package com.comp2042.controller;

import com.comp2042.badge.Achievement;
import com.comp2042.badge.Achievements;
import com.comp2042.hack.Hack;
import com.comp2042.hack.Hacks;
import com.comp2042.model.BlueCoin;
import com.comp2042.model.BoardGeometry;
import com.comp2042.model.Coin;
import com.comp2042.model.Direction;
import com.comp2042.model.Game;
import com.comp2042.model.GoldCoin;
import com.comp2042.model.Obstacle;
import com.comp2042.model.RainbowCoin;
import com.comp2042.model.SilverCoin;
import com.comp2042.model.Snake;
import com.comp2042.run.RunHistory;
import com.comp2042.run.RunRecord;
import com.comp2042.run.RunSummary;
import com.comp2042.settings.Action;
import com.comp2042.settings.KeyBindings;
import com.comp2042.view.AudioService;
import com.comp2042.view.GameView;
import com.comp2042.view.Main;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Random;

/**
 * Runs one game: the animation loop, input, scoring, the run clock and the
 * hand-over to the history and the badges when the run ends.
 *
 * <p>The controller owns no drawing code and no game rules of its own. It asks
 * {@link Game} and {@link Snake} what happened, and tells {@link GameView} what
 * to show, which is what keeps the rules testable without a window.</p>
 *
 * <p>Where to look first: {@code step()} for one tick, {@code handle} for input,
 * {@code recordRun} for what happens when a run ends.</p>
 */
public class GameController {

    private static final int RESPAWN_PENALTY = 30;
    private static final int EASY_COIN_RADIUS = 6;

    private Snake snek;
    private Coin coin;
    private GameView gameView;
    private Game game;
    private Stage stage;
    private Obstacle obstacle;
    private final AudioService audio = new AudioService();
    private final Random random = new Random();

    private Direction currentDirection = Direction.LEFT;
    private Direction lastDirection = Direction.LEFT;
    private boolean keyPressed = false;
    private boolean paused = false;
    private boolean started = false;
    private int respawnsLeft;
    private boolean headLeftBoard = false;
    private boolean spawnOnBoardNext = true;

    public GameController(Snake snek, Coin coin, Game game, GameView gameView, Obstacle obstacle, Stage stage) {
        this.snek = snek;
        this.coin = coin;
        this.gameView = gameView;
        this.game = game;
        this.stage = stage;

        this.obstacle = obstacle;
        this.respawnsLeft = initialRespawns();
        this.gameView.setPauseActions(this::resumeFromPause, this::restart, this::backToMenu);
        animation.setCycleCount(Animation.INDEFINITE);
        animation.setRate(currentRate());
        clock.setCycleCount(Animation.INDEFINITE);
        clock.play();
    }

    /**
     * Refreshes the clock on the board, redrawing only when the text changes.
     */
    private void updateTimer() {
        // The clock is created before the scene exists, so the first ticks can
        // arrive while there is still no canvas to draw on.
        if (gameView.gc == null) {
            return;
        }
        if (gameView.setTimerText(runClock.formatted())) {
            gameView.drawGrid(coin, snek, obstacle, gameView.gc);
        }
    }

    /**
     * Easy mode gives one automatic respawn; the other difficulties end the run
     * the first time the snake dies.
     *
     * @return number of second chances for this run
     */
    private int initialRespawns() {
        return game.isEasyMode() ? 1 : 0;
    }

    /**
     * Coins spawn within this many cells of the head on easy mode, and on the
     * ghost board so they follow the snake wherever it wanders.
     */
    private int spawnRadius() {
        return (game.isEasyMode() || Hacks.get().isEnabled(Hack.OFF_BOARD)) ? EASY_COIN_RADIUS : 0;
    }

    private final Timeline animation = new Timeline(new KeyFrame(Duration.seconds(1), event -> step()));

    /**
     * Updates the run clock. Separate from the snake timer, because the clock has
     * to tick at a readable rate no matter how fast the snake moves.
     */
    private final Timeline clock = new Timeline(new KeyFrame(Duration.millis(200), event -> updateTimer()));

    /** Counts the run, with paused time taken out. */
    private final RunClock runClock = new RunClock();

    /** Seconds the player waited on the start prompt before pressing a key. */
    private long idleSeconds = 0;

