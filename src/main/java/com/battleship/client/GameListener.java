package com.battleship.client;

import com.battleship.model.Cell;
import com.battleship.model.ShootResult;

import java.util.List;

/**
 * Интерфейс наблюдателя (Observer) для получения событий от BattleshipClient.
 */
public interface GameListener {
    default void onPlaceShipsRequested() {}

    default void onShipsAccepted() {}

    default void onGameStart(boolean yourTurn) {}

    default void onTurnChanged(boolean yourTurn) {}

    default void onShootResult(ShootResult result, boolean isYourShot) {}

    default void onRadarResult(List<Cell> detectedCells) {}

    default void onLineStrikeResult(List<ShootResult> results, boolean isYourShot) {}

    default void onGameOver(boolean win) {}

    default void onChatMessage(String text) {}

    default void onPlayerLeft() {}

    default void onRematchOffered() {}

    default void onRematchStart() {}

    default void onError(String errorCode) {}

    default void onDisconnected(String reason) {}
}
