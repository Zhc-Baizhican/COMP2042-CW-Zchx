package com.comp2042.view;

import com.comp2042.settings.Settings;

import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Plays the short sound effects and applies the sound settings.
 *
 * <p>One {@link MediaPlayer} per effect is prepared up front: stopping and
 * replaying an existing player avoids building a new one per coin, and keeps the
 * sound responsive when several coins are eaten in quick succession. All three
 * effects share the same clip; the death thud and the badge chime are the clip
 * played slower and faster, which gives three recognisable sounds without
 * shipping three files. If the clip cannot be loaded the service stays silent
 * instead of failing.</p>
 */
public final class AudioService {

    private static final String CLIP = "/resources/views/res/coinSound.wav";

    /** Playback rate of the pickup blip. */
    private static final double COIN_RATE = 1.0;
    /** Slowed down, the blip becomes a low thud for a lost run. */
    private static final double DEATH_RATE = 0.55;
    /** Sped up, the same blip becomes a bright chime for a new badge. */
    private static final double BADGE_RATE = 1.55;

    private MediaPlayer coinSound;
    private MediaPlayer deathSound;
    private MediaPlayer badgeSound;

    public AudioService() {
        loadSounds();
    }

    private void loadSounds() {
        try {
            String uri = soundUri();
            if (uri == null) {
                System.err.println("Sound resource not found: " + CLIP);
                return;
            }
            coinSound = new MediaPlayer(new Media(uri));
            coinSound.setRate(COIN_RATE);

            deathSound = new MediaPlayer(new Media(uri));
            deathSound.setRate(DEATH_RATE);

            badgeSound = new MediaPlayer(new Media(uri));
            badgeSound.setRate(BADGE_RATE);
        } catch (Exception e) {
            System.err.println("Sound unavailable: " + CLIP + " (" + e.getMessage() + ")");
        }
    }

    /**
     * Resolves the clip to something {@link Media} accepts.
     *
     * <p>Inside a jar the resource URL is a {@code jar:} URL, which JavaFX's
     * media player refuses; the app then runs silently when it is started from
     * the packaged jar. Copying the clip next to the temp folder once and
     * playing it from a {@code file:} URL makes the jar behave like the IDE run.</p>
     *
     * @return a URI the media engine can open, or {@code null} when the clip
     *         cannot be found
     */
    private String soundUri() {
        URL url = getClass().getResource(CLIP);
        if (url == null) {
            return null;
        }
        if (!"jar".equals(url.getProtocol())) {
            return url.toExternalForm();
        }
        try (InputStream in = url.openStream()) {
            Path copy = Files.createTempFile("comp2042-coin-", ".wav");
            copy.toFile().deleteOnExit();
            Files.copy(in, copy, StandardCopyOption.REPLACE_EXISTING);
            return copy.toUri().toString();
        } catch (Exception e) {
            System.err.println("Could not unpack the sound: " + e.getMessage());
            // The jar URL still plays nothing, but the game keeps running.
            return url.toExternalForm();
        }
    }

    /**
     * Plays the pickup sound, respecting the current sound settings.
     */
    public void playCoin() {
        play(coinSound);
    }

    /**
     * Plays the low thud used when a run ends.
     */
    public void playDeath() {
        play(deathSound);
    }

    /**
     * Plays the bright chime used when a badge is unlocked.
     */
    public void playBadge() {
        play(badgeSound);
    }

    private void play(MediaPlayer player) {
        if (player == null) {
            return;
        }
        Settings settings = Settings.get();
        if (!settings.isSoundEnabled()) {
            return;
        }
        player.setVolume(settings.getVolume());
        player.stop();
        player.play();
    }

    /**
     * Stops any sound that is currently playing.
     */
    public void stop() {
        for (MediaPlayer player : new MediaPlayer[]{coinSound, deathSound, badgeSound}) {
            if (player != null) {
                player.stop();
            }
        }
    }
}
