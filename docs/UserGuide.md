[[Table of Contents|Toc]]

# Brailleify User Guide #
Brailleify converts books and documents to braille, lets you check and edit the result, saves it as a PEF file and prints it on an embosser.

This guide describes how Brailleify works today. Features inherited from Dotify Studio, such as converting other file types with Dotify, the library, merging and exporting, are described in the [[Dotify Studio user guide (legacy)|LegacyUserGuide]].

## Getting started ##
When no file is open, Brailleify asks what you would like to do:

 - **Convert a document to braille...** turns an XHTML book (.xhtml) or a word processor document (.docx or .odt) into braille. See "Convert a document to braille" below.
 - **Open a braille file...** opens a braille file (PEF) to view, edit and print.
 - **Print on embosser...** prints the open braille file.

The same actions are always available in the toolbar (**Convert to braille**, **Open braille file**, **Print**) and at the top of the **File** menu, with the same keyboard shortcuts.

## Convert a document to braille ##
Click **Convert to braille** in the toolbar, or use `File/Convert document to braille...`. Brailleify asks what kind of document you want to convert. The choices are in two groups, by how the document is converted:

**Statped (DAISY Pipeline): Norwegian braille**
 - **Word processor document (.docx or .odt)...**: a Microsoft Word, LibreOffice or OpenOffice Writer file.
 - **XHTML book (.xhtml, .html)...**: a book in XHTML, prepared for braille the way Statped's bok_to_pef does.

The file chooser then shows only that kind of file. The document is converted straight away with Statped's settings for that kind of file; there's no template to choose. You can change the settings afterwards in the converter panel.

**Dotify (classic): MTM and other templates**
 - **Text, DAISY XML, EPUB or OBFL file...**: converted with Dotify, the converter from Dotify Studio (see the [[legacy user guide|LegacyUserGuide]]). The file chooser shows only the formats Dotify converts. Then you choose a template, for example one of MTM's (see "Templates" below).

You can also convert a document by opening it (`File/Open braille file...`) or by dragging it onto the window. Word, ODT and XHTML documents are then converted with Statped's settings straight away; other files are converted with Dotify, after the template dialog (see "Templates" below).

### XHTML books ###
XHTML books are converted with the DAISY Pipeline's `html-to-pef` script, prepared the way Statped's bok_to_pef does: a new title page, notes on the braille edition ("Merknad til punktskriftutgaven"), tables of contents for the book and each volume, good volume breaks, and Norwegian 6-dot braille.

The file must be well-formed XHTML.

The converter panel offers these options, with these defaults:

 - **Page width** (characters per line): 38
 - **Page height** (lines per page): 29
 - **Line spacing**: single or double (default single)
 - **Maximum sheets per volume**: 50
 - **Also save a PDF (ASCII braille)**: no

