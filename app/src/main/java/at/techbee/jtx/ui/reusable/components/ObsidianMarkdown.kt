/*
 * Copyright (c) Techbee e.U.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v3.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/gpl.html
 */

package at.techbee.jtx.ui.reusable.components

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.IndeterminateCheckBox
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.outlined.ArrowCircleRight
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Pending
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.TipsAndUpdates
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import at.techbee.jtx.R
import at.techbee.jtx.database.ICalDatabase
import at.techbee.jtx.database.WikiLinkCandidate
import at.techbee.jtx.database.pickWikiLinkMatch
import at.techbee.jtx.database.properties.Attachment
import coil3.compose.AsyncImage
import com.mikepenz.markdown.annotator.AnnotatorSettings
import com.mikepenz.markdown.annotator.DefaultAnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.coil3.Coil3ImageTransformerImpl
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.compose.elements.highlightedCodeBlock
import com.mikepenz.markdown.compose.elements.highlightedCodeFence
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.model.ImageData
import com.mikepenz.markdown.model.ImageTransformer
import com.mikepenz.markdown.model.ImageWidth
import com.mikepenz.markdown.model.MarkdownAnnotator
import com.mikepenz.markdown.model.PlaceholderConfig
import com.mikepenz.markdown.model.markdownAnnotator
import com.mikepenz.markdown.model.markdownInlineContent
import com.mikepenz.markdown.model.rememberMarkdownState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import java.util.WeakHashMap

/** How deep notes may be embedded into each other before only a preview is shown */
private const val MAX_EMBED_DEPTH = 2

/**
 * The entry whose description is shown. Needed to resolve links and embeds.
 * @param ownContent the text that is shown if it is not stored in an entry, ![[#Heading]] embeds from it
 */
data class ObsidianSource(
    val iCalObjectId: Long? = null,
    val collectionId: Long? = null,
    val attachments: List<Attachment> = emptyList(),
    val ownContent: String? = null
)

private fun highlightBackground(color: HighlightColor) = Color(color.argb).copy(alpha = 0.4f)

// ---------------------------------------------------------------------------------------------
// Inline formatting: highlights and HTML tags
// ---------------------------------------------------------------------------------------------

/** HTML elements that are open in a text that is currently built, see [annotateHtmlTag] */
private val openHtmlElements = WeakHashMap<AnnotatedString.Builder, ArrayDeque<String>>()

