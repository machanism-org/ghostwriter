package org.machanism.machai.gw.processor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class LoggingConfigTest {

    private static final String LEVEL_PROPERTY = "org.slf4j.simpleLogger.defaultLogLevel";

    private final ClassLoader originalContextClassLoader = Thread.currentThread().getContextClassLoader();
    private final String originalLevel = System.getProperty(LEVEL_PROPERTY);

    @AfterEach
    void restoreGlobalState() {
        Thread.currentThread().setContextClassLoader(originalContextClassLoader);
        if (originalLevel == null) {
            System.clearProperty(LEVEL_PROPERTY);
        } else {
            System.setProperty(LEVEL_PROPERTY, originalLevel);
        }
    }

    @Test
    void applyClasspathResourceLoadsPrefixedPropertiesAndKeepsExistingValuesByDefault() throws IOException {
        // Arrange
        System.setProperty(LEVEL_PROPERTY, "warn");
        installResource("# logger config\norg.slf4j.simpleLogger.defaultLogLevel = debug  \nother.setting=ignored\n");

        // Act
        LoggingConfig.applyClasspathResource("/logging-test.properties");

        // Assert
        assertEquals("warn", System.getProperty(LEVEL_PROPERTY));
    }

    @Test
    void applyClasspathResourceCanOverrideExistingPropertiesAndTrimsValues() throws IOException {
        // Arrange
        System.setProperty(LEVEL_PROPERTY, "warn");
        installResource("org.slf4j.simpleLogger.defaultLogLevel = debug  \nother.setting=ignored\n");

        // Act
        LoggingConfig.applyClasspathResource("logging-test.properties", true);

        // Assert
        assertEquals("debug", System.getProperty(LEVEL_PROPERTY));
    }

    @Test
    void applyClasspathResourceReportsMissingResource() {
        // Arrange
        installResource(null);

        // Act + Assert
        IOException exception = assertThrows(IOException.class,
                () -> LoggingConfig.applyClasspathResource("missing-logging-test.properties"));
        assertEquals("Resource not found on classpath: missing-logging-test.properties", exception.getMessage());
    }

    @Test
    void applyClasspathResourceRejectsNullResourceName() {
        // Act + Assert
        assertThrows(NullPointerException.class, () -> LoggingConfig.applyClasspathResource(null, false));
    }

    private void installResource(String content) {
        Thread.currentThread().setContextClassLoader(new ClassLoader(null) {
            @Override
            public InputStream getResourceAsStream(String name) {
                if (content == null || !"logging-test.properties".equals(name)) {
                    return null;
                }
                return new java.io.ByteArrayInputStream(content.getBytes(StandardCharsets.ISO_8859_1));
            }
        });
    }
}
