package com.battleship.ui;

import com.battleship.model.Board;
import com.battleship.model.Cell;
import com.battleship.model.Direction;
import com.battleship.model.Ship;

import javax.swing.JPanel;
import javax.swing.Timer;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Панель отрисовки игрового поля 10x10 на базе Swing.
 * Поддерживает отображение кораблей, промахов, попаданий, силуэтов разведки 3x3,
 * предпросмотр расстановки/серии ударов и покадровую анимацию взрыва (3 кадра).
 */
public class BoardPanel extends JPanel {
    private static final int CELL_SIZE = 34;
    private static final int MARGIN = 28;
    private static final String[] COL_HEADERS = {"А", "Б", "В", "Г", "Д", "Е", "Ж", "З", "И", "К"};

    private static final Color BG_WATER = new Color(235, 243, 250);
    private static final Color GRID_LINE = new Color(185, 204, 224);
    private static final Color SHIP_FILL = new Color(56, 74, 98);
    private static final Color SUNK_FILL = new Color(36, 46, 62);
    private static final Color HIT_COLOR = new Color(214, 58, 58);
    private static final Color MISS_COLOR = new Color(102, 126, 153);
    private static final Color RADAR_BG = new Color(173, 216, 230, 120);
    private static final Color RADAR_SILHOUETTE = new Color(41, 128, 185);
    private static final Color PREVIEW_VALID = new Color(46, 204, 113, 140);
    private static final Color PREVIEW_INVALID = new Color(231, 76, 60, 140);
    private static final Color STRIKE_PREVIEW = new Color(230, 126, 34, 150);

    private final String title;
    private Board board;
    private boolean showShips;
    private BiConsumer<Integer, Integer> cellClickHandler;
    private Runnable rightClickHandler;

    private Point hoverCell = null;
    private int previewShipSize = 0;
    private boolean previewHorizontal = true;
    private boolean radarPreview = false;
    private Direction strikePreviewDir = null;

    // Покадровая анимация взрыва: (x,y) -> текущий кадр (1..3)
    private final Map<Point, Integer> explosionFrames = new HashMap<>();

    public BoardPanel(String title, Board board, boolean showShips) {
        this.title = title;
        this.board = board;
        this.showShips = showShips;
        int totalSize = MARGIN + Board.SIZE * CELL_SIZE + 10;
        setPreferredSize(new Dimension(totalSize, totalSize + 24));
        setBackground(Color.WHITE);

        MouseAdapter mouseAdapter = new MouseAdapter() {
            @Override
            public void mouseMoved(MouseEvent e) {
                Point cell = toGridCoord(e.getX(), e.getY());
                if ((cell == null && hoverCell != null) || (cell != null && !cell.equals(hoverCell))) {
                    hoverCell = cell;
                    repaint();
                }
            }

            @Override
            public void mouseExited(MouseEvent e) {
                hoverCell = null;
                repaint();
            }

            @Override
            public void mousePressed(MouseEvent e) {
                if (e.getButton() == MouseEvent.BUTTON3 && rightClickHandler != null) {
                    rightClickHandler.run();
                    repaint();
                    return;
                }
                if (e.getButton() == MouseEvent.BUTTON1 && cellClickHandler != null) {
                    Point cell = toGridCoord(e.getX(), e.getY());
                    if (cell != null) {
                        cellClickHandler.accept(cell.x, cell.y);
                    }
                }
            }
        };
        addMouseListener(mouseAdapter);
        addMouseMotionListener(mouseAdapter);
    }

    public void setBoard(Board board) {
        this.board = board;
        repaint();
    }

    public void setShowShips(boolean showShips) {
        this.showShips = showShips;
        repaint();
    }

    public void setCellClickHandler(BiConsumer<Integer, Integer> handler) {
        this.cellClickHandler = handler;
    }

    public void setRightClickHandler(Runnable handler) {
        this.rightClickHandler = handler;
    }

    public void setShipPlacementPreview(int size, boolean horizontal) {
        this.previewShipSize = size;
        this.previewHorizontal = horizontal;
        repaint();
    }

    public void setRadarPreview(boolean active) {
        this.radarPreview = active;
        repaint();
    }

    public void setStrikePreviewDirection(Direction dir) {
        this.strikePreviewDir = dir;
        repaint();
    }

