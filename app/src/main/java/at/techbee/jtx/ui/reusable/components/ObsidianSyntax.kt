/*
 * Copyright (c) Techbee e.U.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v3.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/gpl.html
 */

package at.techbee.jtx.ui.reusable.components

import java.net.URLDecoder
import java.net.URLEncoder

/*
 * Support for Obsidian Flavored Markdown (https://help.obsidian.md/obsidian-flavored-markdown).
 * Everything in this file only prepares text for DISPLAY. The stored description is never changed.
 */

const val WIKILINK_SCHEME = "jtxwiki:"
private const val EMBED_MARKER = "📎 "

// ---------------------------------------------------------------------------------------------
// Hidden content: properties (frontmatter), %% comments %% and ^block-ids
// ---------------------------------------------------------------------------------------------

private val yamlKeyRegex = Regex("""^[^\s#:\-][^:]*:(\s.*)?$""")
private val blockIdLineRegex = Regex("""^[\s>]*\^[A-Za-z0-9-]+\s*$""")
private val trailingBlockIdRegex = Regex("""\s+\^[A-Za-z0-9-]+\s*$""")
private val fenceRegex = Regex("""^[\s>]*(`{3,}|~{3,})(.*)$""")

/** Number of lines at the start of the content that form the properties block, 0 if there is none */
fun frontmatterLineCount(lines: List<String>): Int {
    if (lines.firstOrNull()?.trimEnd() != "---") return 0
    val end = (1 until lines.size).firstOrNull { lines[it].trimEnd() == "---" } ?: return 0
    val body = lines.subList(1, end).filter { it.isNotBlank() }
    if (body.isEmpty()) return end + 1

    // Two horizontal rules around normal text must not be treated as properties
    val isJson = body.first().trimStart().startsWith("{")
    val isYaml = yamlKeyRegex.matches(body.first().trimEnd()) && body.all {
        val line = it.trimEnd()
        yamlKeyRegex.matches(line) || line.startsWith(" ") || line.startsWith("\t")
                || line == "-" || line.startsWith("- ") || line.startsWith("#")
    }
    return if (isJson || isYaml) end + 1 else 0
}

/** Keeps track of fenced code blocks while walking through lines */
private class FenceTracker {
    private var openFence: String? = null

    /** @return true if the line belongs to a fenced code block (including the fence lines) */
    fun consume(line: String): Boolean {
        val match = fenceRegex.matchEntire(line.trimEnd('\r'))
        val open = openFence
        if (open == null) {
            if (match == null) return false
            val fence = match.groupValues[1]
            // ```code``` on a single line is an inline code span, not a fence
            if (fence.startsWith("`") && match.groupValues[2].contains('`')) return false
            openFence = fence
            return true
        }
        if (match != null && match.groupValues[1].startsWith(open) && match.groupValues[2].isBlank())
            openFence = null
        return true
    }
}

/** Ranges of inline code spans within one line */
private fun codeSpanRanges(line: String): List<IntRange> {
    val ranges = mutableListOf<IntRange>()
    var index = 0
    while (index < line.length) {
        if (line[index] != '`') {
            index++
            continue
        }
        var runEnd = index
        while (runEnd < line.length && line[runEnd] == '`') runEnd++
        val runLength = runEnd - index
        var search = runEnd
        var closingEnd = -1
        while (search < line.length) {
            if (line[search] != '`') {
                search++
                continue
            }
            var end = search
            while (end < line.length && line[end] == '`') end++
            if (end - search == runLength) {
                closingEnd = end
                break
            }
            search = end
        }
        if (closingEnd >= 0) {
            ranges.add(index until closingEnd)
            index = closingEnd
        } else {
            index = runEnd
        }
    }
    return ranges
}

/** Position of the next %% that is neither escaped nor part of inline code */
private fun findCommentMarker(line: String, startIndex: Int): Int {
    val code = codeSpanRanges(line)
    var index = line.indexOf("%%", startIndex)
    while (index >= 0) {
        val escaped = index > 0 && line[index - 1] == '\\'
        if (!escaped && code.none { index in it }) return index
        index = line.indexOf("%%", index + 1)
    }
    return -1
}