    /**
     * Advances the game by one cell.
     *
     * <p>This is the body of the animation tick. Easy mode calls it directly
     * from a key press instead, which is what makes the snake wait for input
     * rather than move on its own.</p>
     */
    /**
     * One tick of the run: move, decide, react, redraw.
     *
     * <p>The order matters and is the same every tick:</p>
     * <ol>
     *   <li>a run that is already over stops here, before anything moves;</li>
     *   <li>the snake takes one step ({@link Snake#move(char)});</li>
     *   <li>death is handled — the second chance first, then the result;</li>
     *   <li>a pickup is handled — score, power-up, and the next coin;</li>
     *   <li>the board and the status text are redrawn.</li>
     * </ol>
     */
    private void step() {
        // (1) A finished run must not keep moving: the timeline would otherwise
        // carry on steering, eating the coin that was never replaced, and
        // scoring points after the game already ended.
        if (snek.getDead() || game.gameWon()) {
            animation.stop();
            return;
        }

        // (2) One cell forward, with every collision rule inside Snake.
        snek.move(currentDirection.toMoveChar());

        if (!headLeftBoard && isHeadOffBoard()) {
            headLeftBoard = true;
        }

        // (3) Death: spend the second chance, or end the run and record it.
        if (snek.getDead()) {
            if (tryRespawn()) {
                return;
            }
            animation.stop();
            finishClock();
            gameView.shake();
            audio.playDeath();
            recordRun(false);
            gameView.updateStatus(snek, paused);
            return;
        }

        // (4) Pickup: sound, flash, the coin's own effect, points, then either
        // the win screen or a replacement coin.
        if (snek.ateCoin(coin)) {
            playCoinSound();
            gameView.flashCoin(coin.getPos().x, coin.getPos().y);
            powerCoin();
            game.incScore();
            if (game.gameWon()) {
                animation.stop();
                finishClock();
                recordRun(true);
                gameView.drawGrid(coin, snek, obstacle, gameView.gc);
                gameView.updateStatus(snek, paused);
                return;
            }
            newCoin();
        }

        keyPressed = false;

        // (5) Redraw and refresh the status line.
        gameView.drawGrid(coin, snek, obstacle, gameView.gc);
        gameView.updateStatus(snek, paused);
    }

    public void handle(KeyEvent event) {
        Action action = KeyBindings.get().actionFor(event.getCode());
        if (action == null) {
            return;
        }

        // The run does not begin until the player presses something: the first
        // key press only dismisses the prompt.
        if (!started) {
            started = true;
            idleSeconds = runClock.elapsedSeconds();
            gameView.hideStartPrompt();
            if (Hacks.get().isEnabled(Hack.WIN)) {
                // The run ends the moment it starts, but it still counts as a
                // finished run: it has to be recorded and scored for badges, or
                // the waiting secret could never fire.
                game.winNow();
                animation.stop();
                finishClock();
                recordRun(true);
                gameView.drawGrid(coin, snek, obstacle, gameView.gc);
                gameView.updateStatus(snek, paused);
                return;
            }
            startCountdown();
            return;
        }

        if (action.isMovement()) {
            handleMovement(action.getDirection());
            return;
        }

        switch (action) {
            case PAUSE_MENU -> openPauseMenu();
            case RESTART -> restart();
            case FULLSCREEN_ON -> gameView.scaleToFullscreen(true, stage, obstacle, snek, coin);
            case FULLSCREEN_OFF -> gameView.scaleToFullscreen(false, stage, obstacle, snek, coin);
            default -> {
                // Movement actions are handled above.
            }
        }
    }

    /** Resumes the run when the pause menu asks for it. */
    private void resumeFromPause() {
        if (paused) {
            togglePause();
        }
    }

    /**
     * Pause menu on a live run; straight back to the menu once the run ended, so
     * a finished game can never trap the player.
     */
    private void openPauseMenu() {
        if (snek.getDead() || game.gameWon()) {
            backToMenu();
        } else {
            togglePause();
        }
    }

    /**
     * Starts the game loop and turns the snake. The loop is not restarted while
     * paused: the overlay would stay up with the snake moving underneath it.
     */
    private void handleMovement(Direction direction) {
        if (paused || snek.getDead() || game.gameWon()) {
            return;
        }
        animation.play();
        turnTowards(Hack.isOn(Hack.MIRROR) ? direction.mirrored() : direction);
    }

    private void turnTowards(Direction direction) {
        if (paused || keyPressed || direction.isOpposite(currentDirection)) {
            return;
        }
        lastDirection = currentDirection;
        currentDirection = direction;
        keyPressed = true;
        gameView.turnDir(snek, lastDirection, currentDirection);
    }

