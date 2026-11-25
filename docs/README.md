[[Table of Contents|Toc]]

# Brailleify #
 - Licence: GNU General Public License, version 3 or later (see [[Notice]])
 - Based on: Dotify Studio by Joel Håkansson
 - Language: Java
 - Platform: macOS and Windows (installers), Linux (packages)
 - Code URL: https://github.com/llsynit/Brailleify

## Description ##
Brailleify converts books and documents to braille (PEF files) and lets you check, save and print the result. It's made for Statped in Norway: XHTML books are prepared for braille the way Statped's bok_to_pef does, and converted with the DAISY Pipeline.

### Main features ###
  * Convert an XHTML book (.xhtml, .html) to braille with Statped's settings: a title page, notes on the braille edition, tables of contents, good volume breaks and Norwegian 6-dot braille
  * Convert a word processor document (.odt) to braille
  * Single or double line spacing, page size and maximum sheets per volume in the converter panel
  * Edit the HTML in Brailleify and convert it again when you choose
  * Save the braille file next to the source document, or anywhere else
  * A conversion log for every conversion, with the DAISY Pipeline version and the options used
  * Preview, validate and emboss PEF files

Brailleify also keeps the features of Dotify Studio, such as converting other file types with Dotify, merging and splitting PEF files and exporting them as text. See the [[Dotify Studio user guide (legacy)|LegacyUserGuide]].

### What converts the braille ###
Brailleify converts XHTML and ODT files with the DAISY Pipeline, which is installed with Brailleify. **Help > About** shows the versions in your copy: the DAISY Pipeline release and the versions of its `html-to-pef` script (XHTML books) and `dtbook-to-pef` script (ODT documents).

### Supported embossers ###
Brailleify supports a range of embossers, including popular [Index](http://www.indexbraille.com/) and [Braillo](http://www.braillo.com/) embossers. Note however that several embossers are untested, due to lack of access and/or time.

For details, see the complete list of supported embossers by accessing the embosser drop down in `Preferences/Emboss`.

## Installation ##
Download the installer for your computer from the [latest releases](https://github.com/llsynit/Brailleify/releases). Java is included in the macOS and Windows installers, so you don't need to install it.

#### macOS ####
There are two installers: one for Apple Silicon Macs and one for Intel Macs. Open the `.dmg` file and drag Brailleify to the Applications folder. Start Brailleify from the Applications folder.

#### Windows ####
Open the `.msi` file and follow the instructions. When the installer has completed, you can start Brailleify from the Start menu or by double-clicking a PEF file.

Note: If you install other software that opens files ending with .pef (such as Adobe Photoshop or Adobe Creative Suite) after Brailleify, you may have to reinstall Brailleify to restore the .pef file association to Brailleify.

#### Linux ####
The Linux packages don't include Java: install Java 21 or later with JavaFX first.

- On Ubuntu/Debian: download the deb package and run `sudo dpkg -i [path_to_file]`
- On CentOS/RHEL: download the rpm package and run `sudo rpm -i [path_to_file]`

### Configuration ###
Before you can emboss a file for the first time, the embosser has to be configured. Go to the `Preferences` menu item to configure the embosser. Once the embosser has been fully configured, an option to generate a test document will be available. This document can be used to verify that the configuration works as intended.

You don't need to configure anything to convert XHTML or ODT files. For details, see the [[User Guide|UserGuide]].

## Help resources ##
See the latest version of this documentation on
  https://github.com/llsynit/Brailleify/tree/main/docs
