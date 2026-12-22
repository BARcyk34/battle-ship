package com.battleship.model;

import com.battleship.server.ClientHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GameSessionTest {

    private GameSession session;
    private ClientHandler p1;
    private ClientHandler p2;

    @BeforeEach
    void setUp() {
        session = new GameSession(1);
        p1 = new ClientHandler("127.0.0.1:1001");
        p2 = new ClientHandler("127.0.0.1:1002");
        assertTrue(session.addPlayer(p1));
        assertTrue(session.addPlayer(p2));

        Board b1 = new Board();
        b1.placeShipsRandomly();
        Board b2 = new Board();
        b2.placeShipsRandomly();

        session.setBoard(p1, b1.getShips());
        session.setBoard(p2, b2.getShips());
    }

    @Test
    void testTurnSwitchingOnMissAndKeepTurnOnHit() {
        assertEquals(p1, session.getCurrentPlayer());

        // Найдём пустую клетку у p2? Проверим детерминированно с известными досками
        GameSession custom = new GameSession(2);
        custom.addPlayer(p1);
        custom.addPlayer(p2);

        List<Ship> fleet1 = createDeterministicFleet();
        List<Ship> fleet2 = createDeterministicFleet();
        custom.setBoard(p1, fleet1);
        custom.setBoard(p2, fleet2);

        // Попадание в (0,0) сохраняет ход за p1
        ShootResult hit = custom.shoot(0, 0);
        assertEquals(ShootResult.Status.HIT, hit.getStatus());
        assertEquals(p1, custom.getCurrentPlayer());

        // Промах в (9,9) передаёт ход p2
        ShootResult miss = custom.shoot(9, 9);
        assertEquals(ShootResult.Status.MISS, miss.getStatus());
        assertEquals(p2, custom.getCurrentPlayer());
    }

    @Test
    void testAbilityChargesConsumptionAndExhaustion() {
        assertEquals(2, session.getRemainingAbility(p1, AbilityType.RADAR));
        assertEquals(1, session.getRemainingAbility(p1, AbilityType.LINE_STRIKE));

        session.useRadar(0, 0);
        assertEquals(1, session.getRemainingAbility(p1, AbilityType.RADAR));

        session.useRadar(5, 5);
        assertEquals(0, session.getRemainingAbility(p1, AbilityType.RADAR));

        assertThrows(IllegalStateException.class, () -> session.useRadar(2, 2));

        session.useLineStrike(0, 0, Direction.RIGHT);
        assertEquals(0, session.getRemainingAbility(p1, AbilityType.LINE_STRIKE));
    }

    @Test
    void testWinnerDeterminationWhenAllShipsSunk() {
        GameSession custom = new GameSession(3);
        custom.addPlayer(p1);
        custom.addPlayer(p2);
        List<Ship> fleet = createDeterministicFleet();
        custom.setBoard(p1, fleet);
        custom.setBoard(p2, fleet);

        assertNull(custom.getWinner());
        for (Ship s : fleet) {
            for (int[] coord : s.getCoordinates()) {
                custom.shoot(coord[0], coord[1]);
            }
        }
        assertEquals(p1, custom.getWinner());
        assertEquals(GameSession.Status.FINISHED, custom.getStatus());
    }

    private List<Ship> createDeterministicFleet() {
        return List.of(
                new Ship(0, 0, 4, true),
                new Ship(0, 2, 3, true),
                new Ship(4, 2, 3, true),
                new Ship(0, 4, 2, true),
                new Ship(3, 4, 2, true),
                new Ship(6, 4, 2, true),
                new Ship(0, 6, 1, true),
                new Ship(2, 6, 1, true),
                new Ship(4, 6, 1, true),
                new Ship(6, 6, 1, true)
        );
    }
}
