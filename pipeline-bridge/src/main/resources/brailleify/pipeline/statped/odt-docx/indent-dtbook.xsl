<?xml version="1.0" encoding="UTF-8"?>
<!--
  Brailleify: indents the DAISY XML (DTBook) that word-to-dtbook writes, so it's readable in the
  DAISY XML tab. Only whitespace between the structural elements (which can't contain text) is
  removed and replaced by indentation; the text in paragraphs, headings and so on is unchanged.
-->
<xsl:stylesheet version="2.0" xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                xmlns:d="http://www.daisy.org/z3986/2005/dtbook/">
	<xsl:output method="xml" encoding="UTF-8" indent="yes"
	            doctype-public="-//NISO//DTD dtbook 2005-3//EN"
	            doctype-system="http://www.daisy.org/z3986/2005/dtbook-2005-3.dtd"/>
	<xsl:strip-space elements="d:dtbook d:head d:book d:frontmatter d:bodymatter d:rearmatter
	                           d:level d:level1 d:level2 d:level3 d:level4 d:level5 d:level6
	                           d:list d:dl d:table d:thead d:tbody d:tfoot d:tr d:imggroup"/>
	<xsl:template match="@*|node()">
		<xsl:copy>
			<xsl:apply-templates select="@*|node()"/>
		</xsl:copy>
	</xsl:template>
</xsl:stylesheet>
