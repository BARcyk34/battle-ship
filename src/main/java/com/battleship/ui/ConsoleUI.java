package com.battleship.ui;

import com.battleship.client.BattleshipClient;
import com.battleship.client.GameListener;
import com.battleship.model.Board;
import com.battleship.model.Cell;
import com.battleship.model.Direction;
import com.battleship.model.GameSession;
import com.battleship.model.ShootResult;

import java.io.IOException;
import java.util.List;
import java.util.Scanner;

/**
 * Текстовый (консольный) интерфейс клиента.
 */
public class ConsoleUI implements GameListener {
    private static final String[] COL_LABELS = {"А", "Б", "В", "Г", "Д", "Е", "Ж", "З", "И", "К"};

    private final BattleshipClient client;
    private final Scanner scanner;
    private final Board ownBoard = new Board();
    private final Board enemyBoard = new Board();

    private volatile boolean inGame = false;
    private volatile boolean placingPhase = false;
    private volatile boolean yourTurn = false;
    private volatile boolean gameOver = false;
    private int radarLeft = GameSession.INITIAL_RADAR_CHARGES;
    private int strikeLeft = GameSession.INITIAL_LINE_STRIKE_CHARGES;
    private int wins = 0;
    private int losses = 0;

    public ConsoleUI() {
        this.client = new BattleshipClient();
        this.client.addGameListener(this);
        this.scanner = new Scanner(System.in);
    }

    public void start() {
        System.out.println("=== СЕТЕВАЯ ИГРА «МОРСКОЙ БОЙ» (Консольный клиент) ===");
        System.out.print("Введите адрес сервера [localhost]: ");
        String host = scanner.nextLine().trim();
        if (host.isEmpty()) {
            host = "localhost";
        }
        System.out.print("Введите порт сервера [8080]: ");
        String portStr = scanner.nextLine().trim();
        int port = portStr.isEmpty() ? 8080 : Integer.parseInt(portStr);

        try {
            client.connect(host, port);
            System.out.println("Подключено к серверу " + host + ":" + port);
        } catch (IOException e) {
            System.err.println("Не удалось подключиться к серверу: " + e.getMessage());
            return;
        }

        mainLoop();
    }

    private void mainLoop() {
        while (client.isConnected()) {
            if (!inGame && !placingPhase) {
                System.out.println("\n--- ГЛАВНОЕ МЕНЮ ---");
                System.out.println("1. Список доступных игр");
                System.out.println("2. Создать новую игру");
                System.out.println("3. Присоединиться к игре по ID");
                System.out.println("4. Выход");
                System.out.print("Выберите действие: ");
                String choice = scanner.nextLine().trim();

                switch (choice) {
                    case "1" -> printGameList(client.requestGames());
                    case "2" -> {
                        int id = client.createGame();
                        if (id > 0) {
                            System.out.println("Создана партия #" + id + ". Ожидание второго игрока...");
                            waitForPlacementOrGame();
                        } else {
                            System.out.println("Ошибка создания партии.");
                        }
                    }
                    case "3" -> {
                        System.out.print("Введите ID партии: ");
                        try {
                            int id = Integer.parseInt(scanner.nextLine().trim());
                            if (client.joinGame(id)) {
                                System.out.println("Вы присоединились к партии #" + id + ".");
                                waitForPlacementOrGame();
                            } else {
                                System.out.println("Не удалось подключиться к партии #" + id + ".");
                            }
                        } catch (NumberFormatException e) {
                            System.out.println("Некорректный ID.");
                        }
                    }
                    case "4" -> {
                        client.disconnect();
                        System.out.println("Выход из игры.");
                        return;
                    }
                    default -> System.out.println("Неверный выбор.");
                }
            } else if (inGame) {
                playTurnInput();
            }
        }
    }

