# Statped's preparation for braille

Used when Brailleify converts HTML (XHTML) to braille with the DAISY Pipeline's `html-to-pef`
script. The files come from llsynit/bok_to_pef (`xslt/prepare-for-braille/`, commit `1872eef`),
Statped's service that converts books to PEF.

| File | What it does |
| :-- | :-- |
| `prepare-for-braille.xsl` | Adapts the content for braille: language codes, spacing after `sub`/`sup`, numbered lists that don't start at 1. |
| `pre-processing.xsl` | Better volume breaks; removes the title page and table of contents; moves the colophon and copyright page to the end. |
| `add-table-classes.xsl` | Better handling of tables. |
| `insert-boilerplate.xsl` | Makes a new title page and the information about the braille edition. |
| `post-processing.xsl` | Written for Brailleify: the clean-up that bok_to_pef's `prepare_for_pef.py` does with BeautifulSoup after each stylesheet (see the comment in the file). |
| `braille.scss` | Statped's braille style sheet, passed to `html-to-pef`. |

Changed in Brailleify:

- `braille.scss`, double line spacing: double spacing starts with the first table of contents.
  The title page is now single-spaced (it inherited `line-height: 2` from `body`, although it
  was meant to be left out), and the generated tables of contents are now double-spaced (the
  Pipeline inserts them as children of `html`, not `body`, so they didn't inherit it). Marked
  "Changed in Brailleify" in the file.

The stylesheets run in the order above, each followed by `post-processing.xsl`, as in
`prepare_for_pef.py`. The `html-to-pef` options are the ones bok_to_pef uses by default (see
`PipelineOptions` in Brailleify).

Licence: bok_to_pef has no licence file, and `insert-boilerplate.xsl` appears to be based on
NLB's (Norwegian Library of Talking Books and Braille) stylesheets. Confirm the licence before
distributing Brailleify publicly.
