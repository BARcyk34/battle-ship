package com.battleship.client;

import com.battleship.model.Cell;
import com.battleship.model.Direction;
import com.battleship.model.Ship;
import com.battleship.model.ShootResult;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

/**
 * Сетевая часть клиента: устанавливает TCP-соединение с GameServer,
 * отправляет команды протокола и принимает ответы в отдельном потоке.
 */
public class BattleshipClient {
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private volatile boolean connected;

    private final List<GameListener> listeners = new CopyOnWriteArrayList<>();

    private volatile CompletableFuture<List<String>> pendingGamesFuture;
    private volatile List<String> collectingGames;
    private volatile CompletableFuture<Integer> pendingCreateFuture;
    private volatile CompletableFuture<Boolean> pendingJoinFuture;

    public void connect(String host, int port) throws IOException {
        socket = new Socket(host, port);
        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        connected = true;

        Thread readerThread = new Thread(this::readLoop, "battleship-client-reader");
        readerThread.setDaemon(true);
        readerThread.start();
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }

    public void addGameListener(GameListener l) {
        if (l != null && !listeners.contains(l)) {
            listeners.add(l);
        }
    }

    public void removeGameListener(GameListener l) {
        listeners.remove(l);
    }

    public List<String> requestGames() {
        if (!isConnected()) {
            return List.of();
        }
        CompletableFuture<List<String>> future = new CompletableFuture<>();
        collectingGames = new ArrayList<>();
        pendingGamesFuture = future;
        sendRaw("LIST_GAMES");
        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            return List.of();
        } finally {
            pendingGamesFuture = null;
        }
    }

    public int createGame() {
        if (!isConnected()) {
            return -1;
        }
        CompletableFuture<Integer> future = new CompletableFuture<>();
        pendingCreateFuture = future;
        sendRaw("CREATE_GAME");
        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            return -1;
        } finally {
            pendingCreateFuture = null;
        }
    }

    public boolean joinGame(int gameId) {
        if (!isConnected()) {
            return false;
        }
        CompletableFuture<Boolean> future = new CompletableFuture<>();
        pendingJoinFuture = future;
        sendRaw("JOIN_GAME " + gameId);
        try {
            return future.get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            return false;
        } finally {
            pendingJoinFuture = null;
        }
    }

    public void sendShips(List<Ship> ships) {
        StringBuilder sb = new StringBuilder("SHIPS ");
        for (int i = 0; i < ships.size(); i++) {
            if (i > 0) {
                sb.append(";");
            }
            sb.append(ships.get(i).toProtocolString());
        }
        sendRaw(sb.toString());
    }

    public void shoot(int x, int y) {
        sendRaw("SHOOT " + x + " " + y);
    }

    public void useRadar(int x, int y) {
        sendRaw("RADAR " + x + " " + y);
    }

    public void useLineStrike(int x, int y, Direction d) {
        sendRaw("LINE_STRIKE " + x + " " + y + " " + d.name());
    }

    public void sendChat(String text) {
        if (text != null && !text.isBlank()) {
            sendRaw("CHAT " + text.trim());
        }
    }

    public void requestRematch() {
        sendRaw("REMATCH");
    }

    public void disconnect() {
        if (connected) {
            connected = false;
            sendRaw("EXIT");
        }
        if (socket != null && !socket.isClosed()) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private synchronized void sendRaw(String line) {
        if (out != null) {
            out.println(line);
        }
    }

    private void readLoop() {
        try {
            String line;
            while (connected && (line = in.readLine()) != null) {
                if (!line.isBlank()) {
                    processServerLine(line.trim());
                }
            }
        } catch (IOException e) {
            if (connected) {
                connected = false;
                for (GameListener l : listeners) {
                    l.onDisconnected(e.getMessage());
                }
            }
        } finally {
            if (connected) {
                connected = false;
                for (GameListener l : listeners) {
                    l.onDisconnected("Соединение закрыто сервером.");
                }
            }
        }
    }

    private void processServerLine(String line) {
        String[] parts = line.split("\\s+", 2);
        String cmd = parts[0].toUpperCase();
        String args = parts.length > 1 ? parts[1].trim() : "";

        switch (cmd) {
            case "GAMES" -> {
                if (collectingGames == null) {
                    collectingGames = new ArrayList<>();
                } else {
                    collectingGames.clear();
                }
            }
            case "GAME" -> {
                if (collectingGames != null) {
                    collectingGames.add(args);
                }
            }
            case "END" -> {
                CompletableFuture<List<String>> f = pendingGamesFuture;
                if (f != null) {
                    f.complete(new ArrayList<>(collectingGames));
                }
            }
            case "GAME_ID" -> {
                CompletableFuture<Integer> f = pendingCreateFuture;
                if (f != null) {
                    try {
                        f.complete(Integer.parseInt(args));
                    } catch (NumberFormatException e) {
                        f.complete(-1);
                    }
                }
            }
            case "OK" -> {
                CompletableFuture<Boolean> f = pendingJoinFuture;
                if (f != null) {
                    f.complete(true);
                }
            }
            case "PLACE_SHIPS" -> listeners.forEach(GameListener::onPlaceShipsRequested);
            case "SHIPS_OK" -> listeners.forEach(GameListener::onShipsAccepted);
            case "GAME_START" -> {
                boolean yourTurn = "YOUR_TURN".equalsIgnoreCase(args);
                listeners.forEach(l -> l.onGameStart(yourTurn));
            }
            case "TURN" -> {
                boolean yourTurn = "YOUR_TURN".equalsIgnoreCase(args);
                listeners.forEach(l -> l.onTurnChanged(yourTurn));
            }
            case "RESULT" -> handleResultMessage(args);
            case "RADAR_RESULT" -> handleRadarResultMessage(args);
            case "STRIKE_RESULT" -> handleStrikeResultMessage(args);
            case "GAME_OVER" -> {
                boolean win = "WIN".equalsIgnoreCase(args);
                listeners.forEach(l -> l.onGameOver(win));
            }
            case "CHAT" -> listeners.forEach(l -> l.onChatMessage(args));
            case "PLAYER_LEFT" -> listeners.forEach(GameListener::onPlayerLeft);
            case "REMATCH_OFFERED" -> listeners.forEach(GameListener::onRematchOffered);
            case "REMATCH_START" -> listeners.forEach(GameListener::onRematchStart);
            case "ERROR" -> {
                CompletableFuture<Boolean> jf = pendingJoinFuture;
                if (jf != null && !jf.isDone()) {
                    jf.complete(false);
                }
                listeners.forEach(l -> l.onError(args));
            }
            default -> {
                // Игнорируем прочие информационные строки (например, REMATCH_WAITING)
            }
        }
    }

    private void handleResultMessage(String args) {
        String[] tokens = args.split("\\s+");
        if (tokens.length < 3) {
            return;
        }
        int x = Integer.parseInt(tokens[0]);
        int y = Integer.parseInt(tokens[1]);
        ShootResult.Status status = ShootResult.Status.valueOf(tokens[2].toUpperCase());
        boolean isYourShot = tokens.length < 4 || "YOU".equalsIgnoreCase(tokens[3]);
        ShootResult result = new ShootResult(x, y, status);
        listeners.forEach(l -> l.onShootResult(result, isYourShot));
    }

    private void handleRadarResultMessage(String args) {
        List<Cell> cells = new ArrayList<>();
        if (!"NONE".equalsIgnoreCase(args) && !args.isBlank()) {
            String[] pairs = args.split(";");
            for (String pair : pairs) {
                String[] xy = pair.split(",");
                if (xy.length == 2) {
                    int x = Integer.parseInt(xy[0].trim());
                    int y = Integer.parseInt(xy[1].trim());
                    Cell cell = new Cell(x, y);
                    cell.setState(Cell.State.RADAR_SHIP);
                    cells.add(cell);
                }
            }
        }
        listeners.forEach(l -> l.onRadarResult(cells));
    }

    private void handleStrikeResultMessage(String args) {
        String[] parts = args.split("\\s+");
        if (parts.length == 0) {
            return;
        }
        String payload = parts[0];
        boolean isYourShot = parts.length < 2 || "YOU".equalsIgnoreCase(parts[1]);

        List<ShootResult> results = new ArrayList<>();
        for (String item : payload.split(";")) {
            if (item.isBlank()) {
                continue;
            }
            String[] kv = item.split(":");
            if (kv.length == 2) {
                String[] xy = kv[0].split(",");
                int x = Integer.parseInt(xy[0].trim());
                int y = Integer.parseInt(xy[1].trim());
                ShootResult.Status st = ShootResult.Status.valueOf(kv[1].trim().toUpperCase());
                results.add(new ShootResult(x, y, st));
            }
        }
        listeners.forEach(l -> l.onLineStrikeResult(results, isYourShot));
    }
}