    private void togglePause() {
        paused = !paused;
        if (paused) {
            runClock.pause();
            animation.stop();
            clock.stop();
        } else {
            runClock.resume();
            animation.play();
            clock.play();
        }
        gameView.updateStatus(snek, paused);
    }

    private void restart() {
        reset();
    }

    private void backToMenu() {
        // The window is reused, so the timer has to be stopped here: nothing
        // else would stop the snake of an abandoned run.
        animation.stop();
        Main.getViewManager().showMenu();
    }

    /** Full restart from the restart key: score and second chance are reset. */
    private void reset() {
        game.resetScore();
        respawnsLeft = initialRespawns();
        resetBoard();
        resetClock();
    }

    /** Puts the run clock back to 0:00 and starts it again. */
    private void resetClock() {
        runClock.restart();
        idleSeconds = 0;
        gameView.setTimerText("00:00");
        gameView.setEarnedBadges(List.of());
        clock.play();
    }

    /** Freezes the clock; the recorded time is the time of the deciding step. */
    private void finishClock() {
        runClock.freeze();
        clock.stop();
    }

    /**
     * Rebuilds the snake and the coin without touching the score. Used by both
     * the restart key and the easy-mode respawn, so the two paths cannot drift
     * apart.
     */
    private void resetBoard() {
        animation.jumpTo(Duration.ZERO);
        animation.stop();

        // Clear the obstacles first so the new coin cannot be placed on a cell
        // that is about to become free again.
        obstacle.reset();

        snek = new Snake(game.getWidth(), game.getHeight(), game.isNoBorder(), obstacle);
        headLeftBoard = false;
        spawnOnBoardNext = true;
        Coin.Area area = Hacks.get().isEnabled(Hack.OFF_BOARD) ? Coin.Area.BOARD : Coin.Area.ANY;
        coin = new Coin(game.getWidth(), game.getHeight(), snek, obstacle, spawnRadius(), area);

        animation.setRate(currentRate());
        currentDirection = Direction.LEFT;
        lastDirection = Direction.LEFT;
        keyPressed = false;
        paused = false;

        gameView.updateStatus(snek, paused);
        gameView.drawGrid(coin, snek, obstacle, gameView.gc);
    }

    /**
     * Spends the second chance if the difficulty grants one.
     *
     * @return {@code true} when the snake was respawned and the run continues
     */
    private boolean tryRespawn() {
        if (respawnsLeft <= 0) {
            return false;
        }
        respawnsLeft--;
        game.addPoints(-RESPAWN_PENALTY);
        resetBoard();
        // resetBoard stops the timer for a manual restart; a respawn has to keep
        // the snake moving, otherwise the run appears to freeze.
        animation.play();
        return true;
    }

    /**
     * Applies the effect of the coin that was just eaten and awards its points.
     *
     * <p>Each coin carries its original effect: the rainbow coin speeds the game
     * up, the silver coin litters the board with obstacles, and the blue coin
     * lets the snake ignore the borders for a while. The very first coin of a
     * run resets both modifiers, so no effect leaks between coins.</p>
     */
    private void powerCoin() {
        animation.setRate(currentRate());
        snek.ignoreBorders(false);

        if (coin instanceof RainbowCoin rainbow) {
            animation.setRate((game.getSpeed() + rainbow.getSpeedBonus()) * speedMultiplier());
        } else if (coin instanceof SilverCoin) {
            int before = obstacle.getObstacles().size();
            obstacle.newObstacles(snek, coin, random.nextInt(game.getWidth() * game.getHeight() / 20) + 3);
            // Only the cells actually added shrink the board; passing the running
            // total would subtract the same obstacles again on every silver coin.
            game.decMaxScore(obstacle.getObstacles().size() - before);
        } else if (coin instanceof BlueCoin) {
            snek.ignoreBorders(true);
        }

        game.addPoints(coin.getPoints());
    }

