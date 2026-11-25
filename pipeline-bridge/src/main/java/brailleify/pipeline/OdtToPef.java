/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * Based on luisterpunt-bulktool's odt2daisy.java,
 * Copyright © 2024, 2025 Luisterpuntbibliotheek, GPL-3.0 or later.
 */
package brailleify.pipeline;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import com.versusoft.packages.ooo.odt2daisy.Odt2Daisy;

/**
 * ODT to PEF, the way luisterpunt-bulktool does it: odt2daisy turns the ODT into DAISY XML
 * (DTBook), and the Pipeline's dtbook-to-pef script turns that into PEF.
 */
final class OdtToPef implements Conversion {

	static final String SCRIPT = "dtbook-to-pef";

	private final ScriptRunner runner;

	OdtToPef(ScriptRunner runner) {
		this.runner = runner;
	}

	@Override
	public String scriptId() {
		return SCRIPT;
	}

	@Override
	public void convert(File source, File work, File pef, Map<String, String> options, ConversionLog log,
			Consumer<String> out, Consumer<String> jobMessages, DoubleConsumer progress) throws IOException {
		out.accept("Converting " + source.getName() + " to DAISY XML (odt2daisy)");
		File dtbook = toDtbook(source, work);
		progress.accept(PREPARED);
		out.accept("Converting DAISY XML to braille");
		ScriptRunner.Prepared script = runner.prepare(SCRIPT, null, options);
		runner.run(script, dtbook, pef, log, out, jobMessages, p -> progress.accept(PREPARED + (1 - PREPARED) * p));
	}

	/** ODT to DTBook, as in luisterpunt-bulktool's odt2daisy.java. */
	private static File toDtbook(File odt, File work) throws IOException {
		File dtbook = new File(work, odt.getName().replaceAll("\\.[^.]*$", "") + ".xml");
		File images = new File(work, "images");
		images.mkdirs();
		// odt2daisy changes the JVM's default locale while it runs, and doesn't restore it if it
		// fails. That would also change Brailleify's language, so restore it here in every case.
		Locale locale = Locale.getDefault();
		try {
			Odt2Daisy odt2daisy = new Odt2Daisy(odt.getPath());
			odt2daisy.init();
			odt2daisy.setUidParam("no-uid");
			odt2daisy.setWriteCSSParam(false);
			odt2daisy.paginationProcessing();
			odt2daisy.correctionProcessing();
			odt2daisy.convertAsDTBook(dtbook.getPath(), images.getName());
			if (!new Odt2Daisy(null).validateDTD(dtbook.getPath())) {
				throw new IOException("The ODT file was converted to invalid DAISY XML");
			}
		} catch (IOException e) {
			throw e;
		} catch (Exception e) {
			throw new IOException("Could not convert " + odt.getName() + " to DAISY XML: " + e.getMessage(), e);
		} finally {
			Locale.setDefault(locale);
		}
		return dtbook;
	}
}
