package com.battleship.util;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Потокобезопасный журнал событий сервера, записывающий события с временными метками в server.log.
 */
public class GameLogger {
    private static final String DEFAULT_LOG_FILE = "server.log";
    private static final DateTimeFormatter FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final String logFilePath;

    public GameLogger() {
        this(DEFAULT_LOG_FILE);
    }

    public GameLogger(String logFilePath) {
        this.logFilePath = logFilePath;
    }

    public synchronized void log(String message) {
        String timestamp = LocalDateTime.now().format(FORMATTER);
        String line = "[" + timestamp + "] " + message;
        System.out.println(line);
        try (PrintWriter out = new PrintWriter(
                new FileWriter(logFilePath, StandardCharsets.UTF_8, true))) {
            out.println(line);
        } catch (IOException e) {
            System.err.println("Ошибка записи в журнал " + logFilePath + ": " + e.getMessage());
        }
    }

    public void logClientConnected(String address) {
        log("Подсоединился клиент с адреса " + address);
    }

    public void logGameEvent(int gameId, String event) {
        log("[Партия #" + gameId + "] " + event);
    }
}