private val htmlTagPartsRegex = Regex("""^<\s*(/)?\s*([a-zA-Z][a-zA-Z0-9]*)([^>]*?)(/)?\s*>$""", RegexOption.DOT_MATCHES_ALL)
private val styleAttributeRegex = Regex("""style\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
private val hrefAttributeRegex = Regex("""href\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
private val mathValueRegex = Regex("""v="([^"]*)"""")

private val cssColors = mapOf(
    "black" to 0xFF000000, "white" to 0xFFFFFFFF, "gray" to 0xFF808080, "grey" to 0xFF808080,
    "red" to 0xFFFF0000, "darkred" to 0xFF8B0000, "crimson" to 0xFFDC143C, "tomato" to 0xFFFF6347,
    "orange" to 0xFFFFA500, "darkorange" to 0xFFFF8C00, "gold" to 0xFFFFD700, "yellow" to 0xFFFFFF00,
    "green" to 0xFF008000, "lime" to 0xFF00FF00, "darkgreen" to 0xFF006400, "teal" to 0xFF008080,
    "blue" to 0xFF0000FF, "navy" to 0xFF000080, "royalblue" to 0xFF4169E1, "dodgerblue" to 0xFF1E90FF,
    "purple" to 0xFF800080, "violet" to 0xFFEE82EE, "magenta" to 0xFFFF00FF, "pink" to 0xFFFFC0CB,
    "hotpink" to 0xFFFF69B4, "brown" to 0xFFA52A2A, "silver" to 0xFFC0C0C0
)

/** Colors like red, #f00, #ff0000 and rgb(255, 0, 0) */
internal fun parseCssColor(value: String): Color? {
    val text = value.trim().lowercase()
    cssColors[text]?.let { return Color(it) }
    if (text.startsWith("#")) {
        val hex = text.drop(1)
        val full = when (hex.length) {
            3 -> hex.map { "$it$it" }.joinToString("")
            6 -> hex
            else -> return null
        }
        return full.toLongOrNull(16)?.let { Color(0xFF000000 or it) }
    }
    Regex("""^rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)""").find(text)?.let { match ->
        val (r, g, b) = match.destructured
        return Color(r.toInt().coerceIn(0, 255), g.toInt().coerceIn(0, 255), b.toInt().coerceIn(0, 255))
    }
    return null
}

private fun cssStyle(style: String): SpanStyle {
    var result = SpanStyle()
    style.split(';').forEach { declaration ->
        val name = declaration.substringBefore(':').trim().lowercase()
        val value = declaration.substringAfter(':', "").trim().lowercase()
        result = when (name) {
            "color" -> parseCssColor(value)?.let { result.copy(color = it) } ?: result
            "background", "background-color" -> parseCssColor(value)?.let { result.copy(background = it) } ?: result
            "font-weight" -> if (value == "bold" || (value.toIntOrNull() ?: 0) >= 600) result.copy(fontWeight = FontWeight.Bold) else result
            "font-style" -> if (value == "italic") result.copy(fontStyle = FontStyle.Italic) else result
            "text-decoration" -> when {
                "underline" in value -> result.copy(textDecoration = TextDecoration.Underline)
                "line-through" in value -> result.copy(textDecoration = TextDecoration.LineThrough)
                else -> result
            }

            "font-family" -> when {
                "cursive" in value -> result.copy(fontFamily = FontFamily.Cursive)
                "mono" in value -> result.copy(fontFamily = FontFamily.Monospace)
                "sans" in value -> result.copy(fontFamily = FontFamily.SansSerif)
                "serif" in value -> result.copy(fontFamily = FontFamily.Serif)
                else -> result
            }

            else -> result
        }
    }
    return result
}

/**
 * Shows inline HTML like <u>, <sub> or <span style="color: red">. Opening and closing tags are
 * separate nodes, so the open elements are remembered for each text that is built.
 */
private fun AnnotatedString.Builder.annotateHtmlTag(tag: String, linkStyles: TextLinkStyles, code: SpanStyle) {
    val match = htmlTagPartsRegex.matchEntire(tag.trim()) ?: return   // comments and the like stay hidden
    val closing = match.groupValues[1].isNotEmpty()
    val name = match.groupValues[2].lowercase()
    val attributes = match.groupValues[3]
    if (name == "br") {
        append('\n')
        return
    }
    if (name == MATH_TAG) {
        // an inline formula, drawn by the content from rememberMathInlineContent
        val value = mathValueRegex.find(attributes)?.groupValues?.get(1) ?: return
        val latex = mathFromTagValue(value)
        appendInlineContent(mathInlineContentId(latex), latex)
        return
    }
    val open = synchronized(openHtmlElements) { openHtmlElements.getOrPut(this) { ArrayDeque() } }
    if (closing) {
        if (open.lastOrNull() == name) {
            open.removeLast()
            pop()
        }
        return
    }
    if (match.groupValues[4].isNotEmpty()) return

    if (name == "a") {
        val href = hrefAttributeRegex.find(attributes)?.groupValues?.get(1) ?: return
        pushLink(LinkAnnotation.Url(href, linkStyles))
        open.addLast(name)
        return
    }
    val style = when (name) {
        "u", "ins" -> SpanStyle(textDecoration = TextDecoration.Underline)
        "s", "del", "strike" -> SpanStyle(textDecoration = TextDecoration.LineThrough)
        "b", "strong" -> SpanStyle(fontWeight = FontWeight.Bold)
        "i", "em", "cite" -> SpanStyle(fontStyle = FontStyle.Italic)
        "mark" -> SpanStyle(background = highlightBackground(HighlightColor.YELLOW))
        "sub" -> SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 0.75.em)
        "sup" -> SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.75.em)
        "small" -> SpanStyle(fontSize = 0.85.em)
        "kbd", "code", "samp" -> code
        "span", "font", "div", "p" -> null
        else -> return
    }
    val css = styleAttributeRegex.find(attributes)?.groupValues?.get(1)?.let { cssStyle(it) }
    val color = if (name == "font") Regex("""color\s*=\s*["']([^"']*)["']""").find(attributes)?.groupValues?.get(1)?.let { parseCssColor(it) } else null
    val combined = (style ?: SpanStyle()).merge(css).merge(color?.let { SpanStyle(color = it) })
    pushStyle(combined)
    open.addLast(name)
}

