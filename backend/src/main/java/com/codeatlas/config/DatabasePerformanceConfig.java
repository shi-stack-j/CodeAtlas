package com.codeatlas.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Configuration;

/**
 * Applies MySQL/TiDB JDBC protocol optimizations to HikariCP without affecting
 * H2 in-memory test datasources:
 * - elideSetAutoCommits / useLocalSessionState / useLocalTransactionState eliminate
 *   redundant SET autocommit / SET TRANSACTION READ ONLY / COMMIT round trips across
 *   high-latency cloud DB connections (such as TiDB Cloud Tokyo).
 * - cachePrepStmts / useServerPrepStmts / rewriteBatchedStatements accelerate
 *   repeated lookups and multi-row ingestion/analysis inserts.
 */
@Configuration
public class DatabasePerformanceConfig implements BeanPostProcessor {

    @Override
    public Object postProcessBeforeInitialization(Object bean, String beanName) throws BeansException {
        if (bean instanceof HikariDataSource hikari) {
            String jdbcUrl = hikari.getJdbcUrl();
            if (jdbcUrl != null && jdbcUrl.startsWith("jdbc:mysql:")) {
                hikari.addDataSourceProperty("useLocalSessionState", "true");
                hikari.addDataSourceProperty("elideSetAutoCommits", "true");
                hikari.addDataSourceProperty("useLocalTransactionState", "true");
                hikari.addDataSourceProperty("cachePrepStmts", "true");
                hikari.addDataSourceProperty("prepStmtCacheSize", "250");
                hikari.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
                hikari.addDataSourceProperty("useServerPrepStmts", "true");
                hikari.addDataSourceProperty("rewriteBatchedStatements", "true");
                hikari.addDataSourceProperty("tcpKeepAlive", "true");
            }
        }
        return bean;
    }
}
