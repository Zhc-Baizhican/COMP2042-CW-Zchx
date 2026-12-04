package com.comp2042.controller;

import com.comp2042.run.RunHistory;
import com.comp2042.run.RunRecord;
import com.comp2042.view.Main;
import com.comp2042.view.ViewManager;

import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.io.File;
import java.nio.file.Path;

/**
 * Controller for the run history.
 *
 * <p>Each row shows what the run looked like when it ended, the mode, the
 * score, the snake length and the hacks that were on.</p>
 */
public class HistoryController {

    private static final double THUMBNAIL = 96.0;

    @FXML
    private VBox entryList;

    @FXML
    private Label emptyLabel;

    @FXML
    private StackPane viewer;

    @FXML
    private ImageView viewerImage;

    @FXML
    private Label viewerCaption;

    private final ViewManager viewManager = Main.getViewManager();

    @FXML
    private void initialize() {
        refresh();
        installEscape();
        viewer.setOnMouseClicked(event -> closeViewer());
    }

    private void refresh() {
        entryList.getChildren().clear();
        var records = RunHistory.get().getRecords();
        emptyLabel.setVisible(records.isEmpty());

        for (RunRecord record : records) {
            entryList.getChildren().add(buildRow(record));
        }
    }

    private HBox buildRow(RunRecord record) {
        HBox row = new HBox(10);
        row.getStyleClass().add("historyRow");
        row.setMaxWidth(Double.MAX_VALUE);

        row.getChildren().add(buildThumbnail(record));

        VBox details = new VBox(2);
        details.getStyleClass().add("historyDetails");

        Label headline = new Label(record.getResult() + "  ·  " + record.getMode());
        headline.getStyleClass().add("historyHeadline");
        details.getChildren().add(headline);

        details.getChildren().add(line("Score " + record.getScore()
                + "      Time " + record.getDuration()
                + "      Length " + record.getLength()));
        details.getChildren().add(line(record.getTimestamp()));

        if (record.hadHacks()) {
            details.getChildren().add(line("Hacks: " + record.getHacks()));
        } else {
            details.getChildren().add(line("Hacks: none"));
        }

        row.getChildren().add(details);
        return row;
    }

    private Label line(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("historyLine");
        label.setWrapText(true);
        return label;
    }

    private ImageView buildThumbnail(RunRecord record) {
        ImageView view = new ImageView();
        view.setFitWidth(THUMBNAIL);
        view.setFitHeight(THUMBNAIL);
        view.setPreserveRatio(true);
        view.getStyleClass().add("historyShot");

        File file = shotFile(record);
        if (file != null) {
            view.setImage(new Image(file.toURI().toString(), THUMBNAIL, THUMBNAIL, true, true, true));
            // Clicking the picture opens it at full size.
            view.setCursor(Cursor.HAND);
            view.setOnMouseClicked(event -> openViewer(record, file));
        }
        return view;
    }

    /**
     * @param record a finished run
     * @return the picture of that run, or {@code null} when it has none
     */
    private File shotFile(RunRecord record) {
        if (record.getImageName() == null || record.getImageName().isBlank()) {
            return null;
        }
        Path path = RunHistory.get().getShotsDirectory().resolve(record.getImageName());
        File file = path.toFile();
        return file.exists() ? file : null;
    }

    /**
     * Shows the whole picture over the list, scaled to fit the window.
     *
     * @param record the run whose picture is shown
     * @param file   the stored PNG
     */
    private void openViewer(RunRecord record, File file) {
        Image full = new Image(file.toURI().toString());
        viewerImage.setImage(full);

        double room = viewer.getWidth() > 0 ? viewer.getWidth() : 600;
        double height = viewer.getHeight() > 0 ? viewer.getHeight() : 600;
        double scale = Math.min((room - 80) / Math.max(1, full.getWidth()),
                (height - 140) / Math.max(1, full.getHeight()));
        scale = Math.min(scale, 2.5);
        viewerImage.setFitWidth(full.getWidth() * scale);
        viewerImage.setFitHeight(full.getHeight() * scale);

        viewerCaption.setText(record.getResult() + "  ·  " + record.getMode()
                + "  ·  score " + record.getScore()
                + "  ·  " + record.getDuration()
                + "  ·  " + record.getTimestamp()
                + "\nclick anywhere or press Escape to close");

        viewer.setVisible(true);
        viewer.toFront();
    }

    /** Hides the full-size picture again. */
    private void closeViewer() {
        viewer.setVisible(false);
        viewerImage.setImage(null);
    }

    @FXML
    private void handleClear() {
        RunHistory.get().clear();
        refresh();
    }

    @FXML
    private void handleBack() {
        viewManager.showMenu();
    }

    /** Escape closes the full-size picture first, then leaves the history. */
    private void installEscape() {
        Platform.runLater(() -> {
            if (entryList.getScene() != null) {
                entryList.getScene().setOnKeyPressed(event -> {
                    if (event.getCode() == KeyCode.ESCAPE) {
                        if (viewer.isVisible()) {
                            closeViewer();
                        } else {
                            handleBack();
                        }
                    }
                });
            }
        });
    }
}
