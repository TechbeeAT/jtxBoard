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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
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
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.MarkdownAnnotator
import com.mikepenz.markdown.model.markdownAnnotator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes

/** How deep notes may be embedded into each other before only a link is shown */
private const val MAX_EMBED_DEPTH = 2

private val imageExtensions = setOf("avif", "bmp", "gif", "jpg", "jpeg", "png", "svg", "webp")
private val fileExtensions = imageExtensions + setOf(
    "flac", "m4a", "mp3", "ogg", "wav", "webm", "3gp", "mkv", "mov", "mp4", "ogv", "pdf", "canvas",
    "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "csv", "zip"
)

/** The entry whose description is shown. Needed to resolve links and embeds. */
data class ObsidianSource(
    val iCalObjectId: Long? = null,
    val collectionId: Long? = null,
    val attachments: List<Attachment> = emptyList()
)

private fun highlightBackground(color: HighlightColor) = Color(color.argb).copy(alpha = 0.4f)

/** Handles colored highlights like ==🔴text==. Highlights without color are handled by the library. */
@Composable
fun obsidianAnnotator(): MarkdownAnnotator {
    val linkStyle = markdownTypography().textLink
    return remember(linkStyle) {
        var settings: AnnotatorSettings? = null
        val annotator = markdownAnnotator { content, child ->
            val currentSettings = settings
            if (child.type != GFMElementTypes.HIGHLIGHT || currentSettings == null)
                return@markdownAnnotator false

            // the first two and the last two children are the == delimiters
            val inner = child.children.drop(2).dropLast(2)
            val first = inner.firstOrNull() ?: return@markdownAnnotator false
            val firstText = first.getTextInNode(content).toString()
            val color = HighlightColor.entries.firstOrNull { firstText.startsWith(it.emoji) }
                ?: return@markdownAnnotator false

            pushStyle(SpanStyle(background = highlightBackground(color)))
            append(firstText.removePrefix(color.emoji))
            buildMarkdownAnnotatedString(content, inner.drop(1), currentSettings)
            pop()
            true
        }
        settings = DefaultAnnotatorSettings(
            linkTextSpanStyle = linkStyle,
            codeSpanStyle = SpanStyle(fontFamily = FontFamily.Monospace),
            highlightSpanStyle = SpanStyle(),
            annotator = annotator
        )
        annotator
    }
}

/** A line with wikilinks and highlights, e.g. the text of a checkbox */
@Composable
fun obsidianInlineText(text: String): AnnotatedString {
    val linkStyle = TextLinkStyles(
        style = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    )
    val highlight = SpanStyle(
        background = MaterialTheme.colorScheme.secondaryContainer,
        color = MaterialTheme.colorScheme.onSecondaryContainer
    )
    val uriHandler = LocalUriHandler.current

    fun AnnotatedString.Builder.add(parts: List<InlinePart>) {
        parts.forEach { part ->
            when (part) {
                is InlinePart.Plain -> append(part.text)
                is InlinePart.Link -> withLink(
                    LinkAnnotation.Url(wikiLinkUri(part.name), linkStyle) { uriHandler.openUri(wikiLinkUri(part.name)) }
                ) { append(part.text) }

                is InlinePart.Highlight -> withStyle(
                    part.color?.let { SpanStyle(background = highlightBackground(it)) } ?: highlight
                ) { add(part.parts) }
            }
        }
    }

    return buildAnnotatedString { add(parseInlineParts(text)) }
}

/**
 * Intercepts clicks on wikilinks and opens the entry whose summary equals the link target.
 * All other links are opened as usual.
 */
@Composable
fun WikiLinkHandler(
    source: ObsidianSource,
    onOpenEntry: (Long) -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultUriHandler = LocalUriHandler.current

    val uriHandler = object : UriHandler {
        override fun openUri(uri: String) {
            val name = wikiLinkNameFromUri(uri) ?: return defaultUriHandler.openUri(uri)
            scope.launch {
                val match = findEntry(context, name, source)
                if (match != null)
                    onOpenEntry(match.id)
                else
                    Toast.makeText(context, context.getString(R.string.wikilink_not_found, name), Toast.LENGTH_LONG).show()
            }
        }
    }

    CompositionLocalProvider(LocalUriHandler provides uriHandler, content = content)
}

private suspend fun findEntry(context: Context, name: String, source: ObsidianSource): WikiLinkCandidate? =
    withContext(Dispatchers.IO) {
        val candidates = ICalDatabase.getInstance(context).iCalDatabaseDao().getWikiLinkCandidates()
        pickWikiLinkMatch(candidates, name, source.collectionId, source.iCalObjectId)
    }

