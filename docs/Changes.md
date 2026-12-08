[[Table of Contents|Toc]]

# What's new in Brailleify #

# 1.0 #

## Converting to braille ##
- **Also save a PDF (ASCII braille)** in the converter panel, for XHTML books and ODT documents: saves a PDF of the braille, shown as ASCII braille, next to the source document
- With double line spacing, level 1 headings and the line of dots under them stay single-spaced, as with single line spacing

## Converter panel ##
- The settings are shown in a fixed order (page size first) instead of alphabetically, and the title says what kind of document it is, for example "Braille settings: XHTML book (Statped)"
- **Cancel** next to the progress bar stops a conversion
- The status shows each stage of a conversion: **Starting the DAISY Pipeline...** (first conversion only), **Preparing the conversion...**, then **Converting to braille...**
- After a conversion, the status says how big the result is, for example "Result: 6 volumes, 522 braille pages"
- **Open PDF** and **Open conversion log** open the files in your PDF reader and text editor. **Open conversion log** replaces **Save conversion log...**, also in the error message when a conversion fails
- Numbers (page width, page height, maximum sheets) are checked as you type: a wrong value is marked in red with the reason, and the conversion can't start until it's corrected
- The button is called **Convert again** after the first conversion (it was **Apply**), and so is `Converter/Update` in the menu. The "Converter tools" heading is gone
- **Watch source** isn't shown for XHTML books and ODT documents, which are only converted when you click the button

## Other changes ##
- Fixed: a conversion could fail now and then with "ConcurrentModificationException" while Brailleify read the DAISY Pipeline's progress messages
- Windows: Word can save a document after Brailleify has converted it (Brailleify no longer keeps it open), and Brailleify then says that the document has changed
- The macOS app is signed ad hoc, so macOS doesn't call it "damaged" after it's downloaded. It isn't notarized by Apple yet: the first time, allow it in System Settings > Privacy & Security ("Open Anyway")
- Brailleify asks whether to save the braille before closing a converted document or quitting, if the braille isn't saved. `File/Close` and Ctrl+F4 now also ask before closing a document with unsaved changes, as the tab's close button already did
- The **Console** and **Problems** panels are hidden at the start; **Problems** opens by itself when a file has problems
- Problems can be copied: select one or more and press Ctrl+C (Cmd+C on a Mac), or right-click and choose **Copy** or **Copy all**
- All text can be copied: right-click any text (a setting, a status, a list item, the text of a message) and choose **Copy**. `Edit` > **Copy** (Ctrl+C, Cmd+C on a Mac) copies what has focus
- Follows the computer's dark mode on macOS and Windows (checked when Brailleify starts). The braille preview stays light
- New look: a blue bar at the top with the logo and name, the menus and the tool bar, flat controls with rounded corners, blue main buttons, and flat tabs. Dark mode uses deep navy colours
- On macOS, the title bar is the same blue as the bar below it, as in Docker Desktop
- On Windows, the title bar is dark in dark mode, and blue like the header on Windows 11
- The green light in the corner of the braille preview, left over from Dotify Studio, is gone
- Braille settings are stacked: the name, then a field across the panel, then the description, so all fields line up. A changed setting is highlighted again
- Text that was hard to read in dark mode (About, Emboss, Find, Import) is fixed
- Converts Word documents (.docx) to braille, with the DAISY Pipeline's `word-to-dtbook` script, then `dtbook-to-pef`, with the same settings as ODT documents
- **Edit document** in the converter panel opens a Word or ODT document in your word processor
- The **DAISY XML** tab shows the DAISY XML a Word or ODT document is turned into, for editing; **Convert again** converts the edited version
- Word and ODT documents: Norwegian 6-dot braille is added to the braille codes and is the default (it was Dutch 6-dot)
- **Convert a document to braille** groups the choices by how documents are converted: **Statped (DAISY Pipeline)** for Word, ODT and XHTML, and **Dotify (classic)** for text, DAISY XML, EPUB and OBFL files, which lists only Dotify's formats and templates
- Templates are only for Dotify (classic) documents: **Save template...** and **Apply template...** are greyed out for Word, ODT and XHTML documents, the template dialog lists only Dotify's templates (MTM's and your own), and opening or dropping a Word, ODT or XHTML file applies Statped's settings without the template dialog
- ODT files saved by Microsoft Word convert: they lack parts odt2daisy needs (`text:sequence-decls`, sometimes `settings.xml`), which are now added to a copy for the conversion. A Word document with an .odt name gets a clear message instead of "entry"
- Word and ODT documents get a braille layout based on Statped's: headings with margins (a line of ⠉ under level 1 headings), indented paragraphs, lists with ⠤⠤ or numbers on the same line as the item, nested lists indented, the title and author centred, and braille page numbers
- ODT files with lists saved by Microsoft Word no longer make Brailleify hang in "Preparing" and run out of memory (a loop in odt2daisy, which Word's lists triggered)
- New icon: braille cell "b" in white on blue
- Fixed: options that differ from the template were meant to be highlighted, but weren't, because of a mistake in the style sheet

# 0.9 #
The first version of Brailleify, based on Dotify Studio 1.0.0.

## Converting to braille ##
- Converts XHTML books with the DAISY Pipeline's `html-to-pef` script, prepared the way Statped's bok_to_pef does: a new title page, notes on the braille edition, tables of contents for the book and each volume, good volume breaks and Norwegian 6-dot braille
- Converts ODT documents with odt2daisy and the DAISY Pipeline's `dtbook-to-pef` script
- Single or double line spacing. Double spacing starts with the first table of contents, and the title page stays the same
- XHTML and ODT documents always go to the DAISY Pipeline. If it's missing, Brailleify says so instead of converting with Dotify
- Writes a conversion log next to the source document for every conversion, with the DAISY Pipeline and script versions, the options used and any errors. **Save conversion log...** saves a copy
- Bundles DAISY Pipeline 1.15.5 (see **Help > About** for the versions in your copy)

## User interface ##
- A start screen with **Convert a document to braille**, **Open a braille file** and **Print on embosser**, and the same actions in a toolbar and at the top of the File menu
- **Convert document to braille** asks whether the document is an XHTML book or an ODT document, and shows only that kind of file
- Built-in Statped templates for XHTML books and ODT documents, listed first in the template dialog. The XHTML template lists every parameter sent to the DAISY Pipeline
- The converter panel shows which DAISY Pipeline and script are converting, what the converter is doing, and a progress bar
- A bar above the preview of a converted document shows the braille file's name and a **Save braille file...** button. It suggests the source document's folder and name
- XHTML and ODT documents are converted again only when you click **Apply**. After you edit and save the HTML in the Source tab, Brailleify says it has changed; if you click Apply with unsaved changes, it asks whether to save them first
- **Help > About** shows the DAISY Pipeline release and the `html-to-pef` and `dtbook-to-pef` versions
- English, Norwegian and Swedish texts for the new features

## Installers ##
- Installers for macOS (Apple Silicon and Intel) and Windows, with Java included
- Licensed under the GNU General Public License, version 3 or later

For the version history of Dotify Studio, see the [[Dotify Studio version history (legacy)|LegacyChanges]].
