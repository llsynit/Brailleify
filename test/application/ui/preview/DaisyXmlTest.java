package application.ui.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.Map;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import application.pipeline.PipelineEngine.Route;

/** When Convert again uses the document, and when the DAISY XML the user edited. */
public class DaisyXmlTest {
	@Rule public TemporaryFolder tmp = new TemporaryFolder();

	@Test
	public void onlyWordAndOdtDocumentsBecomeDaisyXml() {
		assertTrue(DaisyXml.isUsedBy(Route.ODT));
		assertTrue(DaisyXml.isUsedBy(Route.DOCX));
		assertFalse(DaisyXml.isUsedBy(Route.HTML));
	}

	@Test
	public void makesTheXmlFromTheDocumentUntilTheUserEditsIt() throws Exception {
		File doc = tmp.newFile("Book.docx");
		DaisyXml xml = new DaisyXml(doc, tmp.newFolder("work"));
		// Before the first conversion: no XML, so the document is converted and the XML kept.
		assertFalse(xml.file().isPresent());
		assertEquals(xml.folder().getPath(), xml.optionsFor(false).get(DaisyXml.FOLDER_OPTION));
		// The converter has written the XML.
		File made = writeXml(xml, "<dtbook/>", 1_000_000L);
		xml.madeFromDocument(doc.lastModified());
		assertEquals(made, xml.file().get());
		assertFalse("not edited yet", xml.isEdited());
		assertFalse(xml.documentChanged());
		// The user edits and saves the XML.
		made.setLastModified(2_000_000L);
		assertTrue(xml.isEdited());
		Map<String, String> options = xml.optionsFor(true);
		assertEquals(made.getPath(), options.get(DaisyXml.XML_OPTION));
		// The document is saved too.
		doc.setLastModified(doc.lastModified() + 5000);
		assertTrue(xml.documentChanged());
	}

	@Test
	public void remembersAcrossRestarts() throws Exception {
		File doc = tmp.newFile("Book.odt");
		File work = tmp.newFolder("work");
		DaisyXml first = new DaisyXml(doc, work);
		File made = writeXml(first, "<dtbook/>", 1_000_000L);
		first.madeFromDocument(doc.lastModified());
		made.setLastModified(2_000_000L);
		DaisyXml later = new DaisyXml(doc, work);
		assertEquals(made, later.file().get());
		assertTrue("the edit is remembered", later.isEdited());
		assertFalse(later.documentChanged());
	}

	@Test
	public void keepsDocumentsWithTheSameNameApart() throws Exception {
		File work = tmp.newFolder("work");
		File a = new File(tmp.newFolder("a"), "Book.docx");
		File b = new File(tmp.newFolder("b"), "Book.docx");
		assertFalse(new DaisyXml(a, work).folder().equals(new DaisyXml(b, work).folder()));
	}

	private static File writeXml(DaisyXml xml, String text, long time) throws Exception {
		xml.folder().mkdirs();
		File f = new File(xml.folder(), "Book.xml");
		Files.writeString(f.toPath(), text);
		f.setLastModified(time);
		return f;
	}
}
