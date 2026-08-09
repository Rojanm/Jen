import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/**
 * A single player paddle. Handles its own movement, bounds clamping,
 * and rendering. Movement speed is expressed in pixels/second and
 * combined with delta time in update() for frame-rate independence.
 */
public class Paddle {

    public static final int WIDTH = 14;
    public static final int HEIGHT = 90;
    private static final float SPEED = 480f; // pixels per second

    private final float x;
    private float y;
    private final int panelHeight;

    private boolean movingUp;
    private boolean movingDown;

    public Paddle(float x, float y, int panelHeight) {
        this.x = x;
        this.y = y;
        this.panelHeight = panelHeight;
    }

    public void setMovingUp(boolean movingUp) {
        this.movingUp = movingUp;
    }

    public void setMovingDown(boolean movingDown) {
        this.movingDown = movingDown;
    }

    public void update(double deltaTime) {
        if (movingUp) {
            y -= SPEED * deltaTime;
        }
        if (movingDown) {
            y += SPEED * deltaTime;
        }
        if (y < 0) {
            y = 0;
        }
        if (y + HEIGHT > panelHeight) {
            y = panelHeight - HEIGHT;
        }
    }

    public void resetPosition() {
        y = (panelHeight - HEIGHT) / 2f;
        movingUp = false;
        movingDown = false;
    }

    public Rectangle getBounds() {
        return new Rectangle((int) x, (int) y, WIDTH, HEIGHT);
    }

    /**
     * Returns where (0.0 top .. 1.0 bottom) the given y-coordinate hit
     * the paddle, used to compute bounce angle. 0.5 = dead center.
     */
    public float getHitFactor(float ballCenterY) {
        float paddleCenter = y + HEIGHT / 2f;
        float offset = (ballCenterY - paddleCenter) / (HEIGHT / 2f);
        if (offset < -1f) offset = -1f;
        if (offset > 1f) offset = 1f;
        return offset;
    }

    public void draw(Graphics2D g) {
        g.setColor(Color.WHITE);
        g.fillRect((int) x, (int) y, WIDTH, HEIGHT);
    }
}
