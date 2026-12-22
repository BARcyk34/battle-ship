package com.battleship.ui;

import com.battleship.client.BattleshipClient;
import com.battleship.client.GameListener;
import com.battleship.model.Board;
import com.battleship.model.Cell;
import com.battleship.model.Direction;
import com.battleship.model.GameSession;
import com.battleship.model.Ship;
import com.battleship.model.ShootResult;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Главное окно графического интерфейса на базе Swing.
 * Объединяет экран меню, ручную/случайную расстановку кораблей, игровой экран с
 * панелью способностей, чатом и покадровой анимацией взрыва.
 */
public class GuiClientFrame extends JFrame implements GameListener {
    private static final String CARD_MENU = "MENU";
    private static final String CARD_GAME = "GAME";
    private static final String[] COL_LETTERS = {"А", "Б", "В", "Г", "Д", "Е", "Ж", "З", "И", "К"};

    private static final Color NAVY_DARK = new Color(26, 40, 62);
    private static final Color ACCENT_BLUE = new Color(34, 139, 214);
    private static final Color ACCENT_ORANGE = new Color(214, 92, 46);
    private static final Color BG_LIGHT = new Color(245, 247, 250);

    private final BattleshipClient client;
    private final Board ownBoard = new Board();
    private final Board enemyBoard = new Board();

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel mainContainer = new JPanel(cardLayout);

    // Компоненты меню
    private JTextField hostField;
    private JTextField portField;
    private JLabel menuStatusLabel;

    // Компоненты игрового экрана и расстановки
    private BoardPanel enemyPanel;
    private BoardPanel ownPanel;
    private JPanel rightSidePanel;
    private CardLayout rightCardLayout;

    // Панель расстановки
    private final Map<Integer, Integer> remainingShips = new HashMap<>();
    private final Map<Integer, JButton> shipTypeButtons = new HashMap<>();
    private int selectedShipSize = 4;
    private boolean placementHorizontal = true;
    private JButton readyButton;
    private JButton rotateButton;

    // Панель способностей и чата
    private JButton radarButton;
    private JButton strikeButton;
    private JComboBox<Direction> strikeDirCombo;
    private JTextArea chatArea;
    private JTextField chatInput;
    private JLabel statusLabel;

    private enum ActiveTool {
        NORMAL_SHOT,
        RADAR,
        LINE_STRIKE
    }

    private ActiveTool activeTool = ActiveTool.NORMAL_SHOT;
    private boolean yourTurn = false;
    private boolean inPlacement = false;
    private int radarLeft = GameSession.INITIAL_RADAR_CHARGES;
    private int strikeLeft = GameSession.INITIAL_LINE_STRIKE_CHARGES;
    private int wins = 0;
    private int losses = 0;

