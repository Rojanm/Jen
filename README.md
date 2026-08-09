# Pixel Pong

Retro 2-player Pong built in pure Java (Swing/AWT).

## Run it

```
javac -d out src/*.java
java -cp out Main
```

Requires JDK 17+ (built/tested on JDK 21). No external assets — sound
effects are synthesized at runtime with javax.sound.sampled.

## Controls

- Player 1: `W` / `S`
- Player 2: `UP` / `DOWN`
- Menus: navigate with arrow keys **or** the mouse (hover highlights,
  click selects); `ENTER` also selects
- `ESC` or the on-screen **MENU** button (top-right during a match):
  opens the pause menu, which has Resume, Back to Home, and Quit Game

## Files

- `Main.java` — entry point, creates the window and starts the loop
- `GamePanel.java` — game loop, keyboard + mouse input, state machine, rendering
- `GameState.java` — HOME / PLAYING / PAUSED / GAME_OVER enum
- `Paddle.java` — paddle position, movement, bounce-angle calculation
- `Ball.java` — ball physics, collision, trail effect
- `SoundManager.java` — synthesized retro sound effects (tick/blip/beep/click/tones)