/** Markdown including callouts and embeds. Wikilinks only work within a [WikiLinkHandler]. */
@Composable
fun ObsidianMarkdown(
    markdown: String,
    source: ObsidianSource,
    modifier: Modifier = Modifier,
    embedDepth: Int = 0
) {
    val blocks = remember(markdown) { parseObsidianBlocks(markdown) }
    val annotator = obsidianAnnotator()

    Column(modifier = modifier.fillMaxWidth()) {
        blocks.forEach { block ->
            when (block) {
                is ObsidianBlock.Text -> Markdown(
                    content = block.markdown,
                    imageTransformer = Coil3ImageTransformerImpl,
                    annotator = annotator,
                    typography = deviceMarkdownTypography(),
                    modifier = Modifier.fillMaxWidth()
                )

                is ObsidianBlock.Callout -> Callout(block, source, embedDepth)
                is ObsidianBlock.Embed -> Embed(block.link, source, embedDepth)
            }
        }
    }
}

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

@Composable
private fun Callout(
    callout: ObsidianBlock.Callout,
    source: ObsidianSource,
    embedDepth: Int
) {
    val header = callout.header
    var expanded by rememberSaveable(header.title, callout.body) { mutableStateOf(header.initiallyExpanded) }
    val color = calloutColor(header.type)

    Surface(
        color = color.copy(alpha = 0.12f),
        shape = MaterialTheme.shapes.small,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (header.foldable) Modifier.clickable { expanded = !expanded } else Modifier)
            ) {
                Text(header.type.icon)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = obsidianInlineText(header.title),
                    color = color,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (header.foldable)
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = color
                    )
            }
            if (expanded && callout.body.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                // nested callouts are handled by the recursion
                ObsidianMarkdown(callout.body, source, embedDepth = embedDepth)
            }
        }
    }
}

@Composable
private fun Embed(link: WikiLink, source: ObsidianSource, embedDepth: Int) {
    val extension = link.target.substringAfterLast('.', "").lowercase()
    if (extension in fileExtensions)
        FileEmbed(link, source, isImage = extension in imageExtensions)
    else
        NoteEmbed(link, source, embedDepth)
}

/** Obsidian files are matched with the attachments by their filename */
@Composable
private fun FileEmbed(link: WikiLink, source: ObsidianSource, isImage: Boolean) {
    val context = LocalContext.current
    val filename = link.target.substringAfterLast('/').trim()
    val ownAttachment = source.attachments.firstOrNull { it.filename.equals(filename, ignoreCase = true) }

    // first search the attachments of this entry, then the attachments of all entries
    val result by produceState(ownAttachment?.let { Result.success<Attachment?>(it) }, filename, ownAttachment) {
        value = Result.success(
            ownAttachment ?: withContext(Dispatchers.IO) {
                ICalDatabase.getInstance(context).iCalDatabaseDao().getAttachmentByFilename(filename)
            }
        )
    }
    val loaded = result ?: return
    val attachment = loaded.getOrNull()

    if (attachment?.uri == null) {
        MissingEmbed(stringResource(R.string.embed_attachment_not_found, filename))
        return
    }

    if (isImage) {
        // ![[image.png|300]] or ![[image.png|300x200]]
        val width = link.alias?.substringBefore('x')?.toIntOrNull()
        AsyncImage(
            model = attachment.uri,
            contentDescription = filename,
            contentScale = ContentScale.FillWidth,
            modifier = (if (width != null) Modifier.width(width.dp) else Modifier.fillMaxWidth())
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
                Icon(Icons.Filled.AttachFile, null, modifier = Modifier.size(20.dp))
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
            val dao = ICalDatabase.getInstance(context).iCalDatabaseDao()
            // ![[#Heading]] refers to the same note
            val id = if (link.name.isEmpty()) source.iCalObjectId
            else pickWikiLinkMatch(dao.getWikiLinkCandidates(), link.name, source.collectionId, source.iCalObjectId)?.id
            val entry = id?.let { dao.getICalObjectById(it) } ?: return@withContext null

            val displayed = obsidianDisplayLines(entry.description ?: "").filterNotNull().joinToString("\n")
            val subpath = link.subpath
            val content = when {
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
            Text(
                text = note.summary,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { uriHandler.openUri(wikiLinkUri(note.summary)) }
            )
            if (embedDepth + 1 < MAX_EMBED_DEPTH && link.name.isNotEmpty())
                ObsidianMarkdown(note.content, note.source, embedDepth = embedDepth + 1)
            else
                Markdown(
                    content = obsidianPreviewMarkdown(note.content),
                    annotator = obsidianAnnotator(),
                    typography = deviceMarkdownTypography(),
                    modifier = Modifier.fillMaxWidth()
                )
        }
    }
}

@Composable
private fun MissingEmbed(text: String) {
    Text(
        text = "📎 $text",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp)
    )
}
