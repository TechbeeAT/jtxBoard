package at.techbee.jtx.ui.reusable.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import java.text.Collator
import java.util.Locale

/**
 * Custom Markdown component that supports interactive checkboxes in checklists
 *
 * This component renders Markdown content with interactive checkboxes for task lists.
 * When a checkbox is clicked, the underlying Markdown content is updated to reflect
 * the new state (checked/unchecked). It also supports the Obsidian syntax, see [ObsidianMarkdown].
 *
 * @param content The Markdown content to render
 * @param onContentChange Callback when content changes (e.g., checkbox state changes)
 * @param modifier Modifier for the component
 * @param source The entry the content belongs to, needed to resolve [[wikilinks]] and embeds
 * @param onOpenEntry Called when a wikilink to an existing entry is clicked
 * @param onOpenTag Called when a #tag is clicked
 */
@Composable
fun InteractiveMarkdown(
    content: String,
    onContentChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    source: ObsidianSource = ObsidianSource(),
    onOpenEntry: (Long) -> Unit = { },
    onOpenTag: ((String) -> Unit)? = null
) = WikiLinkHandler(source, onOpenEntry, onOpenTag) {
    // Properties, comments and block identifiers are hidden, but the line numbers stay the same
    val lines = remember(content) { resolveFootnotes(obsidianSourceLines(content)) }
    ObsidianMarkdown(
        lines = lines,
        source = source,
        modifier = modifier,
        onToggleTask = { task -> onContentChange(toggleTaskStatus(content, task.index, done = task.status == ' ')) }
    )
}

internal val checkboxLineRegex = Regex("""^(\s*)([-*+])\s*\[([ xX])]\s*(.*?)\r?$""")

/**
 * Filters out lines containing checked checkboxes from the given content.
 *
 * @param content The Markdown content to filter
 * @return The filtered content with checked checkbox lines removed
 */
fun filterCheckedCheckboxes(content: String): String {
    return content.lines().filter { line ->
        val match = checkboxLineRegex.matchEntire(line)
        !(match != null && match.groupValues[3].equals("x", ignoreCase = true))
    }.joinToString("\n")
}

sealed interface MarkdownSegment {
    data class MarkdownText(val content: String) : MarkdownSegment
    data class CheckboxItem(
        val lineIndex: Int,
        val text: String,
        val isChecked: Boolean
    ) : MarkdownSegment
}

fun parseMarkdownSegments(content: String): List<MarkdownSegment> {
    if (content.isEmpty()) return emptyList()

    val segments = mutableListOf<MarkdownSegment>()
    val markdownLines = mutableListOf<String>()

    fun flushMarkdownLines() {
        if (markdownLines.isEmpty()) return
        segments.add(MarkdownSegment.MarkdownText(markdownLines.joinToString("\n")))
        markdownLines.clear()
    }

    // Properties, comments and block identifiers are hidden, but the line numbers stay the same
    obsidianDisplayLines(content).forEachIndexed { index, line ->
        if (line == null) return@forEachIndexed
        val match = checkboxLineRegex.matchEntire(line)
        if (match != null) {
            flushMarkdownLines()
            segments.add(
                MarkdownSegment.CheckboxItem(
                    lineIndex = index,
                    text = match.groupValues[4],
                    isChecked = match.groupValues[3].equals("x", ignoreCase = true)
                )
            )
        } else {
            markdownLines.add(line)
        }
    }

    flushMarkdownLines()

    return segments
}

/**
 * Reorders each run of consecutive checkbox items so that unchecked items come
 * first and checked items last, sorting each group alphabetically in the given
 * locale, ignoring case. Items with equal sort keys keep their relative order.
 * Only the display order changes; lineIndex still points to the original line.
 */
fun moveCheckedCheckboxesToBottom(
    segments: List<MarkdownSegment>,
    locale: Locale = Locale.getDefault()
): List<MarkdownSegment> {
    val collator = Collator.getInstance(locale).apply { strength = Collator.SECONDARY }
    val comparator = compareBy<MarkdownSegment.CheckboxItem> { it.isChecked }
        .thenComparator { first, second -> collator.compare(inlinePlainText(first.text), inlinePlainText(second.text)) }
    val result = mutableListOf<MarkdownSegment>()
    val run = mutableListOf<MarkdownSegment.CheckboxItem>()

    fun flushRun() {
        result.addAll(run.sortedWith(comparator))
        run.clear()
    }

    segments.forEach { segment ->
        if (segment is MarkdownSegment.CheckboxItem) {
            run.add(segment)
        } else {
            flushRun()
            result.add(segment)
        }
    }
    flushRun()

    return result
}

fun updateCheckboxState(
    originalContent: String,
    lineIndex: Int,
    newState: Boolean
): String = toggleTaskStatus(originalContent, lineIndex, newState)
