package com.codeatlas.ai;

import com.codeatlas.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Set;

/**
 * Validates custom OpenAI-compatible base URLs and blocks SSRF targets
 * (non-HTTPS schemes, localhost, private networks, link-local, and cloud metadata endpoints).
 */
@Component
public class CustomEndpointValidator {

    private static final Set<String> BLOCKED_HOSTNAMES = Set.of(
            "localhost",
            "localhost.localdomain",
            "ip6-localhost",
            "metadata.google.internal",
            "metadata",
            "169.254.169.254"
    );

    @FunctionalInterface
    public interface HostAddressResolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private final HostAddressResolver hostAddressResolver;

    public CustomEndpointValidator() {
        this(InetAddress::getAllByName);
    }

    public CustomEndpointValidator(HostAddressResolver hostAddressResolver) {
        this.hostAddressResolver = hostAddressResolver;
    }

    public String validateAndNormalize(String rawBaseUrl) {
        if (rawBaseUrl == null || rawBaseUrl.isBlank()) {
            throw new BadRequestException("Custom API base URL is required for custom providers");
        }

        URI uri;
        try {
            uri = URI.create(rawBaseUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid custom API base URL format");
        }

        if (uri.getScheme() == null || !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new BadRequestException("Custom API base URL must use https://");
        }
        if (uri.getRawUserInfo() != null) {
            throw new BadRequestException("Custom API base URL must not contain embedded credentials");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new BadRequestException("Custom API base URL must not contain query parameters or fragments");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BadRequestException("Custom API base URL must include a valid host");
        }

        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (BLOCKED_HOSTNAMES.contains(normalizedHost)
                || normalizedHost.endsWith(".localhost")
                || normalizedHost.endsWith(".local")
                || normalizedHost.endsWith(".internal")) {
            throw new BadRequestException("Custom API base URL host is not permitted");
        }

        InetAddress[] addresses;
        try {
            addresses = hostAddressResolver.resolve(normalizedHost);
        } catch (UnknownHostException ex) {
            throw new BadRequestException("Custom API base URL host could not be resolved");
        }

        if (addresses == null || addresses.length == 0) {
            throw new BadRequestException("Custom API base URL host could not be resolved");
        }

        for (InetAddress address : addresses) {
            if (isDisallowedAddress(address)) {
                throw new BadRequestException("Custom API base URL cannot target private, loopback, or metadata network addresses");
            }
        }

        String normalizedPath = uri.getPath() == null ? "" : uri.getPath().replaceAll("/+$", "");
        String portSuffix = uri.getPort() != -1 ? ":" + uri.getPort() : "";
        return "https://" + normalizedHost + portSuffix + normalizedPath;
    }

    private static boolean isDisallowedAddress(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return true;
        }

        byte[] raw = address.getAddress();
        if (raw.length == 4) {
            int first = raw[0] & 0xFF;
            int second = raw[1] & 0xFF;
            // 100.64.0.0/10 (Carrier-Grade NAT) and 0.0.0.0/8
            if (first == 0 || (first == 100 && second >= 64 && second <= 127)) {
                return true;
            }
        } else if (raw.length == 16) {
            int first = raw[0] & 0xFF;
            // IPv6 Unique Local Address fc00::/7
            if ((first & 0xFE) == 0xFC) {
                return true;
            }
        }
        return false;
    }
}
