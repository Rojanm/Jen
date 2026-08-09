import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The ball: position, velocity, collision bounds, and a short fading
 * trail effect. Speed increases slightly on every paddle hit to keep
 * long rallies feeling more intense.
 */
public class Ball {

    public static final int SIZE = 14;
    private static final float BASE_SPEED = 380f;   // px/sec
    private static final float MAX_SPEED = 900f;
    private static final float SPEED_INCREMENT = 22f;
    private static final float MAX_BOUNCE_ANGLE = (float) Math.toRadians(50);

    private float x, y;
    private float vx, vy;
    private float speed;
    private final int panelWidth, panelHeight;
    private final Random random = new Random();

    private final List<float[]> trail = new ArrayList<>(); // [x, y]
    private static final int TRAIL_LENGTH = 8;

    public Ball(int panelWidth, int panelHeight) {
        this.panelWidth = panelWidth;
        this.panelHeight = panelHeight;
        reset(random.nextBoolean() ? 1 : -1);
    }

    /** Resets to center with a random-ish direction toward the given side (1 = right, -1 = left). */
    public void reset(int direction) {
        x = panelWidth / 2f - SIZE / 2f;
        y = panelHeight / 2f - SIZE / 2f;
        speed = BASE_SPEED;
        double angle = (random.nextDouble() * 0.6 - 0.3); // +/- ~17 degrees
        vx = (float) Math.cos(angle) * speed * direction;
        vy = (float) Math.sin(angle) * speed;
        trail.clear();
    }

    public void update(double deltaTime) {
        trail.add(new float[]{x, y});
        while (trail.size() > TRAIL_LENGTH) {
            trail.remove(0);
        }

        x += vx * deltaTime;
        y += vy * deltaTime;

        // Bounce off top/bottom walls.
        if (y <= 0) {
            y = 0;
            vy = -vy;
        } else if (y + SIZE >= panelHeight) {
            y = panelHeight - SIZE;
            vy = -vy;
        }
    }

    /** Attempts to bounce off a paddle; returns true if a collision happened. */
    public boolean bounceOffPaddle(Paddle paddle, boolean isLeftPaddle) {
        if (!getBounds().intersects(paddle.getBounds())) {
            return false;
        }

        float hitFactor = paddle.getHitFactor(y + SIZE / 2f);
        float angle = hitFactor * MAX_BOUNCE_ANGLE;

        speed = Math.min(speed + SPEED_INCREMENT, MAX_SPEED);
        int direction = isLeftPaddle ? 1 : -1;

        vx = (float) Math.cos(angle) * speed * direction;
        vy = (float) Math.sin(angle) * speed;

        // Nudge the ball out of the paddle so it doesn't re-trigger next frame.
        Rectangle p = paddle.getBounds();
        x = isLeftPaddle ? p.x + p.width + 1 : p.x - SIZE - 1;

        return true;
    }

    public boolean isPastLeftWall() {
        return x + SIZE < 0;
    }

    public boolean isPastRightWall() {
        return x > panelWidth;
    }

    public Rectangle getBounds() {
        return new Rectangle((int) x, (int) y, SIZE, SIZE);
    }

    public void draw(Graphics2D g) {
        for (int i = 0; i < trail.size(); i++) {
            float[] p = trail.get(i);
            float alpha = (i + 1f) / (trail.size() + 1f) * 0.35f;
            g.setColor(new Color(1f, 1f, 1f, alpha));
            g.fillRect((int) p[0], (int) p[1], SIZE, SIZE);
        }
        g.setColor(Color.WHITE);
        g.fillRect((int) x, (int) y, SIZE, SIZE);
    }
}
