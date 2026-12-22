package com.battleship.model;

/**
 * Представляет одну клетку игрового поля 10x10.
 */
public class Cell {
    public enum State {
        EMPTY,
        SHIP,
        MISS,
        HIT,
        SUNK,
        RADAR_SHIP
    }

    private final int x;
    private final int y;
    private State state;
    private Ship ship;

    public Cell(int x, int y) {
        this.x = x;
        this.y = y;
        this.state = State.EMPTY;
    }

    public int getX() {
        return x;
    }

    public int getY() {
        return y;
    }

    public State getState() {
        return state;
    }

    public void setState(State state) {
        this.state = state;
    }

    public Ship getShip() {
        return ship;
    }

    public void setShip(Ship ship) {
        this.ship = ship;
        if (ship != null && this.state == State.EMPTY) {
            this.state = State.SHIP;
        }
    }

    public boolean hasShip() {
        return ship != null;
    }

    public boolean isHitOrMiss() {
        return state == State.MISS || state == State.HIT || state == State.SUNK;
    }

    @Override
    public String toString() {
        return "(" + x + "," + y + ":" + state + ")";
    }
}
