package com.codeatlas.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

import javax.net.ssl.HandshakeCompletedListener;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketAddress;
import java.net.SocketException;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/**
 * {@link SimpleClientHttpRequestFactory} configured with bounded multi-IP failover
 * (Happy-Eyeballs-style address cycling) for HTTPS connections.
 *
 * <p>Standard JDK {@code HttpClient} and {@code HttpURLConnection} attempt only a single
 * DNS-ordered IP per connect call, hanging until the full connect timeout when an edge IP
 * (e.g. a Fastly/GitHub Anycast node) drops SYN packets. This factory probes candidate
 * addresses with a short per-address TCP connect timeout, caches the working IP per host,
 * demotes unreachable IPs temporarily, and wraps the connected socket with the default
 * {@link SSLSocketFactory} so SNI and full X.509/PKIX verification remain strictly enforced.
 */
public class HappyEyeballsHttpRequestFactory extends SimpleClientHttpRequestFactory {

    private static final Logger log = LoggerFactory.getLogger(HappyEyeballsHttpRequestFactory.class);
    private static final Duration FAILED_IP_COOLDOWN = Duration.ofMinutes(5);
    private static final int MAX_ADDRESS_ATTEMPTS = 4;

    private final int perAddressTimeoutMs;
    private final Function<String, InetAddress[]> addressResolver;
    private final Clock clock;
    private final Map<String, InetAddress> healthyAddressByHost = new ConcurrentHashMap<>();
    private final Map<String, Instant> failedAddressExpiry = new ConcurrentHashMap<>();
    private final FailoverSslSocketFactory sslSocketFactory;

    public HappyEyeballsHttpRequestFactory(int connectTimeoutMs, int perAddressTimeoutMs, int readTimeoutMs) {
        this(
                connectTimeoutMs,
                perAddressTimeoutMs,
                readTimeoutMs,
                (SSLSocketFactory) SSLSocketFactory.getDefault(),
                HappyEyeballsHttpRequestFactory::defaultResolveAll,
                Clock.systemUTC()
        );
    }

    HappyEyeballsHttpRequestFactory(
            int connectTimeoutMs,
            int perAddressTimeoutMs,
            int readTimeoutMs,
            SSLSocketFactory delegateFactory,
            Function<String, InetAddress[]> addressResolver,
            Clock clock
    ) {
        setConnectTimeout(Math.max(500, connectTimeoutMs));
        setReadTimeout(Math.max(1000, readTimeoutMs));
        this.perAddressTimeoutMs = Math.max(500, Math.min(perAddressTimeoutMs, Math.max(500, connectTimeoutMs)));
        this.addressResolver = Objects.requireNonNull(addressResolver);
        this.clock = Objects.requireNonNull(clock);
        this.sslSocketFactory = new FailoverSslSocketFactory(Objects.requireNonNull(delegateFactory));
    }

    @Override
    protected void prepareConnection(HttpURLConnection connection, String httpMethod) throws IOException {
        super.prepareConnection(connection, httpMethod);
        if (connection instanceof HttpsURLConnection https) {
            https.setSSLSocketFactory(sslSocketFactory);
        }
    }

    HttpURLConnection openManagedConnection(java.net.URL url, int readTimeoutOverrideMs) throws IOException {
        HttpURLConnection connection = openConnection(url, null);
        prepareConnection(connection, "GET");
        connection.setInstanceFollowRedirects(false);
        if (readTimeoutOverrideMs > 0) {
            connection.setReadTimeout(readTimeoutOverrideMs);
        }
        return connection;
    }

    SSLSocketFactory getSslSocketFactory() {
        return sslSocketFactory;
    }

