import java.io.File;
import java.nio.file.Files;
import java.util.Map;

import application.pipeline.PipelineEngine;

/**
 * Used by test-dmg.sh and test-msi.ps1: converts a Word document to braille with the installed app's own jars and
 * Java runtime, to check that the runtime can load the native libraries (liblouis) when signed.
 * Arguments: the .docx file and the PEF file to write.
 */
public class SmokeConvert {
	public static void main(String[] args) {
		int status = 1;
		try {
			File pef = new File(args[1]);
			PipelineEngine.getInstance().convert(PipelineEngine.Route.DOCX, new File(args[0]), pef,
					Map.of("braille-code", "(liblouis-table:\"no-no-g0.utb\")"), m -> {}, null, log -> {});
			status = Files.readString(pef.toPath()).contains("⠁") ? 0 : 1;
			// The document must not be left open: on Windows an open file can't be renamed or
			// replaced, and Word then can't save it.
			File doc = new File(args[0]);
			File moved = new File(args[0] + ".moved");
			if (!doc.renameTo(moved) || !moved.renameTo(doc)) {
				System.out.println("The document is still open after converting");
				status = 1;
			}
		} catch (Throwable e) {
			e.printStackTrace();
		}
		System.out.println(status == 0 ? "CONVERTED" : "NOT CONVERTED");
		// The Pipeline leaves threads running.
		System.exit(status);
	}
}
