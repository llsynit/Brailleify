# Work plan: ODT to braille in Brailleify, based on luisterpunt-bulktool

**How to mark progress:** change `- [ ]` to `- [x]`. Tick the task boxes as you go. Tick a work
package in the overview when all its tasks are done, or when you decide to drop it (note why
under the package).

## What luisterpunt-bulktool does

luisterpunt-bulktool is a small conversion tool made for the Luisterpuntbibliotheek, the Flemish
library for blind and visually impaired readers. It has no windows or buttons: you run it by
typing a command, give it one document, and say what you want back.

**What goes in:**

- a word-processor document in OpenDocument format (`.odt`, as made by LibreOffice), or
- a DAISY XML file (`.xml`, a structured document format used for accessible books).

**What comes out (you choose one):**

1. **A braille file for printing (`.brf`)**, to send to a braille embosser (a printer that
   punches raised dots into paper).
2. **E-braille:** a web page whose text is written in braille characters, for reading on a
   braille display.
3. **DAISY XML:** it converts the `.odt` to the structured DAISY format and stops there.

**Settings you can change:**

- 6-dot or 8-dot braille
- print on one side of the paper or both
- the maximum number of sheets per volume (a long book is split into several braille volumes;
  the default is 36 sheets)
- whether capital letters are marked in braille

The page size is fixed at 30 characters per line and 28 lines per page.

**How it does it:** the tool does very little itself. It hands the work to the DAISY Pipeline,
which is built into the tool as a Java library (no separate Pipeline install is needed). The
Pipeline:

1. reads the document and works out its structure: headings, paragraphs, lists, page numbers;
2. translates the text into braille;
3. lays it out in braille pages and volumes, with page numbers and a table of contents;
4. saves the result in the format you asked for.

It also saves a log file next to the result, so you can see what happened if something goes
wrong.

Example:

    java -jar main.jar brf mybook.odt output-folder --dots 6 --duplex true

This turns `mybook.odt` into a 6-dot braille file for double-sided printing.

**What it doesn't do:** it has no preview, editor or embosser settings screen; Brailleify has
all of those. It only accepts `.odt` and DAISY XML (no plain text, HTML or Word `.docx`).

## What we want to do

Let people open an `.odt` file in Brailleify, convert it to braille the same way
luisterpunt-bulktool does, and then see the result in Brailleify as it shows braille files
today, ready to preview, edit and emboss.

## Overview