    List<InetAddress> orderCandidates(String host, InetAddress[] resolved) {
        Instant now = clock.instant();
        failedAddressExpiry.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));

        Set<InetAddress> unique = new LinkedHashSet<>();
        if (resolved != null) {
            for (InetAddress addr : resolved) {
                if (addr != null) {
                    unique.add(addr);
                }
            }
        }

        List<InetAddress> healthyFirst = new ArrayList<>(unique.size());
        List<InetAddress> coolingDown = new ArrayList<>();

        InetAddress cachedHealthy = healthyAddressByHost.get(host);
        if (cachedHealthy != null && unique.contains(cachedHealthy) && !isCoolingDown(cachedHealthy, now)) {
            healthyFirst.add(cachedHealthy);
        }

        for (InetAddress addr : unique) {
            if (addr.equals(cachedHealthy) && !isCoolingDown(addr, now)) {
                continue;
            }
            if (isCoolingDown(addr, now)) {
                coolingDown.add(addr);
            } else {
                healthyFirst.add(addr);
            }
        }

        healthyFirst.addAll(coolingDown);
        return healthyFirst;
    }

    Socket connectWithFailover(String host, int port, int requestedTimeoutMs) throws IOException {
        InetAddress[] resolved = addressResolver.apply(host);
        List<InetAddress> candidates = orderCandidates(host, resolved);
        if (candidates.isEmpty()) {
            throw new UnknownHostException(host);
        }

        int attemptBudget = Math.min(candidates.size(), MAX_ADDRESS_ATTEMPTS);
        int effectivePerAttempt = requestedTimeoutMs > 0
                ? Math.min(perAddressTimeoutMs, requestedTimeoutMs)
                : perAddressTimeoutMs;

        IOException lastFailure = null;
        for (int i = 0; i < attemptBudget; i++) {
            InetAddress candidate = candidates.get(i);
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress(candidate, port), effectivePerAttempt);
                markHealthy(host, candidate);
                return socket;
            } catch (IOException ex) {
                closeQuietly(socket);
                markFailed(host, candidate);
                lastFailure = ex;
                log.warn("TCP connect attempt {}/{} failed host={} ip={} error={}",
                        i + 1, attemptBudget, host, candidate.getHostAddress(), ex.getMessage());
            }
        }

        throw lastFailure != null ? lastFailure : new IOException("Unable to connect to " + host + ":" + port);
    }

    void markHealthy(String host, InetAddress addr) {
        healthyAddressByHost.put(host, addr);
        failedAddressExpiry.remove(addr.getHostAddress());
    }

    void markFailed(String host, InetAddress addr) {
        healthyAddressByHost.remove(host, addr);
        failedAddressExpiry.put(addr.getHostAddress(), clock.instant().plus(FAILED_IP_COOLDOWN));
    }

    private boolean isCoolingDown(InetAddress addr, Instant now) {
        Instant expiresAt = failedAddressExpiry.get(addr.getHostAddress());
        return expiresAt != null && expiresAt.isAfter(now);
    }

    private static InetAddress[] defaultResolveAll(String host) {
        try {
            return InetAddress.getAllByName(host);
        } catch (UnknownHostException ex) {
            throw new IllegalStateException("DNS lookup failed for " + host, ex);
        }
    }

    private static void closeQuietly(Socket socket) {
        if (socket == null) {
            return;
        }
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private final class FailoverSslSocketFactory extends SSLSocketFactory {

        private final SSLSocketFactory delegate;

        private FailoverSslSocketFactory(SSLSocketFactory delegate) {
            this.delegate = delegate;
        }

        @Override
        public String[] getDefaultCipherSuites() {
            return delegate.getDefaultCipherSuites();
        }

        @Override
        public String[] getSupportedCipherSuites() {
            return delegate.getSupportedCipherSuites();
        }

        @Override
        public Socket createSocket() {
            return new FailoverSslSocket(delegate);
        }

        @Override
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            return delegate.createSocket(s, host, port, autoClose);
        }

        @Override
        public Socket createSocket(String host, int port) throws IOException {
            Socket tcp = connectWithFailover(host, port, perAddressTimeoutMs);
            try {
                return delegate.createSocket(tcp, host, port, true);
            } catch (IOException | RuntimeException ex) {
                closeQuietly(tcp);
                throw ex;
            }
        }

        @Override
        public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException {
            Socket tcp = connectWithFailover(host, port, perAddressTimeoutMs);
            try {
                return delegate.createSocket(tcp, host, port, true);
            } catch (IOException | RuntimeException ex) {
                closeQuietly(tcp);
                throw ex;
            }
        }

        @Override
        public Socket createSocket(InetAddress address, int port) throws IOException {
            return delegate.createSocket(address, port);
        }

        @Override
        public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort)
                throws IOException {
            return delegate.createSocket(address, port, localAddress, localPort);
        }
    }

    /**
     * Lazy-connected SSLSocket used by {@link HttpsURLConnection} so multi-IP TCP failover
     * happens inside {@link #connect(SocketAddress, int)} while keeping the hostname intact
     * for SNI and TLS certificate validation.
     */
    private final class FailoverSslSocket extends SSLSocket {

        private final SSLSocketFactory delegateFactory;
        private final List<HandshakeCompletedListener> listeners = new CopyOnWriteArrayList<>();

        private volatile SSLSocket delegate;
        private boolean closed;
        private Integer pendingSoTimeout;
        private Boolean pendingTcpNoDelay;
        private Boolean pendingUseClientMode;
        private Boolean pendingNeedClientAuth;
        private Boolean pendingWantClientAuth;
        private Boolean pendingEnableSessionCreation;
        private String[] pendingProtocols;
        private String[] pendingCipherSuites;
        private SSLParameters pendingSslParameters;
        private SSLSocket optionHolder;

        private FailoverSslSocket(SSLSocketFactory delegateFactory) {
            this.delegateFactory = delegateFactory;
        }

        @Override
        public void connect(SocketAddress endpoint) throws IOException {
            connect(endpoint, perAddressTimeoutMs);
        }

        @Override
        public synchronized void connect(SocketAddress endpoint, int timeout) throws IOException {
            if (closed) {
                throw new SocketException("Socket is closed");
            }
            if (!(endpoint instanceof InetSocketAddress inet)) {
                throw new IllegalArgumentException("Unsupported SocketAddress: " + endpoint);
            }
            String host = inet.getHostString();
            int port = inet.getPort();
            Socket plainSocket = connectWithFailover(host, port, timeout);
            try {
                SSLSocket ssl = (SSLSocket) delegateFactory.createSocket(plainSocket, host, port, true);
                applyPendingSettings(ssl);
                this.delegate = ssl;
            } catch (IOException | RuntimeException ex) {
                closeQuietly(plainSocket);
                throw ex;
            }
        }

        private synchronized SSLSocket getOrCreateOptionHolder() {
            if (delegate != null) {
                return delegate;
            }
            if (optionHolder == null) {
                try {
                    optionHolder = (SSLSocket) delegateFactory.createSocket();
                } catch (IOException ex) {
                    throw new IllegalStateException("Unable to inspect default SSLSocket capabilities", ex);
                }
            }
            return optionHolder;
        }

        private void applyPendingSettings(SSLSocket ssl) throws SocketException {
            if (pendingSoTimeout != null) {
                ssl.setSoTimeout(pendingSoTimeout);
            }
            if (pendingTcpNoDelay != null) {
                ssl.setTcpNoDelay(pendingTcpNoDelay);
            }
            if (pendingProtocols != null) {
                ssl.setEnabledProtocols(pendingProtocols);
            }
            if (pendingCipherSuites != null) {
                ssl.setEnabledCipherSuites(pendingCipherSuites);
            }
            if (pendingSslParameters != null) {
                ssl.setSSLParameters(pendingSslParameters);
            }
            if (pendingUseClientMode != null) {
                ssl.setUseClientMode(pendingUseClientMode);
            }
            if (pendingNeedClientAuth != null) {
                ssl.setNeedClientAuth(pendingNeedClientAuth);
            }
            if (pendingWantClientAuth != null) {
                ssl.setWantClientAuth(pendingWantClientAuth);
            }
            if (pendingEnableSessionCreation != null) {
                ssl.setEnableSessionCreation(pendingEnableSessionCreation);
            }
            for (HandshakeCompletedListener listener : listeners) {
                ssl.addHandshakeCompletedListener(listener);
            }
            closeQuietly(optionHolder);
            optionHolder = null;
        }

        private SSLSocket requireConnected() throws IOException {
            SSLSocket current = this.delegate;
            if (current == null) {
                throw new SocketException("Socket is not connected");
            }
            return current;
        }

        @Override
        public synchronized void close() throws IOException {
            closed = true;
            if (delegate != null) {
                delegate.close();
            }
            if (optionHolder != null) {
                optionHolder.close();
            }
        }

        @Override
        public boolean isClosed() {
            return closed || (delegate != null && delegate.isClosed());
        }

        @Override
        public boolean isConnected() {
            return delegate != null && delegate.isConnected();
        }

        @Override
        public InputStream getInputStream() throws IOException {
            return requireConnected().getInputStream();
        }

        @Override
        public OutputStream getOutputStream() throws IOException {
            return requireConnected().getOutputStream();
        }

        @Override
        public synchronized void setSoTimeout(int timeout) throws SocketException {
            if (delegate != null) {
                delegate.setSoTimeout(timeout);
            } else {
                pendingSoTimeout = timeout;
            }
        }

        @Override
        public synchronized int getSoTimeout() throws SocketException {
            if (delegate != null) {
                return delegate.getSoTimeout();
            }
            return pendingSoTimeout != null ? pendingSoTimeout : 0;
        }

        @Override
        public synchronized void setTcpNoDelay(boolean on) throws SocketException {
            if (delegate != null) {
                delegate.setTcpNoDelay(on);
            } else {
                pendingTcpNoDelay = on;
            }
        }

        @Override
        public synchronized boolean getTcpNoDelay() throws SocketException {
            if (delegate != null) {
                return delegate.getTcpNoDelay();
            }
            return Boolean.TRUE.equals(pendingTcpNoDelay);
        }

        @Override
        public InetAddress getInetAddress() {
            return delegate != null ? delegate.getInetAddress() : null;
        }

        @Override
        public InetAddress getLocalAddress() {
            return delegate != null ? delegate.getLocalAddress() : null;
        }

        @Override
        public int getPort() {
            return delegate != null ? delegate.getPort() : 0;
        }

        @Override
        public int getLocalPort() {
            return delegate != null ? delegate.getLocalPort() : -1;
        }

        @Override
        public SocketAddress getRemoteSocketAddress() {
            return delegate != null ? delegate.getRemoteSocketAddress() : null;
        }

        @Override
        public SocketAddress getLocalSocketAddress() {
            return delegate != null ? delegate.getLocalSocketAddress() : null;
        }

        @Override
        public void shutdownInput() throws IOException {
            requireConnected().shutdownInput();
        }

        @Override
        public void shutdownOutput() throws IOException {
            requireConnected().shutdownOutput();
        }

        @Override
        public String[] getSupportedCipherSuites() {
            return delegate != null ? delegate.getSupportedCipherSuites() : getOrCreateOptionHolder().getSupportedCipherSuites();
        }

        @Override
        public String[] getEnabledCipherSuites() {
            if (delegate != null) {
                return delegate.getEnabledCipherSuites();
            }
            return pendingCipherSuites != null
                    ? pendingCipherSuites.clone()
                    : getOrCreateOptionHolder().getEnabledCipherSuites();
        }

        @Override
        public synchronized void setEnabledCipherSuites(String[] suites) {
            if (delegate != null) {
                delegate.setEnabledCipherSuites(suites);
            } else {
                pendingCipherSuites = suites != null ? suites.clone() : null;
            }
        }

        @Override
        public String[] getSupportedProtocols() {
            return delegate != null ? delegate.getSupportedProtocols() : getOrCreateOptionHolder().getSupportedProtocols();
        }

        @Override
        public String[] getEnabledProtocols() {
            if (delegate != null) {
                return delegate.getEnabledProtocols();
            }
            return pendingProtocols != null
                    ? pendingProtocols.clone()
                    : getOrCreateOptionHolder().getEnabledProtocols();
        }

        @Override
        public synchronized void setEnabledProtocols(String[] protocols) {
            if (delegate != null) {
                delegate.setEnabledProtocols(protocols);
            } else {
                pendingProtocols = protocols != null ? protocols.clone() : null;
            }
        }

        @Override
        public SSLSession getSession() {
            return delegate != null ? delegate.getSession() : getOrCreateOptionHolder().getSession();
        }

        @Override
        public SSLSession getHandshakeSession() {
            return delegate != null ? delegate.getHandshakeSession() : null;
        }

        @Override
        public void addHandshakeCompletedListener(HandshakeCompletedListener listener) {
            if (delegate != null) {
                delegate.addHandshakeCompletedListener(listener);
            } else {
                listeners.add(listener);
            }
        }

        @Override
        public void removeHandshakeCompletedListener(HandshakeCompletedListener listener) {
            if (delegate != null) {
                delegate.removeHandshakeCompletedListener(listener);
            } else {
                listeners.remove(listener);
            }
        }

        @Override
        public void startHandshake() throws IOException {
            requireConnected().startHandshake();
        }

        @Override
        public synchronized void setUseClientMode(boolean mode) {
            if (delegate != null) {
                delegate.setUseClientMode(mode);
            } else {
                pendingUseClientMode = mode;
            }
        }

        @Override
        public synchronized boolean getUseClientMode() {
            return delegate != null
                    ? delegate.getUseClientMode()
                    : (pendingUseClientMode != null ? pendingUseClientMode : true);
        }

        @Override
        public synchronized void setNeedClientAuth(boolean need) {
            if (delegate != null) {
                delegate.setNeedClientAuth(need);
            } else {
                pendingNeedClientAuth = need;
            }
        }

        @Override
        public synchronized boolean getNeedClientAuth() {
            return delegate != null ? delegate.getNeedClientAuth() : Boolean.TRUE.equals(pendingNeedClientAuth);
        }

        @Override
        public synchronized void setWantClientAuth(boolean want) {
            if (delegate != null) {
                delegate.setWantClientAuth(want);
            } else {
                pendingWantClientAuth = want;
            }
        }

        @Override
        public synchronized boolean getWantClientAuth() {
            return delegate != null ? delegate.getWantClientAuth() : Boolean.TRUE.equals(pendingWantClientAuth);
        }

        @Override
        public synchronized void setEnableSessionCreation(boolean flag) {
            if (delegate != null) {
                delegate.setEnableSessionCreation(flag);
            } else {
                pendingEnableSessionCreation = flag;
            }
        }

        @Override
        public synchronized boolean getEnableSessionCreation() {
            return delegate != null
                    ? delegate.getEnableSessionCreation()
                    : (pendingEnableSessionCreation != null ? pendingEnableSessionCreation : true);
        }

        @Override
        public synchronized SSLParameters getSSLParameters() {
            if (delegate != null) {
                return delegate.getSSLParameters();
            }
            return pendingSslParameters != null
                    ? pendingSslParameters
                    : getOrCreateOptionHolder().getSSLParameters();
        }

        @Override
        public synchronized void setSSLParameters(SSLParameters params) {
            if (delegate != null) {
                delegate.setSSLParameters(params);
            } else {
                pendingSslParameters = params;
            }
        }

        @Override
        public String getApplicationProtocol() {
            return delegate != null ? delegate.getApplicationProtocol() : "";
        }

        @Override
        public String getHandshakeApplicationProtocol() {
            return delegate != null ? delegate.getHandshakeApplicationProtocol() : "";
        }
    }
}
