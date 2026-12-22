package com.battleship.server;

import com.battleship.model.GameSession;
import com.battleship.util.GameLogger;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Главный класс сервера: принимает TCP-подключения, запускает потоки ClientHandler
 * и хранит потокобезопасный реестр игровых партий.
 */
public class GameServer {
    public static final int DEFAULT_PORT = 8080;

    private final int port;
    private final Map<Integer, GameSession> games = new ConcurrentHashMap<>();
    private final AtomicInteger nextGameId = new AtomicInteger(1);
    private final GameLogger logger;
    private volatile boolean running;
    private ServerSocket serverSocket;

    public GameServer(int port) {
        this(port, new GameLogger());
    }

    public GameServer(int port, GameLogger logger) {
        this.port = port;
        this.logger = logger;
    }

    public GameLogger getLogger() {
        return logger;
    }

    /**
     * Запускает сервер и принимает входящие подключения в цикле accept().
     */
    public void start() {
        running = true;
        try (ServerSocket ss = new ServerSocket(port)) {
            this.serverSocket = ss;
            logger.log("Сервер запущен и прослушивает TCP-порт " + port);
            while (running) {
                try {
                    Socket clientSocket = ss.accept();
                    ClientHandler handler = new ClientHandler(clientSocket, this);
                    logger.logClientConnected(handler.getAddress());
                    Thread thread = new Thread(handler, "client-" + handler.getAddress());
                    thread.start();
                } catch (IOException e) {
                    if (running) {
                        logger.log("Ошибка при принятии подключения: " + e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            logger.log("Не удалось запустить сервер на порту " + port + ": " + e.getMessage());
        }
    }

    public void stop() {
        running = false;
        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }
    }

    /**
     * Создаёт новую игровую партию и регистрирует создателя как первого игрока.
     */
    public GameSession createGame(ClientHandler player) {
        int id = nextGameId.getAndIncrement();
        GameSession session = new GameSession(id);
        session.addPlayer(player);
        games.put(id, session);
        logger.logGameEvent(id, "Создана новая партия игроком " + player.getAddress());
        return session;
    }

    /**
     * Возвращает список партий в статусе ожидания второго игрока.
     */
    public List<GameSession> getAvailableGames() {
        List<GameSession> available = new ArrayList<>();
        for (GameSession session : games.values()) {
            if (session.getStatus() == GameSession.Status.WAITING && !session.isFull()) {
                available.add(session);
            }
        }
        return available;
    }

    public GameSession getGame(int id) {
        return games.get(id);
    }

    /**
     * Подключает второго игрока к существующей партии.
     */
    public boolean joinGame(int id, ClientHandler p) {
        GameSession session = games.get(id);
        if (session == null) {
            return false;
        }
        boolean added = session.addPlayer(p);
        if (added) {
            logger.logGameEvent(id, "Игрок " + p.getAddress() + " присоединился к партии. Ожидание расстановки кораблей.");
        }
        return added;
    }

    /**
     * Удаляет партию из реестра.
     */
    public void removeGame(int gameId) {
        GameSession removed = games.remove(gameId);
        if (removed != null) {
            logger.logGameEvent(gameId, "Партия удалена из реестра.");
        }
    }
}