    /**
     * Chooses the next coin to appear.
     *
     * <p>The previous version tested {@code ran == 1} twice, so the rainbow coin
     * branch was unreachable and the speed power-up never spawned. The silver
     * coin branch also required the board to have no obstacles at all, which is
     * mutually exclusive with the situation in which it is meant to appear.
     * Each branch now has its own value.</p>
     */
    private void newCoin() {
        int radius = spawnRadius();
        Coin.Area area = spawnArea();
        if (Hack.isOn(Hack.MIDAS)) {
            coin = new GoldCoin(game.getWidth(), game.getHeight(), snek, obstacle, radius, area);
            return;
        }
        if (!game.isPowerUp()) {
            coin = new Coin(game.getWidth(), game.getHeight(), snek, obstacle, radius, area);
            return;
        }

        int ran = random.nextInt(12);
        switch (ran) {
            case 1 -> coin = new GoldCoin(game.getWidth(), game.getHeight(), snek, obstacle, radius, area);
            case 2 -> coin = new RainbowCoin(game.getWidth(), game.getHeight(), snek, obstacle, radius, area);
            case 3 -> coin = new BlueCoin(game.getWidth(), game.getHeight(), snek, obstacle, radius, area);
            // The silver coin litters the board with obstacles, which is a hard
            // mode mechanic only.
            case 4 -> coin = game.isHardMode()
                    ? new SilverCoin(game.getWidth(), game.getHeight(), snek, obstacle, radius, area)
                    : new Coin(game.getWidth(), game.getHeight(), snek, obstacle, radius, area);
            default -> coin = new Coin(game.getWidth(), game.getHeight(), snek, obstacle, radius, area);
        }
    }

    /**
     * Chooses the region the next coin may appear in.
     *
     * <p>On the ghost board the coins stay on the painted board until the snake
     * first leaves it. From then on they alternate: one on the board, one in the
     * transparent area around it.</p>
     *
     * @return the region for the next coin
     */
    private Coin.Area spawnArea() {
        if (!Hacks.get().isEnabled(Hack.OFF_BOARD)) {
            return Coin.Area.ANY;
        }
        if (!headLeftBoard) {
            return Coin.Area.BOARD;
        }
        spawnOnBoardNext = !spawnOnBoardNext;
        return spawnOnBoardNext ? Coin.Area.BOARD : Coin.Area.OUTSIDE;
    }

    /**
     * @return {@code true} once the snake's head is outside the painted board
     */
    private boolean isHeadOffBoard() {
        java.awt.Point head = snek.getHead();
        return !BoardGeometry.onBoard(head.x, head.y, game.getWidth(), game.getHeight());
    }

    /**
     * @return the speed multiplier applied by the turbo and slow-motion hacks
     */
    private double speedMultiplier() {
        double factor = 1;
        if (Hack.isOn(Hack.TURBO)) {
            factor *= 2.2;
        }
        if (Hack.isOn(Hack.SLOW_MOTION)) {
            factor *= 0.45;
        }
        return factor;
    }

    /**
     * @return the animation rate the current difficulty and hacks ask for
     */
    private double currentRate() {
        return game.getSpeed() * speedMultiplier();
    }

    /**
     * Counts 3, 2, 1 over the board and only then releases the snake, so the run
     * does not begin while the player is still reading the prompt.
     */
    private void startCountdown() {
        Timeline countdown = new Timeline(
                new KeyFrame(Duration.ZERO, event -> gameView.showCountdown(3)),
                new KeyFrame(Duration.millis(420), event -> gameView.showCountdown(2)),
                new KeyFrame(Duration.millis(840), event -> gameView.showCountdown(1)),
                new KeyFrame(Duration.millis(1260), event -> gameView.showCountdown(0)),
                new KeyFrame(Duration.millis(1560), event -> {
                    gameView.hideStartPrompt();
                    animation.play();
                }));
        countdown.play();
    }

    /** Plays the pickup sound, subject to the sound settings. */
    private void playCoinSound() {
        audio.playCoin();
    }

    /**
     * Stores a finished run, with a picture of the board, for the history
     * screen. Called once per run: the timeline is stopped first, so the step
     * that follows returns immediately.
     *
     * @param won whether the run ended in a win
     */
    private void recordRun(boolean won) {
        String imageName = "";
        Path shot = Paths.get(RunHistory.get().getShotsDirectory().toString(),
                "run-" + System.currentTimeMillis() + ".png");
        if (gameView.captureBoard(shot.toFile(), snek)) {
            imageName = shot.getFileName().toString();
        }

        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        long seconds = runClock.elapsedSeconds();
        int length = snek.getBody().size() + 1;
        String hacks = Hacks.get().describeEnabled();

        RunSummary summary = new RunSummary(won, game.getModeName(), game.getScorePoints(),
                length, seconds, hacks, idleSeconds);
        List<Achievement> fresh = Achievements.get().evaluate(summary);
        gameView.setEarnedBadges(fresh);
        if (!fresh.isEmpty()) {
            audio.playBadge();
        }

        RunRecord record = new RunRecord(stamp, game.getModeName(), won,
                game.getScorePoints(), length, hacks, imageName, RunClock.format(seconds));
        RunHistory.get().add(record);
    }
}