    private void waitForPlacementOrGame() {
        while (client.isConnected() && !inGame && !gameOver) {
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    private void playTurnInput() {
        System.out.println("\nКоманды: shoot x y | radar x y | strike x y DIR | chat текст | exit");
        System.out.println("(Координаты x, y от 0 до 9; DIR: LEFT, RIGHT, UP, DOWN, UP_LEFT, UP_RIGHT, DOWN_LEFT, DOWN_RIGHT)");
        System.out.println("Способности — Разведка 3x3: " + radarLeft + ", Серия ударов: " + strikeLeft);
        System.out.print("> ");
        if (!scanner.hasNextLine()) {
            return;
        }
        String line = scanner.nextLine().trim();
        if (line.isEmpty()) {
            return;
        }
        String[] parts = line.split("\\s+");
        String cmd = parts[0].toLowerCase();

        switch (cmd) {
            case "shoot" -> {
                if (!yourTurn) {
                    System.out.println("Сейчас не ваш ход!");
                    return;
                }
                if (parts.length == 3) {
                    try {
                        int x = Integer.parseInt(parts[1]);
                        int y = Integer.parseInt(parts[2]);
                        client.shoot(x, y);
                    } catch (NumberFormatException e) {
                        System.out.println("Некорректные координаты.");
                    }
                } else {
                    System.out.println("Использование: shoot <x> <y>");
                }
            }
            case "radar" -> {
                if (!yourTurn) {
                    System.out.println("Сейчас не ваш ход!");
                    return;
                }
                if (parts.length == 3) {
                    try {
                        int x = Integer.parseInt(parts[1]);
                        int y = Integer.parseInt(parts[2]);
                        if (radarLeft > 0) {
                            radarLeft--;
                        }
                        client.useRadar(x, y);
                    } catch (NumberFormatException e) {
                        System.out.println("Некорректные координаты.");
                    }
                } else {
                    System.out.println("Использование: radar <x> <y>");
                }
            }
            case "strike" -> {
                if (!yourTurn) {
                    System.out.println("Сейчас не ваш ход!");
                    return;
                }
                if (parts.length == 4) {
                    try {
                        int x = Integer.parseInt(parts[1]);
                        int y = Integer.parseInt(parts[2]);
                        Direction dir = Direction.fromString(parts[3]);
                        if (dir == null) {
                            System.out.println("Некорректное направление.");
                            return;
                        }
                        if (strikeLeft > 0) {
                            strikeLeft--;
                        }
                        client.useLineStrike(x, y, dir);
                    } catch (NumberFormatException e) {
                        System.out.println("Некорректные координаты.");
                    }
                } else {
                    System.out.println("Использование: strike <x> <y> <DIR>");
                }
            }
            case "chat" -> {
                if (parts.length > 1) {
                    client.sendChat(line.substring(4).trim());
                }
            }
            case "rematch" -> client.requestRematch();
            case "exit" -> {
                client.disconnect();
                inGame = false;
            }
            default -> System.out.println("Неизвестная команда.");
        }
    }

    public void renderBoard(Board own, Board enemy) {
        System.out.println("\n      ВАШЕ ПОЛЕ                           ПОЛЕ ПРОТИВНИКА");
        System.out.print("   ");
        for (int i = 0; i < Board.SIZE; i++) {
            System.out.print(i + " ");
        }
        System.out.print("          ");
        for (int i = 0; i < Board.SIZE; i++) {
            System.out.print(i + " ");
        }
        System.out.println();

        for (int y = 0; y < Board.SIZE; y++) {
            System.out.printf("%2d ", y);
            for (int x = 0; x < Board.SIZE; x++) {
                System.out.print(symbolFor(own.getCell(x, y).getState()) + " ");
            }
            System.out.print("       ");
            System.out.printf("%2d ", y);
            for (int x = 0; x < Board.SIZE; x++) {
                System.out.print(symbolFor(enemy.getCell(x, y).getState()) + " ");
            }
            System.out.println();
        }
    }

    private char symbolFor(Cell.State state) {
        return switch (state) {
            case EMPTY -> '~';
            case SHIP -> '#';
            case MISS -> '.';
            case HIT, SUNK -> 'X';
            case RADAR_SHIP -> '?';
        };
    }

    public void printGameList(List<String> games) {
        System.out.println("\nДоступные партии:");
        if (games.isEmpty()) {
            System.out.println("  Нет партий в ожидании. Создайте новую!");
            return;
        }
        for (String g : games) {
            String[] p = g.split("\\s+");
            if (p.length >= 2) {
                System.out.println("  Партия #" + p[0] + " (игроков: " + p[1] + "/2)");
            }
        }
    }

    public void printResult(ShootResult r) {
        String label = switch (r.getStatus()) {
            case MISS -> "Мимо";
            case HIT -> "Ранил!";
            case SUNK, ALL_SUNK -> "Убил!";
        };
        System.out.println("Результат (" + COL_LABELS[r.getX()] + (r.getY() + 1) + " / " + r.getX() + "," + r.getY() + "): " + label);
    }

    public void printRadarResult(List<Cell> cells) {
        if (cells.isEmpty()) {
            System.out.println("Разведка 3x3: вражеские корабли в зоне не обнаружены.");
        } else {
            StringBuilder sb = new StringBuilder("Разведка 3x3: обнаружены палубы в клетках ");
            for (int i = 0; i < cells.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append("(").append(cells.get(i).getX()).append(",").append(cells.get(i).getY()).append(")");
            }
            System.out.println(sb);
        }
    }

    @Override
    public void onPlaceShipsRequested() {
        placingPhase = true;
        gameOver = false;
        ownBoard.clear();
        enemyBoard.clear();
        radarLeft = GameSession.INITIAL_RADAR_CHARGES;
        strikeLeft = GameSession.INITIAL_LINE_STRIKE_CHARGES;

        ownBoard.placeShipsRandomly();
        System.out.println("\nОба игрока подключены! Выполнена автоматическая расстановка ваших кораблей:");
        renderBoard(ownBoard, enemyBoard);
        client.sendShips(ownBoard.getShips());
    }

    @Override
    public void onGameStart(boolean yourTurn) {
        this.placingPhase = false;
        this.inGame = true;
        this.yourTurn = yourTurn;
        System.out.println("\n=== ИГРА НАЧАЛАСЬ! ===");
        System.out.println(yourTurn ? "Ваш ход!" : "Ход противника. Ожидайте...");
        renderBoard(ownBoard, enemyBoard);
    }

    @Override
    public void onTurnChanged(boolean yourTurn) {
        this.yourTurn = yourTurn;
        System.out.println(yourTurn ? "\n>>> Ваш ход!" : "\n>>> Ход противника...");
    }

    @Override
    public void onShootResult(ShootResult result, boolean isYourShot) {
        if (isYourShot) {
            enemyBoard.markEnemyShot(result.getX(), result.getY(), result.getStatus());
            System.out.print("[Ваш выстрел] ");
        } else {
            ownBoard.fire(result.getX(), result.getY());
            System.out.print("[Выстрел противника] ");
        }
        printResult(result);
        renderBoard(ownBoard, enemyBoard);
    }

    @Override
    public void onRadarResult(List<Cell> detectedCells) {
        for (Cell c : detectedCells) {
            enemyBoard.markRadarCell(c.getX(), c.getY());
        }
        printRadarResult(detectedCells);
        renderBoard(ownBoard, enemyBoard);
    }

    @Override
    public void onLineStrikeResult(List<ShootResult> results, boolean isYourShot) {
        System.out.println(isYourShot ? "\n[Ваша серия ударов]" : "\n[Серия ударов противника]");
        for (ShootResult r : results) {
            if (isYourShot) {
                enemyBoard.markEnemyShot(r.getX(), r.getY(), r.getStatus());
            } else {
                ownBoard.fire(r.getX(), r.getY());
            }
            printResult(r);
        }
        renderBoard(ownBoard, enemyBoard);
    }

    @Override
    public void onGameOver(boolean win) {
        this.inGame = false;
        this.gameOver = true;
        if (win) {
            wins++;
            System.out.println("\n*** ПОЗДРАВЛЯЕМ! ВЫ ПОБЕДИЛИ! ***");
        } else {
            losses++;
            System.out.println("\n*** ВЫ ПРОИГРАЛИ. ВСЕ ВАШИ КОРАБЛИ ПОТОПЛЕНЫ. ***");
        }
        System.out.println("Текущий счёт (Победы:Поражения): " + wins + ":" + losses);
    }

    @Override
    public void onChatMessage(String text) {
        System.out.println("\n[Чат от противника]: " + text);
    }

    @Override
    public void onPlayerLeft() {
        System.out.println("\nПротивник покинул игру. Партия завершена.");
        inGame = false;
        placingPhase = false;
        gameOver = true;
    }

    @Override
    public void onError(String errorCode) {
        System.out.println("\n[Ошибка сервера]: " + errorCode);
    }
}
