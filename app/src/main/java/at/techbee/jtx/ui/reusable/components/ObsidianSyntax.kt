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
import java.text.Collator
import java.util.Locale

/*
 * Support for Obsidian Flavored Markdown (https://help.obsidian.md/obsidian-flavored-markdown).
 * Everything in this file only prepares text for DISPLAY. The stored description is never changed,
 * except by [updateCheckboxState], which toggles a single checkbox.
 */

const val WIKILINK_SCHEME = "jtxwiki:"
const val TAG_SCHEME = "jtxtag:"
const val ANCHOR_SCHEME = "jtxanchor:"
const val FILE_IMAGE_SCHEME = "jtxfile:"

/** Anchor of the list of footnotes at the end of a note */
const val FOOTNOTES_ANCHOR = "fn"

val imageExtensions = setOf("avif", "bmp", "gif", "jpg", "jpeg", "png", "svg", "webp")
val fileExtensions = imageExtensions + setOf(
    "flac", "m4a", "mp3", "ogg", "wav", "webm", "3gp", "mkv", "mov", "mp4", "ogv", "pdf", "canvas",
    "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "csv", "zip"
)

private fun encode(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

private fun decode(value: String) = try {
    URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
} catch (e: IllegalArgumentException) {
    value
}

// ---------------------------------------------------------------------------------------------
// Hidden content: properties (frontmatter), %% comments %% and ^block-ids
// ---------------------------------------------------------------------------------------------

private val yamlKeyRegex = Regex("""^[^\s#:\-][^:]*:(\s.*)?$""")
private val blockIdLineRegex = Regex("""^[\s>]*\^([A-Za-z0-9-]+)\s*$""")
private val trailingBlockIdRegex = Regex("""\s+\^([A-Za-z0-9-]+)\s*$""")
private val fenceRegex = Regex("""^[\s>]*(`{3,}|~{3,})(.*)$""")

private val invisibleCharacters = setOf(0xFEFF, 0x200B, 0x200C, 0x200D, 0x2060).map { Char(it) }.toSet()

/** Number of lines at the start of the content that form the properties block, 0 if there is none */
fun frontmatterLineCount(lines: List<String>): Int {
    // Obsidian needs --- in the very first line. Notes that were copied or synchronized may start
    // with empty lines or invisible characters like a byte order mark, these are accepted as well.
    fun clean(line: String) = line.trim { it.isWhitespace() || it in invisibleCharacters }
    val first = lines.indexOfFirst { clean(it).isNotEmpty() }
    if (first < 0 || clean(lines[first]) != "---") return 0
    val end = (first + 1 until lines.size).firstOrNull { clean(lines[it]) == "---" || clean(lines[it]) == "..." } ?: return 0
    val body = lines.subList(first + 1, end).filter { it.isNotBlank() }
    if (body.isEmpty()) return end + 1

    // Two horizontal rules around normal text must not be treated as properties
    val isJson = body.first().trimStart().startsWith("{")
    val isYaml = yamlKeyRegex.matches(body.first().trimEnd()) && body.all {
        val line = it.trimEnd()
        // indented lines belong to the key above, also with non-breaking spaces from copying
        yamlKeyRegex.matches(line) || line.first().isWhitespace()
                || line == "-" || line.startsWith("- ") || line.startsWith("#")
    }
    return if (isJson || isYaml) end + 1 else 0
}

/** Keeps track of fenced code blocks while walking through lines */
private class FenceTracker {
    private var openFence: String? = null
    private var openPrefix = ""

    /** true within a fenced code block */
    val isOpen: Boolean get() = openFence != null

    /** The language of the open code block, e.g. dataview, null if there is none */
    var language: String? = null
        private set

    /** The line that closes the open code block, including quote markers */
    val closingLine: String? get() = openFence?.let { openPrefix + it }

    /** @return true if the line belongs to a fenced code block (including the fence lines) */
    fun consume(line: String): Boolean {
        val text = line.trimEnd('\r')
        val match = fenceRegex.matchEntire(text)
        val open = openFence
        if (open == null) {
            if (match == null) return false
            val fence = match.groupValues[1]
            // ```code``` on a single line is an inline code span, not a fence
            if (fence.startsWith("`") && match.groupValues[2].contains('`')) return false
            openFence = fence
            openPrefix = text.substring(0, match.groups[1]!!.range.first)
            language = match.groupValues[2].trim().substringBefore(' ').lowercase().ifEmpty { null }
            return true
        }
        if (match != null && match.groupValues[1].startsWith(open) && match.groupValues[2].isBlank()) {
            openFence = null
            language = null
        }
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

/**
 * A line of a note as it is shown.
 * @param index the line in the stored description, -1 for lines that are not stored like that
 * @param anchor the key of a block identifier that refers to this line, see [anchorKey]
 */
data class SourceLine(val index: Int, val text: String, val anchor: String? = null)

/** The shown lines of a description, with their position in the stored text and block identifiers */
fun obsidianSourceLines(content: String): List<SourceLine> {
    val lines = content.lines()
    val anchors = mutableMapOf<Int, String>()
    val frontmatter = frontmatterLineCount(lines)
    val fence = FenceTracker()
    lines.forEachIndexed { index, line ->
        if (index < frontmatter || fence.consume(line)) return@forEachIndexed
        val own = blockIdLineRegex.matchEntire(line)
        if (own != null) {
            // an identifier on its own line belongs to the block above
            var target = index - 1
            while (target >= 0 && lines[target].isBlank()) target--
            if (target >= 0) anchors[target] = anchorKey("^" + own.groupValues[1])
        } else {
            trailingBlockIdRegex.find(line)?.let { anchors[index] = anchorKey("^" + it.groupValues[1]) }
        }
    }
    return obsidianDisplayLines(content).mapIndexedNotNull { index, line ->
        line?.let { SourceLine(index, it, anchors[index]) }
    }
}

/** A link that scrolls to the heading or block with the [anchorKey] */
fun anchorUri(key: String): String = ANCHOR_SCHEME + encode(key)

/** @return the [anchorKey] of an [anchorUri], null for other uris */
fun anchorFromUri(uri: String): String? = if (uri.startsWith(ANCHOR_SCHEME)) decode(uri.removePrefix(ANCHOR_SCHEME)) else null

/** @return the tag of a #tag link, null for other uris */
fun tagFromUri(uri: String): String? = if (uri.startsWith(TAG_SCHEME)) decode(uri.removePrefix(TAG_SCHEME)) else null

/** Lines that are only shown, e.g. the content of an embedded note */
fun String.toGeneratedLines(): List<SourceLine> = lines().map { SourceLine(-1, it) }

/** The key under which a heading or block can be found, for [[#Heading]] and [[#^block]] */
fun anchorKey(subpath: String): String =
    if (subpath.trim().startsWith("^")) subpath.trim().lowercase()
    else "#" + subpath.substringAfterLast('#').trim().lowercase()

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

    /** The file extension in lower case, empty for notes */
    val extension: String
        get() = name.substringAfterLast('.', "").lowercase()

    val isFile: Boolean
        get() = extension in fileExtensions

    val displayText: String
        get() {
            val section = subpath?.split('#')?.joinToString(" > ") { it.trim() }
            return when {
                !alias.isNullOrBlank() -> alias
                target.isBlank() -> section?.removePrefix("^") ?: ""
                section != null -> "${target.removeSuffix(".md")} > $section"
                else -> target.removeSuffix(".md")
            }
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

fun wikiLinkUri(name: String, subpath: String? = null): String =
    WIKILINK_SCHEME + encode(name) + (subpath?.let { "#" + encode(it) } ?: "")

/**
 * @return the linked note for wikilinks and for internal links in Markdown format
 * like [text](My%20note.md#Heading), null for every other uri
 */
fun wikiLinkFromUri(uri: String): WikiLink? {
    if (uri.startsWith(WIKILINK_SCHEME)) {
        val value = uri.removePrefix(WIKILINK_SCHEME)
        val subpath = value.substringAfter('#', "").ifEmpty { null }
        return WikiLink(decode(value.substringBefore('#')), subpath?.let { decode(it) })
    }

    val path = uri.substringBefore('#')
    if (path.contains(':') || !path.endsWith(".md", ignoreCase = true)) return null
    val subpath = uri.substringAfter('#', "").ifEmpty { null }
    return WikiLink(decode(path).substringAfterLast('/').dropLast(3), subpath?.let { decode(it) })
}

/** @return the name of the linked note, see [wikiLinkFromUri] */
fun wikiLinkNameFromUri(uri: String): String? = wikiLinkFromUri(uri)?.name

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

private val htmlTagRegex = Regex("""<[^<>]*>""")

/** Applies [transform] to all parts of the text that are not HTML tags like <span style="..."> */
private fun transformOutsideHtmlTags(text: String, transform: (String) -> String): String {
    val result = StringBuilder()
    var position = 0
    htmlTagRegex.findAll(text).forEach { tag ->
        result.append(transform(text.substring(position, tag.range.first)))
        result.append(tag.value)
        position = tag.range.last + 1
    }
    result.append(transform(text.substring(position)))
    return result.toString()
}

/**
 * Replaces [[wikilinks]] by their display text. With [clickable] they become Markdown links and
 * embedded images become images.
 */
fun replaceWikiLinks(line: String, clickable: Boolean): String = transformOutsideCode(line) { part ->
    replaceWikiLinksInPart(part, clickable)
}

private fun replaceWikiLinksInPart(part: String, clickable: Boolean): String =
    wikiLinkRegex.replace(part) { match ->
        if (match.range.first > 0 && part[match.range.first - 1] == '\\') return@replace match.value

        val isEmbed = match.groupValues[1] == "!"
        val link = parseWikiLink(match.groupValues[2])
        if (isEmbed && clickable && link.extension in imageExtensions)
            return@replace "![${link.name}](${fileImageUri(link.name, link.alias)})"

        // the alias of an embed is its size, not a text
        val text = (if (isEmbed) link.copy(alias = null) else link).displayText
        if (clickable && (link.name.isNotEmpty() || link.subpath != null))
            "[$text](${wikiLinkUri(link.name, link.subpath)})"
        else
            text
    }

// ---------------------------------------------------------------------------------------------
// Images that are attachments: ![[image.png|300]] and ![alt|300](image.png)
// ---------------------------------------------------------------------------------------------

data class ImageSize(val width: Int?, val height: Int?)

private val imageSizeRegex = Regex("""^\s*(\d+)?\s*(?:x\s*(\d+))?\s*$""")

/** The size of ![[image.png|300]] or ![[image.png|300x200]], null if the text is no size */
fun parseImageSize(text: String?): ImageSize? {
    val match = text?.let { imageSizeRegex.matchEntire(it) } ?: return null
    val size = ImageSize(match.groups[1]?.value?.toIntOrNull(), match.groups[2]?.value?.toIntOrNull())
    return if (size.width == null && size.height == null) null else size
}

/** An image that the image transformer loads from the attachments */
fun fileImageUri(filename: String, size: String?): String {
    val parsed = parseImageSize(size)
    return FILE_IMAGE_SCHEME + (parsed?.width ?: "") + "x" + (parsed?.height ?: "") + "/" + encode(filename)
}

private val fileImageUriRegex = Regex("""^${FILE_IMAGE_SCHEME}(\d*)x(\d*)/(.+)$""")

/** @return the filename and the size of a [fileImageUri], null for other uris */
fun parseFileImageUri(uri: String): Pair<String, ImageSize?>? {
    val match = fileImageUriRegex.matchEntire(uri) ?: return null
    val size = ImageSize(match.groupValues[1].toIntOrNull(), match.groupValues[2].toIntOrNull())
    return decode(match.groupValues[3]) to size.takeIf { it.width != null || it.height != null }
}

private val markdownImageRegex = Regex("""!\[([^\[\]]*)]\((<[^<>]+>|[^()\s]+)\)""")

/** The filename of an image destination that is not a url, e.g. "Folder/My%20image.png" */
private fun localImageFilename(destination: String): String? {
    val path = destination.removePrefix("<").removeSuffix(">").trim()
    if (path.isEmpty() || path.contains(':')) return null
    return decode(path).substringAfterLast('/').trim().ifEmpty { null }
}

/** ![alt|300](image.png) on its own line as an embed */
private fun localImageEmbed(line: String): WikiLink? {
    val match = markdownImageRegex.matchEntire(line.trim()) ?: return null
    val filename = localImageFilename(match.groupValues[2]) ?: return null
    return WikiLink(filename, alias = match.groupValues[1].substringAfter('|', "").ifEmpty { null })
}

private fun replaceLocalImages(part: String): String = markdownImageRegex.replace(part) { match ->
    val filename = localImageFilename(match.groupValues[2]) ?: return@replace match.value
    val alt = match.groupValues[1]
    "![${alt.substringBefore('|')}](${fileImageUri(filename, alt.substringAfter('|', ""))})"
}

// ---------------------------------------------------------------------------------------------
// Tags and HTML entities
// ---------------------------------------------------------------------------------------------

private val tagRegex = Regex("""(?<![^\s(])#([\p{L}\p{N}\p{So}_/-]+)""")

/** #tags become links, a tag needs at least one character that is not a digit */
private fun replaceTags(part: String): String = transformOutsideHtmlTags(part) { text ->
    tagRegex.replace(text) { match ->
        val tag = match.groupValues[1].trimEnd('/', '-')
        if (tag.isEmpty() || tag.all { it.isDigit() || it == '/' || it == '-' }) return@replace match.value
        "[#$tag](${TAG_SCHEME}${encode(tag)})" + match.groupValues[1].substring(tag.length)
    }
}

private val entityRegex = Regex("""&(#\d{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});""")
private val namedEntities = mapOf(
    "nbsp" to " ", "amp" to "&", "lt" to "\\<", "gt" to "\\>", "quot" to "\"", "apos" to "'",
    "copy" to "©", "reg" to "®", "trade" to "™", "hellip" to "…", "mdash" to "—", "ndash" to "–",
    "euro" to "€", "deg" to "°", "times" to "×", "middot" to "·", "laquo" to "«", "raquo" to "»",
    "bdquo" to "„", "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’", "shy" to "­",
    "ensp" to " ", "emsp" to " ", "thinsp" to " "
)

/** &nbsp; and other HTML entities are shown as the character they stand for */
fun decodeHtmlEntities(text: String, markdown: Boolean = true): String = entityRegex.replace(text) { match ->
    val name = match.groupValues[1]
    val codePoint = when {
        name.startsWith("#x") || name.startsWith("#X") -> name.substring(2).toIntOrNull(16)
        name.startsWith("#") -> name.substring(1).toIntOrNull()
        else -> null
    }
    val decoded = when {
        codePoint != null && Character.isValidCodePoint(codePoint) && codePoint != 0 ->
            String(Character.toChars(codePoint)).let { if (it in setOf("<", ">", "*", "_", "`", "#", "[", "]")) "\\$it" else it }

        else -> namedEntities[name] ?: match.value
    }
    // characters with a meaning in Markdown are escaped above, plain text does not need that
    if (markdown || decoded.length != 2 || decoded[0] != '\\') decoded else decoded.substring(1)
}

/** All replacements within a line of Markdown text that is rendered with the Markdown library */
fun obsidianInlineMarkdown(line: String): String = transformOutsideCode(line) { part ->
    replaceTags(decodeHtmlEntities(replaceLocalImages(replaceWikiLinksInPart(replaceInlineMath(part), clickable = true))))
}

// ---------------------------------------------------------------------------------------------
// Math
// ---------------------------------------------------------------------------------------------

/** The HTML tag that stands for an inline formula in the Markdown given to the library */
const val MATH_TAG = "jtxmath"

private val inlineDisplayMathRegex = Regex("""(?<!\\)\$\$(.+?)(?<!\\)\$\$""")

/**
 * $formula$ like in Obsidian: no space after the opening and before the closing dollar sign and
 * no digit after the closing one, so that "5 $ and 10 $" stays text. Unlike Obsidian, the opening
 * dollar sign must not follow a letter or digit, so that "5$, 10$" stays text as well.
 */
private val inlineMathRegex = Regex("""(?<![\\$\w])\$(?=[^\s$])((?:\\.|[^$\\])+?)(?<!\s)\$(?!\d)""")
private val mathTagRegex = Regex("""<$MATH_TAG v="([^"]*)"/>""")

/** Formulas become an HTML tag, the Markdown parser would otherwise change their content */
private fun replaceInlineMath(part: String): String {
    if (!part.contains('$')) return part
    val withDisplay = inlineDisplayMathRegex.replace(part) { mathTag(it.groupValues[1].trim()) }
    return inlineMathRegex.replace(withDisplay) { mathTag(it.groupValues[1]) }
}

private fun mathTag(latex: String) = "<$MATH_TAG v=\"${encode(latex)}\"/>"

/** The formula of a tag created for an inline formula */
fun mathFromTagValue(value: String): String = decode(value)

/** The formulas of the inline math tags in [markdown] */
fun inlineMathFormulas(markdown: String): Set<String> =
    if (!markdown.contains(MATH_TAG)) emptySet()
    else mathTagRegex.findAll(markdown).map { mathFromTagValue(it.groupValues[1]) }.toSet()

// ---------------------------------------------------------------------------------------------
// Highlights and inline parts (used where no Markdown renderer is involved)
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
            val display = (if (isEmbed) link.copy(alias = null) else link).displayText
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
enum class CalloutType(val identifiers: List<String>) {
    NOTE(listOf("note")),
    ABSTRACT(listOf("abstract", "summary", "tldr")),
    INFO(listOf("info")),
    TODO(listOf("todo")),
    TIP(listOf("tip", "hint", "important")),
    SUCCESS(listOf("success", "check", "done")),
    QUESTION(listOf("question", "help", "faq")),
    WARNING(listOf("warning", "caution", "attention")),
    FAILURE(listOf("failure", "fail", "missing")),
    DANGER(listOf("danger", "error")),
    BUG(listOf("bug")),
    EXAMPLE(listOf("example")),
    QUOTE(listOf("quote", "cite"));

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
// Tasks
// ---------------------------------------------------------------------------------------------

private val taskRegex = Regex("""^(\s*)([-*+]|\d{1,9}[.)])\s+\[(.)](?:\s+(.*?))?\s*$""")
private val taskStatusRegex = Regex("""^([\s>]*(?:[-*+]|\d{1,9}[.)])\s+\[)(.)(].*)$""")

/** Statuses that count as finished: done, cancelled and moved */
private val finishedStatuses = setOf('x', 'X', '-', '>')

/**
 * Sets the checkbox in the line [lineIndex] of the stored text to done or open. Only the character
 * between the brackets is changed, everything else stays as it is.
 */
fun toggleTaskStatus(originalContent: String, lineIndex: Int, done: Boolean): String {
    val lines = originalContent.split("\n").toMutableList()
    if (lineIndex !in lines.indices) return originalContent
    val match = taskStatusRegex.matchEntire(lines[lineIndex].removeSuffix("\r")) ?: return originalContent
    val lineEnd = if (lines[lineIndex].endsWith("\r")) "\r" else ""
    lines[lineIndex] = match.groupValues[1] + (if (done) "x" else " ") + match.groupValues[3] + lineEnd
    return lines.joinToString("\n")
}

/** Puts unfinished tasks first and sorts alphabetically, subtasks stay below their parent */
fun arrangeTasks(tasks: List<ObsidianBlock.Task>, locale: Locale = Locale.getDefault()): List<ObsidianBlock.Task> {
    val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
    val comparator = compareBy<TaskNode> { it.task.isFinished }
        .thenComparator { first, second -> collator.compare(inlinePlainText(first.task.text), inlinePlainText(second.task.text)) }

    // build the tree from the indentation
    val roots = mutableListOf<TaskNode>()
    val stack = ArrayDeque<TaskNode>()
    tasks.forEach { task ->
        while (stack.isNotEmpty() && stack.last().task.indent >= task.indent) stack.removeLast()
        val node = TaskNode(task)
        (stack.lastOrNull()?.children ?: roots).add(node)
        stack.addLast(node)
    }

    val result = mutableListOf<ObsidianBlock.Task>()
    fun add(nodes: List<TaskNode>, depth: Int) {
        nodes.sortedWith(comparator).forEach {
            result.add(it.task.copy(depth = depth))
            add(it.children, depth + 1)
        }
    }
    add(roots, 0)
    return result
}

private class TaskNode(val task: ObsidianBlock.Task, val children: MutableList<TaskNode> = mutableListOf())

// ---------------------------------------------------------------------------------------------
// Footnotes
// ---------------------------------------------------------------------------------------------

private val footnoteDefinitionRegex = Regex("""^\[\^([^\]\s]+)]:\s?(.*)$""")
private val footnoteReferenceRegex = Regex("""\[\^([^\]\s]+)](?!:)|\^\[([^\[\]]+)]""")
private const val SUPERSCRIPT_DIGITS = "⁰¹²³⁴⁵⁶⁷⁸⁹"

private fun superscript(number: Int) = number.toString().map { SUPERSCRIPT_DIGITS[it - '0'] }.joinToString("")

/**
 * Footnotes [^1] and ^[inline notes] become superscript numbers that link to a list at the end.
 * The definitions [^1]: text are removed from where they are written.
 */
fun resolveFootnotes(lines: List<SourceLine>): List<SourceLine> {
    val definitions = mutableMapOf<String, MutableList<String>>()
    val body = mutableListOf<SourceLine>()
    val definitionFence = FenceTracker()
    var current: String? = null
    lines.forEach { line ->
        if (definitionFence.consume(line.text)) {
            current = null
            body.add(line)
            return@forEach
        }
        val definition = footnoteDefinitionRegex.matchEntire(line.text)
        val open = current
        when {
            definition != null -> {
                current = definition.groupValues[1]
                definitions[definition.groupValues[1]] = mutableListOf(definition.groupValues[2].trim())
            }
            open != null && line.text.isNotBlank() && (line.text.startsWith("  ") || line.text.startsWith("\t")) ->
                definitions[open]?.add(line.text.trim())

            else -> {
                current = null
                body.add(line)
            }
        }
    }
    if (definitions.isEmpty() && body.none { it.text.contains("^[") }) return lines

    val numbers = mutableMapOf<String, Int>()
    val notes = mutableListOf<List<String>>()
    val fence = FenceTracker()
    val result = body.map { line ->
        if (fence.consume(line.text)) return@map line
        val replaced = transformOutsideCode(line.text) { part ->
            footnoteReferenceRegex.replace(part) { match ->
                val id = match.groups[1]?.value
                val number = if (id != null) {
                    val text = definitions[id] ?: return@replace match.value
                    numbers.getOrPut(id) { notes.add(text); notes.size }
                } else {
                    notes.add(listOf(match.groupValues[2].trim()))
                    notes.size
                }
                "[${superscript(number)}](${anchorUri(anchorKey("^$FOOTNOTES_ANCHOR"))})"
            }
        }
        if (replaced == line.text) line else line.copy(text = replaced)
    }
    if (notes.isEmpty()) return result

    val list = notes.flatMapIndexed { index, note ->
        val prefix = "${index + 1}. "
        note.mapIndexed { row, text ->
            SourceLine(-1, (if (row == 0) prefix else " ".repeat(prefix.length)) + text + if (row < note.lastIndex) "  " else "")
        }
    }
    return result + SourceLine(-1, "") + SourceLine(-1, "---", anchorKey("^$FOOTNOTES_ANCHOR")) + list
}

// ---------------------------------------------------------------------------------------------
// HTML blocks
// ---------------------------------------------------------------------------------------------

private val htmlBlockStartRegex = Regex(
    """^ {0,3}<(details|div|table|p|center|section|article|figure|iframe|blockquote|ul|ol|dl|pre|h[1-6]|video|audio)(\s|>|/>|$)""",
    RegexOption.IGNORE_CASE
)
private val srcRegex = Regex("""\ssrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
private val summaryRegex = Regex("""<summary[^>]*>(.*?)</summary>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val tableRowRegex = Regex("""<tr[^>]*>(.*?)</tr>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val tableCellRegex = Regex("""<t([hd])[^>]*>(.*?)</t[hd]>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val blockTagRegex = Regex(
    """</?(div|p|center|section|article|figure|figcaption|blockquote|ul|ol|li|dl|dt|dd|pre|h[1-6]|table|thead|tbody|tr|td|th|details|summary|iframe|video|audio|source)\b[^>]*>""",
    RegexOption.IGNORE_CASE
)
private val lineBreakTagRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
private val markdownSpecialRegex = Regex("""([\\`*_~=\[\]#|$])""")

/** Markdown is not rendered within HTML, therefore all Markdown characters are escaped */
private fun escapeMarkdown(text: String) = transformOutsideHtmlTags(text) { markdownSpecialRegex.replace(it, "\\\\$1") }

/** The text of HTML with block elements as paragraphs, inline elements like <b> are kept */
fun htmlToMarkdown(html: String): String = html
    .replace(lineBreakTagRegex, "\u0000")
    .replace(blockTagRegex, "\n\n")
    .split(Regex("""\n\s*\n"""))
    .map { paragraph -> paragraph.split('\n').joinToString(" ") { it.trim() }.trim() }
    .filter { it.isNotEmpty() }
    .joinToString("\n\n") { paragraph ->
        escapeMarkdown(paragraph)
            .replace("\u0000", "  \n")
            .replace(Regex("""^([-+>]|\d+\.)(\s)""")) { "\\${it.value}" }
    }

/** A <table> as a Markdown table */
fun htmlTableToMarkdown(html: String): String? {
    val rows = tableRowRegex.findAll(html).map { row ->
        tableCellRegex.findAll(row.groupValues[1]).map { cell ->
            escapeMarkdown(cell.groupValues[2].replace(blockTagRegex, " ").replace(lineBreakTagRegex, " ").trim())
                .replace("\n", " ")
        }.toList()
    }.filter { it.isNotEmpty() }.toList()
    if (rows.isEmpty()) return null
    val columns = rows.maxOf { it.size }
    fun row(cells: List<String>) = "| " + (0 until columns).joinToString(" | ") { cells.getOrElse(it) { "" } } + " |"
    return (listOf(row(rows.first()), row(List(columns) { "---" })) + rows.drop(1).map { row(it) }).joinToString("\n")
}

private fun convertHtmlBlock(html: String): List<ObsidianBlock> {
    val tag = htmlBlockStartRegex.find(html)?.groupValues?.get(1)?.lowercase()
    return when (tag) {
        "iframe", "video", "audio" -> srcRegex.find(html)?.let { listOf(ObsidianBlock.WebEmbed(it.groupValues[1])) }
            ?: emptyList()

        "details" -> {
            val summary = summaryRegex.find(html)
            val title = summary?.groupValues?.get(1)?.let { htmlToMarkdown(it).replace("\n", " ") } ?: "Details"
            val content = summary?.let { html.removeRange(it.range) } ?: html
            val open = Regex("""<details[^>]*\sopen""", RegexOption.IGNORE_CASE).containsMatchIn(html)
            listOf(ObsidianBlock.Details(title, htmlToMarkdown(content).toGeneratedLines(), open))
        }

        "table" -> listOf(ObsidianBlock.Text(htmlTableToMarkdown(html) ?: htmlToMarkdown(html)))
        else -> htmlToMarkdown(html).takeIf { it.isNotBlank() }?.let { listOf(ObsidianBlock.Text(it)) } ?: emptyList()
    }
}

// ---------------------------------------------------------------------------------------------
// Web pages
// ---------------------------------------------------------------------------------------------

private val youTubeIdRegex = Regex(
    """^https?://(?:www\.|m\.)?(?:youtube\.com/(?:watch\?(?:.*&)?v=|embed/|shorts/|live/)|youtu\.be/)([A-Za-z0-9_-]{6,})"""
)
private val tweetRegex = Regex("""^https?://(?:www\.|mobile\.)?(?:twitter\.com|x\.com)/[^/]+/status/\d+""")
private val webEmbedLineRegex = Regex("""^\s*!\[[^\[\]]*]\((https?://[^()\s]+)\)\s*$""")

/** The id of a YouTube video, null for other urls */
fun youTubeVideoId(url: String): String? = youTubeIdRegex.find(url)?.groupValues?.get(1)

private fun isWebEmbed(url: String) = youTubeVideoId(url) != null || tweetRegex.containsMatchIn(url)

// ---------------------------------------------------------------------------------------------
// Blocks
// ---------------------------------------------------------------------------------------------

sealed interface ObsidianBlock {
    /** Markdown rendered by the library, [anchors] are the headings and blocks it starts with */
    data class Text(val markdown: String, val anchors: List<String> = emptyList()) : ObsidianBlock
    data class Callout(val header: CalloutHeader, val body: List<SourceLine>) : ObsidianBlock {
        val bodyText: String get() = body.joinToString("\n") { it.text }
    }
    data class Quote(val body: List<SourceLine>) : ObsidianBlock
    data class Embed(val link: WikiLink) : ObsidianBlock
    data class WebEmbed(val url: String) : ObsidianBlock
    data class Details(val summary: String, val body: List<SourceLine>, val open: Boolean) : ObsidianBlock

    /** A $$ formula $$ that is shown centered on its own */
    data class Math(val latex: String) : ObsidianBlock

    /** A ```mermaid code block */
    data class Mermaid(val code: String) : ObsidianBlock

    /**
     * A line with a checkbox
     * @param index the line in the stored text, -1 if it cannot be changed
     * @param indent the number of spaces before the list marker
     * @param depth the level within the list of tasks, set by [arrangeTasks]
     */
    data class Task(val index: Int, val indent: Int, val status: Char, val text: String, val depth: Int = 0) : ObsidianBlock {
        val isFinished: Boolean get() = status in finishedStatuses
    }
}

private val blockStartRegex = Regex("""^\s{0,3}([-*+]\s|\d+[.)]\s|#{1,6}\s|>|\||`{3,}|~{3,}|<)""")

/**
 * Joins Markdown lines like Obsidian shows them: every line break within a paragraph is shown
 * (the setting "strict line breaks" is off by default), while Markdown needs two spaces at the end
 * of the line for that. Lines in code blocks, headings, tables and lines before a new block stay
 * unchanged.
 */
fun joinWithLineBreaks(lines: List<String>): String {
    val fence = FenceTracker()
    val inCode = lines.map { fence.consume(it) }
    return lines.indices.joinToString("\n") { index ->
        val line = lines[index]
        val next = lines.getOrNull(index + 1)
        val continues = next != null && next.isNotBlank() && !inCode[index] && !inCode[index + 1]
                && line.isNotBlank() && !line.endsWith("  ") && !line.endsWith("\\")
                && !blockStartRegex.containsMatchIn(line.replaceFirst(quotePrefixRegex, ""))
                && !blockStartRegex.containsMatchIn(next.replaceFirst(quotePrefixRegex, ""))
                && !line.trimEnd().endsWith("|") && !line.startsWith("    ")
        if (continues) line.trimEnd() + "  " else line
    }
}

private val mermaidFenceRegex = Regex("""^ {0,3}(`{3,}|~{3,})\s*mermaid\s*$""", RegexOption.IGNORE_CASE)

private fun isClosingFence(line: String, opening: String): Boolean {
    val text = line.trim()
    return text.length >= opening.length && text.all { it == opening[0] }
}

private val embedLineRegex = Regex("""^ {0,3}!\[\[([^\[\]\r\n]+)]]\s*$""")
private val headingRegex = Regex("""^ {0,3}(#{1,6})\s+(.*?)\s*#*\s*$""")

private fun indentWidth(text: String) = text.takeWhile { it == ' ' || it == '\t' }.sumOf { if (it == '\t') 4 else 1 }

fun parseObsidianBlocks(markdown: String): List<ObsidianBlock> = parseObsidianBlocks(markdown.toGeneratedLines())

/** Splits Markdown into callouts, quotes, embeds, tasks and normal Markdown */
fun parseObsidianBlocks(lines: List<SourceLine>): List<ObsidianBlock> {
    val blocks = mutableListOf<ObsidianBlock>()
    val text = mutableListOf<String>()
    var textAnchors = mutableListOf<String>()
    // where the current paragraph starts in [text], blank lines within code blocks do not count
    var paragraphStart = 0
    val fence = FenceTracker()

    fun flushText(lines: List<String> = text.toList(), anchors: List<String> = textAnchors) {
        // an empty line after a task separates two lists, which are sorted separately
        if (lines.any { it.isNotBlank() } || anchors.isNotEmpty() || (lines.isNotEmpty() && blocks.lastOrNull() is ObsidianBlock.Task))
            blocks.add(ObsidianBlock.Text(joinWithLineBreaks(lines), anchors.toList()))
        text.clear()
        textAnchors = mutableListOf()
        paragraphStart = 0
    }

    fun collectQuote(start: Int): Int {
        var end = start
        while (end < lines.size && quoteRegex.matches(lines[end].text)) end++
        return end
    }

    var index = 0
    while (index < lines.size) {
        val line = lines[index]

        // ```mermaid diagrams
        val mermaidFence = if (fence.isOpen) null else mermaidFenceRegex.matchEntire(line.text)?.groupValues?.get(1)
        if (mermaidFence != null) {
            var end = index + 1
            while (end < lines.size && !isClosingFence(lines[end].text, mermaidFence)) end++
            flushText()
            blocks.add(ObsidianBlock.Mermaid(lines.subList(index + 1, end).joinToString("\n") { it.text }))
            index = end + 1
            continue
        }

        // a callout starts at the first line of a blockquote, which may also start a code block
        val callout = parseCalloutHeader(line.text)
        val startsQuote = !fence.isOpen && quoteRegex.matches(line.text)
        if (startsQuote) {
            flushText()
            val end = collectQuote(index)
            val first = if (callout != null) index + 1 else index
            val body = lines.subList(first, end).map { it.copy(text = it.text.replaceFirst(quotePrefixRegex, "")) }
            blocks.add(if (callout != null) ObsidianBlock.Callout(callout, body) else ObsidianBlock.Quote(body))
            index = end
            continue
        }

        if (fence.consume(line.text)) {
            text.add(line.text)
            index++
            continue
        }

        // $$ math $$ on its own lines
        if (line.text.trim().startsWith("$$")) {
            val first = line.text.trim().removePrefix("$$")
            val formula = mutableListOf<String>()
            var end = index
            if (first.trim().endsWith("$$") && first.isNotBlank()) {
                formula.add(first.trim().removeSuffix("$$"))
            } else {
                if (first.isNotBlank()) formula.add(first)
                end++
                while (end < lines.size && !lines[end].text.trim().endsWith("$$")) formula.add(lines[end++].text)
                lines.getOrNull(end)?.text?.trim()?.removeSuffix("$$")?.takeIf { it.isNotBlank() }?.let { formula.add(it) }
            }
            if (end < lines.size) {
                flushText()
                blocks.add(ObsidianBlock.Math(formula.joinToString("\n") { it.trim() }.trim()))
                index = end + 1
                continue
            }
        }

        val embed = embedLineRegex.matchEntire(line.text)?.let { parseWikiLink(it.groupValues[1]) }
            ?: localImageEmbed(line.text)
        val webEmbed = webEmbedLineRegex.matchEntire(line.text)?.groupValues?.get(1)?.takeIf { isWebEmbed(it) }
        val task = taskRegex.matchEntire(line.text)
        val heading = headingRegex.matchEntire(line.text)
        when {
            embed != null -> {
                flushText()
                blocks.add(ObsidianBlock.Embed(embed))
            }

            webEmbed != null -> {
                flushText()
                blocks.add(ObsidianBlock.WebEmbed(webEmbed))
            }

            htmlBlockStartRegex.containsMatchIn(line.text) -> {
                flushText()
                var end = index
                while (end < lines.size && lines[end].text.isNotBlank()) end++
                blocks.addAll(convertHtmlBlock(lines.subList(index, end).joinToString("\n") { it.text }))
                index = end
                continue
            }

            task != null -> {
                flushText()
                blocks.add(
                    ObsidianBlock.Task(
                        index = line.index,
                        indent = indentWidth(task.groupValues[1]),
                        status = task.groupValues[3].first(),
                        text = task.groups[4]?.value ?: ""
                    )
                )
            }

            heading != null -> {
                flushText()
                textAnchors.add(anchorKey(heading.groupValues[2]))
                line.anchor?.let { textAnchors.add(it) }
                text.add(obsidianInlineMarkdown(line.text))
            }

            else -> {
                if (line.anchor != null) {
                    // the anchor belongs to the paragraph or list that contains this line
                    val start = paragraphStart
                    if (start > 0) {
                        val paragraph = text.subList(start, text.size).toList()
                        flushText(text.subList(0, start).toList())
                        text.addAll(paragraph)
                    }
                    textAnchors.add(line.anchor)
                }
                text.add(obsidianInlineMarkdown(line.text))
                if (line.text.isBlank()) paragraphStart = text.size
            }
        }
        index++
    }
    flushText()
    return blocks
}

/**
 * Simplified Markdown for the previews in the lists: nothing is clickable or foldable there,
 * so that a tap always opens the entry. Headings are shown as bold text, so that they do not take
 * up the space of the preview.
 * @param title the summary of the entry, a first heading with the same text is left out
 * @param maxLength the preview ends with the line that reaches this length. Cutting within a line
 * could leave Markdown characters like ** visible.
 */
fun obsidianPreviewMarkdown(content: String, title: String? = null, maxLength: Int = Int.MAX_VALUE): String {
    val fence = FenceTracker()
    val result = mutableListOf<String>()
    var length = 0
    var cut = false
    // the language of the code block that the previous line belongs to
    var lastLanguage: String? = null
    // quote depth of the collapsed callout whose content is currently skipped, 0 if there is none
    var collapsedDepth = 0
    for (line in obsidianDisplayLines(content).filterNotNull()) {
        if (length > maxLength) {
            cut = true
            break
        }
        if (collapsedDepth > 0 && quoteDepth(line) >= collapsedDepth) continue
        collapsedDepth = 0

        val wasInCode = fence.isOpen
        if (fence.consume(line)) {
            // queries of Obsidian plugins like Dataview or Tasks only show their source here
            if ((fence.language ?: lastLanguage) in queryLanguages) {
                lastLanguage = fence.language
                continue
            }
            lastLanguage = fence.language
            result.add(line)
            length += line.length + 1
            continue
        }
        if (wasInCode) lastLanguage = null

        // remove the quote markers of outer levels to find nested callouts
        var outer = ""
        var rest = line
        while (parseCalloutHeader(rest) == null && quoteDepth(rest) > 1) {
            rest = rest.replaceFirst(quotePrefixRegex, "")
            outer += "> "
        }
        val callout = parseCalloutHeader(rest)
        val heading = sectionHeadingRegex.matchEntire(line)
        val shown = when {
            // the two spaces at the end are a line break between title and content
            callout != null -> {
                if (!callout.initiallyExpanded) collapsedDepth = quoteDepth(line)
                "$outer> **${replaceWikiLinks(callout.title, clickable = false)}**  "
            }

            heading != null -> {
                val text = heading.groupValues[2]
                if (result.all { it.isBlank() } && title != null && text.trim().equals(title.trim(), ignoreCase = true)) continue
                "**${decodeHtmlEntities(replaceWikiLinks(text, clickable = false))}**"
            }

            else -> decodeHtmlEntities(replaceWikiLinks(line, clickable = false))
        }
        result.add(shown)
        length += shown.length + 1
    }
    // a code block that was cut off would hide the dots
    if (cut) fence.closingLine?.let { if (fence.language !in queryLanguages) result.add(it) }
    val preview = joinWithLineBreaks(result).trim()
    return if (cut) "$preview\n\n…" else preview
}

/** Code blocks that Obsidian plugins show as the result of a query */
private val queryLanguages = setOf("dataview", "dataviewjs", "tasks", "query", "base", "bases")

private val plainFenceRegex = Regex("""^[\s>]*(`{3,}|~{3,}).*$""")

/** The most common Markdown characters that only take up space in a short plain text */
private val plainMarkupRegexes = listOf(
    Regex("""^\s{0,3}#{1,6}\s+""") to "",
    Regex("""!?\[([^\[\]]*)]\([^()\s]*\)""") to "$1",
    Regex("""(\*\*|__|==|~~)(\S|\S.*?\S)\1""") to "$2",
    Regex("""(?<![\w*])\*(\S|\S.*?\S)\*(?![\w*])""") to "$1",
    Regex("""(?<![\w_])_(\S|\S.*?\S)_(?![\w_])""") to "$1"
)

/**
 * Plain text for the previews in the lists when Markdown is switched off there: properties,
 * comments and block identifiers are hidden, links show their text and callouts their title.
 * @param title the summary of the entry, a first line with the same text is left out
 * @param maxLength the text is cut off anyway after this length, so lines after it are not needed
 */
fun obsidianPlainPreview(content: String, title: String? = null, maxLength: Int = Int.MAX_VALUE): String {
    val result = mutableListOf<String>()
    var length = 0
    obsidianDisplayLines(content).filterNotNull().forEach { line ->
        if (length > maxLength) return@forEach
        var rest = line
        while (parseCalloutHeader(rest) == null && quoteDepth(rest) > 1)
            rest = rest.replaceFirst(quotePrefixRegex, "")
        val text = parseCalloutHeader(rest)?.title ?: line
        if (plainFenceRegex.matches(text)) return@forEach
        var plain = decodeHtmlEntities(replaceWikiLinks(text, clickable = false), markdown = false).trimEnd()
        plainMarkupRegexes.forEach { (regex, replacement) -> plain = regex.replace(plain, replacement) }
        // several empty lines in a row only take up space
        if (plain.isBlank() && result.lastOrNull()?.isBlank() != false) return@forEach
        // a heading that repeats the summary
        if (result.isEmpty() && title != null && plain.trim().equals(title.trim(), ignoreCase = true)) return@forEach
        result.add(plain)
        length += plain.length + 1
    }
    return result.joinToString("\n").trim()
}

private fun quoteDepth(line: String): Int =
    line.takeWhile { it == '>' || it == ' ' }.count { it == '>' }

// ---------------------------------------------------------------------------------------------
// Embedded notes
// ---------------------------------------------------------------------------------------------

private val sectionHeadingRegex = Regex("""^(#{1,6})\s+(.*?)\s*#*\s*$""")

/**
 * The part of a note that is referenced by [[Note#Heading]] or [[Note#^block]]
 * @return null if the heading or block does not exist
 */
fun extractSection(content: String, subpath: String): String? {
    val lines = content.lines()
    // headings and identifiers within code blocks do not count
    val fence = FenceTracker()
    val isCode = lines.map { fence.consume(it) }

    if (subpath.startsWith("^")) {
        val id = Regex("""(^|\s)${Regex.escape(subpath)}\s*$""")
        val found = lines.indices.firstOrNull { !isCode[it] && id.containsMatchIn(lines[it]) } ?: -1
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
        // a heading above the paragraph is a block of its own
        while (start > 0 && lines[start - 1].isNotBlank() && sectionHeadingRegex.matchEntire(lines[start - 1]) == null) start--
        return lines.subList(start, found + 1).joinToString("\n")
    }

    // for [[Note#Heading#Subheading]] the last heading counts
    val wanted = subpath.substringAfterLast('#').trim()
    val start = lines.indices.firstOrNull {
        !isCode[it] && sectionHeadingRegex.matchEntire(lines[it])?.groupValues?.get(2).equals(wanted, ignoreCase = true)
    } ?: return null
    val level = sectionHeadingRegex.matchEntire(lines[start])!!.groupValues[1].length
    var end = start + 1
    while (end < lines.size) {
        val heading = if (isCode[end]) null else sectionHeadingRegex.matchEntire(lines[end])
        if (heading != null && heading.groupValues[1].length <= level) break
        end++
    }
    return lines.subList(start, end).joinToString("\n")
}
