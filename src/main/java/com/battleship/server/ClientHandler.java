package com.battleship.server;

import com.battleship.model.Board;
import com.battleship.model.Cell;
import com.battleship.model.Direction;
import com.battleship.model.GameSession;
import com.battleship.model.Ship;
import com.battleship.model.ShootResult;
import com.battleship.util.GameLogger;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

/**
 * Обработчик одного подключённого клиента в отдельном потоке.
 * Читает текстовые команды протокола через BufferedReader и отправляет ответы через PrintWriter.
 */
public class ClientHandler implements Runnable {
    private final Socket socket;
    private final GameServer server;
    private final String address;
    private PrintWriter out;
    private BufferedReader in;
    private GameSession currentSession;
    private volatile boolean connected = true;

    public ClientHandler(Socket socket, GameServer server) {
        this.socket = socket;
        this.server = server;
        this.address = socket.getRemoteSocketAddress() != null
                ? socket.getRemoteSocketAddress().toString()
                : "unknown";
    }

    /**
     * Конструктор для модульного тестирования игровой сессии без сокета.
     */
    public ClientHandler(String testAddress) {
        this.socket = null;
        this.server = null;
        this.address = testAddress;
    }

    @Override
    public void run() {
        try {
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            String line;
            while (connected && (line = in.readLine()) != null) {
                if (!line.isBlank()) {
                    handleCommand(line.trim());
                }
            }
        } catch (IOException e) {
            if (connected && server != null) {
                server.getLogger().log("Разрыв соединения с клиентом " + address + ": " + e.getMessage());
            }
        } finally {
            cleanupDisconnect();
        }
    }

    public synchronized void sendMessage(String msg) {
        if (out != null) {
            out.println(msg);
        }
    }

    public String getAddress() {
        return address;
    }

    public void handleCommand(String line) {
        String[] parts = line.split("\\s+", 2);
        String command = parts[0].toUpperCase();
        String args = parts.length > 1 ? parts[1].trim() : "";

        switch (command) {
            case "LIST_GAMES" -> handleListGames();
            case "CREATE_GAME" -> handleCreateGame();
            case "JOIN_GAME" -> handleJoinGame(args);
            case "SHIPS" -> handleShips(args);
            case "SHOOT" -> handleShoot(args);
            case "RADAR" -> handleRadar(args);
            case "LINE_STRIKE" -> handleLineStrike(args);
            case "CHAT" -> handleChat(args);
            case "REMATCH" -> handleRematch();
            case "EXIT" -> handleExit();
            default -> {
                logError("Неизвестная команда от " + address + ": " + line);
                sendMessage("ERROR UNKNOWN_COMMAND");
            }
        }
    }

    private void handleListGames() {
        List<GameSession> available = server.getAvailableGames();
        sendMessage("GAMES " + available.size());
        for (GameSession g : available) {
            sendMessage("GAME " + g.getId() + " " + g.getPlayerCount());
        }
        sendMessage("END");
    }

    private void handleCreateGame() {
        if (currentSession != null) {
            leaveCurrentSession();
        }
        GameSession session = server.createGame(this);
        this.currentSession = session;
        sendMessage("GAME_ID " + session.getId());
    }

    private void handleJoinGame(String args) {
        int gameId;
        try {
            gameId = Integer.parseInt(args);
        } catch (NumberFormatException e) {
            logError("Некорректный ID партии от " + address + ": " + args);
            sendMessage("ERROR NO_SUCH_GAME");
            return;
        }

        GameSession target = server.getGame(gameId);
        if (target == null) {
            logError("Попытка подключения к несуществующей партии #" + gameId + " от " + address);
            sendMessage("ERROR NO_SUCH_GAME");
            return;
        }
        if (target.isFull()) {
            logError("Попытка подключения к заполненной партии #" + gameId + " от " + address);
            sendMessage("ERROR GAME_FULL");
            return;
        }

        if (!server.joinGame(gameId, this)) {
            sendMessage("ERROR GAME_FULL");
            return;
        }

        this.currentSession = target;
        sendMessage("OK");
        // Запрашиваем расстановку кораблей у обоих игроков
        for (ClientHandler p : target.getPlayers()) {
            p.sendMessage("PLACE_SHIPS");
        }
    }

    private void handleShips(String args) {
        if (currentSession == null) {
            sendMessage("ERROR NO_ACTIVE_GAME");
            return;
        }
        try {
            List<Ship> ships = Board.parseShips(args);
            currentSession.setBoard(this, ships);
            sendMessage("SHIPS_OK");
            server.getLogger().logGameEvent(currentSession.getId(),
                    "Игрок " + address + " отправил корректную расстановку кораблей.");

            if (currentSession.areBothBoardsReady()) {
                ClientHandler first = currentSession.getCurrentPlayer();
                server.getLogger().logGameEvent(currentSession.getId(),
                        "Игра стартовала! Первый ход: " + first.getAddress());
                for (ClientHandler p : currentSession.getPlayers()) {
                    p.sendMessage("GAME_START " + (p.equals(first) ? "YOUR_TURN" : "OPPONENT_TURN"));
                }
            }
        } catch (IllegalArgumentException e) {
            logError("Некорректная расстановка кораблей от " + address + ": " + e.getMessage());
            sendMessage("ERROR INVALID_SHIPS");
        }
    }

