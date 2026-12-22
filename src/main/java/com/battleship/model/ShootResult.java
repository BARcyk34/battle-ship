package com.battleship.model;

/**
 * Результат выстрела по клетке игрового поля.
 */
public class ShootResult {
    public enum Status {
        MISS,
        HIT,
        SUNK,
        ALL_SUNK
    }

    private final int x;
    private final int y;
    private final Status status;
    private final Ship sunkShip;

    public ShootResult(int x, int y, Status status) {
        this(x, y, status, null);
    }

    public ShootResult(int x, int y, Status status, Ship sunkShip) {
        this.x = x;
        this.y = y;
        this.status = status;
        this.sunkShip = sunkShip;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public Status getStatus() {
        return status;
    }

    public Ship getSunkShip() {
        return sunkShip;
    }

    /**
     * Строковое представление статуса для протокола обмена (MISS, HIT, SUNK).
     */
    public String toProtocolStatus() {
        return status == Status.ALL_SUNK ? "SUNK" : status.name();
    }

    public boolean isHit() {
        return status == Status.HIT || status == Status.SUNK || status == Status.ALL_SUNK;
    }

    @Override
    public String toString() {
        return "ShootResult(" + x + "," + y + " -> " + status + ")";
    }
}
