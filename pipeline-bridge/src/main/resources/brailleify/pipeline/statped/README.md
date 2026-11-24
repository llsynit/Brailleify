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

- `pre-processing.xsl`: no colon after `h5` headings (and `h6` headings in a part). The template
  that added it is removed and replaced by the comment "Kolon etter h5 (og h6 i part) er fjernet:
  skal ikke ha kolon etter overskrift". The headings themselves are kept.

The other Statped files are unchanged. Brailleify adds one file of its own:

| File | What it does |
| :-- | :-- |
| `double-line-spacing.scss` | Only when double line spacing is passed as a parameter (`line-spacing: double`), this rule is added to the end of a temporary working copy of `braille.scss` for that conversion. Statped's requirement is that double spacing starts with the first table of contents, but with `braille.scss` alone the generated tables of contents stay single-spaced: the Pipeline inserts them as children of `html`, not `body`. It gives them double spacing, and keeps the title page as with single spacing (the title page would otherwise inherit double spacing from `body`). The conversion log says when it's used. |

The stylesheets run in the order above, each followed by `post-processing.xsl`, as in
`prepare_for_pef.py`. The `html-to-pef` options are the ones bok_to_pef uses by default (see
`PipelineOptions` in Brailleify).

Licence: bok_to_pef has no licence file, and `insert-boilerplate.xsl` appears to be based on
NLB's (Norwegian Library of Talking Books and Braille) stylesheets. Confirm the licence before
distributing Brailleify publicly.