    private void handleShoot(String args) {
        if (currentSession == null || currentSession.getStatus() != GameSession.Status.PLAYING) {
            sendMessage("ERROR GAME_NOT_ACTIVE");
            return;
        }
        if (!this.equals(currentSession.getCurrentPlayer())) {
            logError("Ход вне очереди от " + address + " в партии #" + currentSession.getId());
            sendMessage("ERROR NOT_YOUR_TURN");
            return;
        }

        String[] coords = args.split("\\s+");
        if (coords.length != 2) {
            logError("Некорректные координаты выстрела от " + address + ": " + args);
            sendMessage("ERROR INVALID_COORDINATES");
            return;
        }

        int x;
        int y;
        try {
            x = Integer.parseInt(coords[0]);
            y = Integer.parseInt(coords[1]);
            if (!Board.isValidCoordinate(x, y)) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            logError("Координаты выстрела вне поля от " + address + ": " + args);
            sendMessage("ERROR INVALID_COORDINATES");
            return;
        }

        ShootResult result = currentSession.shoot(x, y);
        String protoStatus = result.toProtocolStatus();
        server.getLogger().logGameEvent(currentSession.getId(),
                "Выстрел игрока " + address + " в (" + x + "," + y + ") -> " + protoStatus);

        ClientHandler opponent = currentSession.getOpponent(this);
        this.sendMessage("RESULT " + x + " " + y + " " + protoStatus + " YOU");
        if (opponent != null) {
            opponent.sendMessage("RESULT " + x + " " + y + " " + protoStatus + " OPPONENT");
        }

        if (result.getStatus() == ShootResult.Status.ALL_SUNK) {
            int winnerNum = currentSession.getPlayerNumber(this);
            server.getLogger().logGameEvent(currentSession.getId(),
                    "Игра завершена. Победитель: " + address + " (Игрок #" + winnerNum + ")");
            this.sendMessage("GAME_OVER WIN");
            if (opponent != null) {
                opponent.sendMessage("GAME_OVER LOSE");
            }
        } else {
            ClientHandler next = currentSession.getCurrentPlayer();
            for (ClientHandler p : currentSession.getPlayers()) {
                p.sendMessage("TURN " + (p.equals(next) ? "YOUR_TURN" : "OPPONENT_TURN"));
            }
        }
    }