/**
 * Returns one entry per line of [content]. Lines that must not be shown at all are null, all other
 * lines are returned with comments and block identifiers removed. The list index always equals the
 * line index in the original content, which is needed to toggle checkboxes.
 */
fun obsidianDisplayLines(content: String): List<String?> {
    val lines = content.lines()
    val frontmatter = frontmatterLineCount(lines)
    val fence = FenceTracker()
    var inComment = false

    return lines.mapIndexed { index, original ->
        if (index < frontmatter) return@mapIndexed null

        var line = original
        if (inComment) {
            val end = line.indexOf("%%")
            if (end < 0) return@mapIndexed null
            inComment = false
            line = line.substring(end + 2)
            if (line.isBlank()) return@mapIndexed null
        } else if (fence.consume(line)) {
            return@mapIndexed line
        }

        var changed = line != original
        var searchFrom = 0
        while (true) {
            val start = findCommentMarker(line, searchFrom)
            if (start < 0) break
            val end = line.indexOf("%%", start + 2)
            if (end >= 0) {
                line = line.removeRange(start, end + 2)
                searchFrom = start
                changed = true
            } else if (line.substring(0, start).all { it.isWhitespace() || it == '>' }) {
                // a block comment starts at the beginning of a line and ends at the next %%
                inComment = true
                line = line.substring(0, start)
                changed = true
                break
            } else {
                break
            }
        }
        if (changed && line.all { it.isWhitespace() || it == '>' }) return@mapIndexed null

        if (blockIdLineRegex.matches(line)) return@mapIndexed null
        trailingBlockIdRegex.find(line)?.let { line = line.removeRange(it.range) }
        line
    }
}

// ---------------------------------------------------------------------------------------------
// Wikilinks [[...]] and embeds ![[...]]
// ---------------------------------------------------------------------------------------------

data class WikiLink(
    /** The part before # and |, may contain folders and may be empty for links within the same note */
    val target: String,
    /** Heading or ^block after the first #, without the # */
    val subpath: String? = null,
    /** Display text (or image size for embeds) after the | */
    val alias: String? = null
) {
    /** The name that is compared with the summary of an entry or the filename of an attachment */
    val name: String
        get() = target.substringAfterLast('/').trim().removeSuffix(".md")

    val displayText: String
        get() = when {
            !alias.isNullOrBlank() -> alias
            target.isBlank() -> subpath?.removePrefix("^") ?: ""
            subpath != null -> "${target.removeSuffix(".md")}#$subpath"
            else -> target.removeSuffix(".md")
        }
}

private val wikiLinkRegex = Regex("""(!?)\[\[([^\[\]\r\n]+)]]""")

fun parseWikiLink(inner: String): WikiLink {
    val pipe = inner.indexOf('|')
    // within tables the pipe has to be escaped: [[Note\|Text]]
    val destination = (if (pipe >= 0) inner.substring(0, pipe).removeSuffix("\\") else inner).trim()
    val alias = if (pipe >= 0) inner.substring(pipe + 1).trim() else null
    val hash = destination.indexOf('#')
    return WikiLink(
        target = if (hash >= 0) destination.substring(0, hash).trim() else destination,
        subpath = if (hash >= 0) destination.substring(hash + 1).trim().ifEmpty { null } else null,
        alias = alias?.ifEmpty { null }
    )
}

fun wikiLinkUri(name: String): String =
    WIKILINK_SCHEME + URLEncoder.encode(name, "UTF-8").replace("+", "%20")

/**
 * @return the name of the linked note for wikilinks and for internal links in Markdown format
 * like [text](My%20note.md), null for every other uri
 */
fun wikiLinkNameFromUri(uri: String): String? {
    fun decode(value: String) = try {
        URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    } catch (e: IllegalArgumentException) {
        value
    }

    if (uri.startsWith(WIKILINK_SCHEME))
        return decode(uri.removePrefix(WIKILINK_SCHEME))

    val path = uri.substringBefore('#')
    if (path.contains(':') || !path.endsWith(".md", ignoreCase = true)) return null
    return decode(path).substringAfterLast('/').dropLast(3)
}

