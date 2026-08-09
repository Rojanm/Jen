import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;
import javax.swing.JPanel;

/**
 * Owns the game loop (fixed-timestep-ish, delta-time based), all input
 * handling, state transitions, and rendering. Kept intentionally as a
 * single coordinator class; Paddle/Ball/SoundManager hold their own
 * behavior so this class mostly wires things together.
 */
public class GamePanel extends JPanel implements Runnable {

    public static final int WIDTH = 900;
    public static final int HEIGHT = 600;
    private static final int TARGET_FPS = 60;

    private static final Font TITLE_FONT = new Font("Monospaced", Font.BOLD, 52);
    private static final Font MENU_FONT = new Font("Monospaced", Font.BOLD, 26);
    private static final Font SCORE_FONT = new Font("Monospaced", Font.BOLD, 48);
    private static final Font HINT_FONT = new Font("Monospaced", Font.PLAIN, 16);
    private static final Font SUB_FONT = new Font("Monospaced", Font.BOLD, 30);
    private static final Font BUTTON_FONT = new Font("Monospaced", Font.BOLD, 16);

    private Thread gameThread;
    private volatile boolean running = false;

    private GameState state = GameState.HOME;
    private final Set<Integer> pressedKeys = new HashSet<>();

    // ----- Home menu -----
    private int homeSelection = 0; // 0=START, 1=MAX SCORE, 2=EXIT
    private int maxScore = 10;
    private static final int MIN_MAX_SCORE = 3;
    private static final int MAX_MAX_SCORE = 20;

    // ----- Pause menu -----
    private int pauseSelection = 0; // 0=RESUME, 1=BACK TO HOME, 2=QUIT GAME
    private static final String[] PAUSE_ITEMS = {"RESUME", "BACK TO HOME", "QUIT GAME"};

    // ----- Game over menu -----
    private int gameOverSelection = 0; // 0=PLAY AGAIN, 1=BACK TO HOME
    private static final String[] GAME_OVER_ITEMS = {"PLAY AGAIN", "BACK TO HOME"};
    private int winner = 0;

    // ----- Gameplay -----
    private Paddle player1;
    private Paddle player2;
    private Ball ball;
    private int score1 = 0;
    private int score2 = 0;
    private double flashTimer = 0;

    private final SoundManager sound = new SoundManager();

    // ----- Clickable regions, recomputed every frame in the draw methods -----
    private final List<Rectangle> homeItemBounds = new ArrayList<>();
    private Rectangle homeLeftArrowBounds;
    private Rectangle homeRightArrowBounds;
    private List<Rectangle> pauseItemBounds = new ArrayList<>();
    private List<Rectangle> gameOverItemBounds = new ArrayList<>();
    private Rectangle inGameMenuButtonBounds;

    public GamePanel() {
        setPreferredSize(new java.awt.Dimension(WIDTH, HEIGHT));
        setBackground(Color.BLACK);
        setFocusable(true);
        setDoubleBuffered(true);

        player1 = new Paddle(40, HEIGHT / 2f - Paddle.HEIGHT / 2f, HEIGHT);
        player2 = new Paddle(WIDTH - 40 - Paddle.WIDTH, HEIGHT / 2f - Paddle.HEIGHT / 2f, HEIGHT);
        ball = new Ball(WIDTH, HEIGHT);

        addKeyListener(new InputHandler());
        PointerHandler pointerHandler = new PointerHandler();
        addMouseListener(pointerHandler);
        addMouseMotionListener(pointerHandler);
    }

    public void startGameLoop() {
        running = true;
        gameThread = new Thread(this, "game-loop");
        gameThread.start();
    }

