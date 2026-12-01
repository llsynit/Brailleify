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
 * (DTBook), and the Pipeline's dtbook-to-pef script turns that into PEF (see {@link ViaDaisyXml}).
 */
final class OdtToPef extends ViaDaisyXml {

	OdtToPef(ScriptRunner runner) {
		super(runner);
	}

	@Override
	File toDaisyXml(File source, File folder, ConversionLog log, Consumer<String> out, Consumer<String> jobMessages,
			DoubleConsumer progress) throws IOException {
		out.accept("Converting " + source.getName() + " to DAISY XML (odt2daisy)");
		// ODT files from Microsoft Word lack parts odt2daisy needs; add them to a copy. The copy
		// goes next to the DAISY XML folder, not in it, so it isn't kept with the XML.
		File odt = OdtCompatibility.prepare(source, folder.getAbsoluteFile().getParentFile(), out);
		File dtbook = toDtbook(odt, folder);
		progress.accept(1);
		return dtbook;
	}

	/** ODT to DTBook, as in luisterpunt-bulktool's odt2daisy.java. */
	private static File toDtbook(File odt, File folder) throws IOException {
		File dtbook = new File(folder, odt.getName().replaceAll("\\.[^.]*$", "") + ".xml");
		File images = new File(folder, "images");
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
