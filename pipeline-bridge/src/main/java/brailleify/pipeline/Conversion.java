/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package brailleify.pipeline;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/**
 * One way of converting a document to PEF ({@link OdtToPef}, {@link HtmlToPef}).
 * {@link PipelineConverter} picks one and takes care of the log, the temporary folder and errors.
 */
interface Conversion {

	/**
	 * The progress when the document has been prepared and the Pipeline script starts: progress
	 * goes from 0 to this while the document is prepared (Statped's stylesheets, or odt2daisy),
	 * then on to 1 while the script runs. Brailleify shows "Preparing" and then "Converting" by it
	 * (application.pipeline.PipelineEngine.PREPARED).
	 */
	double PREPARED = 0.2;

	/** @return the id of the Pipeline script this conversion ends with */
	String scriptId();

	/**
	 * Converts a document to PEF.
	 *
	 * @param source the document, an existing file
	 * @param work a temporary folder, deleted afterwards
	 * @param pef the PEF file to write
	 * @param options the caller's options, may be null
	 * @param log the conversion log
	 * @param out messages that also go to the conversion log
	 * @param jobMessages the Pipeline job's own messages, which only go to the caller; may be null
	 * @param progress the progress from 0 to 1
	 * @throws IOException if the conversion fails
	 */
	void convert(File source, File work, File pef, Map<String, String> options, ConversionLog log,
			Consumer<String> out, Consumer<String> jobMessages, DoubleConsumer progress) throws IOException;
}
