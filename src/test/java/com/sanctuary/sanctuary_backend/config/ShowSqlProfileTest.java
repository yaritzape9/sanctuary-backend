package com.sanctuary.sanctuary_backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/** SQL logging stays off outside the dev profile (roadmap 3.7). No database needed. */
class ShowSqlProfileTest {

    @Test
    void showSqlIsOffByDefault() throws IOException {
        assertThat(load("application.properties").getProperty("spring.jpa.show-sql")).isEqualTo("false");
    }

    @Test
    void showSqlIsOnOnlyInTheDevProfile() throws IOException {
        assertThat(load("application-dev.properties").getProperty("spring.jpa.show-sql")).isEqualTo("true");
    }

    private Properties load(String name) throws IOException {
        return PropertiesLoaderUtils.loadProperties(new ClassPathResource(name));
    }
}
