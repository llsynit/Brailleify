[![Installers](https://github.com/llsynit/Brailleify/actions/workflows/installers.yml/badge.svg)](https://github.com/llsynit/Brailleify/actions/workflows/installers.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPL%20v3%20%28or%20later%29-blue.svg)](https://www.gnu.org/licenses/gpl-3.0)

# Brailleify #
Brailleify builds on [Dotify Studio](https://github.com/brailleapps/dotify-studio). It provides an accessible graphical user interface for creating, managing and embossing PEF-files.

## Using ##
Download the installer for your computer from the [latest release](https://github.com/llsynit/Brailleify/releases/latest). For more information, see the user guide in the docs folder.

## Building ##
Build with `gradlew build` (Windows) or `./gradlew build` (Mac/Linux)

## Installers ##
The installers are built from [brailleify-installer](brailleify-installer/). First run `./gradlew publishToMavenLocal` here, then build the installer from that folder.

## Repository layout ##
 - The root folder holds the app (a Gradle project).
 - [brailleify-installer/](brailleify-installer/) builds the macOS, Windows and Linux installers.
 - [pipeline-bridge/](pipeline-bridge/) converts ODT and HTML files to braille with the DAISY Pipeline. ODT goes through odt2daisy and the Pipeline's dtbook-to-pef script. HTML goes through Statped's stylesheets and the html-to-pef script. It's shipped in `lib/pipeline/` and loaded separately from the rest of the app. Its [README](pipeline-bridge/README.md) lists the Pipeline's other conversions and how to make the installers smaller.
 - [.github/workflows/installers.yml](.github/workflows/installers.yml) builds and tests the installers on GitHub Actions on every push, and publishes a GitHub release when a `v<version>` tag is pushed.

## Requirements & Compatibility ##
 - Requires Java 21 or later with JavaFX 21, for example [Azul Zulu FX](https://www.azul.com/downloads/?package=jdk-fx) or [BellSoft Liberica Full](https://bell-sw.com/pages/downloads/). The installers include one.
 - Building requires Java 21 or later. `./gradlew run` starts the app with JavaFX added automatically.

## License ##
Brailleify is free software under the [GNU General Public License, version 3](LICENSE) or (at your option) any later version.

It is based on Dotify Studio, which is licensed under the [GNU Lesser General Public License, version 2.1](LICENSE.LGPL-2.1) or (at your option) any later version. The files that come from Dotify Studio keep their original copyright and licence notices.

## More information ##
See the user guide in [docs](docs/). For background on the original project, see the [Dotify wiki](https://github.com/brailleapps/wiki/wiki).