With **double** line spacing, double spacing starts with the first table of contents, and the title page stays exactly as with single spacing (Statped's rules). Level 1 headings and the line of dots under them also stay single-spaced.

The other settings are fixed, as bok_to_pef sets them: Dotify and liblouis, 6-dot uncontracted braille, tables of contents two levels deep, no hyphenation (except automatic Norwegian hyphenation from Statped's style sheet), hyphenation at page breaks except at volume breaks, and the volume-break preferences.

### Word and ODT documents ###
Word documents (.docx) are converted to DAISY XML with the DAISY Pipeline's `word-to-dtbook` script, and ODT documents (.odt) with odt2daisy. Then the DAISY XML is converted to braille with the DAISY Pipeline's `dtbook-to-pef` script. A Word document doesn't need to be saved as ODT first. The braille layout follows Statped's for XHTML books in a simpler form: headings with space around them (and a line of ⠉ under level 1 headings), paragraphs indented by two cells, lists with ⠤⠤ or a number in front of each item, nested lists indented, and braille page numbers at the bottom.

The converter panel offers these options, with these defaults:

 - **Braille code**: Norwegian 6-dot (default, the same braille as XHTML books), Dutch 6-dot, Dutch 8-dot, English UEB grade 1 or grade 2
 - **Page width** (characters per line): 30
 - **Page height** (lines per page): 28
 - **Print on both sides**: yes
 - **Line spacing**: single or double (default single)
 - **Maximum sheets per volume**: 36
 - **Also save a PDF (ASCII braille)**: no

These defaults come from luisterpunt-bulktool, the tool the ODT conversion is based on, except the braille code: luisterpunt-bulktool uses Dutch braille, Brailleify Norwegian. Word documents use the same settings.

#### Editing the document ####
**Edit document** opens the document in your word processor, for example Word or LibreOffice. When you save it there, the converter panel says so; click **Convert again** to update the braille.

#### Editing the DAISY XML ####
Below the braille preview, the **DAISY XML** tab shows the DAISY XML that the document was turned into, after the first conversion. You can edit it there, for example to fix a heading or a list that came out wrong, and save it (`File/Save`). **Convert again** then converts your edited DAISY XML instead of the document. As long as you haven't edited it, **Convert again** makes the DAISY XML from the document again, so changes you make in the word processor are picked up.

If you edited the DAISY XML and the document has also been saved since, Brailleify asks which to convert: your edited DAISY XML, or the document (which discards your DAISY XML edits).

The DAISY XML is kept in Brailleify's own folder in the computer's temporary folder, not next to your document. To keep a copy, use `File/Save as...` in the DAISY XML tab.

### PDF with ASCII braille ###
With **Also save a PDF (ASCII braille)** set to yes, each conversion also saves a PDF next to the source document, named after it (`book.xhtml` gives `book.pdf`). It has one page per braille page and shows the braille as ASCII braille, for sighted readers such as teachers and proofreaders. The ASCII braille table depends on the document's language. Each conversion replaces the PDF from the one before. The converter panel and the conversion log say where it was saved; if the source document's folder isn't writable, it's saved in the DAISY Pipeline's log folder instead.

### The converter panel ###
The converter panel is on the left of a converted document. Click `<` to hide it and `>` to show it again.

 - **Settings**: the options for this kind of document (see above), titled for example "Braille settings: XHTML book (Statped)". Change them and click **Convert again**. A number that isn't valid (such as a page width of "3x") is marked in red at once, with the reason below it, and **Convert again** stays greyed out until it's corrected. An empty number field means the default.
 - **Which converter**: a blue label shows which DAISY Pipeline and script are converting the document, for example "Using DAISY Pipeline 1.15.5, script html-to-pef 10.0.1".
 - **Status and progress**: while converting, the status says what's happening, with a progress bar:
   1. **Starting the DAISY Pipeline...**: only for the first conversion after Brailleify starts, which takes a few seconds.
   1. **Preparing the conversion...**: the document is prepared for braille (Statped's preparation for XHTML books, or the conversion to DAISY XML for Word and ODT documents).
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
Templates store Dotify's converter settings under a name. They're only for documents converted with Dotify (classic): text, DAISY XML, EPUB and OBFL files. Word, ODT and XHTML documents are converted with the DAISY Pipeline and Statped's settings, which aren't templates; for them, `Converter/Save template...` and `Converter/Apply template...` are greyed out.

The template dialog appears when you convert a file with Dotify (**Dotify (classic)** in **Convert a document to braille**, or by opening or dragging such a file onto the window), and with `Converter/Apply template...`. It can be turned off in Preferences. It lists:

 - The Swedish MTM templates (A - G), from Dotify Studio's MTM add-on, which the installers include; see the [[legacy user guide|LegacyUserGuide]].
 - Templates you have saved yourself (`Converter/Save template...`), which can be deleted.

## Open a braille file ##
To open a braille file, click **Open braille file** in the toolbar, or select `File/Open braille file...`. Brailleify opens PEF files, and HTML files for editing with preview, and OBFL, XML and TXT files for editing without preview. If you choose a document that can only be converted, such as a .docx or .odt file, it's converted instead.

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
**Help > About** shows the version of Brailleify, and which DAISY Pipeline and scripts it converts with: the DAISY Pipeline release, the `html-to-pef` version (XHTML books) and the `dtbook-to-pef` version (Word and ODT documents).

## Appearance ##
The logo, the menus and the tool bar are in one blue bar at the top, with the tool bar buttons on the right. If the window is too narrow for all the buttons, the ones that don't fit are behind a » button. On macOS the title bar is the same blue, with the window buttons on it, and the title isn't shown (it's still there for VoiceOver and Mission Control); drag the title bar to move the window, and double-click it to zoom. On Windows the title bar is dark in dark mode, and on Windows 11 it's the same blue as the bar below it. The braille settings are in a panel on the left, and the main action in each place (for example **Convert a document to braille...**) is a blue button.

Brailleify follows your computer's dark mode on macOS and Windows: if it's on when Brailleify starts, the windows and dialogs are dark. The braille preview stays light, like paper. Restart Brailleify after switching dark mode on or off.

The **Console** and **Problems** panels at the bottom of the window are hidden at the start. **Problems** opens by itself when a file has problems (for example a braille file that isn't valid). Both can be shown from the `Window` menu.

To copy problems, select one or more (Shift-click or Ctrl-click, Cmd-click on a Mac) and press Ctrl+C (Cmd+C on a Mac), or right-click and choose **Copy** or **Copy all**. Each problem is copied on a line of its own.

### Copying text ###
All text in Brailleify can be copied:
 - Right-click any text, for example a setting, a status, a list item or the text of a message, and choose **Copy**.
 - Ctrl+C (Cmd+C on a Mac), or `Edit` > **Copy**, copies what has focus: the selected text in a text field, the editor, the braille preview, the console or the help, the selected problems, or the whole text of a message.