/** Applies [transform] to all parts of the line that are not inline code */
private fun transformOutsideCode(line: String, transform: (String) -> String): String {
    val result = StringBuilder()
    var position = 0
    // a wikilink must not start inside a code span
    codeSpanRanges(line).forEach { range ->
        result.append(transform(line.substring(position, range.first)))
        result.append(line.substring(range.first, range.last + 1))
        position = range.last + 1
    }
    result.append(transform(line.substring(position)))
    return result.toString()
}

/**
 * Replaces [[wikilinks]] by their display text. With [clickable] they become Markdown links.
 */
fun replaceWikiLinks(line: String, clickable: Boolean): String = transformOutsideCode(line) { part ->
    wikiLinkRegex.replace(part) { match ->
        if (match.range.first > 0 && part[match.range.first - 1] == '\\') return@replace match.value

        val isEmbed = match.groupValues[1] == "!"
        val link = parseWikiLink(match.groupValues[2])
        // the alias of an embed is its size, not a text
        val text = if (isEmbed) EMBED_MARKER + link.copy(alias = null).displayText else link.displayText
        if (clickable && link.name.isNotEmpty()) "[$text](${wikiLinkUri(link.name)})" else text
    }
}

// ---------------------------------------------------------------------------------------------
// Highlights and inline parts (used where no Markdown renderer is involved, e.g. checkbox lines)
// ---------------------------------------------------------------------------------------------

enum class HighlightColor(val emoji: String, val argb: Long) {
    RED("🔴", 0xFFE5484D),
    ORANGE("🟠", 0xFFF76B15),
    YELLOW("🟡", 0xFFFFD60A),
    GREEN("🟢", 0xFF30A46C),
    BLUE("🔵", 0xFF3E8EF7),
    PURPLE("🟣", 0xFF8E4EC6)
}

sealed interface InlinePart {
    data class Plain(val text: String) : InlinePart
    data class Link(val text: String, val name: String) : InlinePart
    data class Highlight(val parts: List<InlinePart>, val color: HighlightColor?) : InlinePart
}

private val inlineRegex = Regex("""(!?)\[\[([^\[\]\r\n]+)]]|==(?=[^\s=])(.+?)(?<=[^\s=])==""")

/** Splits a single line into plain text, wikilinks and highlights */
fun parseInlineParts(text: String): List<InlinePart> {
    val code = codeSpanRanges(text)
    val parts = mutableListOf<InlinePart>()
    var plainStart = 0
    var searchFrom = 0

    fun addPlain(end: Int) {
        if (end > plainStart) parts.add(InlinePart.Plain(text.substring(plainStart, end)))
    }

    while (searchFrom < text.length) {
        val match = inlineRegex.find(text, searchFrom) ?: break
        if (code.any { match.range.first in it }) {
            searchFrom = match.range.first + 1
            continue
        }
        addPlain(match.range.first)
        val highlighted = match.groups[3]?.value
        if (highlighted != null) {
            val color = HighlightColor.entries.firstOrNull { highlighted.startsWith(it.emoji) }
            val inner = if (color != null) highlighted.removePrefix(color.emoji) else highlighted
            parts.add(InlinePart.Highlight(parseInlineParts(inner), color))
        } else {
            val isEmbed = match.groupValues[1] == "!"
            val link = parseWikiLink(match.groupValues[2])
            val display = if (isEmbed) EMBED_MARKER + link.copy(alias = null).displayText else link.displayText
            parts.add(
                if (link.name.isEmpty()) InlinePart.Plain(display)
                else InlinePart.Link(display, link.name)
            )
        }
        plainStart = match.range.last + 1
        searchFrom = plainStart
    }
    addPlain(text.length)
    return parts
}