/**
 * The settings for building text from Markdown: colored highlights like ==🔴text==, highlights in
 * the Obsidian yellow and inline HTML.
 */
@Composable
fun obsidianAnnotatorSettings(): AnnotatorSettings {
    val linkStyles = obsidianLinkStyles()
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    return remember(linkStyles, codeBackground) {
        val code = SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)
        lateinit var settings: AnnotatorSettings
        val annotator = markdownAnnotator { content, child ->
            when (child.type) {
                GFMElementTypes.HIGHLIGHT -> {
                    // the first two and the last two children are the == delimiters
                    val inner = child.children.drop(2).dropLast(2)
                    val firstText = inner.firstOrNull()?.getTextInNode(content)?.toString() ?: ""
                    val color = HighlightColor.entries.firstOrNull { firstText.startsWith(it.emoji) }
                    pushStyle(SpanStyle(background = highlightBackground(color ?: HighlightColor.YELLOW)))
                    if (color != null) {
                        append(firstText.removePrefix(color.emoji))
                        buildMarkdownAnnotatedString(content, inner.drop(1), settings)
                    } else {
                        buildMarkdownAnnotatedString(content, inner, settings)
                    }
                    pop()
                    true
                }

                // the library passes the content of code spans through the annotator, so <br> in
                // `<br>` would become a line break, the text is added as it is instead
                MarkdownElementTypes.CODE_SPAN -> {
                    val inner = child.children.drop(1).dropLast(1)
                    pushStyle(code)
                    append(' ')
                    if (inner.isNotEmpty()) append(content.substring(inner.first().startOffset, inner.last().endOffset))
                    append(' ')
                    pop()
                    true
                }

                MarkdownTokenTypes.HTML_TAG -> {
                    annotateHtmlTag(child.getTextInNode(content).toString(), linkStyles, code)
                    true
                }

                else -> false
            }
        }
        settings = DefaultAnnotatorSettings(
            linkTextSpanStyle = linkStyles,
            codeSpanStyle = code,
            highlightSpanStyle = SpanStyle(background = highlightBackground(HighlightColor.YELLOW)),
            annotator = annotator
        )
        settings
    }
}

@Composable
fun obsidianAnnotator(): MarkdownAnnotator = obsidianAnnotatorSettings().annotator

/** A single line with all inline formatting, e.g. the text of a task or the title of a callout */
@Composable
fun obsidianInlineText(text: String, style: TextStyle = MaterialTheme.typography.bodyLarge): AnnotatedString {
    val settings = obsidianAnnotatorSettings()
    return remember(text, settings, style) {
        val annotated = obsidianInlineMarkdown(text).buildMarkdownAnnotatedString(style, settings)
        // text that the parser does not see as a paragraph, e.g. "1. item", is shown as it is
        if (annotated.isBlank() && text.isNotBlank()) AnnotatedString(text) else annotated
    }
}

// ---------------------------------------------------------------------------------------------
// Images that are attachments
// ---------------------------------------------------------------------------------------------

@Composable
private fun rememberAttachment(filename: String, source: ObsidianSource): Result<Attachment?>? {
    val context = LocalContext.current
    val own = source.attachments.firstOrNull { it.filename.equals(filename, ignoreCase = true) }
    val result by produceState(own?.let { Result.success<Attachment?>(it) }, filename, own) {
        value = Result.success(own ?: findAttachment(context, filename, source))
    }
    return result
}

/** The attachments of this entry first, then the attachments of all entries */
private suspend fun findAttachment(context: Context, filename: String, source: ObsidianSource): Attachment? =
    source.attachments.firstOrNull { it.filename.equals(filename, ignoreCase = true) }
        ?: withContext(Dispatchers.IO) {
            ICalDatabase.getInstance(context).iCalDatabaseDao().getAttachmentByFilename(filename)
        }