- [ ] [WP1: Switch Brailleify to GPL-3.0](#wp1-switch-brailleify-to-gpl-30)
- [ ] [WP2: Open an ODT file and convert it as luisterpunt-bulktool does](#wp2-open-an-odt-file-and-convert-it-as-luisterpunt-bulktool-does)
- [ ] [WP3: Show the result the way Brailleify does now](#wp3-show-the-result-the-way-brailleify-does-now)
- [ ] [WP4: Make the interface easier to understand](#wp4-make-the-interface-easier-to-understand)
- [ ] [WP5: Packaging and installers](#wp5-packaging-and-installers)
- [ ] [WP6: Tests, documentation and credits](#wp6-tests-documentation-and-credits)
- [ ] [WP7: More input formats (optional)](#wp7-more-input-formats-optional)
- [ ] [WP8: More output formats (optional)](#wp8-more-output-formats-optional)

**Order:** WP1 → WP2 → WP3 → WP4 → WP5 → WP6. WP7 and WP8 can follow a first release.

The riskiest part is WP2's proof of concept and dependency step. If the Pipeline's built-in
Dotify and Saxon can't sit alongside Brailleify's, the fallback is to run the Pipeline in a
separate Java process that Brailleify starts and stops itself. It would still ship inside
Brailleify's installer.

---

## WP1: Switch Brailleify to GPL-3.0

Why: luisterpunt-bulktool is GPL-3.0. Switching lets Brailleify reuse its code (the Java
steps, the XProc scripts and the braille style sheet) instead of rewriting it. Brailleify's
code from Dotify Studio is LGPL-2.1 "or any later version", which allows it to be used in a
GPL-3.0 program.

Size: S.

- [x] Check that every library Brailleify ships is compatible with GPL-3.0 (LGPL, Apache-2.0,
  MIT and BSD are), including the DAISY Pipeline.
- [x] Replace [LICENSE](LICENSE) with the GPL-3.0 text.
- [x] Keep the existing copyright and LGPL notices in the files that came from Dotify Studio.
- [x] Update the licence badge and section in [README.md](README.md).
- [x] Update the licence in the `pom` block of [build.gradle](build.gradle).
- [x] Update [docs/Notice.md](docs/Notice.md): Brailleify is GPL-3.0, based on Dotify Studio
  (LGPL-2.1 or later).
- [ ] Note the bulktool's copyright (Luisterpuntbibliotheek) on any files copied from it in WP2.

This is a general plan, not legal advice. If Brailleify is distributed by an organisation, have
its legal contact confirm the switch.

Notes:

- Licences checked: Brailleify's 52 runtime libraries are LGPL, Apache-2.0, BSD or MIT, apart
  from Saxon (below). The DAISY Pipeline (`org.daisy.pipeline:assembly`) is LGPL-3.0. odt2daisy
  and JODL are LGPL-3.0 or later. All are compatible with GPL-3.0.
- **Open point: Saxon.** `org.daisy.libs:saxon-he:9.5.1.5` (pulled in by braille-utils.pef-tools,
  dotify.formatter.impl and dotify.task.impl) is listed under the Mozilla Public License 1.0,
  which isn't compatible with the GPL. Newer Saxon-HE versions use MPL-2.0, which is. Check in
  WP2 whether the Pipeline's newer Saxon can replace 9.5 for the whole app.
- The old licence text is kept as [LICENSE.LGPL-2.1](LICENSE.LGPL-2.1), because the code from
  Dotify Studio stays under it. None of the source files carry per-file licence headers.
- The bulktool's copyright notice is added when its files are copied in (WP2).

## WP2: Open an ODT file and convert it as luisterpunt-bulktool does

**Already in Brailleify:** Brailleify can already open `.odt` (and Word `.docx`) files. Its
Dotify engine converts them through HTML to PEF (the `OdtTask` in `docs-to-html`). This work
package adds the bulktool's route through the DAISY Pipeline, which keeps more of the document's
structure and adds Dutch braille through liblouis, volumes and a table of contents. WP3 decides
which engine handles `.odt` files.

Goal: when a user opens an `.odt` file in Brailleify, it is converted with the same steps as the
bulktool's `brf` format (ODT → DAISY XML → braille), but the result is kept as a PEF file (the
braille format Brailleify works with and can display) instead of being turned into `.brf`.

The `.brf` step isn't needed in the conversion, because Brailleify already turns PEF into
embosser output when the user prints:

- **Emboss (print):** [EmbossTask.java](src/application/ui/preview/EmbossTask.java) reads the
  PEF, converts it on the fly to the selected embosser's format with the braille table set in
  Brailleify's embosser settings, and sends it to the printer.
- **Export to text:** [PefExportActions.java](src/application/ui/impl/export/PefExportActions.java)
  saves the PEF as a braille text file with a chosen table, which gives a `.brf` file.

Size: L.

### Clarify first

- [ ] Compare a sample `.odt` converted by Brailleify's existing route with the bulktool's
  result, to confirm what the Pipeline route adds.
- [ ] Accept the Pipeline developers' offer to update the bulktool code to the latest Pipeline
  API.
- [ ] Ask the Pipeline developers (the first three were answered by the proof of concept, see
  Notes):
  - [x] What is the current assembly version, and does it run on Java 21 without OSGi (plain
    `ServiceLoader`)?
  - [x] Does it bundle its own Dotify, Saxon and liblouis? If so, which versions?
  - [x] Is there a released Maven artifact for odt2daisy, or does the Pipeline now read ODT
    itself? (The bulktool builds odt2daisy from source, from the odt2daisy and JODL git
    submodules.)
  - [ ] Where do the Pipeline's temp, log and data folders go, and how are they set? (Found so
    far: without `-Dorg.daisy.pipeline.logdir=…` it writes its log to a folder called
    `org.daisy.pipeline.logdir_IS_UNDEFINED` in the current directory.)
  - [ ] Can a running job be cancelled?
  - [ ] Which Pipeline modules does `dtbook-to-pef` need, so Brailleify can ship those instead
    of the whole assembly (see the size note)?
- [ ] Decide which braille code and language to use by default.

### Proof of concept outside Brailleify

- [x] Create a separate small Gradle project with the Pipeline assembly and odt2daisy
  (`experiments/pipeline-poc`, commit `e95470f`; replaced by [pipeline-bridge](pipeline-bridge/)).
- [x] Run the conversion on one sample `.odt` file and save the PEF.
- [x] Run it on Java 21 on macOS.
- [ ] Run it on Java 21 on Windows.
- [x] Record the download size and startup time.

**Done when:** a PEF comes out and opens in Brailleify.

### Inside Brailleify

- [x] Decide how to keep the Pipeline's libraries apart from Brailleify's (see Notes): a separate
  class loader inside Brailleify, or a separate Java process. **Decided: separate class loader.**
- [x] Add the Pipeline and odt2daisy to the build, kept apart as decided.
- [x] Add the odt2daisy and JODL sources (LGPL-3.0 or later) with the XPath fix from the proof of
  concept ([pipeline-bridge/third-party](pipeline-bridge/third-party/)).
- [x] Call odt2daisy directly, then the Pipeline's `dtbook-to-pef` script, as in the proof of
  concept. This replaces the bulktool's custom `odt2daisy` step and `text-to-brf.xpl` script.
- [ ] Add a braille style sheet if the plain options aren't enough. The bulktool's
  `braille.scss` imports `dedicon-default.scss`, which isn't in the Pipeline jars, so it can't
  be used as-is.
- [ ] Pass the settings to the conversion: dots, duplex, maximum sheets per volume, capital
  letters. Page size, duplex and braille code already work as `dtbook-to-pef` options. Dots and
  capital letters were variables of the bulktool's Dedicon style sheet; find out how to set them
  with the Pipeline (for example through the braille table: `nl-NL-g0.utb` is 6-dot,
  `nl-comp8.utb` 8-dot).
- [x] Write a converter that runs the job in the background, based on the job part of the
  bulktool's `main.java`
  ([OdtToPefConverter](pipeline-bridge/src/main/java/brailleify/pipeline/OdtToPefConverter.java),
  called through [PipelineEngine](src/application/pipeline/PipelineEngine.java)).
- [x] Send the job's progress messages to Brailleify, and keep the job log for error reports.
- [x] Add an automated test
  ([PipelineEngineTest](test/application/pipeline/PipelineEngineTest.java)).
- [ ] Test on Windows (the installer workflow runs on the next push).

**Done when:** opening an `.odt` file in Brailleify produces a PEF file, and the existing
conversions still work (`./gradlew build` passes).

Notes:

- **Proof of concept works** (`experiments/pipeline-poc`, in commit `e95470f`). Both
  sample `.odt` files from the bulktool convert to PEF, and Brailleify's PEF validator accepts
  the result. With `--page-width 30 --page-height 28 --duplex true --braille-code
  (liblouis-table:"nl-NL-g0.utb")` it produces Dutch 6-dot braille on 30 × 28 pages, duplex.
- **Simpler than the bulktool:** odt2daisy can be called directly from Java, and the Pipeline's
  standard `dtbook-to-pef` script does the rest. No custom Pipeline scripts or steps are needed.
- **Pipeline version:** the latest release is 1.15.5. It runs on Java 21 without OSGi, through
  `ServiceLoader`. The API is close to the bulktool's; `MessageAccessor.getProgress()` gives a
  progress value for a progress bar. The JVM doesn't exit by itself after a job, because the
  Pipeline keeps background threads running.
- **ODT input:** the Pipeline has no ODT script (its `word-to-…` scripts take `.docx`).
  odt2daisy and JODL aren't on Maven Central, so their sources have to be included. JODL uses a
  JDK-internal class (`com.sun.org.apache.xpath.internal.XPathAPI`) that Java 21 blocks; the
  proof of concept replaces it with the standard XPath API.
- **Excluded:** `org.rococoa` (macOS text-to-speech), which the assembly needs but which isn't
  on Maven Central. Braille doesn't use it.
- **Time:** about 11 seconds per conversion on a cold start: about 3 s for odt2daisy, 3 s to
  start the Pipeline and 4 s for the conversion.
- **Size:** the assembly adds 169 jars, about 233 MB, to Brailleify's current 47 MB. Most of it
  is for things Brailleify doesn't need (EPUB, audio, text-to-speech, Word). Shipping only the
  modules `dtbook-to-pef` needs should cut this a lot.
- **Library conflicts:** 6,399 classes are in both Brailleify and the Pipeline. Most are
  different versions of the same library, which Gradle can resolve by choosing one (POI, Saxon,
  Jing, commons-compress, JNA, slf4j). The real problem is `dotify.library-1.0.10`, the
  Pipeline's own copy of Dotify and braille-utils: it contains 946 classes that Brailleify has
  in other versions (dotify.api 5.0.7, dotify.formatter.impl 5.0.8, braille-utils.impl 7.0.0
  and others). They can't share one classpath. Options:
  - **Separate class loader (recommended):** load the Pipeline's jars in their own class loader
    inside Brailleify. Fast after the first conversion (the Pipeline stays loaded), and both
    engines keep their own versions.
  - **Separate Java process:** Brailleify starts a small converter program for each conversion.
    Simplest and fully isolated, but every conversion pays the ~6 s start-up.
- **Saxon (from WP1):** the Pipeline uses Saxon-HE 9.8 (MPL-2.0, GPL-compatible). If the
  Pipeline is kept apart, Brailleify's own Saxon 9.5 (MPL-1.0) stays; replacing it with 9.8 is a
  separate check.
- **How it's built (separate class loader):** the [pipeline-bridge](pipeline-bridge/) module
  holds the converter, odt2daisy and JODL, and is built against the Pipeline. Its jars (171,
  about 226 MB) are shipped in `lib/pipeline/`, not on Brailleify's classpath.
  [PipelineEngine](src/application/pipeline/PipelineEngine.java) loads them in a class loader whose
  parent only sees the JDK, and calls the converter with JDK types only. In development, the
  build passes the jars' location in the `brailleify.pipeline.path` system property.
- **Tested:** the automated test converts both samples in the same JVM as Brailleify's Dotify,
  and Brailleify's PEF validator accepts the results. An installed copy and the macOS installer
  (with its bundled Java 21) find the jars in `lib/pipeline/` and convert correctly.
- **Speed with the Pipeline kept loaded:** the first conversion takes about 11 s (about 4 s to
  start the Pipeline); later ones take about 1.6–1.8 s.
- **Logs:** the Pipeline's logs now go to `brailleify-pipeline-logs` in the temporary folder.
  Each conversion's log is copied to a temporary file and named in the error if it fails.
- **Locale:** odt2daisy changes Java's default locale while it runs; the converter restores it
  in every case, so Brailleify's language isn't affected (tested).
- **Size (for WP5):** the macOS installer grows from about 100 MB to 377 MB, and the app
  distribution zip from 41 MB to 271 MB.
- **Default braille code (open):** the proof of concept's sample files are in English, so the
  PEF says `en-US` even with a Dutch table. Decide whether the braille code follows the
  document's language or a setting.

## WP3: Show the result the way Brailleify does now

Goal: after conversion, the user sees the braille in Brailleify's usual preview, and can edit,
validate, export and emboss it as with any other braille file.

Size: M.

- [x] Decide how `.odt` files are handled now that there are two engines: the Pipeline route
  only, or a choice between the Pipeline and the existing Dotify route. **Decided for now: the
  Pipeline converts `.odt` files whenever it's installed; otherwise Dotify does, as before.** All
  other formats still go to Dotify.
- [x] Route `.odt` files to the Pipeline converter from WP2, through the existing conversion
  and preview flow in [DotifyController.java](src/application/ui/preview/DotifyController.java).
  Import, drag and drop, and opening an `.odt` file at start-up all go this way.
- [ ] Open the resulting PEF in the preview, as for other converted files. (Uses the existing
  code; the app produced the PEF, but the preview hasn't been checked on screen.)
- [ ] Re-run the conversion when the `.odt` file changes, as Brailleify does for other source
  files. (Uses the existing file watcher and Apply button; not checked on screen.)
- [x] Show the conversion settings in the existing options panel: braille code (Dutch 6-dot or
  8-dot, English UEB grade 1 or 2), page width and height, both sides, maximum sheets per
  volume ([PipelineOptions.java](src/application/ui/preview/PipelineOptions.java)). The defaults
  are the bulktool's: Dutch 6-dot, 30 × 28, both sides, 36 sheets.
- [x] Show progress while converting, and a clear message if the conversion fails (including
  a check that the number fields contain whole numbers).
- [x] Translate the new labels into English, Swedish and Norwegian. (The Swedish and Norwegian
  texts should be checked by a native speaker.)
- [ ] Check that edit, validate, export and emboss work on the converted file.
- [ ] Check that printing gives the same braille as the bulktool's `.brf`. The bulktool uses
  table `DE_DE`, charset `IBM00858`, DOS line endings and padding. Find the matching table and
  embosser settings in Brailleify, and make them the default for converted `.odt` files if
  needed.

**Done when:** a user can open an `.odt` file and emboss the result without leaving Brailleify.

Notes:

- Tested: `./gradlew run` with a long Dutch `.odt` file converted it with the Pipeline
  (30 × 28, duplex, Dutch 6-dot braille, 39 pages in one volume). Unit tests cover the options
  ([PipelineOptionsTest](test/application/ui/preview/PipelineOptionsTest.java)).
- A maximum of 10 sheets on a 39-page document gives volumes of 20 and 19 pages, so the volume
  limit works.
- Capital letters can't be switched off yet: the Pipeline's Dutch tables always mark them. That
  was a variable of the bulktool's Dedicon style sheet (see WP2).

## WP4: Make the interface easier to understand

Goal: make it obvious how to convert a document, open a braille file and print, without knowing
what "Open" and "Import" mean in Brailleify.

Size: M.

- [x] Start screen: when no file is open, show large buttons to convert a document to braille
  and to open a braille file, with a short explanation of each.
- [x] Toolbar with Convert, Open and Print, always visible. Print is available when a braille
  file is open.
- [x] Plainer menu names: "Open braille file…", "Convert document to braille…", "Import braille
  text file (.brf)…", "Print on embosser…", all directly in the File menu.
- [x] Forgiving Open: if the user opens a document that isn't braille (such as `.odt`), convert
  it instead of showing nothing.
- [ ] Accessibility: clear labels for screen readers, keyboard shortcuts, and a working tab
  order on the start screen and toolbar. (Labels, descriptions and shortcuts are in place; check
  with a screen reader such as VoiceOver or NVDA.)
- [x] Translate the new texts into Swedish and Norwegian. (To be checked by a native speaker.)
- [x] Update the user guide ([docs/UserGuide.md](docs/UserGuide.md)).

Notes:

- File menu, top to bottom: Convert document to braille… (Ctrl/⌘+Shift+O), Open braille
  file… (Ctrl/⌘+O), Print on embosser… (Ctrl/⌘+P); Save, Save As; Import braille text file
  (.brf)…, Merge PEF-files…, Export; Close; Preferences; Quit. The shortcuts are the ones
  Brailleify already had.
- The start screen shows the same three actions as the top of the File menu, each with its
  keyboard shortcut: Convert a document to braille…, Open a braille file…, Print on embosser…
  (greyed out until a file is open). It comes back whenever the last file is closed.
  "Convert a document to braille…" is the default button, so Enter starts it.
- Open lists braille files, the files Brailleify can edit (text, HTML, XML, OBFL) and documents
  it can convert. Documents that can only be converted (such as `.odt` and `.docx`) are
  converted; text, HTML and XML still open in the editor, as before.
- Checked with snapshots of the real main window: the start screen shows when no file is open,
  is hidden while a PEF is open, and comes back after the PEF is closed (with File > Close or
  the tab's close button). The menu, toolbar and start screen texts are right, and Print is
  disabled until a file is open.

## WP5: Packaging and installers

Size: M.

- [ ] Make sure each installer contains the native libraries (such as liblouis) for its platform:
  - [ ] macOS Apple Silicon
  - [ ] macOS Intel
  - [ ] Windows x64
- [ ] Move the Pipeline's temp, log and data folders to a user-writable location (on Windows,
  `C:\Program Files\Brailleify` isn't writable).
- [ ] Check how much bigger the installers get.
- [ ] Extend `brailleify-installer/scripts/test-dmg.sh` and `test-msi.ps1` to convert one
  `.odt` file, so CI catches problems on each platform.
- [ ] Register `.odt` as a file type Brailleify can open (Windows installer and macOS app), if
  wanted.

Notes:

-

## WP6: Tests, documentation and credits

Size: S.

- [ ] Add sample `.odt` files (the bulktool's test files can be reused under GPL-3.0).
- [ ] Add automated conversion tests.
- [ ] Update the user guide in [docs/](docs/): how to open an `.odt` file and the conversion
  settings.
- [ ] Add the DAISY Pipeline, odt2daisy, the bulktool and Statped's bok_to_pef stylesheets to
  [docs/Notice.md](docs/Notice.md).

Notes:

-

## WP7: More input formats (optional)

Size: S–M each.

- [ ] DAISY XML (DTBook): the bulktool already supports it, so it mostly needs adding to the
  file types.
- [x] HTML (XHTML), through the Pipeline's `html-to-pef` script, prepared the way Statped's
  bok_to_pef does (llsynit/bok_to_pef, commit `1872eef`):
  - The four prepare-for-braille stylesheets run in order (`prepare-for-braille.xsl`,
    `pre-processing.xsl`, `add-table-classes.xsl`, `insert-boilerplate.xsl`), each followed by
    the clean-up from bok_to_pef's `prepare_for_pef.py`, rewritten as `post-processing.xsl`.
    The files are in
    [pipeline-bridge/src/main/resources/brailleify/pipeline/statped](pipeline-bridge/src/main/resources/brailleify/pipeline/statped/).
  - `html-to-pef` runs with Statped's `braille.scss` and bok_to_pef's default options: transform
    `(formatter:dotify)(translator:liblouis)(dots:6)(grade:0)`, 38 × 29 pages, hyphenation at
    page breaks except at volume breaks, and the style sheet parameters
    `(skip-margin-top-of-page:true)(toc-depth:2)(include-production-notes:true)(hyphenation:none)`
    `(allow-volume-break-inside-leaf-section-factor:10)(prefer-volume-break-before-higher-level-factor:1)`
    `(maximum-number-of-sheets:50)`. The converter panel shows page width, page height and
    maximum sheets per volume.
  - Line spacing (single or double) is in the converter panel, for HTML and ODT. It's a variable
    of the Pipeline's default style sheets and of Statped's `braille.scss`. In the PEF, double
    spacing is `rowgap="4"` on the rows (one empty line after each).
  - Double spacing starts with the first table of contents (Statped's requirement). Statped's
    `braille.scss` is kept unchanged. With it alone, the generated tables of contents stay
    single-spaced, because the Pipeline inserts them under `html` rather than `body`. So when
    double spacing is passed as a parameter, Brailleify adds one rule (in
    `double-line-spacing.scss`) to the end of a temporary working copy of `braille.scss` for
    that conversion; it only double-spaces the tables of contents. The conversion log says so. If the Pipeline doesn't support `line-spacing`, the log
    says double spacing wasn't applied; and if the PEF ends up with no double-spaced rows, the log
    has a warning.
  - `pre-processing.xsl` no longer adds a colon after `h5` headings (and `h6` headings in a
    part); the template is replaced by a comment saying so. Checked: the headings are kept,
    without the colon.
  - The title page stays exactly the same with single and double spacing (Statped's
    requirement). `braille.scss` leaves it out of its double-spacing rule, but it inherits double
    spacing from `body`, so the added rule also gives it `line-height: 1`.
  - Open question: `braille.scss` also tries to keep the braille-edition notes
    (`.braille-specific-info`, "Merknad til punktskriftutgaven") and the back matter (such as the
    colophon) single-spaced, but they inherit double spacing from `body` too. They come after the
    first table of contents, so they're left double-spaced for now. Confirm with Statped.
  - The converter checks every option: options of the script are passed as script options,
    variables of the style sheets (the script's `css/default.scss` and Statped's `braille.scss`,
    read with the Pipeline's `CssAnalyzer`) as style sheet parameters, and anything else is left
    out and listed as not supported. So the HTML options are given as bok_to_pef gives them.
  - Each conversion writes a log next to the source file, `<name>.conversion.log` (replaced by
    the next conversion of the same file; if the folder isn't writable, it goes to
    `brailleify-pipeline-logs` in the temporary folder). It's written also when the conversion
    fails, at any step. It contains: the source, start time and Pipeline version; the steps;
    the report ("Produced by DAISY Pipeline 1.15.5, script html-to-pef 10.0.1" or dtbook-to-pef
    13.0.1, the style sheet, the script options, the style sheet parameters, what wasn't
    supported); the result; the error with its stack trace if it failed; and the Pipeline's own
    log. The report and the log's location also appear in the console.
  - "Save conversion log…" in the converter panel saves a copy of the latest log anywhere. When
    a conversion fails, the error message says where the log is and has a "Save log…" button.
  - With Pipeline 1.15.5, two of bok_to_pef's options are not supported and left out:
    `include-production-notes` (only in the Pipeline's `_legacy.scss`, which isn't used) and
    `skip-margin-top-of-page` (in none of the Pipeline's style sheets).
  - In Pipeline 1.15.5, `toc-depth`, `hyphenation` and the two volume-break factors aren't script
    options (the Pipeline rejects them), so they are passed as style sheet parameters. With `hyphenation:none`, Statped's `braille.scss` still turns on
    automatic hyphenation for Norwegian text (`@if $hyphenation and $force-norwegian`), as in
    bok_to_pef.
  - Tested: [PipelineEngineTest](test/application/pipeline/PipelineEngineTest.java) converts the
    real book in `test-files/863800.xhtml` (not in the repository; the test is skipped without it)
    with double line spacing and checks the log, and converts
    [sample-book.xhtml](test/application/pipeline/resource-files/sample-book.xhtml); the result
    has Statped's title page, tables of contents for the book and the volume, and the notes on
    the braille edition, in Norwegian 6-dot braille on 38 × 29 pages. Converting through the real
    window shows the Statped options and the preview.
  - HTML files that are converted (Convert, drag and drop) now go to the Pipeline instead of
    Dotify. They must be well-formed XHTML, because the stylesheets read XML.
  - **Licence (open):** bok_to_pef has no licence file, and `insert-boilerplate.xsl` appears to
    be based on NLB's stylesheets. Confirm before distributing Brailleify publicly.
- [ ] Word `.docx`: check whether the Pipeline supports it.

Notes:

-

## WP8: More output formats (optional)

Size: S.

- [ ] Saving a `.brf` file: Brailleify's "Export to text"
  ([PefExportActions.java](src/application/ui/impl/export/PefExportActions.java)) already saves
  PEF as braille text with a chosen table. Check whether it matches the bulktool's `.brf`
  (charset `IBM00858`, DOS line endings, padding). If not, add a "Save as BRF" option with those
  settings.
- [ ] E-braille HTML, based on the bulktool's `text-to-ebraille.xpl`, only if it's needed.

Notes:

-

---

## Appendix: how luisterpunt-bulktool works

### It calls the DAISY Pipeline API

It calls the Pipeline's Java API directly, inside its own Java process. It doesn't use the
Pipeline web service or the Pipeline command line. It depends on a single Maven artifact,
`org.daisy.pipeline:assembly:1.15.0`, which brings in almost the whole Pipeline (everything
except the web service and persistence parts).

### The job-running code (`main.java`)

1. Gets the `ScriptRegistry` and `JobFactory` with `java.util.ServiceLoader`. The Pipeline runs
   without OSGi here.
2. Picks a script by ID (`odt-to-dtbook`, `text-to-brf`, `text-to-ebraille` or `odt2braille`).
3. Builds the job input with `BoundScript.Builder`: `withInput("source", file)`,
   `withInput("stylesheet", braille.scss)` and `withOption("stylesheet-parameters", ...)`.
4. Uses `CssAnalyzer` to read the variables declared in the style sheet, checks the user's
   `--parameters` against them, and passes the matching ones as stylesheet parameters.
5. Creates the job (`jobFactory.newJob(...).build().get()`) and runs it on its own thread.
6. Checks the job status every second and prints new INFO messages, including the nested
   messages inside `ProgressMessage`.
7. On success, copies each result (`job.getResults().getResults("result")`) to the output
   folder, choosing a new name instead of overwriting, and copies the job's log file next to it.

The part that talks to the Pipeline is about 60 lines. The rest is argument parsing, file
handling and starting a bundled Java when the current one is older than Java 8.

### What it adds on top of the Pipeline

- **Its own scripts** (`scripts.java`, registered in `META-INF/services`), each an XProc file
  that reuses standard Pipeline modules:
  - `text-to-brf.xpl`: ODT → DTBook (with odt2daisy) or loads DTBook. Then DTBook → PEF with
    the Pipeline's `px:dtbook-to-pef`. Then PEF → BRF with `px:pef-store` (table `DE_DE`,
    charset `IBM00858`, DOS line endings, `.brf`).
  - `text-to-ebraille.xpl`: DTBook → ZedAI → HTML, then braille CSS.
  - `odt-to-dtbook.xpl`: ODT → DTBook.
  - `odt2braille.xpl`: ODT → braille with the separate odt2braille tool.
- **Two custom XProc steps in Java:**
  - `odt2daisy.java` (`pxi:odt2daisy`) wraps the odt2daisy library (ODT → DTBook) and validates
    the result against the DTBook DTD.
  - `odt2braille.java` (`pxi:odt2braille`) wraps odt2braille, which needs native liblouis files.
- **A braille style sheet** (`braille.scss`): page size 30 × 28, duplex, maximum sheets per
  volume, table of contents depth 2, print and braille page numbers. It imports a
  `dedicon-default.scss` that isn't in the repository. The code loads it from the classpath, so
  it presumably comes from one of the Pipeline jars.

### How it's built

- A `Makefile` that runs through a Java-based shell (`java-shell-for-make`), with Maven to
  download the Pipeline jars (`lib/pom.xml`) and Ant to build odt2daisy.
- odt2daisy, JODL and odt2braille come from git submodules and are built from source.
  odt2braille is a SNAPSHOT version.
- It bundles a trimmed Java 11 runtime (`build-jre.xml`, jlink) for macOS Apple Silicon and
  Windows x64, and packages a Windows `.exe` and a ZIP.
- Tests: one xprocspec test of `px:odt2daisy` on sample ODT files.

### What this means for Brailleify

- The Pipeline does the braille formatting itself: `px:dtbook-to-pef` produces the PEF, so
  Brailleify can stop there and open it.
- Pipeline 1.15.0 formats with its own Dotify and liblouis. Brailleify already ships Dotify
  5.x, so version conflicts are likely (WP2).
- The code is for Java 8–11 and Pipeline 1.15.0 (the latest release is 1.15.5); it needs updating for Java 21 and the current
  Pipeline API.
- Not needed: odt2braille, the command-line handling, the overwrite logic, the Java relaunch,
  `java-shell-for-make`. `CssAnalyzer` only if style sheet variables should appear as options
  automatically.

### API documentation

- [ScriptRegistry](https://daisy.github.io/pipeline/api/org/daisy/pipeline/script/ScriptRegistry.html)
  (and ScriptService, Script)
- [BoundScript.Builder](https://daisy.github.io/pipeline/api/org/daisy/pipeline/script/BoundScript.html)
- [JobFactory](https://daisy.github.io/pipeline/api/org/daisy/pipeline/job/JobFactory.html)
  (and JobFactory.Builder, Job, Job.Status, JobMonitor, MessageAccessor, Message, JobResultSet,
  JobResult)
- [ProgressMessage](https://daisy.github.io/pipeline/api/org/daisy/common/messaging/ProgressMessage.html)

### How Brailleify converts today

Brailleify converts files with Dotify, through the Streamline task system in
[DotifyController.java](src/application/ui/preview/DotifyController.java). The Pipeline becomes a
second conversion engine behind the same open and preview flow.
