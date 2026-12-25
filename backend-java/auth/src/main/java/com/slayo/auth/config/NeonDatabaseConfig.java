package com.slayo.auth.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import javax.sql.DataSource;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Uses the Neon Postgres connection string ({@code DATABASE_URL}) when it is
 * present in the environment, converting the libpq-style URL into the JDBC
 * format Spring/Hikari need. An explicit {@code SPRING_DATASOURCE_URL} still
 * wins so existing deployments keep working. Without either, Spring Boot's
 * normal datasource configuration (H2 for local dev) is used.
 */
@Configuration
@ConditionalOnProperty(name = "DATABASE_URL")
public class NeonDatabaseConfig {

    record ParsedUrl(String jdbcUrl, String username, String password) {
    }

    @Bean
    public DataSource dataSource(Environment environment) {
        String explicitUrl = environment.getProperty("SPRING_DATASOURCE_URL", "").trim();
        HikariConfig config = new HikariConfig();
        config.setPoolName("slayo-neon");

        if (!explicitUrl.isEmpty()) {
            config.setJdbcUrl(explicitUrl);
            String username = environment.getProperty("SPRING_DATASOURCE_USERNAME", "");
            String password = environment.getProperty("SPRING_DATASOURCE_PASSWORD", "");
            if (!username.isBlank()) {
                config.setUsername(username);
            }
            if (!password.isBlank()) {
                config.setPassword(password);
            }
        } else {
            String databaseUrl = environment.getProperty("DATABASE_URL", "");
            ParsedUrl parsed = parse(databaseUrl);
            config.setJdbcUrl(parsed.jdbcUrl());
            if (parsed.username() != null) {
                config.setUsername(parsed.username());
            }
            if (parsed.password() != null) {
                config.setPassword(parsed.password());
            }
        }

        config.setDriverClassName("org.postgresql.Driver");
        config.setMaximumPoolSize(10);
        return new HikariDataSource(config);
    }

    /**
     * Converts {@code postgresql://user:pass@host:port/db?sslmode=require}
     * into the JDBC URL plus separated credentials.
     */
    static ParsedUrl parse(String databaseUrl) {
        if (databaseUrl == null || databaseUrl.isBlank()) {
            throw new IllegalStateException("DATABASE_URL is blank");
        }
        String value = databaseUrl.trim();
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
            value = value.substring(1, value.length() - 1).trim();
        }
        if (!value.startsWith("postgres://") && !value.startsWith("postgresql://")) {
            throw new IllegalStateException(
                    "DATABASE_URL must start with postgres:// or postgresql://");
        }

        URI uri = URI.create(value);
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalStateException("DATABASE_URL is missing a host");
        }

        String username = null;
        String password = null;
        String userInfo = uri.getUserInfo();
        if (userInfo != null && !userInfo.isEmpty()) {
            int separator = userInfo.indexOf(':');
            if (separator >= 0) {
                username = URLDecoder.decode(userInfo.substring(0, separator), StandardCharsets.UTF_8);
                password = URLDecoder.decode(userInfo.substring(separator + 1), StandardCharsets.UTF_8);
            } else {
                username = URLDecoder.decode(userInfo, StandardCharsets.UTF_8);
            }
        }

        StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(host);
        if (uri.getPort() > 0) {
            jdbc.append(':').append(uri.getPort());
        }
        String path = uri.getPath();
        jdbc.append(path == null || path.isEmpty() ? "/" : path);

        String query = uri.getRawQuery();
        List<String> params = new ArrayList<>();
        if (query != null && !query.isBlank()) {
            params.add(query);
        }
        if (query == null || !query.toLowerCase().contains("sslmode=")) {
            params.add("sslmode=require");
        }
        if (!params.isEmpty()) {
            jdbc.append('?').append(String.join("&", params));
        }

        return new ParsedUrl(jdbc.toString(), username, password);
    }
}