/** Loads images from the web and images like ![[image.png|300]] from the attachments */
private class ObsidianImageTransformer(private val source: ObsidianSource) : ImageTransformer {

    @Composable
    override fun transform(link: String): ImageData? {
        val (filename, _) = parseFileImageUri(link) ?: return Coil3ImageTransformerImpl.transform(link)
        val uri = rememberAttachment(filename, source)?.getOrNull()?.uri ?: return null
        return Coil3ImageTransformerImpl.transform(uri)
    }

    @Composable
    override fun intrinsicSize(painter: Painter): Size = Coil3ImageTransformerImpl.intrinsicSize(painter)

    override fun placeholderConfig(
        link: String,
        density: Density,
        containerSize: Size,
        imageWidth: ImageWidth,
        imageSize: Size,
        imageSizeChanged: ((link: String, Size) -> Unit)?
    ): PlaceholderConfig {
        val size = parseFileImageUri(link)?.second
            ?: return super.placeholderConfig(link, density, containerSize, imageWidth, imageSize, imageSizeChanged)
        val ratio = if (!imageSize.isUnspecified && imageSize.width > 0f) imageSize.height / imageSize.width else 1f
        var width = size.width?.toFloat() ?: (size.height!! / ratio)
        var height = size.height?.toFloat() ?: (width * ratio)
        val maxWidth = if (containerSize.isUnspecified) Float.MAX_VALUE else with(density) { containerSize.width.toDp().value }
        if (width > maxWidth) {
            height *= maxWidth / width
            width = maxWidth
        }
        return PlaceholderConfig(Size(width, height))
    }
}

// ---------------------------------------------------------------------------------------------
// Links
// ---------------------------------------------------------------------------------------------

/** Headings and blocks of the shown note that links like [[#Heading]] scroll to */
class ObsidianAnchors {
    private val requesters = mutableMapOf<String, MutableList<BringIntoViewRequester>>()

    fun register(key: String, requester: BringIntoViewRequester) {
        requesters.getOrPut(key) { mutableListOf() }.add(requester)
    }

    fun unregister(key: String, requester: BringIntoViewRequester) {
        requesters[key]?.remove(requester)
    }

    /** Scrolls the anchor to the top of the screen */
    suspend fun scrollTo(key: String, windowHeight: Float): Boolean {
        val requester = requesters[key]?.firstOrNull() ?: return false
        // A rect of the height of the window moves a target below the screen to the top,
        // the small one afterwards moves a target above the screen to the top.
        requester.bringIntoView(Rect(0f, 0f, 1f, windowHeight))
        requester.bringIntoView(Rect(0f, 0f, 1f, 1f))
        return true
    }
}

/** The anchors of the note that is shown, null within embedded notes */
val LocalObsidianAnchors = compositionLocalOf<ObsidianAnchors?> { null }

/**
 * Handles clicks on wikilinks, #tags, footnotes and links to attachments. Wikilinks open the entry
 * whose summary equals the link target, links within the note scroll to the heading or block.
 * All other links are opened as usual.
 */
