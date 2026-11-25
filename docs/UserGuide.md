[[Table of Contents|Toc]]

# Brailleify User Guide #
Brailleify converts books and documents to braille, lets you check and edit the result, saves it as a PEF file and prints it on an embosser.

This guide describes how Brailleify works today. Features inherited from Dotify Studio, such as converting other file types with Dotify, the library, merging and exporting, are described in the [[Dotify Studio user guide (legacy)|LegacyUserGuide]].

## Getting started ##
When no file is open, Brailleify asks what you would like to do:

 - **Convert a document to braille...** turns an XHTML book (.xhtml) or a word processor document (.odt) into braille. See "Convert a document to braille" below.
 - **Open a braille file...** opens a braille file (PEF) to view, edit and print.
 - **Print on embosser...** prints the open braille file.

The same actions are always available in the toolbar (**Convert to braille**, **Open braille file**, **Print**) and at the top of the **File** menu, with the same keyboard shortcuts.

## Convert a document to braille ##
Click **Convert to braille** in the toolbar, or use `File/Convert document to braille...`. Brailleify asks what kind of document you want to convert:

 - **XHTML book (.xhtml, .html)...**: a book in XHTML, prepared for braille the way Statped's bok_to_pef does.
 - **Word processor document (.odt)...**: a LibreOffice or OpenOffice Writer file.

The file chooser then shows only that kind of file. The document is converted straight away with Statped's settings for that kind of file; you can change the settings afterwards in the converter panel.

**Other file type...** at the bottom of the window converts any other file type Brailleify supports, with the Dotify converter (see the [[legacy user guide|LegacyUserGuide]]).

You can also convert a document by opening it (`File/Open braille file...`) or by dragging it onto the window. Brailleify then shows the template dialog first (see "Templates" below).

### XHTML books ###
XHTML books are converted with the DAISY Pipeline's `html-to-pef` script, prepared the way Statped's bok_to_pef does: a new title page, notes on the braille edition ("Merknad til punktskriftutgaven"), tables of contents for the book and each volume, good volume breaks, and Norwegian 6-dot braille.

The file must be well-formed XHTML.

The converter panel offers these options, with these defaults:

 - **Page width** (characters per line): 38
 - **Page height** (lines per page): 29
 - **Line spacing**: single or double (default single)
 - **Maximum sheets per volume**: 50
 - **Also save a PDF (ASCII braille)**: no

