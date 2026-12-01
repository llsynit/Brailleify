# Statped's braille layout

Brailleify converts documents with Statped's braille layout. The files are in two folders, one for
each kind of conversion:

| Folder | Used for | What's in it |
| :-- | :-- | :-- |
| [`html-to-pef/`](html-to-pef/) | XHTML books, with the DAISY Pipeline's `html-to-pef` script (`HtmlToPef`) | Statped's preparation for braille (from bok_to_pef) and Statped's braille style sheet `braille.scss`, plus Brailleify's `double-line-spacing.scss`. See [its README](html-to-pef/README.md). |
| [`odt-docx/`](odt-docx/) | Word (.docx) and ODT (.odt) documents, which become DAISY XML (DTBook) first, then go through the DAISY Pipeline's `dtbook-to-pef` script (`ViaDaisyXml`) | `statped-odt-docx-style.scss`: written for Brailleify, a simple version of Statped's `braille.scss` with DTBook's element names: headings, paragraphs, lists, title and author, braille page numbers. `indent-dtbook.xsl`: indents the DAISY XML that `word-to-dtbook` writes on one line, so it's readable in Brailleify's DAISY XML tab (the text is unchanged). |

In both cases the braille code, the page size and the line spacing come from the settings in
Brailleify's converter panel.