    private void handleRadar(String args) {
        if (currentSession == null || currentSession.getStatus() != GameSession.Status.PLAYING) {
            sendMessage("ERROR GAME_NOT_ACTIVE");
            return;
        }
        if (!this.equals(currentSession.getCurrentPlayer())) {
            logError("Попытка разведки вне очереди от " + address);
            sendMessage("ERROR NOT_YOUR_TURN");
            return;
        }

        String[] coords = args.split("\\s+");
        if (coords.length != 2) {
            sendMessage("ERROR INVALID_COORDINATES");
            return;
        }

        int x;
        int y;
        try {
            x = Integer.parseInt(coords[0]);
            y = Integer.parseInt(coords[1]);
            if (!Board.isValidCoordinate(x, y)) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException e) {
            logError("Некорректные координаты разведки от " + address + ": " + args);
            sendMessage("ERROR INVALID_COORDINATES");
            return;
        }

        try {
            List<Cell> detected = currentSession.useRadar(x, y);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < detected.size(); i++) {
                if (i > 0) {
                    sb.append(";");
                }
                sb.append(detected.get(i).getX()).append(",").append(detected.get(i).getY());
            }
            String payload = sb.length() == 0 ? "NONE" : sb.toString();
            server.getLogger().logGameEvent(currentSession.getId(),
                    "Игрок " + address + " применил РАЗВЕДКУ 3x3 в (" + x + "," + y + "), найдено клеток: " + detected.size());
            sendMessage("RADAR_RESULT " + payload);
        } catch (IllegalStateException e) {
            logError("Попытка использовать исчерпанную способность RADAR игроком " + address);
            sendMessage("ERROR NO_ABILITY_LEFT");
        }
    }

    private void handleLineStrike(String args) {
        if (currentSession == null || currentSession.getStatus() != GameSession.Status.PLAYING) {
            sendMessage("ERROR GAME_NOT_ACTIVE");
            return;
        }
        if (!this.equals(currentSession.getCurrentPlayer())) {
            logError("Попытка серии ударов вне очереди от " + address);
            sendMessage("ERROR NOT_YOUR_TURN");
            return;
        }

        String[] parts = args.split("\\s+");
        if (parts.length != 3) {
            sendMessage("ERROR INVALID_PARAMETERS");
            return;
        }

        int x;
        int y;
        Direction dir;
        try {
            x = Integer.parseInt(parts[0]);
            y = Integer.parseInt(parts[1]);
            if (!Board.isValidCoordinate(x, y)) {
                throw new NumberFormatException();
            }
            dir = Direction.fromString(parts[2]);
            if (dir == null) {
                logError("Некорректное направление серии ударов от " + address + ": " + parts[2]);
                sendMessage("ERROR INVALID_DIRECTION");
                return;
            }
        } catch (NumberFormatException e) {
            logError("Некорректные координаты серии ударов от " + address + ": " + args);
            sendMessage("ERROR INVALID_COORDINATES");
            return;
        }

        try {
            List<ShootResult> results = currentSession.useLineStrike(x, y, dir);
            StringBuilder sb = new StringBuilder();
            boolean gameOver = false;
            for (int i = 0; i < results.size(); i++) {
                if (i > 0) {
                    sb.append(";");
                }
                ShootResult r = results.get(i);
                sb.append(r.getX()).append(",").append(r.getY()).append(":").append(r.toProtocolStatus());
                if (r.getStatus() == ShootResult.Status.ALL_SUNK) {
                    gameOver = true;
                }
            }
            String payload = sb.toString();
            server.getLogger().logGameEvent(currentSession.getId(),
                    "Игрок " + address + " применил СЕРИЮ УДАРОВ из (" + x + "," + y + ") " + dir + " -> " + payload);

            ClientHandler opponent = currentSession.getOpponent(this);
            this.sendMessage("STRIKE_RESULT " + payload + " YOU");
            if (opponent != null) {
                opponent.sendMessage("STRIKE_RESULT " + payload + " OPPONENT");
            }

            if (gameOver) {
                server.getLogger().logGameEvent(currentSession.getId(),
                        "Игра завершена серией ударов. Победитель: " + address);
                this.sendMessage("GAME_OVER WIN");
                if (opponent != null) {
                    opponent.sendMessage("GAME_OVER LOSE");
                }
            } else {
                ClientHandler next = currentSession.getCurrentPlayer();
                for (ClientHandler p : currentSession.getPlayers()) {
                    p.sendMessage("TURN " + (p.equals(next) ? "YOUR_TURN" : "OPPONENT_TURN"));
                }
            }
        } catch (IllegalStateException e) {
            logError("Попытка использовать исчерпанную способность LINE_STRIKE игроком " + address);
            sendMessage("ERROR NO_ABILITY_LEFT");
        }
    }

    private void handleChat(String text) {
        if (currentSession == null || text.isEmpty()) {
            return;
        }
        ClientHandler opponent = currentSession.getOpponent(this);
        if (opponent != null) {
            opponent.sendMessage("CHAT " + text);
        }
    }

    private void handleRematch() {
        if (currentSession == null) {
            return;
        }
        ClientHandler opponent = currentSession.getOpponent(this);
        if (opponent == null) {
            sendMessage("ERROR OPPONENT_LEFT");
            return;
        }
        boolean startRematch = currentSession.requestRematch(this);
        if (startRematch) {
            server.getLogger().logGameEvent(currentSession.getId(), "Оба игрока согласились на реванш.");
            for (ClientHandler p : currentSession.getPlayers()) {
                p.sendMessage("REMATCH_START");
                p.sendMessage("PLACE_SHIPS");
            }
        } else {
            sendMessage("REMATCH_WAITING");
            opponent.sendMessage("REMATCH_OFFERED");
        }
    }

    private void handleExit() {
        connected = false;
        leaveCurrentSession();
    }

    private synchronized void leaveCurrentSession() {
        if (currentSession != null) {
            GameSession session = currentSession;
            currentSession = null;
            session.markPlayerLeft(this);
            ClientHandler opponent = session.getOpponent(this);
            if (opponent != null) {
                opponent.sendMessage("PLAYER_LEFT");
            }
            if (server != null) {
                server.getLogger().logGameEvent(session.getId(),
                        "Игрок " + address + " вышел из партии. Противнику засчитана победа.");
                server.removeGame(session.getId());
            }
        }
    }

    private void cleanupDisconnect() {
        connected = false;
        leaveCurrentSession();
        if (server != null) {
            server.getLogger().log("Клиент отключился: " + address);
        }
        if (socket != null && !socket.isClosed()) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void logError(String msg) {
        if (server != null) {
            GameLogger logger = server.getLogger();
            logger.log("ОШИБКА: " + msg);
        }
    }

    @Override
    public boolean equals(Object o) {
        return this == o;
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(address) ^ System.identityHashCode(this);
    }
}
