package com.battleship.model;

import com.battleship.server.ClientHandler;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Игровая партия: хранит двух игроков, их доски, запас способностей,
 * очередность ходов и определяет победителя.
 */
public class GameSession {
    public enum Status {
        WAITING,
        PLACING,
        PLAYING,
        FINISHED
    }

    public static final int INITIAL_RADAR_CHARGES = 2;
    public static final int INITIAL_LINE_STRIKE_CHARGES = 1;

    private final int id;
    private final List<ClientHandler> players = new ArrayList<>(2);
    private final Map<ClientHandler, Board> boards = new HashMap<>();
    private final Map<ClientHandler, EnumMap<AbilityType, Integer>> abilities = new HashMap<>();
    private final Set<ClientHandler> readyBoards = new HashSet<>();
    private final Set<ClientHandler> rematchVotes = new HashSet<>();

    private Status status = Status.WAITING;
    private int currentPlayerIndex = 0;
    private ClientHandler winner = null;

    public GameSession(int id) {
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public synchronized Status getStatus() {
        return status;
    }

    public synchronized List<ClientHandler> getPlayers() {
        return new ArrayList<>(players);
    }

    public synchronized int getPlayerCount() {
        return players.size();
    }

    public synchronized boolean isFull() {
        return players.size() >= 2;
    }

    /**
     * Добавляет игрока в партию (не более 2).
     */
    public synchronized boolean addPlayer(ClientHandler p) {
        if (p == null || players.size() >= 2 || players.contains(p)) {
            return false;
        }
        players.add(p);
        boards.put(p, new Board());
        EnumMap<AbilityType, Integer> charges = new EnumMap<>(AbilityType.class);
        charges.put(AbilityType.RADAR, INITIAL_RADAR_CHARGES);
        charges.put(AbilityType.LINE_STRIKE, INITIAL_LINE_STRIKE_CHARGES);
        abilities.put(p, charges);

        if (players.size() == 2) {
            status = Status.PLACING;
        }
        return true;
    }

    /**
     * Устанавливает расстановку кораблей для игрока.
     */
    public synchronized void setBoard(ClientHandler p, List<Ship> ships) {
        if (!players.contains(p)) {
            throw new IllegalArgumentException("Игрок не состоит в партии #" + id);
        }
        if (!Board.validateFleet(ships)) {
            throw new IllegalArgumentException("Некорректная расстановка флота");
        }
        Board board = new Board();
        for (Ship s : ships) {
            board.placeShip(new Ship(s.getX(), s.getY(), s.getSize(), s.isHorizontal()));
        }
        boards.put(p, board);
        readyBoards.add(p);

        if (players.size() == 2 && readyBoards.size() == 2) {
            status = Status.PLAYING;
            currentPlayerIndex = 0;
            winner = null;
        }
    }

    public synchronized boolean areBothBoardsReady() {
        return players.size() == 2 && readyBoards.size() == 2;
    }

    public synchronized ClientHandler getCurrentPlayer() {
        if (players.isEmpty()) {
            return null;
        }
        return players.get(currentPlayerIndex);
    }

    public synchronized ClientHandler getOpponent(ClientHandler p) {
        for (ClientHandler player : players) {
            if (!player.equals(p)) {
                return player;
            }
        }
        return null;
    }

    public synchronized int getPlayerNumber(ClientHandler p) {
        return players.indexOf(p) + 1;
    }

    public synchronized ClientHandler getWinner() {
        return winner;
    }

    public synchronized int getRemainingAbility(ClientHandler p, AbilityType t) {
        EnumMap<AbilityType, Integer> map = abilities.get(p);
        if (map == null) {
            return 0;
        }
        return map.getOrDefault(t, 0);
    }

    /**
     * Выполняет обычный выстрел текущего игрока по доске противника.
     */
    public synchronized ShootResult shoot(int x, int y) {
        if (status != Status.PLAYING) {
            throw new IllegalStateException("Партия не находится в активной фазе игры.");
        }
        ClientHandler attacker = getCurrentPlayer();
        ClientHandler defender = getOpponent(attacker);
        Board defenderBoard = boards.get(defender);

        ShootResult result = defenderBoard.fire(x, y);
        if (result.getStatus() == ShootResult.Status.ALL_SUNK) {
            winner = attacker;
            status = Status.FINISHED;
        } else if (result.getStatus() == ShootResult.Status.MISS) {
            switchTurn();
        }
        return result;
    }

    /**
     * Применяет способность «Разведка области 3x3 спутником».
     */
    public synchronized List<Cell> useRadar(int x, int y) {
        if (status != Status.PLAYING) {
            throw new IllegalStateException("Партия не находится в активной фазе игры.");
        }
        ClientHandler attacker = getCurrentPlayer();
        int remaining = getRemainingAbility(attacker, AbilityType.RADAR);
        if (remaining <= 0) {
            throw new IllegalStateException("NO_ABILITY_LEFT");
        }
        abilities.get(attacker).put(AbilityType.RADAR, remaining - 1);

        ClientHandler defender = getOpponent(attacker);
        return boards.get(defender).scanArea(x, y);
    }

    /**
     * Применяет способность «Серия ударов» (линия из 5 клеток).
     */
    public synchronized List<ShootResult> useLineStrike(int x, int y, Direction d) {
        if (status != Status.PLAYING) {
            throw new IllegalStateException("Партия не находится в активной фазе игры.");
        }
        ClientHandler attacker = getCurrentPlayer();
        int remaining = getRemainingAbility(attacker, AbilityType.LINE_STRIKE);
        if (remaining <= 0) {
            throw new IllegalStateException("NO_ABILITY_LEFT");
        }
        abilities.get(attacker).put(AbilityType.LINE_STRIKE, remaining - 1);

        ClientHandler defender = getOpponent(attacker);
        List<ShootResult> results = boards.get(defender).lineStrike(x, y, d);

        boolean anyHit = false;
        boolean allSunk = false;
        for (ShootResult r : results) {
            if (r.isHit()) {
                anyHit = true;
            }
            if (r.getStatus() == ShootResult.Status.ALL_SUNK) {
                allSunk = true;
            }
        }

        if (allSunk) {
            winner = attacker;
            status = Status.FINISHED;
        } else if (!anyHit) {
            switchTurn();
        }
        return results;
    }

    /**
     * Регистрирует запрос на реванш. Возвращает true, если оба игрока согласны на реванш.
     */
    public synchronized boolean requestRematch(ClientHandler p) {
        if (!players.contains(p)) {
            return false;
        }
        rematchVotes.add(p);
        if (rematchVotes.size() == 2 && players.size() == 2) {
            resetForRematch();
            return true;
        }
        return false;
    }

    private void resetForRematch() {
        readyBoards.clear();
        rematchVotes.clear();
        winner = null;
        currentPlayerIndex = 0;
        status = Status.PLACING;
        for (ClientHandler p : players) {
            boards.put(p, new Board());
            EnumMap<AbilityType, Integer> charges = new EnumMap<>(AbilityType.class);
            charges.put(AbilityType.RADAR, INITIAL_RADAR_CHARGES);
            charges.put(AbilityType.LINE_STRIKE, INITIAL_LINE_STRIKE_CHARGES);
            abilities.put(p, charges);
        }
    }

    public synchronized void markPlayerLeft(ClientHandler leaver) {
        ClientHandler opponent = getOpponent(leaver);
        if (opponent != null && status != Status.FINISHED) {
            winner = opponent;
        }
        status = Status.FINISHED;
    }

    private void switchTurn() {
        currentPlayerIndex = (currentPlayerIndex + 1) % players.size();
    }
}
