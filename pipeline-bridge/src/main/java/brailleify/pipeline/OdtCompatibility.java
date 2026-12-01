/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package brailleify.pipeline;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

/**
 * Adds parts of an ODT file that the ODF standard makes optional, but odt2daisy needs. Microsoft
 * Word, for example, saves ODT files without them, and odt2daisy then fails ("Cannot invoke
 * Node.getNodeName() because node is null").
 *
 * <ul>
 * <li>{@code text:sequence-decls} at the start of the text: odt2daisy finds the document's
 * content as what follows it.</li>
 * <li>{@code settings.xml}: odt2daisy reads it.</li>
 * </ul>
 *
 * <p>The document itself isn't changed: if something is missing, a copy with it added is written
 * to the conversion's temporary folder.</p>
 */
final class OdtCompatibility {

	private static final String OFFICE = "urn:oasis:names:tc:opendocument:xmlns:office:1.0";
	private static final String TEXT = "urn:oasis:names:tc:opendocument:xmlns:text:1.0";
	// What may come before text:sequence-decls in office:text (ODF 1.2, section 3.4)
	private static final Set<String> BEFORE_SEQUENCE_DECLS = new HashSet<>(Arrays.asList(
			OFFICE + " forms", TEXT + " tracked-changes", TEXT + " variable-decls"));
	private static final String EMPTY_SETTINGS = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
			+ "<office:document-settings xmlns:office=\"" + OFFICE + "\" office:version=\"1.2\">"
			+ "<office:settings/></office:document-settings>";

	private OdtCompatibility() {
	}

	/**
	 * Returns the ODT file, or a copy of it with the missing parts added.
	 *
	 * @param odt the ODT file
	 * @param work a folder for the copy
	 * @param out messages for the conversion log
	 * @return the file to give odt2daisy
	 */
	static File prepare(File odt, File work, java.util.function.Consumer<String> out) throws IOException {
		try (ZipFile zip = new ZipFile(odt)) {
			ZipEntry contentEntry = zip.getEntry("content.xml");
			if (contentEntry == null) {
				throw new IOException(odt.getName() + " isn't an ODT document (it has no content.xml)."
						+ " Is it a Word document (.docx) with an .odt name?");
			}
			byte[] content;
			try (InputStream in = zip.getInputStream(contentEntry)) {
				content = in.readAllBytes();
			}
			byte[] fixedContent = withSequenceDecls(content);
			boolean addSettings = zip.getEntry("settings.xml") == null;
			if (fixedContent == null && !addSettings) {
				return odt;
			}
			StringBuilder note = new StringBuilder("The document lacks parts that odt2daisy needs (");
			note.append(fixedContent != null ? "text:sequence-decls" : "");
			note.append(fixedContent != null && addSettings ? ", " : "");
			note.append(addSettings ? "settings.xml" : "");
			note.append("), as ODT files from Microsoft Word do; they were added to a copy for this conversion.");
			out.accept(note.toString());
			File copy = new File(work, odt.getName());
			try (ZipOutputStream zout = new ZipOutputStream(new FileOutputStream(copy))) {
				// The mimetype comes first, uncompressed.
				ZipEntry mimetype = zip.getEntry("mimetype");
				if (mimetype != null) {
					try (InputStream in = zip.getInputStream(mimetype)) {
						putStored(zout, "mimetype", in.readAllBytes());
					}
				}
				for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements();) {
					ZipEntry entry = e.nextElement();
					if (entry.isDirectory() || "mimetype".equals(entry.getName())) {
						continue;
					}
					byte[] bytes;
					if ("content.xml".equals(entry.getName()) && fixedContent != null) {
						bytes = fixedContent;
					} else {
						try (InputStream in = zip.getInputStream(entry)) {
							bytes = in.readAllBytes();
						}
					}
					zout.putNextEntry(new ZipEntry(entry.getName()));
					zout.write(bytes);
					zout.closeEntry();
				}
				if (addSettings) {
					zout.putNextEntry(new ZipEntry("settings.xml"));
					zout.write(EMPTY_SETTINGS.getBytes(StandardCharsets.UTF_8));
					zout.closeEntry();
				}
			}
			return copy;
		}
	}

	/**
	 * @return content.xml with an empty text:sequence-decls added, or null if it has one
	 */
	static byte[] withSequenceDecls(byte[] content) throws IOException {
		try {
			DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
			dbf.setNamespaceAware(true);
			DocumentBuilder db = dbf.newDocumentBuilder();
			db.setEntityResolver((publicId, systemId) -> new InputSource(new ByteArrayInputStream(new byte[0])));
			Document doc = db.parse(new ByteArrayInputStream(content));
			Element text = first(doc.getDocumentElement(), OFFICE, "body");
			text = text != null ? first(text, OFFICE, "text") : null;
			if (text == null || first(text, TEXT, "sequence-decls") != null) {
				return null;
			}
			Node before = text.getFirstChild();
			while (before != null && (before.getNodeType() != Node.ELEMENT_NODE
					|| BEFORE_SEQUENCE_DECLS.contains(before.getNamespaceURI() + " " + before.getLocalName()))) {
				before = before.getNextSibling();
			}
			Element decls = doc.createElementNS(TEXT, prefixOf(text, TEXT) + "sequence-decls");
			text.insertBefore(decls, before);
			Transformer t = TransformerFactory.newInstance().newTransformer();
			t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
			ByteArrayOutputStream bytes = new ByteArrayOutputStream();
			t.transform(new DOMSource(doc), new StreamResult(bytes));
			return bytes.toByteArray();
		} catch (Exception e) {
			throw new IOException("Could not read the ODT document's content.xml: " + e.getMessage(), e);
		}
	}

	private static Element first(Element parent, String ns, String localName) {
		for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling()) {
			if (n.getNodeType() == Node.ELEMENT_NODE && ns.equals(n.getNamespaceURI()) && localName.equals(n.getLocalName())) {
				return (Element) n;
			}
		}
		return null;
	}

	/** The prefix the document uses for a namespace, with the colon ("text:"). */
	private static String prefixOf(Element e, String ns) {
		String prefix = e.lookupPrefix(ns);
		return prefix == null || prefix.isEmpty() ? "text:" : prefix + ":";
	}

	private static void putStored(ZipOutputStream zout, String name, byte[] bytes) throws IOException {
		ZipEntry entry = new ZipEntry(name);
		entry.setMethod(ZipEntry.STORED);
		entry.setSize(bytes.length);
		entry.setCompressedSize(bytes.length);
		CRC32 crc = new CRC32();
		crc.update(bytes);
		entry.setCrc(crc.getValue());
		zout.putNextEntry(entry);
		zout.write(bytes);
		zout.closeEntry();
	}
}
