package com.comp2042.view;

import javafx.application.Application;

/**
 * Starts the application from a plain class rather than from the
 * {@link Application} subclass itself.
 *
 * <p>JavaFX refuses to start when the main class extends {@code Application} and
 * the modules are on the class path instead of the module path, which is exactly
 * how the packaged jar runs. Launching {@code Main} from here sidesteps that.</p>
 */
public class Launcher {

    public static void main(String[] args) {
        Application.launch(Main.class, args);
    }
}