    /**
     * Запускает покадровую анимацию взрыва (3 кадра спрайта) на клетке (x, y).
     */
    public void triggerExplosion(int x, int y) {
        Point p = new Point(x, y);
        explosionFrames.put(p, 1);
        repaint();

        Timer timer = new Timer(120, null);
        timer.addActionListener(e -> {
            Integer current = explosionFrames.get(p);
            if (current == null || current >= 3) {
                explosionFrames.remove(p);
                timer.stop();
            } else {
                explosionFrames.put(p, current + 1);
            }
            repaint();
        });
        timer.start();
    }

    private Point toGridCoord(int px, int py) {
        int gx = (px - MARGIN) / CELL_SIZE;
        int gy = (py - MARGIN - 20) / CELL_SIZE;
        if (px < MARGIN || py < MARGIN + 20) {
            return null;
        }
        if (Board.isValidCoordinate(gx, gy)) {
            return new Point(gx, gy);
        }
        return null;
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Заголовок доски
        g2.setColor(new Color(28, 45, 70));
        g2.fillRoundRect(MARGIN, 2, Board.SIZE * CELL_SIZE, 20, 6, 6);
        g2.setColor(Color.WHITE);
        g2.setFont(new Font("SansSerif", Font.BOLD, 12));
        int titleW = g2.getFontMetrics().stringWidth(title);
        g2.drawString(title, MARGIN + (Board.SIZE * CELL_SIZE - titleW) / 2, 16);

        int offsetY = MARGIN + 20;

        // Подписи столбцов и строк
        g2.setColor(new Color(60, 75, 95));
        g2.setFont(new Font("SansSerif", Font.BOLD, 11));
        for (int i = 0; i < Board.SIZE; i++) {
            String col = COL_HEADERS[i];
            int cw = g2.getFontMetrics().stringWidth(col);
            g2.drawString(col, MARGIN + i * CELL_SIZE + (CELL_SIZE - cw) / 2, offsetY - 6);

            String row = String.valueOf(i + 1);
            int rw = g2.getFontMetrics().stringWidth(row);
            g2.drawString(row, MARGIN - rw - 6, offsetY + i * CELL_SIZE + CELL_SIZE / 2 + 4);
        }

        // Клетки поля
        for (int y = 0; y < Board.SIZE; y++) {
            for (int x = 0; x < Board.SIZE; x++) {
                int cx = MARGIN + x * CELL_SIZE;
                int cy = offsetY + y * CELL_SIZE;

                g2.setColor(BG_WATER);
                g2.fillRect(cx, cy, CELL_SIZE, CELL_SIZE);

                if (board != null) {
                    Cell.State state = board.getCell(x, y).getState();
                    drawCellState(g2, cx, cy, state);
                }

                g2.setColor(GRID_LINE);
                g2.drawRect(cx, cy, CELL_SIZE, CELL_SIZE);
            }
        }

        // Предпросмотр при наведении мыши
        if (hoverCell != null) {
            drawHoverPreview(g2, offsetY);
        }

        // Кадры анимации взрыва
        for (Map.Entry<Point, Integer> entry : explosionFrames.entrySet()) {
            Point p = entry.getKey();
            int frame = entry.getValue();
            int cx = MARGIN + p.x * CELL_SIZE;
            int cy = offsetY + p.y * CELL_SIZE;
            drawExplosionFrame(g2, cx, cy, frame);
        }

        g2.dispose();
    }

