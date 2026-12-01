<?xml version="1.0" encoding="UTF-8"?>
<!--
  Brailleify: the clean-up that bok_to_pef's prepare_for_pef.py does with BeautifulSoup after each
  of the prepare-for-braille stylesheets, written as XSLT:

  1. In the title page (section.pef-titlepage), replace the right-aligned paragraph with the
     production number (p.Høyre-justert) with an empty paragraph.
  2. Move section.braille-specific-info (created empty if missing) right after the title page;
     without a title page, right before the first section with epub:type="frontmatter"; without
     that, right before the first section with epub:type="bodymatter"; otherwise first in body.
  3. Move the contents of section.pef-about to the start of section.braille-specific-info, and
     remove section.pef-about.
  4. Remove leading and trailing whitespace inside each aside.
-->
<xsl:stylesheet xmlns:xsl="http://www.w3.org/1999/XSL/Transform"
                xmlns:xs="http://www.w3.org/2001/XMLSchema"
                xmlns:epub="http://www.idpf.org/2007/ops"
                xmlns:f="urn:brailleify:functions"
                xpath-default-namespace="http://www.w3.org/1999/xhtml"
                xmlns="http://www.w3.org/1999/xhtml"
                exclude-result-prefixes="#all"
                version="2.0">

    <xsl:output method="xhtml" include-content-type="no" indent="no"/>

    <xsl:function name="f:has-class" as="xs:boolean">
        <xsl:param name="element" as="element()"/>
        <xsl:param name="class" as="xs:string"/>
        <xsl:sequence select="$class = tokenize(normalize-space($element/@class), '\s+')"/>
    </xsl:function>

    <!-- Whitespace as Python's str.strip() sees it, including no-break spaces. -->
    <xsl:function name="f:is-blank" as="xs:boolean">
        <xsl:param name="text" as="xs:string"/>
        <xsl:sequence select="matches($text, '^[\s\p{Z}]*$')"/>
    </xsl:function>

    <xsl:variable name="title" select="(//section[f:has-class(., 'pef-titlepage')])[1]"/>
    <xsl:variable name="about" select="(//section[f:has-class(., 'pef-about')])[1]"/>
    <xsl:variable name="info" select="(//section[f:has-class(., 'braille-specific-info')])[1]"/>
    <xsl:variable name="frontmatter" select="(//section[@epub:type = 'frontmatter'])[1]"/>
    <xsl:variable name="bodymatter" select="(//section[@epub:type = 'bodymatter'])[1]"/>
    <xsl:variable name="right-aligned" select="($title//p[f:has-class(., 'Høyre-justert')])[1]"/>

    <xsl:template match="@* | node()">
        <xsl:copy>
            <xsl:apply-templates select="@* | node()"/>
        </xsl:copy>
    </xsl:template>

    <!-- 1. Production number in the title page -->
    <xsl:template match="p[. is $right-aligned]">
        <p>&#160;</p>
    </xsl:template>

    <!-- 2. and 3. Remove the sections where they are, and insert braille-specific-info in its place -->
    <xsl:template match="section[. is $info or . is $about]"/>

    <xsl:template match="section[exists($title) and . is $title]">
        <xsl:next-match/>
        <xsl:call-template name="braille-specific-info"/>
    </xsl:template>

    <xsl:template match="section[empty($title) and . is $frontmatter]">
        <xsl:call-template name="braille-specific-info"/>
        <xsl:next-match/>
    </xsl:template>

    <xsl:template match="section[empty($title) and empty($frontmatter) and . is $bodymatter]">
        <xsl:call-template name="braille-specific-info"/>
        <xsl:next-match/>
    </xsl:template>

    <xsl:template match="body[empty($title) and empty($frontmatter) and empty($bodymatter)]">
        <xsl:copy>
            <xsl:apply-templates select="@*"/>
            <xsl:call-template name="braille-specific-info"/>
            <xsl:apply-templates select="node()"/>
        </xsl:copy>
    </xsl:template>

    <xsl:template name="braille-specific-info">
        <section>
            <xsl:choose>
                <xsl:when test="exists($info)">
                    <xsl:apply-templates select="$info/@*"/>
                </xsl:when>
                <xsl:otherwise>
                    <xsl:attribute name="class" select="'braille-specific-info'"/>
                </xsl:otherwise>
            </xsl:choose>
            <xsl:apply-templates select="$about/node()"/>
            <xsl:apply-templates select="$info/node()"/>
        </section>
    </xsl:template>

    <!-- 4. Leading and trailing whitespace inside each aside -->
    <xsl:template match="text()[ancestor::aside]">
        <xsl:variable name="text" select="."/>
        <xsl:variable name="asides" select="ancestor::aside"/>
        <!-- Whitespace-only text before the first or after the last real text of an aside is removed. -->
        <xsl:variable name="outside" as="xs:boolean" select="some $a in $asides satisfies (
            empty(f:texts($a)) or $text &lt;&lt; f:texts($a)[1] or $text &gt;&gt; f:texts($a)[last()])"/>
        <xsl:variable name="first" as="xs:boolean" select="some $a in $asides satisfies $text is f:texts($a)[1]"/>
        <xsl:variable name="last" as="xs:boolean" select="some $a in $asides satisfies $text is f:texts($a)[last()]"/>
        <xsl:if test="not($outside)">
            <xsl:variable name="value" select="if ($first) then replace(., '^[\s\p{Z}]+', '') else string(.)"/>
            <xsl:value-of select="if ($last) then replace($value, '[\s\p{Z}]+$', '') else $value"/>
        </xsl:if>
    </xsl:template>

    <!-- The text nodes of an aside that aren't whitespace only. -->
    <xsl:function name="f:texts" as="text()*">
        <xsl:param name="aside" as="element()"/>
        <xsl:sequence select="$aside//text()[not(f:is-blank(.))]"/>
    </xsl:function>
</xsl:stylesheet>