@Composable
fun WikiLinkHandler(
    source: ObsidianSource,
    onOpenEntry: (Long) -> Unit,
    onOpenTag: ((String) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultUriHandler = LocalUriHandler.current
    val anchors = remember { ObsidianAnchors() }
    val windowHeight = LocalWindowInfo.current.containerSize.height.toFloat()

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    val uriHandler = object : UriHandler {
        override fun openUri(uri: String) {
            anchorFromUri(uri)?.let { key ->
                scope.launch { anchors.scrollTo(key, windowHeight) }
                return
            }
            tagFromUri(uri)?.let { tag ->
                onOpenTag?.invoke(tag)
                return
            }
            val link = wikiLinkFromUri(uri)
            if (link == null) {
                try {
                    defaultUriHandler.openUri(uri)
                } catch (e: Exception) {
                    toast(context.getString(R.string.link_cannot_be_opened, uri))
                }
                return
            }

            scope.launch {
                val subpath = link.subpath
                when {
                    link.name.isEmpty() -> subpath?.let { anchors.scrollTo(anchorKey(it), windowHeight) }
                    link.isFile -> findAttachment(context, link.name, source)?.openFile(context)
                        ?: toast(context.getString(R.string.embed_attachment_not_found, link.name))

                    else -> {
                        val match = findEntry(context, link.name, source)
                        when {
                            match == null -> toast(context.getString(R.string.wikilink_not_found, link.name))
                            match.id == source.iCalObjectId && subpath != null -> anchors.scrollTo(anchorKey(subpath), windowHeight)
                            match.id != source.iCalObjectId -> onOpenEntry(match.id)
                        }
                    }
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalUriHandler provides uriHandler,
        LocalObsidianAnchors provides anchors,
        content = content
    )
}

private suspend fun findEntry(context: Context, name: String, source: ObsidianSource): WikiLinkCandidate? =
    withContext(Dispatchers.IO) {
        val candidates = ICalDatabase.getInstance(context).iCalDatabaseDao().getWikiLinkCandidates()
        pickWikiLinkMatch(candidates, name, source.collectionId, source.iCalObjectId)
    }

// ---------------------------------------------------------------------------------------------
// Blocks
// ---------------------------------------------------------------------------------------------

/** Markdown including callouts and embeds, e.g. the content of an embedded note */
@Composable
fun ObsidianMarkdown(
    markdown: String,
    source: ObsidianSource,
    modifier: Modifier = Modifier,
    embedDepth: Int = 0
) = ObsidianMarkdown(remember(markdown) { markdown.toGeneratedLines() }, source, modifier, embedDepth)

/**
 * Markdown including callouts, embeds and tasks. Links only work within a [WikiLinkHandler].
 * @param onToggleTask called when a task is tapped, tasks cannot be changed if it is null
 */
@Composable
fun ObsidianMarkdown(
    lines: List<SourceLine>,
    source: ObsidianSource,
    modifier: Modifier = Modifier,
    embedDepth: Int = 0,
    onToggleTask: ((ObsidianBlock.Task) -> Unit)? = null
) {
    val locale = LocalConfiguration.current.locales[0]
    val blocks = remember(lines, locale) { arrangeTaskRuns(parseObsidianBlocks(lines), locale) }

    Column(modifier = modifier.fillMaxWidth()) {
        blocks.forEach { block ->
            when (block) {
                is ObsidianBlock.Text -> TextBlock(block, source)
                is ObsidianBlock.Callout -> Callout(block, source, embedDepth, onToggleTask)
                is ObsidianBlock.Quote -> Quote(block, source, embedDepth, onToggleTask)
                is ObsidianBlock.Details -> Details(block, source, embedDepth)
                is ObsidianBlock.Embed -> Embed(block.link, source, embedDepth)
                is ObsidianBlock.WebEmbed -> WebEmbed(block.url)
                is ObsidianBlock.Task -> Task(block, onToggleTask)
                is ObsidianBlock.Math -> MathBlock(block.latex, deviceMarkdownTypography().text.fontSize)
                is ObsidianBlock.Mermaid -> {
                    val asCode = @Composable { TextBlock(ObsidianBlock.Text("```mermaid\n${block.code}\n```"), source) }
                    // embedded notes only show the code, a note with many embeds would need many WebViews
                    if (embedDepth > 0) asCode() else MermaidBlock(block.code, fallback = asCode)
                }
            }
        }
    }
}

/** Sorts each run of consecutive tasks, see [arrangeTasks] */
private fun arrangeTaskRuns(blocks: List<ObsidianBlock>, locale: java.util.Locale): List<ObsidianBlock> {
    val result = mutableListOf<ObsidianBlock>()
    val run = mutableListOf<ObsidianBlock.Task>()
    fun flush() {
        result.addAll(arrangeTasks(run, locale))
        run.clear()
    }
    blocks.forEach { block ->
        if (block is ObsidianBlock.Task) run.add(block)
        else {
            flush()
            result.add(block)
        }
    }
    flush()
    return result
}

@Composable
private fun TextBlock(block: ObsidianBlock.Text, source: ObsidianSource) {
    val anchors = LocalObsidianAnchors.current
    val requester = remember { BringIntoViewRequester() }
    if (anchors != null && block.anchors.isNotEmpty()) {
        DisposableEffect(anchors, block.anchors) {
            block.anchors.forEach { anchors.register(it, requester) }
            onDispose { block.anchors.forEach { anchors.unregister(it, requester) } }
        }
    }
    if (block.markdown.isBlank()) return

    val components = remember { markdownComponents(codeFence = highlightedCodeFence, codeBlock = highlightedCodeBlock) }
    val imageTransformer = remember(source) { ObsidianImageTransformer(source) }
    val typography = deviceMarkdownTypography()
    val math = rememberMathInlineContent(block.markdown, typography.text.fontSize)
    Markdown(
        markdownState = rememberImmediateMarkdownState(block.markdown),
        imageTransformer = imageTransformer,
        annotator = obsidianAnnotator(),
        typography = typography,
        components = components,
        inlineContent = markdownInlineContent(math),
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(requester)
    )
}

/**
 * Parses the Markdown right away. The library parses in the background by default, so a long note
 * would be blank at first.
 */
@Composable
private fun rememberImmediateMarkdownState(markdown: String) =
    rememberMarkdownState(content = markdown, retainState = true, immediate = true)

private fun calloutColor(type: CalloutType): Color = Color(
    when (type) {
        CalloutType.NOTE, CalloutType.INFO, CalloutType.TODO -> 0xFF3E8EF7
        CalloutType.ABSTRACT, CalloutType.TIP -> 0xFF12A594
        CalloutType.SUCCESS -> 0xFF30A46C
        CalloutType.QUESTION, CalloutType.WARNING -> 0xFFF76B15
        CalloutType.FAILURE, CalloutType.DANGER, CalloutType.BUG -> 0xFFE5484D
        CalloutType.EXAMPLE -> 0xFF8E4EC6
        CalloutType.QUOTE -> 0xFF8B8D98
    }
)

private fun calloutIcon(type: CalloutType): ImageVector = when (type) {
    CalloutType.NOTE -> Icons.Outlined.Edit
    CalloutType.ABSTRACT -> Icons.Outlined.Summarize
    CalloutType.INFO -> Icons.Outlined.Info
    CalloutType.TODO -> Icons.Outlined.CheckCircle
    CalloutType.TIP -> Icons.Outlined.TipsAndUpdates
    CalloutType.SUCCESS -> Icons.Outlined.Done
    CalloutType.QUESTION -> Icons.AutoMirrored.Outlined.HelpOutline
    CalloutType.WARNING -> Icons.Outlined.WarningAmber
    CalloutType.FAILURE -> Icons.Outlined.Cancel
    CalloutType.DANGER -> Icons.Outlined.Bolt
    CalloutType.BUG -> Icons.Outlined.BugReport
    CalloutType.EXAMPLE -> Icons.AutoMirrored.Outlined.FormatListBulleted
    CalloutType.QUOTE -> Icons.Outlined.FormatQuote
}

/** A box with a title line that can be folded, used for callouts and <details> */
@Composable
private fun FoldableBox(
    title: String,
    icon: ImageVector?,
    color: Color,
    background: Color,
    foldable: Boolean,
    initiallyExpanded: Boolean,
    hasContent: Boolean,
    content: @Composable () -> Unit
) {
    var expanded by rememberSaveable(title) { mutableStateOf(initiallyExpanded) }
    val titleStyle = MaterialTheme.typography.bodyLarge.copy(color = color, fontWeight = FontWeight.Bold)

    Surface(
        color = background,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (foldable) Modifier.clickable { expanded = !expanded } else Modifier)
            ) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = obsidianInlineText(title, titleStyle),
                    style = titleStyle,
                    inlineContent = rememberMathInlineContent(remember(title) { obsidianInlineMarkdown(title) }, titleStyle.fontSize),
                    modifier = Modifier.weight(1f)
                )
                if (foldable)
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = color
                    )
            }
            if (expanded && hasContent) {
                Spacer(Modifier.height(4.dp))
                content()
            }
        }
    }
}