/** The text of a line as it is shown to the user, without any wikilink or highlight syntax */
fun inlinePlainText(text: String): String {
    fun join(parts: List<InlinePart>): String = parts.joinToString("") {
        when (it) {
            is InlinePart.Plain -> it.text
            is InlinePart.Link -> it.text
            is InlinePart.Highlight -> join(it.parts)
        }
    }
    return join(parseInlineParts(text))
}

// ---------------------------------------------------------------------------------------------
// Callouts
// ---------------------------------------------------------------------------------------------

/** All callout types of Obsidian with their aliases, unknown types are shown as note */
enum class CalloutType(val icon: String, val identifiers: List<String>) {
    NOTE("📝", listOf("note")),
    ABSTRACT("📋", listOf("abstract", "summary", "tldr")),
    INFO("ℹ️", listOf("info")),
    TODO("☑️", listOf("todo")),
    TIP("💡", listOf("tip", "hint", "important")),
    SUCCESS("✅", listOf("success", "check", "done")),
    QUESTION("❓", listOf("question", "help", "faq")),
    WARNING("⚠️", listOf("warning", "caution", "attention")),
    FAILURE("❌", listOf("failure", "fail", "missing")),
    DANGER("⚡", listOf("danger", "error")),
    BUG("🐞", listOf("bug")),
    EXAMPLE("🔖", listOf("example")),
    QUOTE("💬", listOf("quote", "cite"));

    companion object {
        fun from(identifier: String): CalloutType =
            entries.firstOrNull { identifier.trim().lowercase() in it.identifiers } ?: NOTE
    }
}

data class CalloutHeader(
    val type: CalloutType,
    val title: String,
    val foldable: Boolean,
    val initiallyExpanded: Boolean
)

private val calloutRegex = Regex("""^ {0,3}>\s?\[!([^\[\]]+)]([+-]?)(.*?)\r?$""")
private val quoteRegex = Regex("""^ {0,3}>.*$""", RegexOption.DOT_MATCHES_ALL)
private val quotePrefixRegex = Regex("""^ {0,3}> ?""")

fun parseCalloutHeader(line: String): CalloutHeader? {
    val match = calloutRegex.matchEntire(line) ?: return null
    val identifier = match.groupValues[1].trim()
    val fold = match.groupValues[2]
    val title = match.groupValues[3].trim().ifEmpty {
        identifier.lowercase().replaceFirstChar { it.uppercase() }
    }
    return CalloutHeader(
        type = CalloutType.from(identifier),
        title = title,
        foldable = fold.isNotEmpty(),
        initiallyExpanded = fold != "-"
    )
}

// ---------------------------------------------------------------------------------------------
// Blocks
// ---------------------------------------------------------------------------------------------

sealed interface ObsidianBlock {
    data class Text(val markdown: String) : ObsidianBlock
    data class Callout(val header: CalloutHeader, val body: String) : ObsidianBlock
    data class Embed(val link: WikiLink) : ObsidianBlock
}

private val embedLineRegex = Regex("""^ {0,3}!\[\[([^\[\]\r\n]+)]]\s*$""")

/** Splits Markdown into callouts, embeds that stand on their own line, and normal Markdown */
fun parseObsidianBlocks(markdown: String): List<ObsidianBlock> {
    val lines = markdown.lines()
    val blocks = mutableListOf<ObsidianBlock>()
    val text = mutableListOf<String>()
    val fence = FenceTracker()

    fun flushText() {
        if (text.any { it.isNotBlank() })
            blocks.add(ObsidianBlock.Text(text.joinToString("\n")))
        text.clear()
    }

    var index = 0
    while (index < lines.size) {
        val line = lines[index]
        if (fence.consume(line)) {
            text.add(line)
            index++
            continue
        }

        val callout = parseCalloutHeader(line)
        // only the first line of a blockquote can start a callout
        if (callout != null && (index == 0 || !quoteRegex.matches(lines[index - 1]))) {
            flushText()
            val body = mutableListOf<String>()
            index++
            while (index < lines.size && quoteRegex.matches(lines[index])) {
                body.add(lines[index].replaceFirst(quotePrefixRegex, ""))
                index++
            }
            blocks.add(ObsidianBlock.Callout(callout, body.joinToString("\n")))
            continue
        }

        val embed = embedLineRegex.matchEntire(line)
        if (embed != null) {
            flushText()
            blocks.add(ObsidianBlock.Embed(parseWikiLink(embed.groupValues[1])))
        } else {
            text.add(replaceWikiLinks(line, clickable = true))
        }
        index++
    }
    flushText()
    return blocks
}

