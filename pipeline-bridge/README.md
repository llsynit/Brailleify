# pipeline-bridge #

Converts documents to PEF with the [DAISY Pipeline](https://daisy.github.io/pipeline/) (1.15.5):

 - **ODT**: odt2daisy turns it into DTBook, then the Pipeline's `dtbook-to-pef` script ([OdtToPef.java](src/main/java/brailleify/pipeline/OdtToPef.java)).
 - ODT files from Microsoft Word lack parts odt2daisy needs; [OdtCompatibility.java](src/main/java/brailleify/pipeline/OdtCompatibility.java) adds them to a copy first.
 - **Word (.docx)**: the Pipeline's `word-to-dtbook` script turns it into DTBook, then `dtbook-to-pef` ([WordToPef.java](src/main/java/brailleify/pipeline/WordToPef.java)).

Both use the braille style sheet [statped/odt-docx/statped-odt-docx-style.scss](src/main/resources/brailleify/pipeline/statped/odt-docx/statped-odt-docx-style.scss), a simple version of Statped's for DTBook. ODT and Word share [ViaDaisyXml.java](src/main/java/brailleify/pipeline/ViaDaisyXml.java). With the option `brailleify-daisy-xml-folder` it keeps the DTBook (and its images) in a folder; with `brailleify-daisy-xml` it converts a given (edited) DTBook instead of the document. Brailleify uses these for its DAISY XML tab. Neither option is passed to the Pipeline.
 - **HTML**: Statped's stylesheets, then the Pipeline's `html-to-pef` script ([HtmlToPef.java](src/main/java/brailleify/pipeline/HtmlToPef.java)).

[PipelineConverter.java](src/main/java/brailleify/pipeline/PipelineConverter.java) is the entry point. Brailleify calls it by reflection from `application.pipeline.PipelineEngine`, so keep its public signatures. This module and the Pipeline are shipped in `lib/pipeline/` and loaded in a class loader of their own, because the Pipeline bundles its own versions of Dotify and braille-utils.

## What's shipped ##

The whole Pipeline assembly is shipped (`org.daisy.pipeline:assembly` in [build.gradle](build.gradle)), on purpose, so its other conversions can be used later. Only `org.rococoa` is left out, because it isn't on Maven Central.

| | Size |
|---|---|
| `lib/pipeline/` | 226 MB, 171 jars |
| Apple Silicon DMG | 363 MB (v0.9, without the Pipeline: 139 MB) |

The assembly has 41 scripts. Brailleify uses two of them (`dtbook-to-pef` and `html-to-pef`).

| Kind | Scripts |
|---|---|
| Braille (PEF) | `dtbook-to-pef`, `html-to-pef`, `epub3-to-pef`, `zedai-to-pef`, `obfl-to-pef` |
| eBraille | `dtbook-to-ebraille`, `epub3-to-ebraille`, `word-to-ebraille` |
| Word (.docx) in | `word-to-dtbook`, `word-to-html`, `word-to-epub3`, `word-to-daisy202`, `word-to-daisy3`, `word-to-mp3` |
| Office formats out | `dtbook-to-odt` (LibreOffice/Word), `dtbook-to-rtf` (Word), `dtbook-to-latex` |
| EPUB | `html-to-epub3`, `dtbook-to-epub3`, `zedai-to-epub3`, `daisy202-to-epub3`, `daisy3-to-epub3`, `epub2-to-epub3`, `epub3-to-epub3` |
| DAISY | `dtbook-to-daisy3`, `epub-to-daisy`, `epub3-to-daisy202`, `epub3-to-daisy3`, `daisy202-to-daisy3`, `daisy3-to-daisy202`, `daisy3-upgrader`, `daisy202-unscrambler` |
| HTML and other | `dtbook-to-html`, `zedai-to-html`, `dtbook-to-zedai` |
| MP3 | `daisy202-to-mp3`, `daisy3-to-mp3` (from DAISY books that already have audio), `word-to-mp3` |
| Validators | `dtbook-validator`, `epub3-validator`, `daisy202-validator`, `nimas-fileset-validator` |

`epub3-to-epub3` didn't load when the scripts were listed outside a full Pipeline setup (an unknown data type), so check it before using it.

### HTML to Word or LibreOffice ###

There's no script that does this in one step, and none writes `.docx`. Two ways with what's shipped:

 - HTML → DTBook with the `px:html-to-dtbook` step (in the `html-to-dtbook` module, a step and not a script, so it needs a small XProc or Java wrapper), then `dtbook-to-odt` (ODT opens in LibreOffice and Word) or `dtbook-to-rtf`.
 - HTML → `html-to-epub3` → `epub3-to-daisy3` (DAISY 3 contains a DTBook) → `dtbook-to-odt` or `dtbook-to-rtf`.

The Pandoc module only offers a Markdown to HTML step, not HTML to Word.

### PDF ###

There's no separate PEF to PDF script. `dtbook-to-pef` and `html-to-pef` have an `include-pdf` option that also writes a PDF of the braille result shown as ASCII braille. Brailleify uses it when **Also save a PDF (ASCII braille)** is set in the converter panel: `ScriptRunner` saves the PDF next to the source file as `<name>.pdf` (the same way as the conversion log). The ASCII braille table is chosen from the document's language (`preview-table` can set it). The scripts' other PDF options (`pdf-offset-x`, `pdf-offset-y`, `pdf-scale-font`, `pdf-font-color`) aren't used yet.

### Speech ###

These scripts can add synthesized speech (`audio`/`tts` options): `dtbook-to-daisy3`, `dtbook-to-epub3`, `zedai-to-epub3`, `epub3-to-epub3`, `epub-to-daisy`, and the Word scripts that produce DAISY, EPUB or MP3. They need a speech engine:

| Engine | Needs |
|---|---|
| Windows voices (`tts-adapter-sapinative`) | Windows only, no installation |
| macOS voices (`tts-adapter-osx`) | rococoa, which isn't shipped (not on Maven Central), so it doesn't work as shipped |
| eSpeak (`tts-adapter-espeak`) | eSpeak NG installed |
| Microsoft Azure, Google, Amazon Polly | An account and API key; text is sent to the service |
| Acapela, CereProc, Qfrency | The commercial engine installed |

MP3 output (`audio-encoder-lame`) needs LAME installed.

## Making the installers smaller ##

If the other conversions turn out not to be needed, these modules and libraries can be left out with `exclude` in [build.gradle](build.gradle). A trial on 2026-11-25 made `lib/pipeline/` 74 MB (106 jars) and the Apple Silicon DMG 212 MB. That was before Brailleify converted Word documents; `word-to-dtbook` must now stay (see below). All 39 tests passed, and the 863800 test book converted to a PEF of the same size as with the whole assembly.

| Left out | Size |
|---|---|
| `pandoc-adapter` (Pandoc for every platform) | 85 MB |
| `org.daisy.pipeline:pipeline1-adapter` (DAISY Pipeline 1) | 33 MB |
| Speech engines: `tts-adapter-acapela`, `-azure`, `-cereproc`, `-espeak`, `-google`, `-aws`, `-qfrency`, `-osx`, `-sapinative`, with `com.microsoft.cognitiveservices.speech` (16 MB), `software.amazon.awssdk` and `org.reactivestreams` | about 25 MB |
| MP3: `audio-encoder-lame`, `com.googlecode.soundlibs` | |
| LibreOffice: `org.libreoffice`, `ocr-utils` (check that Word conversion still works) | |
| Other conversions: `daisy202-to-epub3`, `daisy202-to-mp3`, `daisy202-utils`, `daisy202-to-daisy3`, `daisy3-to-daisy202`, `daisy3-to-epub3`, `daisy3-to-mp3`, `dtbook-to-daisy3`, `dtbook-to-html`, `dtbook-to-latex`, `dtbook-to-odt`, `dtbook-to-rtf`, `epub-to-daisy`, `epub3-to-daisy202`, `epub3-to-daisy3`, `epub3-to-html`, `html-to-dtbook`, `epub3-to-pef`, `zedai-to-pef`, with `org.w3c:epubcheck` | |

Modules are in the group `org.daisy.pipeline.modules` unless a group is given.

These look unrelated but must stay, because `dtbook-to-pef` and `html-to-pef` use them, directly or through other modules:

 - `tts-common`: the XML (Saxon) setup that every conversion uses needs it, even without speech.
 - `ace-adapter`, `audio-common`, `daisy3-utils`, `dtbook-to-ebraille`, `dtbook-to-epub3`, `dtbook-to-zedai`, `epubcheck-adapter`, `html-to-epub3`, `zedai-to-epub3`, `zedai-to-html`: the two scripts import steps from them.
 - `mathcat-adapter`, `mathml-utils`, `mathcat4j-core` (15 MB): maths (MathML) in books.
 - `word-to-dtbook` and `org.apache.poi`: Brailleify converts Word documents with them.

After changing the list, run `./gradlew test` (`PipelineEngineTest` converts ODT, Word and HTML) and look for "Cannot import" or `NoClassDefFoundError` in the `.conversion.log` files.
