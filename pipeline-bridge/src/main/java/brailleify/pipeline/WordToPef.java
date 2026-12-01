/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package brailleify.pipeline;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.sax.SAXSource;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

/**
 * Word (.docx) to PEF: the Pipeline's word-to-dtbook script turns the document into DAISY XML
 * (DTBook), and dtbook-to-pef turns that into PEF (see {@link ViaDaisyXml}).
 */
final class WordToPef extends ViaDaisyXml {

	static final String WORD_TO_DTBOOK = "word-to-dtbook";

	WordToPef(ScriptRunner runner) {
		super(runner);
	}

	/**
	 * Indents the DAISY XML, which word-to-dtbook writes mostly on one line, so it's readable in
	 * Brailleify's DAISY XML tab (see statped/odt-docx/indent-dtbook.xsl). The text is unchanged. If it fails, the
	 * file is left as it is.
	 */
	private static void indent(File dtbook) {
		try {
			TransformerFactory factory = TransformerFactory.newInstance("net.sf.saxon.TransformerFactoryImpl",
					WordToPef.class.getClassLoader());
			Transformer transformer;
			try (InputStream xsl = WordToPef.class.getResourceAsStream("statped/odt-docx/indent-dtbook.xsl")) {
				transformer = factory.newTransformer(new StreamSource(xsl));
			}
			// Don't download the DTD: read the file without it.
			SAXParserFactory spf = SAXParserFactory.newInstance();
			spf.setNamespaceAware(true);
			spf.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
			XMLReader reader = spf.newSAXParser().getXMLReader();
			reader.setEntityResolver((publicId, systemId) -> new InputSource(new StringReader("")));
			File indented = new File(dtbook.getParentFile(), dtbook.getName() + ".indented");
			try (InputStream in = new FileInputStream(dtbook)) {
				transformer.transform(new SAXSource(reader, new InputSource(in)), new StreamResult(indented));
			}
			Files.move(indented.toPath(), dtbook.toPath(), StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			// Only for reading; the conversion works either way.
		}
	}

	@Override
	File toDaisyXml(File source, File folder, ConversionLog log, Consumer<String> out, Consumer<String> jobMessages,
			DoubleConsumer progress) throws IOException {
		out.accept("Converting " + source.getName() + " to DAISY XML (" + WORD_TO_DTBOOK + ")");
		List<File> files = runner.runToFolder(WORD_TO_DTBOOK, source, "result", folder, log, jobMessages, progress);
		for (File f : files) {
			if (f.getName().toLowerCase().endsWith(".xml")) {
				indent(f);
				return f;
			}
		}
		throw new IOException(WORD_TO_DTBOOK + " produced no DAISY XML file (it wrote " + files.size() + " files)");
	}
}