@Composable
private fun Callout(
    callout: ObsidianBlock.Callout,
    source: ObsidianSource,
    embedDepth: Int,
    onToggleTask: ((ObsidianBlock.Task) -> Unit)?
) {
    val header = callout.header
    val color = calloutColor(header.type)
    FoldableBox(
        title = header.title,
        icon = calloutIcon(header.type),
        color = color,
        background = color.copy(alpha = 0.12f),
        foldable = header.foldable,
        initiallyExpanded = header.initiallyExpanded,
        hasContent = callout.body.any { it.text.isNotBlank() }
    ) {
        // nested callouts are handled by the recursion
        ObsidianMarkdown(callout.body, source, embedDepth = embedDepth, onToggleTask = onToggleTask)
    }
}

@Composable
private fun Details(details: ObsidianBlock.Details, source: ObsidianSource, embedDepth: Int) {
    FoldableBox(
        title = details.summary,
        icon = null,
        color = MaterialTheme.colorScheme.onSurface,
        background = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        foldable = true,
        initiallyExpanded = details.open,
        hasContent = details.body.any { it.text.isNotBlank() }
    ) {
        ObsidianMarkdown(details.body, source, embedDepth = embedDepth)
    }
}

@Composable
private fun Quote(
    quote: ObsidianBlock.Quote,
    source: ObsidianSource,
    embedDepth: Int,
    onToggleTask: ((ObsidianBlock.Task) -> Unit)?
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .padding(vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.extraSmall)
        )
        ObsidianMarkdown(
            quote.body,
            source,
            embedDepth = embedDepth,
            onToggleTask = onToggleTask,
            modifier = Modifier.padding(start = 12.dp)
        )
    }
}

