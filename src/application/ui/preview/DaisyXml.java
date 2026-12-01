/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package application.ui.preview;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.logging.Level;
import java.util.logging.Logger;

import application.pipeline.PipelineEngine.Route;

/**
 * The DAISY XML (DTBook) that a Word or ODT document is turned into before it becomes braille,
 * kept so it can be shown and edited in the DAISY XML tab.
 *
 * <p>Each document has its own folder under the computer's temporary folder, so the document's
 * own folder stays as it is. A small stamp file there records when the XML was made from the
 * document, and how the document was then. From that:</p>
 * <ul>
 * <li>{@link #isEdited()}: the XML was saved after it was made, so the user edited it.</li>
 * <li>{@link #documentChanged()}: the document was saved after the XML was made from it.</li>
 * </ul>
 *
 * <p>The converter (brailleify.pipeline.ViaDaisyXml) keeps the XML in the folder when it's given
 * {@value #FOLDER_OPTION}, and converts an edited XML instead of the document when it's given
 * {@value #XML_OPTION}.</p>
 */
final class DaisyXml {
	private static final Logger logger = Logger.getLogger(DaisyXml.class.getCanonicalName());
	/** The converter's option for the folder to keep the XML in (ViaDaisyXml.DAISY_XML_FOLDER). */
	static final String FOLDER_OPTION = "brailleify-daisy-xml-folder";
	/** The converter's option for an XML file to convert instead of the document (ViaDaisyXml.DAISY_XML). */
	static final String XML_OPTION = "brailleify-daisy-xml";
	private static final String STAMP = "brailleify-daisy-xml.properties";
	private static final String MADE_AT = "made-at";
	private static final String DOCUMENT_AT = "document-at";

	private final File document;
	private final File folder;
	private long madeAt;
	private long documentAt;

	/**
	 * @param route a kind of conversion
	 * @return true if documents of this kind become DAISY XML first (Word and ODT)
	 */
	static boolean isUsedBy(Route route) {
		return route == Route.ODT || route == Route.DOCX;
	}

	/**
	 * @param document the Word or ODT document
	 */
	DaisyXml(File document) {
		this(document, new File(System.getProperty("java.io.tmpdir"), "brailleify-daisy-xml"));
	}

	DaisyXml(File document, File base) {
		this.document = document.getAbsoluteFile();
		String name = baseName(document).replaceAll("[^\\p{L}\\p{N}._-]+", "_");
		String hash = Integer.toHexString(this.document.getPath().hashCode());
		this.folder = new File(base, name + "-" + hash);
		readStamp();
	}

	/** @return the folder the XML is kept in */
	File folder() {
		return folder;
	}

	/**
	 * @return the XML file, if it has been made from the document
	 */
	Optional<File> file() {
		return madeAt == 0 ? Optional.empty() : findXml();
	}

	/**
	 * @return true if the XML was saved after it was made from the document
	 */
	boolean isEdited() {
		return file().map(f -> f.lastModified() > madeAt).orElse(false);
	}

	/**
	 * @return true if the document was saved after the XML was made from it
	 */
	boolean documentChanged() {
		return madeAt != 0 && document.lastModified() != documentAt;
	}

	/**
	 * The converter options for the next conversion.
	 * @param editedXml true to convert the edited XML, false to make the XML from the document again
	 * @return the options
	 */
	Map<String, String> optionsFor(boolean editedXml) {
		Optional<File> xml = file();
		if (editedXml && xml.isPresent()) {
			return Collections.singletonMap(XML_OPTION, xml.get().getPath());
		}
		return Collections.singletonMap(FOLDER_OPTION, folder.getPath());
	}

	/**
	 * Records that a conversion has just made the XML from the document.
	 * @param documentStamp when the document was last changed, as the conversion started
	 */
	void madeFromDocument(long documentStamp) {
		Optional<File> xml = findXml();
		if (!xml.isPresent()) {
			return;
		}
		madeAt = xml.get().lastModified();
		documentAt = documentStamp;
		writeStamp();
	}

	private Optional<File> findXml() {
		File expected = new File(folder, baseName(document) + ".xml");
		if (expected.isFile()) {
			return Optional.of(expected);
		}
		File[] xml = folder.listFiles(f -> f.isFile() && f.getName().toLowerCase().endsWith(".xml"));
		return xml != null && xml.length > 0 ? Optional.of(xml[0]) : Optional.empty();
	}

	private static String baseName(File f) {
		return f.getName().replaceAll("\\.[^.]*$", "");
	}

	private void readStamp() {
		File stamp = new File(folder, STAMP);
		if (!stamp.isFile()) {
			return;
		}
		Properties p = new Properties();
		try (InputStream in = new FileInputStream(stamp)) {
			p.load(in);
			madeAt = Long.parseLong(p.getProperty(MADE_AT, "0"));
			documentAt = Long.parseLong(p.getProperty(DOCUMENT_AT, "0"));
		} catch (IOException | NumberFormatException e) {
			madeAt = 0;
		}
	}

	private void writeStamp() {
		Properties p = new Properties();
		p.setProperty(MADE_AT, Long.toString(madeAt));
		p.setProperty(DOCUMENT_AT, Long.toString(documentAt));
		try (OutputStream out = new FileOutputStream(new File(folder, STAMP))) {
			p.store(out, "When Brailleify made the DAISY XML from " + document);
		} catch (IOException e) {
			logger.log(Level.INFO, "Could not write " + STAMP, e);
		}
	}
}