    @Override
    public void run() {
        final double nsPerFrame = 1_000_000_000.0 / TARGET_FPS;
        long lastTime = System.nanoTime();
        double accumulator = 0;

        while (running) {
            long now = System.nanoTime();
            double elapsed = now - lastTime;
            lastTime = now;
            accumulator += elapsed;

            while (accumulator >= nsPerFrame) {
                update(nsPerFrame / 1_000_000_000.0);
                accumulator -= nsPerFrame;
            }

            repaint();

            long frameTime = System.nanoTime() - now;
            long sleepMs = (long) ((nsPerFrame - frameTime) / 1_000_000.0);
            if (sleepMs > 0) {
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Update
    // ------------------------------------------------------------------

    private void update(double dt) {
        if (flashTimer > 0) {
            flashTimer -= dt;
        }

        if (state != GameState.PLAYING) {
            return;
        }

        player1.setMovingUp(pressedKeys.contains(KeyEvent.VK_W));
        player1.setMovingDown(pressedKeys.contains(KeyEvent.VK_S));
        player2.setMovingUp(pressedKeys.contains(KeyEvent.VK_UP));
        player2.setMovingDown(pressedKeys.contains(KeyEvent.VK_DOWN));

        player1.update(dt);
        player2.update(dt);

        ball.update(dt);

        if (ball.bounceOffPaddle(player1, true)) {
            sound.playTick();
        } else if (ball.bounceOffPaddle(player2, false)) {
            sound.playTick();
        }

        if (ball.getBounds().y <= 1 || ball.getBounds().y + Ball.SIZE >= HEIGHT - 1) {
            sound.playBlip();
        }

        if (ball.isPastLeftWall()) {
            score2++;
            onScore(1); // ball re-serves toward player 1's side
        } else if (ball.isPastRightWall()) {
            score1++;
            onScore(-1);
        }
    }

    private void onScore(int serveDirection) {
        sound.playBeep();
        flashTimer = 0.15;
        if (score1 >= maxScore || score2 >= maxScore) {
            winner = score1 >= maxScore ? 1 : 2;
            state = GameState.GAME_OVER;
            gameOverSelection = 0;
            sound.playGameOver();
        } else {
            ball.reset(serveDirection);
        }
    }

    private void resetMatch() {
        score1 = 0;
        score2 = 0;
        player1.resetPosition();
        player2.resetPosition();
        ball.reset(Math.random() < 0.5 ? 1 : -1);
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        Graphics2D g2 = (Graphics2D) g;
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);

        g2.setColor(Color.BLACK);
        g2.fillRect(0, 0, WIDTH, HEIGHT);

        switch (state) {
            case HOME -> drawHome(g2);
            case PLAYING -> drawPlayfield(g2);
            case PAUSED -> {
                drawPlayfield(g2);
                pauseItemBounds = drawOverlay(g2, "PAUSED", PAUSE_ITEMS, pauseSelection);
            }
            case GAME_OVER -> {
                drawPlayfield(g2);
                String title = winner == 1 ? "PLAYER 1 WINS" : "PLAYER 2 WINS";
                gameOverItemBounds = drawOverlay(g2, title, GAME_OVER_ITEMS, gameOverSelection);
            }
        }
    }

    private void drawHome(Graphics2D g2) {
        drawCentered(g2, "PONG G", TITLE_FONT, HEIGHT / 2 - 140);

        homeItemBounds.clear();
        homeLeftArrowBounds = null;
        homeRightArrowBounds = null;

        int startY = HEIGHT / 2 - 10;

        String startLabel = (homeSelection == 0 ? "> " : "  ") + "START GAME";
        homeItemBounds.add(inflate(drawCentered(g2, startLabel, MENU_FONT, startY)));

        homeItemBounds.add(inflate(drawMaxScoreRow(g2, startY + 46)));

        String exitLabel = (homeSelection == 2 ? "> " : "  ") + "EXIT";
        homeItemBounds.add(inflate(drawCentered(g2, exitLabel, MENU_FONT, startY + 92)));

        drawCentered(g2, "ARROW KEYS OR MOUSE   ENTER / CLICK SELECT", HINT_FONT, HEIGHT - 40);
    }

    /** Draws the "SET MAX SCORE: < n >" row and records arrow click zones. */
    private Rectangle drawMaxScoreRow(Graphics2D g2, int y) {
        g2.setFont(MENU_FONT);
        g2.setColor(Color.WHITE);
        FontMetrics fm = g2.getFontMetrics();

        String prefix = (homeSelection == 1 ? "> " : "  ") + "SET MAX SCORE:  ";
        String leftArrow = "<";
        String value = "  " + maxScore + "  ";
        String rightArrow = ">";

        int prefixW = fm.stringWidth(prefix);
        int leftW = fm.stringWidth(leftArrow);
        int valueW = fm.stringWidth(value);
        int rightW = fm.stringWidth(rightArrow);
        int totalW = prefixW + leftW + valueW + rightW;

        int x = (WIDTH - totalW) / 2;

        g2.drawString(prefix, x, y);
        int lx = x + prefixW;
        g2.drawString(leftArrow, lx, y);
        int vx = lx + leftW;
        g2.drawString(value, vx, y);
        int rx = vx + valueW;
        g2.drawString(rightArrow, rx, y);

        int top = y - fm.getAscent();
        int height = fm.getHeight();

        homeLeftArrowBounds = new Rectangle(lx - 12, top - 6, leftW + 24, height + 12);
        homeRightArrowBounds = new Rectangle(rx - 12, top - 6, rightW + 24, height + 12);

        return new Rectangle(x, top, totalW, height);
    }

    private void drawPlayfield(Graphics2D g2) {
        // Dashed center line.
        g2.setColor(Color.WHITE);
        int dashHeight = 14;
        int gap = 12;
        for (int y = 0; y < HEIGHT; y += dashHeight + gap) {
            g2.fillRect(WIDTH / 2 - 2, y, 4, dashHeight);
        }

        player1.draw(g2);
        player2.draw(g2);
        ball.draw(g2);

        String scoreText = score1 + " : " + score2;
        drawCentered(g2, scoreText, SCORE_FONT, 70);

        // In-game menu button — only live while actually playing, so it can't
        // be clicked through a pause/game-over overlay drawn on top of it.
        if (state == GameState.PLAYING) {
            inGameMenuButtonBounds = drawButton(g2, "MENU", WIDTH - 100, 30);
            drawCentered(g2, "ESC OR CLICK MENU TO PAUSE", HINT_FONT, HEIGHT - 20);
        } else {
            inGameMenuButtonBounds = null;
        }

        if (flashTimer > 0) {
            float alpha = (float) Math.min(0.35, flashTimer / 0.15 * 0.35);
            g2.setColor(new Color(1f, 1f, 1f, alpha));
            g2.fillRect(0, 0, WIDTH, HEIGHT);
        }
    }

    /** Draws a small pill-shaped button centered at (centerX, centerY) and returns its clickable bounds. */
    private Rectangle drawButton(Graphics2D g2, String label, int centerX, int centerY) {
        g2.setFont(BUTTON_FONT);
        FontMetrics fm = g2.getFontMetrics();
        int textW = fm.stringWidth(label);
        int padX = 16;
        int padY = 8;
        int w = textW + padX * 2;
        int h = fm.getHeight() + padY;
        int x = centerX - w / 2;
        int y = centerY - h / 2;

        g2.setColor(new Color(255, 255, 255, 40));
        g2.fillRoundRect(x, y, w, h, 8, 8);
        g2.setColor(Color.WHITE);
        g2.drawRoundRect(x, y, w, h, 8, 8);
        g2.drawString(label, x + padX, y + padY / 2 + fm.getAscent());

        return new Rectangle(x, y, w, h);
    }

    private List<Rectangle> drawOverlay(Graphics2D g2, String title, String[] items, int selection) {
        g2.setColor(new Color(0, 0, 0, 180));
        g2.fillRect(0, 0, WIDTH, HEIGHT);

        drawCentered(g2, title, SUB_FONT, HEIGHT / 2 - 60);

        List<Rectangle> bounds = new ArrayList<>();
        int startY = HEIGHT / 2 + 10;
        for (int i = 0; i < items.length; i++) {
            String label = (i == selection ? "> " : "  ") + items[i];
            Rectangle r = drawCentered(g2, label, MENU_FONT, startY + i * 42);
            bounds.add(inflate(r));
        }

        drawCentered(g2, "ARROW KEYS OR MOUSE   ENTER / CLICK SELECT", HINT_FONT, HEIGHT - 40);
        return bounds;
    }

    /** Draws text centered horizontally at baseline y, returns its tight bounding box. */
    private Rectangle drawCentered(Graphics2D g2, String text, Font font, int y) {
        g2.setFont(font);
        g2.setColor(Color.WHITE);
        FontMetrics fm = g2.getFontMetrics();
        int x = (WIDTH - fm.stringWidth(text)) / 2;
        g2.drawString(text, x, y);
        return new Rectangle(x, y - fm.getAscent(), fm.stringWidth(text), fm.getHeight());
    }

    /** Pads a tight text bounding box into a more comfortable clickable/hoverable button area. */
    private Rectangle inflate(Rectangle r) {
        return new Rectangle(r.x - 24, r.y - 10, r.width + 48, r.height + 20);
    }

    // ------------------------------------------------------------------
    // Keyboard input
    // ------------------------------------------------------------------

    private class InputHandler extends KeyAdapter {
        @Override
        public void keyPressed(KeyEvent e) {
            int code = e.getKeyCode();
            // Swing fires repeated keyPressed events while a key is held down
            // (OS auto-repeat). For menus we only want to react once per actual
            // press, otherwise holding a key spams navigation + sound effects.
            boolean isRepeat = pressedKeys.contains(code);
            pressedKeys.add(code);
            if (isRepeat && state != GameState.PLAYING) {
                return;
            }

            switch (state) {
                case HOME -> handleHomeKey(code);
                case PLAYING -> {
                    if (code == KeyEvent.VK_ESCAPE) {
                        openPauseMenu();
                    }
                }
                case PAUSED -> handlePausedKey(code);
                case GAME_OVER -> handleGameOverKey(code);
            }
        }

        @Override
        public void keyReleased(KeyEvent e) {
            pressedKeys.remove(e.getKeyCode());
        }
    }

    private void openPauseMenu() {
        state = GameState.PAUSED;
        pauseSelection = 0;
        sound.playClick();
    }

    private void handleHomeKey(int code) {
        switch (code) {
            case KeyEvent.VK_UP -> {
                homeSelection = (homeSelection + 2) % 3;
                sound.playClick();
            }
            case KeyEvent.VK_DOWN -> {
                homeSelection = (homeSelection + 1) % 3;
                sound.playClick();
            }
            case KeyEvent.VK_LEFT -> {
                if (homeSelection == 1 && maxScore > MIN_MAX_SCORE) {
                    maxScore--;
                    sound.playClick();
                }
            }
            case KeyEvent.VK_RIGHT -> {
                if (homeSelection == 1 && maxScore < MAX_MAX_SCORE) {
                    maxScore++;
                    sound.playClick();
                }
            }
            case KeyEvent.VK_ENTER -> {
                sound.playClick();
                applyHomeSelection(homeSelection);
            }
        }
    }

    private void applyHomeSelection(int selection) {
        if (selection == 0) {
            resetMatch();
            state = GameState.PLAYING;
            sound.playReadyTone();
        } else if (selection == 2) {
            System.exit(0);
        }
        // selection == 1 (max score row) has no "activate" action; it's adjusted via left/right.
    }

    private void handlePausedKey(int code) {
        switch (code) {
            case KeyEvent.VK_UP -> {
                pauseSelection = (pauseSelection + 2) % 3;
                sound.playClick();
            }
            case KeyEvent.VK_DOWN -> {
                pauseSelection = (pauseSelection + 1) % 3;
                sound.playClick();
            }
            case KeyEvent.VK_ESCAPE -> {
                state = GameState.PLAYING;
                sound.playClick();
            }
            case KeyEvent.VK_ENTER -> {
                sound.playClick();
                applyPauseSelection(pauseSelection);
            }
        }
    }

    private void applyPauseSelection(int selection) {
        switch (selection) {
            case 0 -> state = GameState.PLAYING;
            case 1 -> {
                resetMatch();
                state = GameState.HOME;
                homeSelection = 0;
            }
            case 2 -> System.exit(0);
        }
    }

    private void handleGameOverKey(int code) {
        switch (code) {
            case KeyEvent.VK_UP, KeyEvent.VK_DOWN -> {
                gameOverSelection = (gameOverSelection + 1) % 2;
                sound.playClick();
            }
            case KeyEvent.VK_ENTER -> {
                sound.playClick();
                applyGameOverSelection(gameOverSelection);
            }
        }
    }

    private void applyGameOverSelection(int selection) {
        if (selection == 0) {
            resetMatch();
            state = GameState.PLAYING;
            sound.playReadyTone();
        } else {
            resetMatch();
            state = GameState.HOME;
            homeSelection = 0;
        }
    }

    // ------------------------------------------------------------------
    // Mouse input
    // ------------------------------------------------------------------

    private class PointerHandler extends MouseAdapter {
        @Override
        public void mousePressed(MouseEvent e) {
            // Clicking anywhere on the panel reliably restores keyboard focus,
            // which otherwise can be lost after interacting with the window chrome.
            requestFocusInWindow();
        }

        @Override
        public void mouseClicked(MouseEvent e) {
            Point p = e.getPoint();
            switch (state) {
                case HOME -> handleHomeClick(p);
                case PLAYING -> handlePlayingClick(p);
                case PAUSED -> handleListClick(p, pauseItemBounds, sel -> {
                    pauseSelection = sel;
                    sound.playClick();
                    applyPauseSelection(sel);
                });
                case GAME_OVER -> handleListClick(p, gameOverItemBounds, sel -> {
                    gameOverSelection = sel;
                    sound.playClick();
                    applyGameOverSelection(sel);
                });
            }
        }

        @Override
        public void mouseMoved(MouseEvent e) {
            Point p = e.getPoint();
            switch (state) {
                case HOME -> handleHomeHover(p);
                case PLAYING -> setCursor(Cursor.getPredefinedCursor(
                        inGameMenuButtonBounds != null && inGameMenuButtonBounds.contains(p)
                                ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
                case PAUSED -> handleListHover(p, pauseItemBounds, pauseSelection, sel -> pauseSelection = sel);
                case GAME_OVER -> handleListHover(p, gameOverItemBounds, gameOverSelection, sel -> gameOverSelection = sel);
            }
        }
    }

    private void handleHomeClick(Point p) {
        if (homeLeftArrowBounds != null && homeLeftArrowBounds.contains(p)) {
            homeSelection = 1;
            if (maxScore > MIN_MAX_SCORE) {
                maxScore--;
                sound.playClick();
            }
            return;
        }
        if (homeRightArrowBounds != null && homeRightArrowBounds.contains(p)) {
            homeSelection = 1;
            if (maxScore < MAX_MAX_SCORE) {
                maxScore++;
                sound.playClick();
            }
            return;
        }
        for (int i = 0; i < homeItemBounds.size(); i++) {
            if (homeItemBounds.get(i).contains(p)) {
                homeSelection = i;
                sound.playClick();
                applyHomeSelection(i);
                return;
            }
        }
    }

    private void handleHomeHover(Point p) {
        int hovered = -1;
        for (int i = 0; i < homeItemBounds.size(); i++) {
            if (homeItemBounds.get(i).contains(p)) {
                hovered = i;
            }
        }
        boolean overArrow = (homeLeftArrowBounds != null && homeLeftArrowBounds.contains(p))
                || (homeRightArrowBounds != null && homeRightArrowBounds.contains(p));

        // Only play a sound and move the selection when the hovered item actually
        // changes — not on every mouse-move event, or it turns into a buzz.
        if (hovered != -1 && hovered != homeSelection) {
            homeSelection = hovered;
            sound.playBlip();
        }
        setCursor(Cursor.getPredefinedCursor((hovered != -1 || overArrow) ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    }

    private void handlePlayingClick(Point p) {
        if (inGameMenuButtonBounds != null && inGameMenuButtonBounds.contains(p)) {
            openPauseMenu();
        }
    }

    private void handleListClick(Point p, List<Rectangle> bounds, IntConsumer onSelect) {
        for (int i = 0; i < bounds.size(); i++) {
            if (bounds.get(i).contains(p)) {
                onSelect.accept(i);
                return;
            }
        }
    }

    private void handleListHover(Point p, List<Rectangle> bounds, int currentSelection, IntConsumer onHover) {
        int hovered = -1;
        for (int i = 0; i < bounds.size(); i++) {
            if (bounds.get(i).contains(p)) {
                hovered = i;
            }
        }
        // Same debounce as handleHomeHover: only fire once per genuine change.
        if (hovered != -1 && hovered != currentSelection) {
            onHover.accept(hovered);
            sound.playBlip();
        }
        setCursor(Cursor.getPredefinedCursor(hovered != -1 ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    }
}