private fun taskIcon(status: Char): ImageVector = when (status) {
    ' ' -> Icons.Filled.CheckBoxOutlineBlank
    'x', 'X' -> Icons.Filled.CheckBox
    '-' -> Icons.Filled.IndeterminateCheckBox
    '/' -> Icons.Outlined.Pending
    '?' -> Icons.AutoMirrored.Outlined.HelpOutline
    '!' -> Icons.Outlined.PriorityHigh
    '>' -> Icons.Outlined.ArrowCircleRight
    '<' -> Icons.Outlined.Schedule
    '*' -> Icons.Outlined.StarOutline
    else -> Icons.Filled.CheckBox
}

@Composable
private fun Task(task: ObsidianBlock.Task, onToggleTask: ((ObsidianBlock.Task) -> Unit)?) {
    val style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (task.depth * 24).dp)
            .then(if (onToggleTask != null && task.index >= 0) Modifier.clickable { onToggleTask(task) } else Modifier)
            .padding(vertical = 4.dp, horizontal = 8.dp)
    ) {
        Icon(
            imageVector = taskIcon(task.status),
            contentDescription = if (task.status == ' ') "Unchecked" else "Checked",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = obsidianInlineText(task.text, style),
            style = style,
            inlineContent = rememberMathInlineContent(remember(task.text) { obsidianInlineMarkdown(task.text) }, style.fontSize)
        )
    }
}

@Composable
private fun Embed(link: WikiLink, source: ObsidianSource, embedDepth: Int) {
    if (link.isFile)
        FileEmbed(link, source, isImage = link.extension in imageExtensions)
    else
        NoteEmbed(link, source, embedDepth)
}

