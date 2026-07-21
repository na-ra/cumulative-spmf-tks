package com.cumulativespmftks.environment;

import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.util.logging.Formatter;
import java.util.logging.LogRecord;

/**
 * Compact single-line log format: {@code 2026-07-18 20:24:10 [INFO ] logger - message}.
 * Avoids pulling in an external logging framework while keeping output readable both on
 * the console and inside {@code experiment.log}.
 */
public final class SimpleLogFormatter extends Formatter {

    private static final DateTimeFormatter TIMESTAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    @Override
    public String format(LogRecord record) {
        String timestamp = TIMESTAMP_FORMAT.format(record.getInstant());
        String level = String.format("%-5s", record.getLevel().getName());
        String logger = shortLoggerName(record.getLoggerName());
        String message = formatMessage(record);

        StringBuilder line = new StringBuilder(128);
        line.append(timestamp).append(" [").append(level).append("] ")
                .append(logger).append(" - ").append(message).append(System.lineSeparator());

        if (record.getThrown() != null) {
            java.io.StringWriter sw = new java.io.StringWriter();
            record.getThrown().printStackTrace(new java.io.PrintWriter(sw));
            line.append(sw);
        }
        return line.toString();
    }

    private String shortLoggerName(String loggerName) {
        if (loggerName == null) {
            return "-";
        }
        int lastDot = loggerName.lastIndexOf('.');
        return lastDot == -1 ? loggerName : loggerName.substring(lastDot + 1);
    }
}