/**
 * Simplified Markdown for the previews in the lists: nothing is clickable or foldable there,
 * so that a tap always opens the entry.
 */
fun obsidianPreviewMarkdown(content: String): String {
    val fence = FenceTracker()
    val result = mutableListOf<String>()
    // quote depth of the collapsed callout whose content is currently skipped, 0 if there is none
    var collapsedDepth = 0
    obsidianDisplayLines(content).filterNotNull().forEach { line ->
        if (collapsedDepth > 0 && quoteDepth(line) >= collapsedDepth) return@forEach
        collapsedDepth = 0

        if (fence.consume(line)) {
            result.add(line)
            return@forEach
        }

        // remove the quote markers of outer levels to find nested callouts
        var outer = ""
        var rest = line
        while (parseCalloutHeader(rest) == null && quoteDepth(rest) > 1) {
            rest = rest.replaceFirst(quotePrefixRegex, "")
            outer += "> "
        }
        val callout = parseCalloutHeader(rest)
        if (callout != null) {
            // the two spaces at the end are a line break between title and content
            result.add("$outer> **${callout.type.icon} ${replaceWikiLinks(callout.title, clickable = false)}**  ")
            if (!callout.initiallyExpanded) collapsedDepth = quoteDepth(line)
        } else {
            result.add(replaceWikiLinks(line, clickable = false))
        }
    }
    return result.joinToString("\n").trim()
}

private fun quoteDepth(line: String): Int =
    line.takeWhile { it == '>' || it == ' ' }.count { it == '>' }

// ---------------------------------------------------------------------------------------------
// Embedded notes
// ---------------------------------------------------------------------------------------------

private val headingRegex = Regex("""^(#{1,6})\s+(.*?)\s*#*\s*$""")

/**
 * The part of a note that is referenced by [[Note#Heading]] or [[Note#^block]]
 * @return null if the heading or block does not exist
 */
fun extractSection(content: String, subpath: String): String? {
    val lines = content.lines()

    if (subpath.startsWith("^")) {
        val id = Regex("""(^|\s)${Regex.escape(subpath)}\s*$""")
        val found = lines.indexOfFirst { id.containsMatchIn(it) }
        if (found < 0) return null

        if (lines[found].trim() == subpath) {
            // identifier on its own line: it belongs to the block above
            var end = found - 1
            while (end >= 0 && lines[end].isBlank()) end--
            if (end < 0) return null
            var start = end
            while (start > 0 && lines[start - 1].isNotBlank()) start--
            return lines.subList(start, end + 1).joinToString("\n")
        }
        if (lines[found].trimStart().matches(Regex("""^([-*+]|\d+[.)])\s.*"""))) return lines[found].trimStart()
        var start = found
        while (start > 0 && lines[start - 1].isNotBlank()) start--
        return lines.subList(start, found + 1).joinToString("\n")
    }

    // for [[Note#Heading#Subheading]] the last heading counts
    val wanted = subpath.substringAfterLast('#').trim()
    val start = lines.indexOfFirst { headingRegex.matchEntire(it)?.groupValues?.get(2).equals(wanted, ignoreCase = true) }
    if (start < 0) return null
    val level = headingRegex.matchEntire(lines[start])!!.groupValues[1].length
    var end = start + 1
    while (end < lines.size) {
        val heading = headingRegex.matchEntire(lines[end])
        if (heading != null && heading.groupValues[1].length <= level) break
        end++
    }
    return lines.subList(start, end).joinToString("\n")
}