/** Obsidian files are matched with the attachments by their filename */
@Composable
private fun FileEmbed(link: WikiLink, source: ObsidianSource, isImage: Boolean) {
    val context = LocalContext.current
    val filename = link.target.substringAfterLast('/').trim()
    val loaded = rememberAttachment(filename, source) ?: return
    val attachment = loaded.getOrNull()

    if (attachment?.uri == null) {
        MissingEmbed(stringResource(R.string.embed_attachment_not_found, filename))
        return
    }

    if (isImage) {
        // ![[image.png|300]] or ![[image.png|300x200]]
        val size = parseImageSize(link.alias)
        val sizeModifier = when {
            size?.width != null && size.height != null -> Modifier.size(size.width.dp, size.height.dp)
            size?.width != null -> Modifier.width(size.width.dp)
            size?.height != null -> Modifier.height(size.height.dp)
            else -> Modifier.fillMaxWidth()
        }
        AsyncImage(
            model = attachment.uri,
            contentDescription = filename,
            contentScale = if (size?.width != null && size.height != null) ContentScale.Fit else ContentScale.FillWidth,
            alignment = Alignment.TopStart,
            modifier = sizeModifier
                .padding(vertical = 4.dp)
                .clickable { attachment.openFile(context) }
        )
    } else {
        OutlinedCard(
            onClick = { attachment.openFile(context) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(8.dp)
            ) {
                Icon(Icons.Outlined.AttachFile, null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(filename)
            }
        }
    }
}

private data class EmbeddedNote(val id: Long, val summary: String, val content: String?, val source: ObsidianSource)

@Composable
private fun NoteEmbed(link: WikiLink, source: ObsidianSource, embedDepth: Int) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    val result by produceState<Result<EmbeddedNote?>?>(null, link, source.iCalObjectId) {
        value = Result.success(withContext(Dispatchers.IO) {
            // a section of a text that is not stored, e.g. the Markdown reference
            val own = source.ownContent
            if (link.name.isEmpty() && own != null) {
                val subpath = link.subpath ?: return@withContext null
                val section = if (subpath.startsWith("^")) extractSection(own, subpath)
                else extractSection(obsidianDisplayLines(own).filterNotNull().joinToString("\n"), subpath)
                return@withContext EmbeddedNote(-1, "", section?.let { obsidianDisplayLines(it).filterNotNull().joinToString("\n") }, source)
            }
            val dao = ICalDatabase.getInstance(context).iCalDatabaseDao()
            // ![[#Heading]] refers to the same note
            val id = if (link.name.isEmpty()) source.iCalObjectId
            else pickWikiLinkMatch(dao.getWikiLinkCandidates(), link.name, source.collectionId, source.iCalObjectId)?.id
            val entry = id?.let { dao.getICalObjectById(it) } ?: return@withContext null

            val displayed = obsidianDisplayLines(entry.description ?: "").filterNotNull().joinToString("\n")
            val subpath = link.subpath
            val content = when {
                // a note must not contain itself completely
                subpath == null && entry.id == source.iCalObjectId -> null
                subpath == null -> displayed
                // block identifiers are removed for display, therefore search in the original text
                subpath.startsWith("^") -> extractSection(entry.description ?: "", subpath)
                    ?.let { obsidianDisplayLines(it).filterNotNull().joinToString("\n") }

                else -> extractSection(displayed, subpath)
            }
            EmbeddedNote(
                id = entry.id,
                summary = entry.summary ?: "",
                content = content,
                source = ObsidianSource(entry.id, entry.collectionId, dao.getAttachmentsSync(entry.id))
            )
        })
    }
    val loaded = result ?: return
    val note = loaded.getOrNull()

    if (note?.content == null) {
        MissingEmbed(stringResource(R.string.embed_note_not_found, link.copy(alias = null).displayText))
        return
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            if (note.summary.isNotEmpty())
                Text(
                    text = note.summary,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { uriHandler.openUri(wikiLinkUri(note.summary, link.subpath)) }
                )
            // headings of embedded notes are no targets for links of the shown note
            CompositionLocalProvider(LocalObsidianAnchors provides null) {
                if (embedDepth + 1 < MAX_EMBED_DEPTH)
                    ObsidianMarkdown(note.content, note.source, embedDepth = embedDepth + 1)
                else
                    Markdown(
                        markdownState = rememberImmediateMarkdownState(obsidianPreviewMarkdown(note.content)),
                        annotator = obsidianAnnotator(),
                        typography = deviceMarkdownTypography(),
                        modifier = Modifier.fillMaxWidth()
                    )
            }
        }
    }
}

/** Web pages that cannot be shown within the app: a YouTube video with its preview, other pages as a link */
@Composable
private fun WebEmbed(url: String) {
    val uriHandler = LocalUriHandler.current
    val videoId = youTubeVideoId(url)
    OutlinedCard(
        onClick = { uriHandler.openUri(if (videoId != null) "https://www.youtube.com/watch?v=$videoId" else url) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        if (videoId != null) {
            Box(contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = "https://img.youtube.com/vi/$videoId/hqdefault.jpg",
                    contentDescription = "YouTube",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
                Icon(
                    Icons.Filled.PlayCircle,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(56.dp)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(8.dp)
        ) {
            Icon(Icons.Outlined.Language, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = if (videoId != null) "YouTube" else url.substringAfter("://").substringBefore('/').removePrefix("www."),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = url,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MissingEmbed(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Icon(
            Icons.Outlined.LinkOff,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
