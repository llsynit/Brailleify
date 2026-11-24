# Proof of concept: ODT to PEF with the DAISY Pipeline

WP2 in [WORKPLAN.md](../../WORKPLAN.md). Converts an `.odt` file to PEF the way
luisterpunt-bulktool does, without the bulktool's custom Pipeline scripts:

1. ODT → DTBook with the odt2daisy library, called directly from Java.
2. DTBook → PEF with the Pipeline's standard `dtbook-to-pef` script, through the Pipeline's Java
   API (`ScriptRegistry`, `BoundScript.Builder`, `JobFactory`).

This is an experiment, not part of the Brailleify build.

## Setup

odt2daisy and JODL aren't published on Maven Central, so get their sources first:

    git clone --depth 1 https://github.com/bertfrees/odt2daisy third-party/odt2daisy
    git clone --depth 1 https://github.com/bertfrees/JODL third-party/JODL
    sed -i.bak '/^import com.sun.org.apache.xpath.internal.XPathAPI;$/d' \
        third-party/JODL/src/com/versusoft/packages/jodl/OdtUtils.java

The last line removes JODL's use of a class that is internal to the JDK and blocked from Java 9
on. [patches/XPathAPI.java](patches/XPathAPI.java) replaces it with the standard XPath API.

## Run

From this folder:

    ../../gradlew run --args="input.odt output-folder"

With the bulktool's page settings and Dutch braille:

    ../../gradlew run --args='input.odt output-folder --page-width 30 --page-height 28 --duplex true --braille-code (liblouis-table:"nl-NL-g0.utb")'

Any `--name value` pair is passed to `dtbook-to-pef` as an option. The PEF and the job's log are
written to the output folder.
