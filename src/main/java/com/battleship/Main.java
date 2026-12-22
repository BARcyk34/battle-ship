package com.battleship;

import com.battleship.server.GameServer;
import com.battleship.ui.ConsoleUI;
import com.battleship.ui.GuiClientFrame;

import javax.swing.SwingUtilities;
import java.util.Scanner;

/**
 * Точка входа приложения: запуск сервера либо клиента (графического или консольного).
 */
public class Main {
    public static void main(String[] args) {
        if (args.length > 0) {
            String mode = args[0].toLowerCase();
            switch (mode) {
                case "server", "--server", "-s" -> {
                    int port = args.length > 1 ? Integer.parseInt(args[1]) : GameServer.DEFAULT_PORT;
                    new GameServer(port).start();
                    return;
                }
                case "console", "--console", "-c" -> {
                    new ConsoleUI().start();
                    return;
                }
                case "gui", "--gui", "-g" -> {
                    SwingUtilities.invokeLater(() -> new GuiClientFrame().setVisible(true));
                    return;
                }
                default -> printUsage();
            }
        }

        // Интерактивный выбор режима при запуске без аргументов
        System.out.println("=== МОРСКОЙ БОЙ ===");
        System.out.println("1. Запустить сервер (порт 8080)");
        System.out.println("2. Запустить графический клиент (Swing GUI)");
        System.out.println("3. Запустить консольный клиент");
        System.out.print("Выберите режим [2]: ");

        Scanner scanner = new Scanner(System.in);
        String choice = scanner.hasNextLine() ? scanner.nextLine().trim() : "2";
        switch (choice) {
            case "1" -> new GameServer(GameServer.DEFAULT_PORT).start();
            case "3" -> new ConsoleUI().start();
            default -> SwingUtilities.invokeLater(() -> new GuiClientFrame().setVisible(true));
        }
    }

    private static void printUsage() {
        System.out.println("Использование:");
        System.out.println("  java -jar battleship-network-1.0.0.jar server [port]");
        System.out.println("  java -jar battleship-network-1.0.0.jar gui");
        System.out.println("  java -jar battleship-network-1.0.0.jar console");
    }
}
