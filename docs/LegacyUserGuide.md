[[Table of Contents|Toc]]

# Dotify Studio user guide (legacy) #

_Brailleify is based on Dotify Studio. This page describes the features Brailleify inherited from it. They still work, but they aren't part of Statped's workflow, and they're documented as Dotify Studio left them. For converting XHTML books and ODT documents, see the [[Brailleify User Guide|UserGuide]]._

## The Dotify converter ##
Dotify is the braille converter built into Dotify Studio. In Brailleify, it converts the file types that the DAISY Pipeline doesn't: use **Other file type...** in the **Convert document to braille** window, or open or drag a file of that type onto the window. The file chooser lists the types it supports.

XHTML and ODT files always go to the DAISY Pipeline, not to Dotify.

Dotify translates with liblouis for many languages. The language is the **target locale**: set its default in `Preferences/General`, or change it for one document in the converter panel. Dotify's options are listed in the converter panel, grouped by step.

When converting, a connection with the source document is maintained until the result is saved as a PEF file. This means that the conversion can be re-run if the source is changed or if an option is modified. If **Watch source** is ticked (the default for Dotify conversions), the conversion runs again automatically when the source is saved, and the result is updated as soon as it's done. If the embedded editor is used, the source document must be saved to start the conversion. If an option is modified, click **Apply** to convert again.

The converter panel options are dynamic, which means that available options may depend on the value of other options. In some cases, additional options can be activated by changing the value of an "activator" parameter. In this case, the conversion must be re-run before the additional options show up.

## Templates ##
Templates can be used to save and load converter options (`Converter/Save template...` and `Converter/Apply template...`).

When saving a template, the currently set options are stored with the specified name and description. The value for options that have not been set are not stored. Therefore, a change in a default value may cause the template to behave differently than it did before.

When loading a template, set options are restored to their defaults before applying the template.

The installers include the Swedish MTM templates (A - G) from Dotify Studio's MTM add-on (`mtm-dotify-addons`), made by MTM, the Swedish Agency for Accessible Media. They set Dotify's options for MTM's book types and aren't meant for Statped's conversions.

## Library ##
If you keep your PEF files below a common folder, they can be found using the metadata supplied with the PEF files, for example by entering the title of a document.

To do this, open the `Library` tab in the tools area by selecting the **Library** menu option in the **Window** menu. By default the "user home folder" is scanned, but it can be changed by clicking the `Select folder` button.

## Import braille text files ##
A braille text file is a text file containing line breaks and form feeds to indicate where lines and pages end. In addition, a small set of characters is used, essentially corresponding one-to-one with a braille cell. To import braille text files, use the menu item `File/Import braille text file (.brf)...`.

If you have a text file that is plain text, but _not_ braille, convert it with **Other file type...** instead.

## Merge PEF files ##
A set of single volume PEF files can be merged into a multi-volume PEF file using the menu item `File/Merge PEF-files...`. All files selected in the import dialog will be included in the merged file. The identifier and file merge order can be configured in the dialog that appears after the files have been chosen.

## Exporting ##
The available export commands depend on the file type in the selected editor. Currently, only PEF files have export commands.

### PEF: Export to text ###
Exporting a PEF file as text can be done by using the menu item `File/Export/Export to text...`. By default, the same translation is used as when previewing a PEF file, but this can be changed in the dialog that appears after the target file has been selected.

### PEF: Split PEF ###
A PEF file can be split into several files using the menu item `File/Export/Split PEF`. Select a folder where the resulting files should be stored. It is recommended that an empty folder is selected. Note that a folder might _appear_ empty when it's not because the dialog only displays folders.

## Version history ##
See the [[Dotify Studio version history (legacy)|LegacyChanges]].
