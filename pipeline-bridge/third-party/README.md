# Third-party sources

These libraries aren't published on Maven Central, so their sources are included here. Both are
licensed under the GNU Lesser General Public License, version 3 or (at your option) any later
version ([COPYING.LESSER](COPYING.LESSER), which supplements the GPL in [../../LICENSE](../../LICENSE)).

| Folder | Library | Source | Commit |
| :-- | :-- | :-- | :-- |
| `odt2daisy/` | odt2daisy: converts OpenDocument Text to DAISY XML (DTBook) | https://github.com/bertfrees/odt2daisy (`src/`) | `7c75a8cabf7d65d108eac2be2e0cd90d3b131363` |
| `JODL/` | JODL: OpenDocument utilities used by odt2daisy | https://github.com/bertfrees/JODL (`src/`) | `c91310bdb071cedd5e90606bb83600293b574a78` |

Changes from the original sources:

- `odt2daisy/com/versusoft/packages/ooo/odt2daisy/gui/` and `JODL/com/versusoft/packages/jodl/gui/`
  are left out (command-line front ends that aren't used).
- `JODL/com/versusoft/packages/jodl/OdtUtils.java`: removed the import of
  `com.sun.org.apache.xpath.internal.XPathAPI`, which is internal to the JDK and blocked from
  Java 9 on.
- `odt2daisy/com/versusoft/packages/ooo/odt2daisy/xslt/odt2daisy.xsl`: `find-offset-numbering-list`
  stops when there's no earlier list. Microsoft Word puts `text:continue-numbering` on every list,
  also the first one, and the template then called itself forever with an empty node until Java
  ran out of memory.
- `JODL/com/versusoft/packages/jodl/XPathAPI.java`: added. Replaces that class with the standard
  `javax.xml.xpath` API.
