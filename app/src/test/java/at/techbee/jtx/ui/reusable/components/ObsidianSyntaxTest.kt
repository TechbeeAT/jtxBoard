package at.techbee.jtx.ui.reusable.components

import at.techbee.jtx.database.WikiLinkCandidate
import at.techbee.jtx.database.pickWikiLinkMatch
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObsidianSyntaxTest {

    private fun shown(content: String) = obsidianDisplayLines(content).filterNotNull().joinToString("\n")

    // properties

    @Test
    fun `frontmatter is hidden`() {
        assertEquals("Text", shown("---\ntags:\n  - a\n- b\naliases: [x]\n---\nText"))
    }

    @Test
    fun `json frontmatter is hidden`() {
        assertEquals("Text", shown("---\n{\n  \"publish\": false\n}\n---\nText"))
    }

    @Test
    fun `two horizontal rules around text are not frontmatter`() {
        val content = "---\nJust some text\n---\nMore"
        assertEquals(content, shown(content))
    }

    @Test
    fun `unclosed or late frontmatter stays visible`() {
        assertEquals("---\nkey: value", shown("---\nkey: value"))
        assertEquals("Text\n---\nkey: value\n---", shown("Text\n---\nkey: value\n---"))
    }

    @Test
    fun `checkbox line numbers stay correct below frontmatter and comments`() {
        val content = "---\nkey: value\n---\n%%\nhidden\n%%\n- [ ] Task ^abc"
        val checkbox = parseMarkdownSegments(content).filterIsInstance<MarkdownSegment.CheckboxItem>().single()

        assertEquals(6, checkbox.lineIndex)
        assertEquals("Task", checkbox.text)
        assertEquals(
            "---\nkey: value\n---\n%%\nhidden\n%%\n- [x] Task ^abc",
            updateCheckboxState(content, checkbox.lineIndex, true)
        )
    }

    // comments and block identifiers

    @Test
    fun `comments are hidden`() {
        assertEquals("This is an  comment.", shown("This is an %%inline%% comment."))
        assertEquals("a\nb", shown("a\n%%\nblock\n\nstill block\n%%\nb"))
        assertEquals(" _italic_", shown("%%comment%% _italic_"))
    }

    @Test
    fun `unclosed block comment hides the rest`() {
        assertEquals("a", shown("a\n%% open\n- [ ] hidden"))
    }

    @Test
    fun `percent signs in code, escaped or alone in a line stay visible`() {
        assertEquals("`%%a%%`", shown("`%%a%%`"))
        assertEquals("\\%%a\\%%", shown("\\%%a\\%%"))
        assertEquals("50 %% sure", shown("50 %% sure"))
        assertEquals("```\n%%a%%\n^id\n```", shown("```\n%%a%%\n^id\n```"))
    }

    @Test
    fun `block identifiers are hidden`() {
        assertEquals("A paragraph", shown("A paragraph ^37066d"))
        assertEquals("> Quote\n", shown("> Quote\n\n^id-1"))
        assertEquals("2^10 is big", shown("2^10 is big"))
    }

    // wikilinks

    @Test
    fun `wikilinks are shown as their display text`() {
        assertEquals("Note", replaceWikiLinks("[[Note]]", false))
        assertEquals("Text", replaceWikiLinks("[[Note|Text]]", false))
        assertEquals("Note > Heading", replaceWikiLinks("[[Note#Heading]]", false))
        assertEquals("Links > Sub", replaceWikiLinks("[[#Links#Sub]]", false))
        assertEquals("Heading", replaceWikiLinks("[[#Heading]]", false))
        assertEquals("Folder/Note", replaceWikiLinks("[[Folder/Note.md]]", false))
        assertEquals("| Text |", replaceWikiLinks("| [[Note\\|Text]] |", false))
        assertEquals("see image.png", replaceWikiLinks("see ![[image.png|300]]", false))
    }

    @Test
    fun `wikilinks in code or escaped stay unchanged`() {
        assertEquals("`[[Note]]`", replaceWikiLinks("`[[Note]]`", false))
        assertEquals("\\[[Note]]", replaceWikiLinks("\\[[Note]]", false))
    }

    @Test
    fun `clickable wikilinks point to the name of the note`() {
        assertEquals("[Text](jtxwiki:My%20note%20%281%29#Part)", replaceWikiLinks("[[Folder/My note (1)#Part|Text]]", true))
        assertEquals("[Heading](jtxwiki:#Heading)", replaceWikiLinks("[[#Heading]]", true))
        assertEquals(WikiLink("", "^block-1"), wikiLinkFromUri(wikiLinkUri("", "^block-1")))
        assertEquals("My note + more", wikiLinkNameFromUri(wikiLinkUri("My note + more")))
    }

    @Test
    fun `internal links in markdown format are recognized`() {
        assertEquals("Three laws", wikiLinkNameFromUri("Three%20laws.md"))
        assertEquals("Note", wikiLinkNameFromUri("folder/Note.md#Heading"))
        assertNull(wikiLinkNameFromUri("https://example.com/readme.md"))
        assertNull(wikiLinkNameFromUri("mailto:someone@example.com"))
    }

    @Test
    fun `wikilink match prefers same collection, then notes over tasks`() {
        val candidates = listOf(
            WikiLinkCandidate(1, "Plan", 1, "TODO"),
            WikiLinkCandidate(2, "plan", 1, "NOTE"),
            WikiLinkCandidate(3, "Plan", 2, "TODO"),
            WikiLinkCandidate(4, "Plan B", 2, "NOTE")
        )
        assertEquals(2L, pickWikiLinkMatch(candidates, "Plan", 1, null)?.id)
        assertEquals(3L, pickWikiLinkMatch(candidates, "Plan", 2, null)?.id)
        assertEquals(1L, pickWikiLinkMatch(candidates, "Plan", 1, 2)?.id)
        assertNull(pickWikiLinkMatch(candidates, "Unknown", 1, null))
    }

    // inline parts

    @Test
    fun `highlights and links are found in a line`() {
        assertEquals(
            listOf(
                InlinePart.Plain("a "),
                InlinePart.Highlight(listOf(InlinePart.Plain("b")), null),
                InlinePart.Plain(" "),
                InlinePart.Highlight(listOf(InlinePart.Link("C", "C")), HighlightColor.RED)
            ),
            parseInlineParts("a ==b== ==🔴[[C]]==")
        )
    }

    @Test
    fun `comparisons and code are not highlighted`() {
        assertEquals("if a == b and c == d", inlinePlainText("if a == b and c == d"))
        assertEquals("`==x==`", inlinePlainText("`==x==`"))
    }

    @Test
    fun `the markdown library parses highlights`() {
        val tree = MarkdownParser(GFMFlavourDescriptor(), cancellationToken = CancellationToken.NonCancellable)
            .buildMarkdownTreeFromString("a ==🔴b== c")
        fun ASTNode.find(): ASTNode? =
            if (type == GFMElementTypes.HIGHLIGHT) this else children.firstNotNullOfOrNull { it.find() }

        assertNotNull(tree.find())
    }

    // callouts

    @Test
    fun `all callout aliases are resolved and unknown types are notes`() {
        assertEquals(CalloutType.ABSTRACT, CalloutType.from("tldr"))
        assertEquals(CalloutType.TIP, CalloutType.from("IMPORTANT"))
        assertEquals(CalloutType.WARNING, CalloutType.from("Caution"))
        assertEquals(CalloutType.DANGER, CalloutType.from("error"))
        assertEquals(CalloutType.QUOTE, CalloutType.from("cite"))
        assertEquals(CalloutType.NOTE, CalloutType.from("my-custom-type"))
    }

    @Test
    fun `callout with title, folding and nesting is parsed`() {
        val blocks = parseObsidianBlocks("Before\n> [!faq]- Foldable?\n> Yes\n> > [!todo] Nested\nAfter")

        assertEquals(3, blocks.size)
        val callout = blocks[1] as ObsidianBlock.Callout
        assertEquals(CalloutHeader(CalloutType.QUESTION, "Foldable?", foldable = true, initiallyExpanded = false), callout.header)
        assertEquals("Yes\n> [!todo] Nested", callout.bodyText)
        assertTrue(parseObsidianBlocks(callout.body)[1] is ObsidianBlock.Callout)
    }

    @Test
    fun `callout without title uses the type as title`() {
        assertEquals("Tip", parseCalloutHeader("> [!tip]")?.title)
        assertNull(parseCalloutHeader("> normal quote"))
    }

    @Test
    fun `callouts in code blocks stay code`() {
        val blocks = parseObsidianBlocks("```\n> [!note]\n![[Note]]\n```")
        assertEquals(listOf(ObsidianBlock.Text("```\n> [!note]\n![[Note]]\n```")), blocks)
    }

    @Test
    fun `preview contains no obsidian syntax`() {
        assertEquals(
            "> **Title**  \n> see Other  \na.png",
            obsidianPreviewMarkdown("---\nk: v\n---\n> [!tip] Title\n> see [[Other]]\n![[a.png]]")
        )
    }

    @Test
    fun `preview hides the content of collapsed callouts`() {
        assertEquals(
            "> **Folded**  \nafter",
            obsidianPreviewMarkdown("> [!faq]- Folded\n> hidden\n> > hidden too\nafter")
        )
    }

    @Test
    fun `preview formats nested callouts`() {
        assertEquals(
            "> **Danger**  \n> > **Nested**  \nafter",
            obsidianPreviewMarkdown("> [!danger]\n> > [!todo]- Nested\n> > hidden\nafter")
        )
    }

    // embeds

    @Test
    fun `embed on its own line becomes a block`() {
        val blocks = parseObsidianBlocks("a\n![[Engelbart.jpg|100x145]]\nb")
        assertEquals(ObsidianBlock.Embed(WikiLink("Engelbart.jpg", null, "100x145")), blocks[1])
    }

    @Test
    fun `sections and blocks of a note can be extracted`() {
        val note = "# One\ntext 1\n## Sub\ntext 2\n# Two\ntext 3\n\n- a\n- b ^item\n\n> quote\n\n^quote-id"
        assertEquals("# One\ntext 1\n## Sub\ntext 2", extractSection(note, "one"))
        assertEquals("## Sub\ntext 2", extractSection(note, "One#Sub"))
        assertEquals("- b ^item", extractSection(note, "^item"))
        assertEquals("> quote", extractSection(note, "^quote-id"))
        assertNull(extractSection(note, "Missing"))
    }
}
