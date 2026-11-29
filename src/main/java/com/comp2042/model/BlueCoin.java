package com.comp2042.model;

import javafx.scene.image.Image;

/**
 * A coin that lets the snake ignore the walls, wrapping around the board, until
 * the next coin is eaten.
 */
public class BlueCoin extends Coin {
    private Image image = new Image("resources/views/res/bluecoin.png");

    public BlueCoin(int x, int y, Snake snek, Obstacle obstacle) {
        super(x, y, snek, obstacle);
    }

    public BlueCoin(int x, int y, Snake snek, Obstacle obstacle, int spawnRadius) {
        super(x, y, snek, obstacle, spawnRadius);
    }

    public BlueCoin(int x, int y, Snake snek, Obstacle obstacle, int spawnRadius, Coin.Area area) {
        super(x, y, snek, obstacle, spawnRadius, area);
    }

    public int getPoints() {
        int points = 5;
        return points;
    }

    public Image getImage() {
        return image;
    }
}
