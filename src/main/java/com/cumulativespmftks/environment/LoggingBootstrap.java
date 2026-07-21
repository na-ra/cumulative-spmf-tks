package com.cumulativespmftks.environment;

import java.io.IOException;
import java.io.InputStream;
import java.util.logging.LogManager;
import java.util.logging.Logger;

/**
 * Loads {@code logging.properties} from the classpath once at startup so the whole
 * application shares the same compact console format, without depending on an
 * external logging framework.
 */
public final class LoggingBootstrap {

    private static volatile boolean initialized = false;

    private LoggingBootstrap() {
    }

    public static synchronized void initialize() {
        if (initialized) {
            return;
        }
        try (InputStream config = LoggingBootstrap.class.getResourceAsStream("/logging.properties")) {
            if (config != null) {
                LogManager.getLogManager().readConfiguration(config);
            }
        } catch (IOException e) {
            Logger.getLogger(LoggingBootstrap.class.getName())
                    .warning("Failed to load logging.properties, using JVM defaults: " + e.getMessage());
        }
        initialized = true;
    }
}
