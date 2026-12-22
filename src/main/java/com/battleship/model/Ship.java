package com.battleship.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Модель корабля: начальные координаты, размер, ориентация и количество попаданий.
 */
public class Ship {
    private final int x;
    private final int y;
    private final int size;
    private final boolean horizontal;
    private int hits;

    public Ship(int x, int y, int size, boolean horizontal) {
        if (size < 1 || size > 4) {
            throw new IllegalArgumentException("Размер корабля должен быть от 1 до 4: " + size);
        }
        this.x = x;
        this.y = y;
        this.size = size;
        this.horizontal = horizontal;
        this.hits = 0;
    }

    public boolean contains(int cx, int cy) {
        if (horizontal) {
            return cy == y && cx >= x && cx < x + size;
        } else {
            return cx == x && cy >= y && cy < y + size;
        }
    }

    public void hit() {
        if (hits < size) {
            hits++;
        }
    }

    public boolean isSunk() {
        return hits >= size;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public int getSize() {
        return size;
    }

    public boolean isHorizontal() {
        return horizontal;
    }

    public int getHits() {
        return hits;
    }

    public List<int[]> getCoordinates() {
        List<int[]> coords = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            int cx = horizontal ? x + i : x;
            int cy = horizontal ? y : y + i;
            coords.add(new int[]{cx, cy});
        }
        return coords;
    }

    public String toProtocolString() {
        return size + ":" + x + "," + y + "," + (horizontal ? "H" : "V");
    }

    public static Ship fromProtocolString(String token) {
        String[] parts = token.trim().split(":");
        if (parts.length != 2) {
            throw new IllegalArgumentException("Некорректный формат корабля: " + token);
        }
        int size = Integer.parseInt(parts[0].trim());
        String[] coords = parts[1].trim().split(",");
        if (coords.length != 3) {
            throw new IllegalArgumentException("Некорректные координаты корабля: " + token);
        }
        int x = Integer.parseInt(coords[0].trim());
        int y = Integer.parseInt(coords[1].trim());
        String orient = coords[2].trim().toUpperCase();
        if (!"H".equals(orient) && !"V".equals(orient)) {
            throw new IllegalArgumentException("Некорректная ориентация корабля: " + orient);
        }
        return new Ship(x, y, size, "H".equals(orient));
    }
}