With **double** line spacing, double spacing starts with the first table of contents, and the title page stays exactly as with single spacing (Statped's rules).

The other settings are fixed, as bok_to_pef sets them: Dotify and liblouis, 6-dot uncontracted braille, tables of contents two levels deep, no hyphenation (except automatic Norwegian hyphenation from Statped's style sheet), hyphenation at page breaks except at volume breaks, and the volume-break preferences. The Statped XHTML template lists them all (see "Templates").

### ODT documents ###
ODT documents are converted to DAISY XML with odt2daisy, then with the DAISY Pipeline's `dtbook-to-pef` script.

The converter panel offers these options, with these defaults:

 - **Braille code**: Dutch 6-dot (default), Dutch 8-dot, English UEB grade 1 or grade 2
 - **Page width** (characters per line): 30
 - **Page height** (lines per page): 28
 - **Print on both sides**: yes
 - **Line spacing**: single or double (default single)
 - **Maximum sheets per volume**: 36
 - **Also save a PDF (ASCII braille)**: no

These defaults come from luisterpunt-bulktool, the tool the ODT conversion is based on.

### PDF with ASCII braille ###
With **Also save a PDF (ASCII braille)** set to yes, each conversion also saves a PDF next to the source document, named after it (`book.xhtml` gives `book.pdf`). It has one page per braille page and shows the braille as ASCII braille, for sighted readers such as teachers and proofreaders. The ASCII braille table depends on the document's language. Each conversion replaces the PDF from the one before. The converter panel and the conversion log say where it was saved; if the source document's folder isn't writable, it's saved in the DAISY Pipeline's log folder instead.

### The converter panel ###
The converter panel is on the left of a converted document. Click `<` to hide it and `>` to show it again.

 - **Settings**: the options for this kind of document (see above), titled for example "Braille settings: XHTML book (Statped)". Change them and click **Convert again**. A number that isn't valid (such as a page width of "3x") is marked in red at once, with the reason below it, and **Convert again** stays greyed out until it's corrected. An empty number field means the default.
 - **Which converter**: a blue label shows which DAISY Pipeline and script are converting the document, for example "Using DAISY Pipeline 1.15.5, script html-to-pef 10.0.1".
 - **Status and progress**: while converting, the status says what's happening, with a progress bar:
   1. **Starting the DAISY Pipeline...**: only for the first conversion after Brailleify starts, which takes a few seconds.
   1. **Preparing the conversion...**: the document is prepared for braille (Statped's preparation for XHTML books, or the conversion to DAISY XML for ODT documents).
   1. **Converting to braille...**: the DAISY Pipeline makes the braille.

   Afterwards, the status says how big the result is (for example "Result: 6 volumes, 522 braille pages") and when it was converted, or that the conversion failed.
 - **Cancel**: next to the progress bar. Stops the conversion; the braille from the previous conversion, if any, is kept.
 - **Convert to braille** (the first time) and **Convert again** (afterwards): converts the document with the current settings. `Converter/Convert again` in the menu does the same.
 - **Open PDF**: shown when the latest conversion saved a PDF (see above). Opens it in your PDF reader.
 - **Open conversion log**: opens the log of the latest conversion (see below).

XHTML books and ODT documents are only converted when you click the button, because converting a book takes a while. Other documents (converted with Dotify) also have **Watch source**, which converts again whenever the source file is saved.

### The conversion log ###
Every conversion writes a log next to the source document, called `<name>.conversion.log` (if that folder isn't writable, it goes to the temporary folder). It's replaced by the next conversion of the same document. The log says which DAISY Pipeline and script produced the braille, which options were used, which weren't supported, and any errors.

If a conversion fails, the error message says where the log is and has an **Open conversion log** button. A cancelled conversion also writes a log, which says it was cancelled.

### If the DAISY Pipeline is missing ###
The DAISY Pipeline is installed with Brailleify. If it's missing, XHTML and ODT documents aren't converted: Brailleify says the DAISY Pipeline is missing and that you should reinstall Brailleify. They aren't converted with Dotify instead, because Dotify doesn't follow Statped's rules. **Help > About** also says whether the DAISY Pipeline is installed.

## Check and save the braille ##
After the conversion, the braille is shown in the preview. **About the book** in the preview shows the book's details, such as its title and number of volumes.

Above the preview, a bar shows the name of the braille file, such as `book.pef` for `book.xhtml`:

 - **Not saved yet** (yellow): the braille only exists in Brailleify so far.
 - **Saved in ...** (green): the braille file has been saved, and where.
 - **Converted again since it was saved** (yellow): the document was converted again after you saved it. Save it again to keep the changes.

Click **Save braille file...** to save it. The save dialog opens in the folder the source document came from, with the document's name and `.pef` already filled in. You can choose another folder or name. Saving doesn't close the document, so you can keep changing the settings, convert again and save again.

If you close the document (or quit Brailleify) while its braille isn't saved, Brailleify asks whether to **Save braille file...**, **Close without saving** or **Cancel**.

`File/Save As...` also saves the braille file, but it then replaces the converted document with the saved PEF file, and stops the connection to the source document.

## Edit the HTML and convert again ##
For XHTML books, you can edit the HTML in Brailleify and convert it again when you choose:

 1. Click the **Source** tab below the preview. It shows the XHTML file in an editor.
 1. Make your changes and save them (`File/Save`, or Ctrl+S / ⌘S). This saves the original .xhtml file.
 1. The converter panel says that the file has been saved since it was converted. The braille isn't changed yet.
 1. Click **Convert again**.

If you click **Convert again** while the Source tab has unsaved changes, Brailleify asks whether to **Save and convert**, **Convert without saving** or **Cancel**, because the conversion always uses the saved file.

## Templates ##
Templates store converter settings under a name. The template dialog appears when you convert a document by opening it or dragging it onto the window, and with `Converter/Apply template...` (it can be turned off in Preferences).

 - **Statped: XHTML book (.xhtml)** and **Statped: ODT document (.odt)** are listed first. They set the converter panel to Statped's settings for that kind of document. The XHTML template's description lists every parameter Brailleify sends to the DAISY Pipeline.
 - Templates you have saved yourself (`Converter/Save template...`) can be deleted.
 - The installers also include the Swedish MTM templates (A - G), from Dotify Studio's MTM add-on. They're for Dotify conversions; see the [[legacy user guide|LegacyUserGuide]].

**Convert document to braille...** doesn't show the template dialog: choosing XHTML or ODT applies the matching Statped template.

## Open a braille file ##
To open a braille file, click **Open braille file** in the toolbar, or select `File/Open braille file...`. Brailleify opens PEF files, and HTML files for editing with preview, and OBFL, XML and TXT files for editing without preview. If you choose a document that can only be converted, such as an .odt file, it's converted instead.

## Preferences ##
The menu item `Preferences` opens a dialog with tabs.

### General ###
The `General` tab contains basic settings, such as the preview font used when viewing a PEF file, whether the template dialog is shown when converting, and the target locale used by the Dotify converter.

![Setup view](images/GeneralSetup.png)

_Screenshot of general setup view._

### Emboss ###
The `Emboss` tab contains settings related to embossing.
 1. First select your **Device**.
 1. Next you need to select the **Embosser** make and model. Given the device name above, it might seem apparent what the choice should be, but the application cannot interpret this information. It is very important that you select the correct embosser make and model, otherwise the application will not be able to emboss your documents correctly.

Additional options will be presented when embosser has been selected. Once all required options has been set, you will be able to emboss documents.

![Setup view](images/EmbosserSetup.png)

_Screenshot of embosser setup view._

#### Embosser limitations ####
All embosser implementations have limitations. In other words, none of the implementations support all features of the PEF 1.0 specification. Some support physical volumes and some support 8-dot to some extent. None support accurate row spacing. Note that this may be caused by limitations in the hardware, in the embosser's protocol or in the "driver" implementation.

Under the **Model** drop-down, support for these key features are presented when a model is selected.

### Manage paper ###
The `Manage paper` tab is used to define and manage custom paper formats.

## Print on an embosser ##
Click **Print** in the toolbar, or use `File/Print on embosser...`, to open the emboss dialog. Review the document information to verify that you are embossing the correct document.

To emboss a range of pages, a single volume or multiple copies, set the corresponding option.

To emboss, click **Emboss**.

![Emboss view](images/EmbossView.png)

_Screenshot of Emboss view._

## About Brailleify ##
**Help > About** shows the version of Brailleify, and which DAISY Pipeline and scripts it converts with: the DAISY Pipeline release, the `html-to-pef` version (XHTML books) and the `dtbook-to-pef` version (ODT documents).

## Appearance ##
Brailleify follows your computer's dark mode on macOS and Windows: if it's on when Brailleify starts, the windows and dialogs are dark. The braille preview stays light, like paper. Restart Brailleify after switching dark mode on or off.

The **Console** and **Problems** panels at the bottom of the window are hidden at the start. **Problems** opens by itself when a file has problems (for example a braille file that isn't valid). Both can be shown from the `Window` menu.
