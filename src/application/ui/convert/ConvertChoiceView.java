/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package application.ui.convert;

import java.util.Optional;

import application.l10n.Messages;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Asks what kind of document to convert to braille: a word processor document (.odt) or an XHTML
 * book, with "Other file type..." for the other formats Brailleify can convert.
 */
public class ConvertChoiceView extends Stage {

	/** The kinds of document. */
	public enum Choice {
		/** A word processor document (.odt). */
		ODT,
		/** An XHTML book (.xhtml, .html), prepared the way Statped's bok_to_pef does. */
		XHTML,
		/** Any other format Brailleify can convert. */
		OTHER
	}

	private Optional<Choice> selected = Optional.empty();

	/**
	 * Creates the view.
	 */
	public ConvertChoiceView() {
		Label heading = new Label(Messages.CONVERT_CHOICE_HEADING.localize());
		heading.getStyleClass().add("start-title");

		Button odt = choiceButton(Messages.CONVERT_CHOICE_ODT, Messages.CONVERT_CHOICE_ODT_DESCRIPTION, Choice.ODT);
		odt.setDefaultButton(true);
		Button xhtml = choiceButton(Messages.CONVERT_CHOICE_XHTML, Messages.CONVERT_CHOICE_XHTML_DESCRIPTION, Choice.XHTML);

		Hyperlink other = new Hyperlink(Messages.CONVERT_CHOICE_OTHER.localize());
		other.setOnAction(ev -> choose(Choice.OTHER));
		Button cancel = new Button(Messages.BUTTON_CANCEL.localize());
		cancel.setCancelButton(true);
		cancel.setOnAction(ev -> close());
		HBox bottom = new HBox(20, other, cancel);
		bottom.setAlignment(Pos.CENTER);

		VBox root = new VBox(12,
				heading,
				odt, description(Messages.CONVERT_CHOICE_ODT_DESCRIPTION),
				xhtml, description(Messages.CONVERT_CHOICE_XHTML_DESCRIPTION),
				bottom);
		root.setAlignment(Pos.CENTER);
		root.setPadding(new Insets(30));
		root.getStyleClass().add("start-screen");

		Scene scene = new Scene(root);
		scene.getStylesheets().add(ConvertChoiceView.class.getResource("/application/ui/main.css").toExternalForm());
		scene.addEventHandler(KeyEvent.KEY_PRESSED, ev -> {
			if (ev.getCode() == KeyCode.ESCAPE) {
				close();
			}
		});
		setScene(scene);
		setTitle(Messages.CONVERT_CHOICE_TITLE.localize());
		setResizable(false);
	}

	private Button choiceButton(Messages text, Messages help, Choice choice) {
		Button b = new Button(text.localize());
		b.getStyleClass().add("start-button");
		b.setMnemonicParsing(false);
		b.setAccessibleHelp(help.localize());
		b.setOnAction(ev -> choose(choice));
		return b;
	}

	private static Label description(Messages text) {
		Label l = new Label(text.localize());
		l.getStyleClass().add("start-description");
		l.setWrapText(true);
		l.setPrefWidth(380);
		l.setMinHeight(Label.USE_PREF_SIZE);
		return l;
	}

	private void choose(Choice choice) {
		selected = Optional.of(choice);
		close();
	}

	/**
	 * Gets the chosen kind of document.
	 *
	 * @return the choice, or nothing if the user cancelled
	 */
	public Optional<Choice> getChoice() {
		return selected;
	}
}
