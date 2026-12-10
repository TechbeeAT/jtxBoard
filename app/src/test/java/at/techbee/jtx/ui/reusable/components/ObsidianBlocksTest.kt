package at.techbee.jtx.ui.reusable.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class ObsidianBlocksTest {

    private fun blocks(content: String) = parseObsidianBlocks(obsidianSourceLines(content))

    // tasks

    @Test
    fun `toggling a task only changes the character in the brackets`() {
        val content = "Intro\r\n> - [ ] in callout\r\n1. [x] numbered\n  * [?] question\n- [ ]"
        assertEquals("Intro\r\n> - [x] in callout\r\n1. [x] numbered\n  * [?] question\n- [ ]", toggleTaskStatus(content, 1, true))
        assertEquals("Intro\r\n> - [ ] in callout\r\n1. [ ] numbered\n  * [?] question\n- [ ]", toggleTaskStatus(content, 2, false))
        assertEquals("Intro\r\n> - [ ] in callout\r\n1. [x] numbered\n  * [ ] question\n- [ ]", toggleTaskStatus(content, 3, false))
        assertEquals("Intro\r\n> - [ ] in callout\r\n1. [x] numbered\n  * [?] question\n- [x]", toggleTaskStatus(content, 4, true))
        assertEquals(content, toggleTaskStatus(content, 0, true))
        assertEquals(content, toggleTaskStatus(content, 9, true))
    }

    @Test
    fun `tasks are found with their line, status and indentation`() {
        val parsed = blocks("---\nk: v\n---\n- [ ] Open\n    - [x] Done\n3) [/] Started\n- [a](https://example.com)\n- [ ]")
        assertEquals(
            listOf(
                ObsidianBlock.Task(3, 0, ' ', "Open"),
                ObsidianBlock.Task(4, 4, 'x', "Done"),
                ObsidianBlock.Task(5, 0, '/', "Started"),
                ObsidianBlock.Text("[a](https://example.com)".let { "- $it" }),
                ObsidianBlock.Task(7, 0, ' ', "")
            ),
            parsed
        )
    }

    @Test
    fun `tasks in callouts keep the line of the stored text`() {
        val callout = blocks("Text\n> [!todo] List\n> - [ ] First") [1] as ObsidianBlock.Callout
        assertEquals(listOf(ObsidianBlock.Task(2, 0, ' ', "First")), parseObsidianBlocks(callout.body))
    }

    @Test
    fun `subtasks stay below their parent when sorting`() {
        val tasks = blocks("- [x] B\n  - [ ] B2\n  - [ ] B1\n- [ ] C\n- [ ] A\n  - [x] A1").filterIsInstance<ObsidianBlock.Task>()
        val arranged = arrangeTasks(tasks, Locale.ENGLISH)
        assertEquals(listOf("A", "A1", "C", "B", "B1", "B2"), arranged.map { it.text })
        assertEquals(listOf(0, 1, 0, 0, 1, 1), arranged.map { it.depth })
    }

    // anchors

    @Test
    fun `headings and block identifiers start blocks that can be scrolled to`() {
        val parsed = blocks("Intro\n## Second Part\ntext\n\nparagraph ^para\n\n- a\n- b\n\n^list")
        assertEquals(
            listOf(
                ObsidianBlock.Text("Intro"),
                ObsidianBlock.Text("## Second Part\ntext\n", listOf("#second part")),
                ObsidianBlock.Text("paragraph\n", listOf("^para")),
                ObsidianBlock.Text("- a\n- b\n", listOf("^list"))
            ),
            parsed
        )
        assertEquals("#externe links", anchorKey("Links#Externe Links"))
    }

    @Test
    fun `blank lines in code blocks do not split a block`() {
        val parsed = blocks(listOf("```", "a", "", "b", "```", "after ^id").joinToString("\n"))
        val expected = listOf("```", "a", "", "b", "```", "after").joinToString("\n")
        assertEquals(listOf(ObsidianBlock.Text(expected, listOf("^id"))), parsed)
    }

    // footnotes

    @Test
    fun `footnotes are numbered and listed at the end`() {
        val lines = resolveFootnotes(obsidianSourceLines("A[^x] B[^1] C^[inline] D[^x]\n\n[^1]: One\n[^x]: Ex\n  more"))
        val fn = anchorUri(anchorKey("^$FOOTNOTES_ANCHOR"))
        assertEquals("A[¹]($fn) B[²]($fn) C[³]($fn) D[¹]($fn)", lines[0].text)
        assertEquals(listOf("1. Ex  ", "   more", "2. One", "3. inline"), lines.takeLast(4).map { it.text })
        assertEquals("^fn", lines[lines.size - 5].anchor)
        assertTrue(lines.none { it.text.startsWith("[^") })
    }

    @Test
    fun `footnotes in code and unknown references stay unchanged`() {
        val content = "`[^1]` and [^2]\n```\n[^1]: code\n```\n[^1]: real"
        assertEquals("`[^1]` and [^2]", resolveFootnotes(obsidianSourceLines(content)).first().text)
    }

    // inline replacements

    @Test
    fun `tags become links but not headings, numbers or colors`() {
        assertEquals("[#a/b](jtxtag:a%2Fb) and #1984", obsidianInlineMarkdown("#a/b and #1984"))
        assertEquals("## Heading", obsidianInlineMarkdown("## Heading"))
        assertEquals("<span style=\"color: #ff0000\">x</span>", obsidianInlineMarkdown("<span style=\"color: #ff0000\">x</span>"))
        assertEquals("`#code`", obsidianInlineMarkdown("`#code`"))
    }

    @Test
    fun `entities are decoded`() {
        assertEquals("a b & \\< ©", decodeHtmlEntities("a&nbsp;b &amp; &lt; &#169;"))
        assertEquals("&unknown;", decodeHtmlEntities("&unknown;"))
    }

    @Test
    fun `images from attachments`() {
        assertEquals("![x](jtxfile:60x/my%20image.png)", obsidianInlineMarkdown("![x|60](my%20image.png)"))
        assertEquals("![a.png](jtxfile:10x20/a.png)", obsidianInlineMarkdown("![[a.png|10x20]]"))
        assertEquals("![x](https://example.com/a.png)", obsidianInlineMarkdown("![x](https://example.com/a.png)"))
        assertEquals("a b.png" to ImageSize(60, null), parseFileImageUri("jtxfile:60x/a%20b.png"))
        assertNull(parseImageSize("Text"))
        assertEquals(
            ObsidianBlock.Embed(WikiLink("photo.jpg", alias = "120")),
            blocks("![Photo|120](<photo.jpg>)").single()
        )
    }

    // other blocks

    @Test
    fun `quotes, web pages and formulas`() {
        val parsed = blocks("> quote\n> ```\n> code\n> ```\n\n![](https://youtu.be/NnTvZWp5Q7o)\n\$\$\na^2\n\$\$")
        assertEquals(ObsidianBlock.Quote(listOf(SourceLine(0, "quote"), SourceLine(1, "```"), SourceLine(2, "code"), SourceLine(3, "```"))), parsed[0])
        assertEquals(ObsidianBlock.WebEmbed("https://youtu.be/NnTvZWp5Q7o"), parsed[1])
        assertEquals(ObsidianBlock.Math("a^2"), parsed[2])
        assertEquals("NnTvZWp5Q7o", youTubeVideoId("https://www.youtube.com/watch?v=NnTvZWp5Q7o"))
    }

    @Test
    fun `inline formulas but not prices`() {
        assertEquals("5 $ und 10 $", obsidianInlineMarkdown("5 $ und 10 $"))
        assertEquals("costs $5 and $10 today", obsidianInlineMarkdown("costs $5 and $10 today"))
        assertEquals("5$, 10$ und 20$", obsidianInlineMarkdown("5$, 10$ und 20$"))
        assertEquals("5$-10$", obsidianInlineMarkdown("5$-10$"))
        assertEquals("\\\$x\\\$", obsidianInlineMarkdown("\\\$x\\\$"))
        assertEquals("`\$x\$`", obsidianInlineMarkdown("`\$x\$`"))
        val markdown = obsidianInlineMarkdown("A \$e^{i\\pi} + 1 = 0\$ and \$\$a_1\$\$.")
        assertEquals(setOf("e^{i\\pi} + 1 = 0", "a_1"), inlineMathFormulas(markdown))
        assertTrue(markdown.startsWith("A <$MATH_TAG v=\""))
        assertTrue(markdown.endsWith("\"/>."))
        assertEquals(setOf("#a"), inlineMathFormulas(obsidianInlineMarkdown("\$#a\$")))
    }

    @Test
    fun `mermaid diagrams`() {
        val parsed = blocks("Text\n```mermaid\ngraph TD\n  A --> B\n```\n~~~\n```mermaid\n~~~\nafter")
        assertEquals(ObsidianBlock.Text("Text"), parsed[0])
        assertEquals(ObsidianBlock.Mermaid("graph TD\n  A --> B"), parsed[1])
        assertTrue((parsed[2] as ObsidianBlock.Text).markdown.contains("```mermaid"))
        assertEquals(ObsidianBlock.Mermaid("pie\n  \"a\" : 1"), blocks("> ```mermaid\n> pie\n>   \"a\" : 1\n> ```").let { (it[0] as ObsidianBlock.Quote).body }.let { parseObsidianBlocks(it) }.single())
    }

    @Test
    fun `sections in code blocks are not embedded`() {
        val content = "```md\n# Part\nCode. ^id\n```\n\n# Part\nReal. ^id"
        assertEquals("Real. ^id", extractSection(content, "^id"))
        assertEquals("# Part\nReal. ^id", extractSection(content, "Part"))
    }

    @Test
    fun `line breaks within paragraphs are kept like in Obsidian`() {
        val parsed = blocks("one\ntwo\n\n- a\n- b\n```\nx\ny\n```\n| a | b |\n| - | - |")
        assertEquals("one  \ntwo\n\n- a\n- b\n```\nx\ny\n```\n| a | b |\n| - | - |", (parsed.single() as ObsidianBlock.Text).markdown)
    }

    @Test
    fun `previews leave out queries and close cut code blocks`() {
        assertEquals("Open points", obsidianPreviewMarkdown("Open points\n\n```tasks\nnot done\n```"))
        assertEquals("Text\n> ~~~~\n> code\n> ~~~~\n\n…", obsidianPreviewMarkdown("Text\n> ~~~~\n> code\n> more\n> ~~~~", maxLength = 12))
    }

    @Test
    fun `markdown previews are short`() {
        val content = "---\ntags: [a]\n---\n# Title\n## Part\n**bold** text\n```\ncode\nmore code\n```\nlast"
        assertEquals("**Part**  \n**bold** text\n```\ncode\nmore code\n```\nlast", obsidianPreviewMarkdown(content, "Title"))
        assertEquals("**Part**  \n**bold** text\n\n…", obsidianPreviewMarkdown(content, "Title", 20))
        assertEquals("**Part**  \n**bold** text\n```\ncode\n```\n\n…", obsidianPreviewMarkdown(content, "Title", 30))
    }

    @Test
    fun `properties of copied or synchronized notes are found`() {
        val properties = "---\r\naliases:\r\n  - X\r\nzeitpunkt: 2026-12-10T10:30:00\r\n---\r\nText"
        assertEquals("Text", obsidianPlainPreview(properties))
        assertEquals("Text", obsidianPlainPreview("﻿$properties"))
        assertEquals("Text", obsidianPlainPreview("\n\n$properties"))
        // a horizontal rule above normal text stays
        assertEquals("---\nNormal text\n---\nText", obsidianPlainPreview("---\nNormal text\n---\nText"))
    }

    @Test
    fun `plain previews hide properties`() {
        val content = "---\naliases:\n  - X\ntags:\n  - y\n---\n\n\n# Title\n[[Note|Alias]] &lt;b&gt; **bold** [web](https://x.org)\n\n\n> [!info] Callout title\n> body\n```\ncode\n```"
        assertEquals("Title\nAlias <b> bold web\n\nCallout title\n> body\ncode", obsidianPlainPreview(content))
        assertEquals("Alias <b> bold web", obsidianPlainPreview(content, "title").lines().first())
        assertEquals("italic and snake_case_name\n* item", obsidianPlainPreview("*italic* and snake_case_name\n* item"))
    }

    @Test
    fun `html blocks`() {
        val parsed = blocks(
            "<details>\n<summary>More</summary>\nHidden **text**\n</details>\n\n" +
                    "<table>\n<tr><th>A</th><th>B</th></tr>\n<tr><td>1</td><td>x|y</td></tr>\n</table>\n\n" +
                    "<iframe src=\"https://www.youtube.com/embed/NnTvZWp5Q7o\"></iframe>"
        )
        val details = parsed[0] as ObsidianBlock.Details
        assertEquals("More", details.summary)
        assertEquals("Hidden \\*\\*text\\*\\*", details.body.joinToString("\n") { it.text })
        assertEquals(ObsidianBlock.Text("| A | B |\n| --- | --- |\n| 1 | x\\|y |"), parsed[1])
        assertEquals(ObsidianBlock.WebEmbed("https://www.youtube.com/embed/NnTvZWp5Q7o"), parsed[2])
    }
}
