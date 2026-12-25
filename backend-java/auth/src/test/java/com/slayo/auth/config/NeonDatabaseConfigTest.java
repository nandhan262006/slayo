package com.slayo.auth.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NeonDatabaseConfigTest {

    @Test
    void convertsNeonPostgresUrlToJdbcUrlAndCredentials() {
        NeonDatabaseConfig.ParsedUrl parsed = NeonDatabaseConfig.parse(
                "postgresql://neondb_owner:s3cr%40t@ep-cool-band-123-pooler.aws.neon.tech/neondb?sslmode=require");

        assertEquals(
                "jdbc:postgresql://ep-cool-band-123-pooler.aws.neon.tech/neondb?sslmode=require",
                parsed.jdbcUrl());
        assertEquals("neondb_owner", parsed.username());
        assertEquals("s3cr@t", parsed.password());
    }

    @Test
    void stripsQuotesAroundEnvFileValues() {
        NeonDatabaseConfig.ParsedUrl parsed = NeonDatabaseConfig.parse(
                "\"postgresql://neondb_owner:pass@ep-test-pooler.aws.neon.tech/neondb?sslmode=require\"");

        assertEquals(
                "jdbc:postgresql://ep-test-pooler.aws.neon.tech/neondb?sslmode=require",
                parsed.jdbcUrl());
        assertEquals("neondb_owner", parsed.username());
    }

    @Test
    void addsSslModeWhenMissingAndPreservesPort() {
        NeonDatabaseConfig.ParsedUrl parsed = NeonDatabaseConfig.parse(
                "postgres://user:pass@localhost:5433/slayo_auth");

        assertEquals("jdbc:postgresql://localhost:5433/slayo_auth?sslmode=require", parsed.jdbcUrl());
        assertEquals("user", parsed.username());
        assertEquals("pass", parsed.password());
    }
}
