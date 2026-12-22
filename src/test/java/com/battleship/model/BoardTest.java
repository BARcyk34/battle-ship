package com.battleship.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BoardTest {

    @Test
    void testCanPlaceWithinBoundsAndNoTouching() {
        Board board = new Board();
        Ship s1 = new Ship(0, 0, 4, true);
        assertTrue(board.canPlace(s1));
        board.placeShip(s1);

        // Выход за границы поля
        assertFalse(board.canPlace(new Ship(8, 0, 4, true)));
        assertFalse(board.canPlace(new Ship(0, 8, 4, false)));
        assertFalse(board.canPlace(new Ship(-1, 0, 2, true)));

        // Касание по горизонтали и по диагонали запрещено
        assertFalse(board.canPlace(new Ship(4, 0, 2, true)));
        assertFalse(board.canPlace(new Ship(4, 1, 2, true)));
        assertFalse(board.canPlace(new Ship(0, 1, 2, false)));

        // Допустимое размещение с отступом в 1 клетку
        assertTrue(board.canPlace(new Ship(0, 2, 3, true)));
    }

    @Test
    void testRandomPlacementProducesValidStandardFleet() {
        Board board = new Board();
        board.placeShipsRandomly();
        assertEquals(10, board.getShips().size());
        assertTrue(Board.validateFleet(board.getShips()));
    }

    @Test
    void testFireMissHitSunkAndAllSunk() {
        Board board = new Board();
        board.placeShip(new Ship(0, 0, 2, true));
        board.placeShip(new Ship(5, 5, 1, true));

        assertEquals(ShootResult.Status.MISS, board.fire(9, 9).getStatus());
        assertEquals(ShootResult.Status.HIT, board.fire(0, 0).getStatus());
        assertEquals(ShootResult.Status.SUNK, board.fire(1, 0).getStatus());
        assertFalse(board.allSunk());

        assertEquals(ShootResult.Status.ALL_SUNK, board.fire(5, 5).getStatus());
        assertTrue(board.allSunk());
    }

    @Test
    void testScanArea3x3DetectsShipsWithoutDamage() {
        Board board = new Board();
        Ship ship = new Ship(4, 4, 2, true);
        board.placeShip(ship);

        List<Cell> detected = board.scanArea(4, 4);
        assertEquals(2, detected.size());
        assertFalse(ship.isSunk());
        assertEquals(0, ship.getHits());
    }

    @Test
    void testLineStrikeAllDirectionsAndBoundaryClipping() {
        for (Direction dir : Direction.values()) {
            Board board = new Board();
            board.placeShip(new Ship(5, 5, 1, true));
            List<ShootResult> results = board.lineStrike(5, 5, dir);
            assertEquals(5, results.size());
            assertEquals(ShootResult.Status.ALL_SUNK, results.get(0).getStatus());
        }

        // Проверка обрезки по границе поля
        Board edgeBoard = new Board();
        List<ShootResult> edgeResults = edgeBoard.lineStrike(8, 8, Direction.RIGHT);
        assertEquals(2, edgeResults.size());
    }
}