    private void drawCellState(Graphics2D g2, int cx, int cy, Cell.State state) {
        switch (state) {
            case SHIP -> {
                if (showShips) {
                    g2.setColor(SHIP_FILL);
                    g2.fillRoundRect(cx + 3, cy + 3, CELL_SIZE - 6, CELL_SIZE - 6, 6, 6);
                    g2.setColor(new Color(140, 160, 185));
                    g2.fillOval(cx + CELL_SIZE / 2 - 3, cy + CELL_SIZE / 2 - 3, 6, 6);
                }
            }
            case MISS -> {
                g2.setColor(MISS_COLOR);
                g2.fillOval(cx + CELL_SIZE / 2 - 4, cy + CELL_SIZE / 2 - 4, 8, 8);
            }
            case HIT -> {
                if (showShips) {
                    g2.setColor(SHIP_FILL);
                    g2.fillRoundRect(cx + 3, cy + 3, CELL_SIZE - 6, CELL_SIZE - 6, 6, 6);
                } else {
                    g2.setColor(new Color(255, 225, 225));
                    g2.fillRect(cx + 1, cy + 1, CELL_SIZE - 2, CELL_SIZE - 2);
                }
                g2.setColor(HIT_COLOR);
                g2.setStroke(new BasicStroke(2.5f));
                g2.drawLine(cx + 7, cy + 7, cx + CELL_SIZE - 7, cy + CELL_SIZE - 7);
                g2.drawLine(cx + CELL_SIZE - 7, cy + 7, cx + 7, cy + CELL_SIZE - 7);
                g2.setStroke(new BasicStroke(1f));
            }
            case SUNK -> {
                g2.setColor(SUNK_FILL);
                g2.fillRoundRect(cx + 2, cy + 2, CELL_SIZE - 4, CELL_SIZE - 4, 6, 6);
                g2.setColor(HIT_COLOR);
                g2.setStroke(new BasicStroke(2.5f));
                g2.drawLine(cx + 6, cy + 6, cx + CELL_SIZE - 6, cy + CELL_SIZE - 6);
                g2.drawLine(cx + CELL_SIZE - 6, cy + 6, cx + 6, cy + CELL_SIZE - 6);
                g2.setStroke(new BasicStroke(1f));
            }
            case RADAR_SHIP -> {
                g2.setColor(RADAR_BG);
                g2.fillRect(cx + 1, cy + 1, CELL_SIZE - 2, CELL_SIZE - 2);
                g2.setColor(RADAR_SILHOUETTE);
                g2.setStroke(new BasicStroke(2f));
                g2.drawRoundRect(cx + 5, cy + 5, CELL_SIZE - 10, CELL_SIZE - 10, 6, 6);
                g2.setStroke(new BasicStroke(1f));
                g2.setFont(new Font("SansSerif", Font.BOLD, 14));
                g2.drawString("?", cx + CELL_SIZE / 2 - 4, cy + CELL_SIZE / 2 + 5);
            }
            case EMPTY -> {
                // Только фон воды
            }
        }
    }

    private void drawHoverPreview(Graphics2D g2, int offsetY) {
        if (previewShipSize > 0 && board != null) {
            Ship candidate = new Ship(hoverCell.x, hoverCell.y, previewShipSize, previewHorizontal);
            boolean valid = board.canPlace(candidate);
            g2.setColor(valid ? PREVIEW_VALID : PREVIEW_INVALID);
            for (int[] c : candidate.getCoordinates()) {
                if (Board.isValidCoordinate(c[0], c[1])) {
                    g2.fillRect(MARGIN + c[0] * CELL_SIZE + 2, offsetY + c[1] * CELL_SIZE + 2,
                            CELL_SIZE - 4, CELL_SIZE - 4);
                }
            }
        } else if (radarPreview) {
            g2.setColor(RADAR_BG);
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = hoverCell.x + dx;
                    int ny = hoverCell.y + dy;
                    if (Board.isValidCoordinate(nx, ny)) {
                        g2.fillRect(MARGIN + nx * CELL_SIZE + 1, offsetY + ny * CELL_SIZE + 1,
                                CELL_SIZE - 2, CELL_SIZE - 2);
                    }
                }
            }
        } else if (strikePreviewDir != null) {
            g2.setColor(STRIKE_PREVIEW);
            for (int step = 0; step < 5; step++) {
                int nx = hoverCell.x + step * strikePreviewDir.getDx();
                int ny = hoverCell.y + step * strikePreviewDir.getDy();
                if (!Board.isValidCoordinate(nx, ny)) {
                    break;
                }
                g2.fillRect(MARGIN + nx * CELL_SIZE + 2, offsetY + ny * CELL_SIZE + 2,
                        CELL_SIZE - 4, CELL_SIZE - 4);
            }
        }
    }

    private void drawExplosionFrame(Graphics2D g2, int cx, int cy, int frame) {
        int centerX = cx + CELL_SIZE / 2;
        int centerY = cy + CELL_SIZE / 2;
        int radius = switch (frame) {
            case 1 -> 7;
            case 2 -> 13;
            default -> 16;
        };
        Color outer = switch (frame) {
            case 1 -> new Color(255, 220, 80, 230);
            case 2 -> new Color(255, 120, 30, 210);
            default -> new Color(200, 50, 30, 150);
        };
        Color inner = switch (frame) {
            case 1 -> Color.WHITE;
            case 2 -> new Color(255, 230, 100);
            default -> new Color(255, 160, 60, 180);
        };

        g2.setColor(outer);
        g2.fillOval(centerX - radius, centerY - radius, radius * 2, radius * 2);
        int innerR = Math.max(3, radius / 2);
        g2.setColor(inner);
        g2.fillOval(centerX - innerR, centerY - innerR, innerR * 2, innerR * 2);
    }
}
