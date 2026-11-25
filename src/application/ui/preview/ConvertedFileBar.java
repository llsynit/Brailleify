/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package application.ui.preview;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import application.l10n.Messages;
import javafx.scene.control.Alert;
import javafx.scene.control.Alert.AlertType;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.stage.FileChooser;
import javafx.stage.FileChooser.ExtensionFilter;

/**
 * Shown above the preview of a converted document: the name of the braille file and a button to
 * save it. The save dialog opens in the source document's folder with the source's name and the
 * .pef extension, and the user can choose another folder or name.
 */
class ConvertedFileBar extends HBox {
	private static final Logger logger = Logger.getLogger(ConvertedFileBar.class.getCanonicalName());
	private static final String EXTENSION = "pef";

	private final DotifyController converter;
	private final Label fileLabel;
	private final Label statusLabel;
	private final Button saveButton;
	// Where the braille file was last saved, and after which conversion
	private File savedTo;
	private int savedConversion = -1;

	ConvertedFileBar(DotifyController converter) {
		this.converter = converter;
		getStyleClass().add("converted-file-bar");
		getStylesheets().add(ConvertedFileBar.class.getResource("resource-files/dotify.css").toExternalForm());
		setSpacing(12);

		fileLabel = new Label(defaultFileName());
		fileLabel.getStyleClass().add("converted-file-name");
		statusLabel = new Label();
		statusLabel.getStyleClass().add("converted-file-status");
		statusLabel.setWrapText(true);
		statusLabel.setMinWidth(0);
		HBox.setHgrow(statusLabel, Priority.ALWAYS);
		statusLabel.setMaxWidth(Double.MAX_VALUE);

		saveButton = new Button(Messages.BUTTON_SAVE_BRAILLE_FILE.localize());
		saveButton.getStyleClass().add("converted-file-save");
		saveButton.setMnemonicParsing(false);
		saveButton.setMinWidth(HBox.USE_PREF_SIZE);
		saveButton.setAccessibleHelp(Messages.TOOLTIP_SAVE_BRAILLE_FILE.localize());
		saveButton.setOnAction(ev -> save());
		saveButton.disableProperty().bind(converter.isIdleProperty().not()
				.or(converter.successfulConversionsProperty().isEqualTo(0)));

		getChildren().addAll(fileLabel, statusLabel, saveButton);
		converter.successfulConversionsProperty().addListener((o, ov, nv) -> update());
		converter.isIdleProperty().addListener((o, ov, nv) -> update());
		update();
	}

	/** The source's name with the .pef extension, such as book.pef for book.xhtml. */
	private String defaultFileName() {
		String name = converter.getInput().getName();
		int dot = name.lastIndexOf('.');
		return (dot > 0 ? name.substring(0, dot) : name) + "." + EXTENSION;
	}

	private void update() {
		int conversions = converter.successfulConversionsProperty().get();
		fileLabel.setText(savedTo != null ? savedTo.getName() : defaultFileName());
		String status;
		if (conversions == 0) {
			status = converter.getIsIdle()
					? Messages.CONVERTED_FILE_NOT_CONVERTED.localize()
					: Messages.CONVERTED_FILE_CONVERTING.localize();
		} else if (savedTo == null) {
			status = Messages.CONVERTED_FILE_NOT_SAVED.localize();
		} else if (savedConversion != conversions) {
			status = Messages.CONVERTED_FILE_CHANGED.localize(savedTo.getParent());
		} else {
			status = Messages.CONVERTED_FILE_SAVED.localize(savedTo.getParent());
		}
		statusLabel.setText(status);
		boolean needsSaving = conversions > 0 && (savedTo == null || savedConversion != conversions);
		getStyleClass().remove("saved");
		if (conversions > 0 && !needsSaving) {
			getStyleClass().add("saved");
		}
	}

	/**
	 * Returns true if the latest conversion's braille file hasn't been saved.
	 * @return true if the braille would be lost when the document is closed
	 */
	boolean needsSaving() {
		int conversions = converter.successfulConversionsProperty().get();
		return conversions > 0 && (savedTo == null || savedConversion != conversions);
	}

	/**
	 * Asks where to save the braille file and saves it.
	 * @return true if it was saved
	 */
	boolean save() {
		Optional<File> result = converter.getLatestResult();
		if (!result.isPresent() || !result.get().isFile()) {
			return false;
		}
		FileChooser chooser = new FileChooser();
		chooser.setTitle(Messages.TITLE_SAVE_BRAILLE_FILE.localize());
		chooser.getExtensionFilters().add(new ExtensionFilter(Messages.EXTENSION_FILTER_FILE.localize("PEF"), "*." + EXTENSION));
		File folder = savedTo != null ? savedTo.getParentFile() : converter.getInput().getAbsoluteFile().getParentFile();
		if (folder != null && folder.isDirectory()) {
			chooser.setInitialDirectory(folder);
		}
		chooser.setInitialFileName(savedTo != null ? savedTo.getName() : defaultFileName());
		File target = chooser.showSaveDialog(getScene() != null ? getScene().getWindow() : null);
		if (target == null) {
			return false;
		}
		if (!target.getName().toLowerCase().endsWith("." + EXTENSION)) {
			target = new File(target.getParentFile(), target.getName() + "." + EXTENSION);
		}
		try {
			Files.copy(result.get().toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
			savedTo = target;
			savedConversion = converter.successfulConversionsProperty().get();
			logger.info("Saved the braille file to " + target);
			update();
			return true;
		} catch (IOException e) {
			logger.log(Level.WARNING, "Could not save the braille file to " + target, e);
			Alert alert = new Alert(AlertType.ERROR, Messages.MESSAGE_SAVE_BRAILLE_FILE_FAILED.localize(target, e.getMessage()), ButtonType.OK);
			if (getScene() != null) {
				alert.initOwner(getScene().getWindow());
			}
			alert.showAndWait();
			return false;
		}
	}
}
