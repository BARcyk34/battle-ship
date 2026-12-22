package com.battleship.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Модель игрового поля 10x10: расстановка кораблей, обработка выстрелов,
 * спутниковая разведка 3x3 и серия ударов по линии из 5 клеток.
 */
public class Board {
    public static final int SIZE = 10;
    public static final int[] FLEET_SIZES = {4, 3, 3, 2, 2, 2, 1, 1, 1, 1};

    private final Cell[][] grid;
    private final List<Ship> ships;
    private final Random random;

    public Board() {
        this.grid = new Cell[SIZE][SIZE];
        this.ships = new ArrayList<>();
        this.random = new Random();
        initGrid();
    }

    private void initGrid() {
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                grid[y][x] = new Cell(x, y);
            }
        }
    }

    public void clear() {
        ships.clear();
        initGrid();
    }

    public static boolean isValidCoordinate(int x, int y) {
        return x >= 0 && x < SIZE && y >= 0 && y < SIZE;
    }

    public Cell getCell(int x, int y) {
        if (!isValidCoordinate(x, y)) {
            throw new IndexOutOfBoundsException("Координаты вне поля: (" + x + ", " + y + ")");
        }
        return grid[y][x];
    }

    public List<Ship> getShips() {
        return Collections.unmodifiableList(ships);
    }

    /**
     * Проверяет допустимость размещения корабля (границы поля и отсутствие касаний, включая диагонали).
     */
    public boolean canPlace(Ship ship) {
        if (ship == null) {
            return false;
        }
        for (int[] coord : ship.getCoordinates()) {
            int cx = coord[0];
            int cy = coord[1];
            if (!isValidCoordinate(cx, cy)) {
                return false;
            }
            for (int dy = 0; dy <= 0; dy++) {
                for (int dx = 0; dx <= 0; dx++) {
                    int nx = cx + dx;
                    int ny = cy + dy;
                    if (isValidCoordinate(nx, ny) && grid[ny][nx].hasShip()) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Размещает корабль на поле.
     */
    public void placeShip(Ship ship) {
        if (!canPlace(ship)) {
            throw new IllegalArgumentException("Невозможно разместить корабль: " + ship.toProtocolString());
        }
        ships.add(ship);
        for (int[] coord : ship.getCoordinates()) {
            grid[coord[1]][coord[0]].setShip(ship);
        }
    }

    /**
     * Удаляет корабль с поля (используется при ручной расстановке).
     */
    public void removeShip(Ship ship) {
        if (ships.remove(ship)) {
            for (int[] coord : ship.getCoordinates()) {
                Cell cell = grid[coord[1]][coord[0]];
                cell.setShip(null);
                cell.setState(Cell.State.EMPTY);
            }
        }
    }

    /**
     * Автоматически расставляет стандартный флот случайным образом.
     */
    public void placeShipsRandomly() {
        for (int attempt = 0; attempt < 200; attempt++) {
            clear();
            boolean success = true;
            for (int size : FLEET_SIZES) {
                boolean placed = false;
                for (int tries = 0; tries < 200; tries++) {
                    boolean horizontal = random.nextBoolean();
                    int x = random.nextInt(SIZE);
                    int y = random.nextInt(SIZE);
                    Ship candidate = new Ship(x, y, size, horizontal);
                    if (canPlace(candidate)) {
                        placeShip(candidate);
                        placed = true;
                        break;
                    }
                }
                if (!placed) {
                    success = false;
                    break;
                }
            }
            if (success) {
                return;
            }
        }
        throw new IllegalStateException("Не удалось расставить корабли случайным образом.");
    }

    /**
     * Проверяет, соответствует ли список кораблей стандартному составу флота и правилам расстановки.
     */
    public static boolean validateFleet(List<Ship> candidateShips) {
        if (candidateShips == null || candidateShips.size() != FLEET_SIZES.length) {
            return false;
        }
        int[] actualSizes = candidateShips.stream().mapToInt(Ship::getSize).sorted().toArray();
        int[] expectedSizes = Arrays.copyOf(FLEET_SIZES, FLEET_SIZES.length);
        Arrays.sort(expectedSizes);
        if (!Arrays.equals(actualSizes, expectedSizes)) {
            return false;
        }
        Board temp = new Board();
        for (Ship s : candidateShips) {
            Ship copy = new Ship(s.getX(), s.getY(), s.getSize(), s.isHorizontal());
            if (!temp.canPlace(copy)) {
                return false;
            }
            temp.placeShip(copy);
        }
        return true;
    }

    /**
     * Обрабатывает выстрел по клетке (x, y).
     */
    public ShootResult fire(int x, int y) {
        if (!isValidCoordinate(x, y)) {
            throw new IllegalArgumentException("Координаты выстрела вне поля: (" + x + ", " + y + ")");
        }
        Cell cell = grid[y][x];
        if (cell.isHitOrMiss()) {
            // Повторный выстрел в уже обстрелянную клетку не наносит нового урона
            if (cell.getState() == Cell.State.SUNK) {
                return new ShootResult(x, y, ShootResult.Status.SUNK, cell.getShip());
            }
            if (cell.getState() == Cell.State.HIT) {
                return new ShootResult(x, y, ShootResult.Status.HIT);
            }
            return new ShootResult(x, y, ShootResult.Status.MISS);
        }

        if (!cell.hasShip()) {
            cell.setState(Cell.State.MISS);
            return new ShootResult(x, y, ShootResult.Status.MISS);
        }

        Ship ship = cell.getShip();
        ship.hit();
        if (ship.isSunk()) {
            for (int[] coord : ship.getCoordinates()) {
                grid[coord[1]][coord[0]].setState(Cell.State.SUNK);
            }
            if (allSunk()) {
                return new ShootResult(x, y, ShootResult.Status.ALL_SUNK, ship);
            }
            return new ShootResult(x, y, ShootResult.Status.SUNK, ship);
        } else {
            cell.setState(Cell.State.HIT);
            return new ShootResult(x, y, ShootResult.Status.HIT);
        }
    }

    /**
     * Сканирование квадратной области 3x3 с центром в (x, y).
     * Возвращает список клеток внутри области, в которых обнаружены палубы кораблей.
     */
    public List<Cell> scanArea(int x, int y) {
        if (!isValidCoordinate(x, y)) {
            throw new IllegalArgumentException("Координаты разведки вне поля: (" + x + ", " + y + ")");
        }
        List<Cell> detected = new ArrayList<>();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                int nx = x + dx;
                int ny = y + dy;
                if (isValidCoordinate(nx, ny)) {
                    Cell cell = grid[ny][nx];
                    if (cell.hasShip()) {
                        detected.add(cell);
                    }
                }
            }
        }
        return detected;
    }

    /**
     * Серия ударов длиной до 5 клеток из стартовой точки (x, y) в направлении d.
     */
    public List<ShootResult> lineStrike(int x, int y, Direction d) {
        if (!isValidCoordinate(x, y)) {
            throw new IllegalArgumentException("Стартовые координаты серии ударов вне поля: (" + x + ", " + y + ")");
        }
        if (d == null) {
            throw new IllegalArgumentException("Направление удара не задано.");
        }
        List<ShootResult> results = new ArrayList<>();
        for (int step = 0; step < 5; step++) {
            int nx = x + step * d.getDx();
            int ny = y + step * d.getDy();
            if (!isValidCoordinate(nx, ny)) {
                break;
            }
            results.add(fire(nx, ny));
        }
        return results;
    }

    /**
     * Проверяет, потоплены ли все корабли на поле.
     */
    public boolean allSunk() {
        if (ships.isEmpty()) {
            return false;
        }
        for (Ship ship : ships) {
            if (!ship.isSunk()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Обновляет состояние клетки на клиентской доске противника по результату выстрела.
     */
    public void markEnemyShot(int x, int y, ShootResult.Status status) {
        if (!isValidCoordinate(x, y)) {
            return;
        }
        Cell cell = grid[y][x];
        switch (status) {
            case MISS -> cell.setState(Cell.State.MISS);
            case HIT -> cell.setState(Cell.State.HIT);
            case SUNK, ALL_SUNK -> {
                cell.setState(Cell.State.SUNK);
                markConnectedHitsAsSunk(x, y);
            }
        }
    }

    private void markConnectedHitsAsSunk(int x, int y) {
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] dir : dirs) {
            int nx = x + dir[0];
            int ny = y + dir[1];
            while (isValidCoordinate(nx, ny) && grid[ny][nx].getState() == Cell.State.HIT) {
                grid[ny][nx].setState(Cell.State.SUNK);
                nx += dir[0];
                ny += dir[1];
            }
        }
    }

    /**
     * Отмечает обнаруженные спутником силуэты кораблей на клиентской доске противника.
     */
    public void markRadarCell(int x, int y) {
        if (!isValidCoordinate(x, y)) {
            return;
        }
        Cell cell = grid[y][x];
        if (cell.getState() == Cell.State.EMPTY) {
            cell.setState(Cell.State.RADAR_SHIP);
        }
    }

    public String toProtocolString() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ships.size(); i++) {
            if (i > 0) {
                sb.append(";");
            }
            sb.append(ships.get(i).toProtocolString());
        }
        return sb.toString();
    }

    public static List<Ship> parseShips(String code) {
        List<Ship> result = new ArrayList<>();
        if (code == null || code.isBlank()) {
            return result;
        }
        String[] tokens = code.trim().split(";");
        for (String token : tokens) {
            if (!token.isBlank()) {
                result.add(Ship.fromProtocolString(token));
            }
        }
        return result;
    }
}