    public GuiClientFrame() {
        super("Морской бой — Сетевая игра");
        this.client = new BattleshipClient();
        this.client.addGameListener(this);

        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                client.disconnect();
                dispose();
                System.exit(0);
            }
        });

        initUI();
        pack();
        setMinimumSize(new Dimension(1080, 560));
        setLocationRelativeTo(null);
        showMenu();
    }

    private void initUI() {
        setLayout(new BorderLayout());
        getContentPane().setBackground(BG_LIGHT);

        mainContainer.add(buildMenuPanel(), CARD_MENU);
        mainContainer.add(buildGameAndPlacementPanel(), CARD_GAME);
        add(mainContainer, BorderLayout.CENTER);

        statusLabel = new JLabel("Статус: Подключитесь к серверу.");
        statusLabel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(210, 215, 222)),
                BorderFactory.createEmptyBorder(6, 12, 6, 12)
        ));
        statusLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        statusLabel.setOpaque(true);
        statusLabel.setBackground(Color.WHITE);
        add(statusLabel, BorderLayout.SOUTH);
    }

    private JPanel buildMenuPanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(BG_LIGHT);
        panel.setBorder(BorderFactory.createEmptyBorder(45, 80, 45, 80));

        JLabel title = new JLabel("МОРСКОЙ БОЙ", SwingConstants.CENTER);
        title.setFont(new Font("SansSerif", Font.BOLD, 38));
        title.setForeground(NAVY_DARK);
        title.setAlignmentX(Component.CENTER_ALIGNMENT);

        JLabel subtitle = new JLabel("Сетевая клиент-серверная игра", SwingConstants.CENTER);
        subtitle.setFont(new Font("SansSerif", Font.PLAIN, 14));
        subtitle.setForeground(new Color(95, 110, 128));
        subtitle.setAlignmentX(Component.CENTER_ALIGNMENT);

        JPanel connPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 8));
        connPanel.setBackground(BG_LIGHT);
        hostField = new JTextField("localhost", 14);
        portField = new JTextField("8080", 6);
        connPanel.add(new JLabel("Сервер:"));
        connPanel.add(hostField);
        connPanel.add(new JLabel("Порт:"));
        connPanel.add(portField);
        connPanel.setMaximumSize(new Dimension(520, 44));

        JButton createBtn = createStyledButton("Создать игру", NAVY_DARK, Color.WHITE);
        createBtn.addActionListener(e -> onCreateGameClicked());

        JButton joinBtn = createStyledButton("Присоединиться", Color.WHITE, NAVY_DARK);
        joinBtn.setBorder(BorderFactory.createLineBorder(NAVY_DARK, 2));
        joinBtn.addActionListener(e -> onJoinGameClicked());

        menuStatusLabel = new JLabel(" ", SwingConstants.CENTER);
        menuStatusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
        menuStatusLabel.setForeground(new Color(180, 40, 40));

        panel.add(Box.createVerticalGlue());
        panel.add(title);
        panel.add(Box.createVerticalStrut(6));
        panel.add(subtitle);
        panel.add(Box.createVerticalStrut(24));
        panel.add(connPanel);
        panel.add(Box.createVerticalStrut(18));
        panel.add(createBtn);
        panel.add(Box.createVerticalStrut(12));
        panel.add(joinBtn);
        panel.add(Box.createVerticalStrut(16));
        panel.add(menuStatusLabel);
        panel.add(Box.createVerticalGlue());
        return panel;
    }

    private JButton createStyledButton(String text, Color bg, Color fg) {
        JButton btn = new JButton(text);
        btn.setFont(new Font("SansSerif", Font.BOLD, 15));
        btn.setBackground(bg);
        btn.setForeground(fg);
        btn.setFocusPainted(false);
        btn.setAlignmentX(Component.CENTER_ALIGNMENT);
        btn.setMaximumSize(new Dimension(260, 44));
        btn.setPreferredSize(new Dimension(260, 44));
        return btn;
    }

    private JPanel buildGameAndPlacementPanel() {
        JPanel root = new JPanel(new BorderLayout(14, 10));
        root.setBackground(BG_LIGHT);
        root.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

        JPanel boardsPanel = new JPanel(new GridLayout(1, 2, 16, 0));
        boardsPanel.setBackground(BG_LIGHT);

        enemyPanel = new BoardPanel("Противник", enemyBoard, false);
        ownPanel = new BoardPanel("Твоя доска", ownBoard, true);

        enemyPanel.setCellClickHandler(this::handleEnemyBoardClick);
        ownPanel.setCellClickHandler(this::handleOwnBoardClick);
        ownPanel.setRightClickHandler(() -> {
            if (inPlacement) {
                placementHorizontal = !placementHorizontal;
                ownPanel.setShipPlacementPreview(selectedShipSize, placementHorizontal);
                updateRotateButtonText();
            }
        });

        boardsPanel.add(enemyPanel);
        boardsPanel.add(ownPanel);

        rightCardLayout = new CardLayout();
        rightSidePanel = new JPanel(rightCardLayout);
        rightSidePanel.setPreferredSize(new Dimension(250, 420));
        rightSidePanel.add(buildPlacementSidePanel(), "PLACEMENT");
        rightSidePanel.add(buildGameplaySidePanel(), "GAMEPLAY");

        root.add(boardsPanel, BorderLayout.CENTER);
        root.add(rightSidePanel, BorderLayout.EAST);
        return root;
    }

    private JPanel buildPlacementSidePanel() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(205, 212, 222)),
                BorderFactory.createEmptyBorder(10, 12, 10, 12)
        ));

        JLabel header = new JLabel("Доступные корабли");
        header.setFont(new Font("SansSerif", Font.BOLD, 14));
        header.setForeground(NAVY_DARK);
        header.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(header);
        panel.add(Box.createVerticalStrut(10));

        for (int size = 4; size >= 1; size--) {
            final int shipSize = size;
            JButton btn = new JButton();
            btn.setAlignmentX(Component.LEFT_ALIGNMENT);
            btn.setMaximumSize(new Dimension(230, 34));
            btn.setFocusPainted(false);
            btn.addActionListener(e -> {
                selectedShipSize = shipSize;
                ownPanel.setShipPlacementPreview(selectedShipSize, placementHorizontal);
            });
            shipTypeButtons.put(size, btn);
            panel.add(btn);
            panel.add(Box.createVerticalStrut(6));
        }

        rotateButton = new JButton("Повернуть: Горизонтально");
        rotateButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        rotateButton.setMaximumSize(new Dimension(230, 34));
        rotateButton.addActionListener(e -> {
            placementHorizontal = !placementHorizontal;
            ownPanel.setShipPlacementPreview(selectedShipSize, placementHorizontal);
            updateRotateButtonText();
        });

        JButton randomBtn = new JButton("Расставить случайно");
        randomBtn.setAlignmentX(Component.LEFT_ALIGNMENT);
        randomBtn.setMaximumSize(new Dimension(230, 36));
        randomBtn.addActionListener(e -> {
            ownBoard.placeShipsRandomly();
            remainingShips.put(4, 0);
            remainingShips.put(3, 0);
            remainingShips.put(2, 0);
            remainingShips.put(1, 0);
            selectedShipSize = 0;
            ownPanel.setShipPlacementPreview(0, placementHorizontal);
            refreshPlacementButtons();
            ownPanel.repaint();
        });

        readyButton = new JButton("Готов к бою");
        readyButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        readyButton.setMaximumSize(new Dimension(230, 40));
        readyButton.setBackground(NAVY_DARK);
        readyButton.setForeground(Color.WHITE);
        readyButton.setFont(new Font("SansSerif", Font.BOLD, 14));
        readyButton.setEnabled(false);
        readyButton.addActionListener(e -> {
            readyButton.setEnabled(false);
            ownPanel.setShipPlacementPreview(0, placementHorizontal);
            client.sendShips(ownBoard.getShips());
            updateStatus("Корабли отправлены. Ожидание противника...");
        });

        panel.add(Box.createVerticalStrut(8));
        panel.add(rotateButton);
        panel.add(Box.createVerticalStrut(8));
        panel.add(randomBtn);
        panel.add(Box.createVerticalGlue());
        panel.add(readyButton);
        return panel;
    }

    private JPanel buildGameplaySidePanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(BG_LIGHT);

        JPanel abilitiesPanel = new JPanel();
        abilitiesPanel.setLayout(new BoxLayout(abilitiesPanel, BoxLayout.Y_AXIS));
        abilitiesPanel.setBackground(Color.WHITE);
        abilitiesPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(205, 212, 222)),
                BorderFactory.createEmptyBorder(10, 10, 10, 10)
        ));

        JLabel title = new JLabel("Способности");
        title.setFont(new Font("SansSerif", Font.BOLD, 14));
        title.setForeground(NAVY_DARK);
        title.setAlignmentX(Component.LEFT_ALIGNMENT);

        radarButton = new JButton();
        radarButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        radarButton.setMaximumSize(new Dimension(230, 42));
        radarButton.setFocusPainted(false);
        radarButton.addActionListener(e -> toggleAbility(ActiveTool.RADAR));

        strikeButton = new JButton();
        strikeButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        strikeButton.setMaximumSize(new Dimension(230, 42));
        strikeButton.setFocusPainted(false);
        strikeButton.addActionListener(e -> toggleAbility(ActiveTool.LINE_STRIKE));

        strikeDirCombo = new JComboBox<>(Direction.values());
        strikeDirCombo.setAlignmentX(Component.LEFT_ALIGNMENT);
        strikeDirCombo.setMaximumSize(new Dimension(230, 28));
        strikeDirCombo.setSelectedItem(Direction.RIGHT);
        strikeDirCombo.addActionListener(e -> {
            if (activeTool == ActiveTool.LINE_STRIKE) {
                enemyPanel.setStrikePreviewDirection((Direction) strikeDirCombo.getSelectedItem());
            }
        });

        abilitiesPanel.add(title);
        abilitiesPanel.add(Box.createVerticalStrut(8));
        abilitiesPanel.add(radarButton);
        abilitiesPanel.add(Box.createVerticalStrut(8));
        abilitiesPanel.add(strikeButton);
        abilitiesPanel.add(Box.createVerticalStrut(6));
        abilitiesPanel.add(strikeDirCombo);

        JPanel chatPanel = new JPanel(new BorderLayout(4, 6));
        chatPanel.setBackground(Color.WHITE);
        chatPanel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(205, 212, 222)),
                BorderFactory.createEmptyBorder(8, 8, 8, 8)
        ));
        JLabel chatTitle = new JLabel("Чат с противником");
        chatTitle.setFont(new Font("SansSerif", Font.BOLD, 13));
        chatArea = new JTextArea();
        chatArea.setEditable(false);
        chatArea.setLineWrap(true);
        chatArea.setWrapStyleWord(true);
        chatInput = new JTextField();
        chatInput.addActionListener(e -> {
            String msg = chatInput.getText().trim();
            if (!msg.isEmpty()) {
                client.sendChat(msg);
                chatArea.append("Вы: " + msg + "\n");
                chatInput.setText("");
            }
        });

        chatPanel.add(chatTitle, BorderLayout.NORTH);
        chatPanel.add(new JScrollPane(chatArea), BorderLayout.CENTER);
        chatPanel.add(chatInput, BorderLayout.SOUTH);

        panel.add(abilitiesPanel, BorderLayout.NORTH);
        panel.add(chatPanel, BorderLayout.CENTER);
        return panel;
    }

    private boolean ensureConnected() {
        if (client.isConnected()) {
            return true;
        }
        String host = hostField.getText().trim();
        int port;
        try {
            port = Integer.parseInt(portField.getText().trim());
        } catch (NumberFormatException e) {
            menuStatusLabel.setText("Некорректный порт.");
            return false;
        }
        try {
            client.connect(host, port);
            menuStatusLabel.setText(" ");
            return true;
        } catch (IOException e) {
            menuStatusLabel.setText("Ошибка подключения: " + e.getMessage());
            return false;
        }
    }

    private void onCreateGameClicked() {
        if (!ensureConnected()) {
            return;
        }
        int id = client.createGame();
        if (id > 0) {
            updateStatus("Создана партия #" + id + ". Ожидание подключения второго игрока...");
            menuStatusLabel.setForeground(NAVY_DARK);
            menuStatusLabel.setText("Партия #" + id + " создана. Ожидание второго игрока...");
        } else {
            menuStatusLabel.setText("Не удалось создать партию.");
        }
    }

    private void onJoinGameClicked() {
        if (!ensureConnected()) {
            return;
        }
        List<String> games = client.requestGames();
        if (games.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Нет доступных партий в ожидании.",
                    "Список партий", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        String[] options = new String[games.size()];
        for (int i = 0; i < games.size(); i++) {
            String[] p = games.get(i).split("\\s+");
            options[i] = "Партия #" + p[0] + " (игроков: " + (p.length > 1 ? p[1] : "1") + "/2)";
        }
        String selected = (String) JOptionPane.showInputDialog(
                this, "Выберите партию для подключения:", "Доступные партии",
                JOptionPane.PLAIN_MESSAGE, null, options, options[0]);
        if (selected != null) {
            int hashIdx = selected.indexOf('#');
            int spaceAfterId = selected.indexOf(' ', hashIdx);
            String idStr = selected.substring(hashIdx + 1, spaceAfterId);
            int gameId = Integer.parseInt(idStr);
            if (!client.joinGame(gameId)) {
                JOptionPane.showMessageDialog(this, "Не удалось подключиться к партии #" + gameId,
                        "Ошибка", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void handleOwnBoardClick(int x, int y) {
        if (!inPlacement || selectedShipSize <= 0) {
            return;
        }
        int count = remainingShips.getOrDefault(selectedShipSize, 0);
        if (count <= 0) {
            return;
        }
        Ship ship = new Ship(x, y, selectedShipSize, placementHorizontal);
        if (ownBoard.canPlace(ship)) {
            ownBoard.placeShip(ship);
            remainingShips.put(selectedShipSize, count - 1);
            if (remainingShips.get(selectedShipSize) == 0) {
                selectedShipSize = findNextAvailableShipSize();
            }
            ownPanel.setShipPlacementPreview(selectedShipSize, placementHorizontal);
            refreshPlacementButtons();
            ownPanel.repaint();
        } else {
            updateStatus("Нельзя разместить корабль здесь: пересечение или касание с другим кораблём.");
        }
    }

    private void handleEnemyBoardClick(int x, int y) {
        if (inPlacement || !yourTurn) {
            return;
        }
        switch (activeTool) {
            case RADAR -> {
                if (radarLeft > 0) {
                    radarLeft--;
                    client.useRadar(x, y);
                    setActiveTool(ActiveTool.NORMAL_SHOT);
                    refreshAbilityButtons();
                }
            }
            case LINE_STRIKE -> {
                if (strikeLeft > 0) {
                    strikeLeft--;
                    Direction dir = (Direction) strikeDirCombo.getSelectedItem();
                    client.useLineStrike(x, y, dir);
                    setActiveTool(ActiveTool.NORMAL_SHOT);
                    refreshAbilityButtons();
                }
            }
            case NORMAL_SHOT -> client.shoot(x, y);
        }
    }

    private void toggleAbility(ActiveTool tool) {
        if (activeTool == tool) {
            setActiveTool(ActiveTool.NORMAL_SHOT);
        } else {
            if (tool == ActiveTool.RADAR && radarLeft <= 0) return;
            if (tool == ActiveTool.LINE_STRIKE && strikeLeft <= 0) return;
            setActiveTool(tool);
        }
    }

    private void setActiveTool(ActiveTool tool) {
        this.activeTool = tool;
        enemyPanel.setRadarPreview(tool == ActiveTool.RADAR);
        enemyPanel.setStrikePreviewDirection(
                tool == ActiveTool.LINE_STRIKE ? (Direction) strikeDirCombo.getSelectedItem() : null);
        refreshAbilityButtons();
    }

    private int findNextAvailableShipSize() {
        for (int size = 4; size >= 1; size--) {
            if (remainingShips.getOrDefault(size, 0) > 0) {
                return size;
            }
        }
        return 0;
    }

    private void refreshPlacementButtons() {
        int totalLeft = 0;
        for (int size = 4; size >= 1; size--) {
            int count = remainingShips.getOrDefault(size, 0);
            totalLeft += count;
            JButton btn = shipTypeButtons.get(size);
            btn.setText(size + "-палубный (×" + count + ")");
            btn.setEnabled(count > 0);
        }
        readyButton.setEnabled(totalLeft == 0);
    }

    private void updateRotateButtonText() {
        rotateButton.setText("Повернуть: " + (placementHorizontal ? "Горизонтально" : "Вертикально"));
    }

    private void refreshAbilityButtons() {
        radarButton.setText("<html><b>Разведка 3×3</b><br>Осталось: " + radarLeft + "</html>");
        radarButton.setEnabled(radarLeft > 0);
        radarButton.setBackground(activeTool == ActiveTool.RADAR ? ACCENT_BLUE : Color.WHITE);
        radarButton.setForeground(activeTool == ActiveTool.RADAR ? Color.WHITE : NAVY_DARK);

        strikeButton.setText("<html><b>Серия ударов</b><br>Линия 5 кл. • Осталось: " + strikeLeft + "</html>");
        strikeButton.setEnabled(strikeLeft > 0);
        strikeButton.setBackground(activeTool == ActiveTool.LINE_STRIKE ? ACCENT_ORANGE : Color.WHITE);
        strikeButton.setForeground(activeTool == ActiveTool.LINE_STRIKE ? Color.WHITE : NAVY_DARK);
    }

    public void showMenu() {
        setTitle("Морской бой — Главное меню");
        menuStatusLabel.setText(" ");
        cardLayout.show(mainContainer, CARD_MENU);
    }

    public void showPlacement() {
        setTitle("Морской бой — Расстановка кораблей");
        inPlacement = true;
        yourTurn = false;
        ownBoard.clear();
        enemyBoard.clear();
        remainingShips.put(4, 1);
        remainingShips.put(3, 2);
        remainingShips.put(2, 3);
        remainingShips.put(1, 4);
        selectedShipSize = 4;
        placementHorizontal = true;
        updateRotateButtonText();
        ownPanel.setShipPlacementPreview(selectedShipSize, placementHorizontal);
        refreshPlacementButtons();

        rightCardLayout.show(rightSidePanel, "PLACEMENT");
        cardLayout.show(mainContainer, CARD_GAME);
        updateStatus("Расставьте корабли на поле «Твоя доска» (ПКМ — поворот) или нажмите «Расставить случайно».");
    }

    public void showGameplay() {
        setTitle("Морской бой — Идёт игра");
        inPlacement = false;
        radarLeft = GameSession.INITIAL_RADAR_CHARGES;
        strikeLeft = GameSession.INITIAL_LINE_STRIKE_CHARGES;
        setActiveTool(ActiveTool.NORMAL_SHOT);
        refreshAbilityButtons();

        rightCardLayout.show(rightSidePanel, "GAMEPLAY");
        cardLayout.show(mainContainer, CARD_GAME);
    }

    public void updateStatus(String text) {
        statusLabel.setText("Статус: " + text + " (Счёт: " + wins + ":" + losses + ")");
    }

    public void onShootResult(ShootResult r) {
        enemyBoard.markEnemyShot(r.getX(), r.getY(), r.getStatus());
        if (r.isHit()) {
            playExplosionAnimation(r.getX(), r.getY());
        }
        enemyPanel.repaint();
    }

    public void playExplosionAnimation(int x, int y) {
        enemyPanel.triggerExplosion(x, y);
    }

    @Override
    public void onRadarResult(List<Cell> cells) {
        SwingUtilities.invokeLater(() -> {
            for (Cell c : cells) {
                enemyBoard.markRadarCell(c.getX(), c.getY());
            }
            enemyPanel.repaint();
            updateStatus(cells.isEmpty()
                    ? "Разведка 3×3: корабли не обнаружены."
                    : "Разведка 3×3: обнаружен силуэт вражеского корабля (" + cells.size() + " кл.).");
        });
    }

    @Override
    public void onGameOver(boolean win) {
        SwingUtilities.invokeLater(() -> {
            if (win) wins++; else losses++;
            String titleText = win ? "ТЫ ПОБЕДИЛ!" : "ТЫ ПРОИГРАЛ";
            String[] choices = {"Реванш", "Остаться в лобби", "Выйти"};
            int res = JOptionPane.showOptionDialog(
                    this,
                    titleText + "\nСчёт сессии (Победы:Поражения): " + wins + ":" + losses,
                    "Игра завершена",
                    JOptionPane.DEFAULT_OPTION,
                    win ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE,
                    null, choices, choices[0]);
            if (res == 0) {
                client.requestRematch();
                updateStatus("Запрос на реванш отправлен. Ожидание противника...");
            } else if (res == 1) {
                showMenu();
            } else {
                client.disconnect();
                System.exit(0);
            }
        });
    }

    @Override
    public void onPlaceShipsRequested() {
        SwingUtilities.invokeLater(this::showPlacement);
    }

    @Override
    public void onGameStart(boolean yourTurn) {
        SwingUtilities.invokeLater(() -> {
            this.yourTurn = yourTurn;
            showGameplay();
            updateStatus(yourTurn ? "Ваш ход!" : "Ход противника. Ожидайте...");
        });
    }

    @Override
    public void onTurnChanged(boolean yourTurn) {
        SwingUtilities.invokeLater(() -> {
            this.yourTurn = yourTurn;
            updateStatus(yourTurn ? "Ваш ход!" : "Ход противника...");
        });
    }

    @Override
    public void onShootResult(ShootResult result, boolean isYourShot) {
        SwingUtilities.invokeLater(() -> {
            String coord = COL_LETTERS[result.getX()] + (result.getY() + 1);
            String resText = switch (result.getStatus()) {
                case MISS -> "Мимо";
                case HIT -> "Ранил!";
                case SUNK, ALL_SUNK -> "Убил!";
            };
            if (isYourShot) {
                onShootResult(result);
                updateStatus("Последний выстрел: " + coord + " — " + resText);
            } else {
                ownBoard.fire(result.getX(), result.getY());
                if (result.isHit()) {
                    ownPanel.triggerExplosion(result.getX(), result.getY());
                }
                ownPanel.repaint();
                updateStatus("Противник выстрелил в " + coord + " — " + resText);
            }
        });
    }

    @Override
    public void onLineStrikeResult(List<ShootResult> results, boolean isYourShot) {
        SwingUtilities.invokeLater(() -> {
            for (ShootResult r : results) {
                if (isYourShot) {
                    onShootResult(r);
                } else {
                    ownBoard.fire(r.getX(), r.getY());
                    if (r.isHit()) {
                        ownPanel.triggerExplosion(r.getX(), r.getY());
                    }
                    ownPanel.repaint();
                }
            }
            updateStatus(isYourShot ? "Выполнена серия ударов!" : "Противник применил серию ударов!");
        });
    }

    @Override
    public void onChatMessage(String text) {
        SwingUtilities.invokeLater(() -> chatArea.append("Противник: " + text + "\n"));
    }

    @Override
    public void onPlayerLeft() {
        SwingUtilities.invokeLater(() -> {
            JOptionPane.showMessageDialog(this, "Противник покинул партию.",
                    "Выход противника", JOptionPane.INFORMATION_MESSAGE);
            showMenu();
        });
    }

    @Override
    public void onRematchOffered() {
        SwingUtilities.invokeLater(() -> updateStatus("Противник предлагает реванш!"));
    }

    @Override
    public void onRematchStart() {
        SwingUtilities.invokeLater(() -> updateStatus("Реванш начинается! Расставьте корабли."));
    }

    @Override
    public void onError(String errorCode) {
        SwingUtilities.invokeLater(() -> updateStatus("Ошибка: " + errorCode));
    }
}
