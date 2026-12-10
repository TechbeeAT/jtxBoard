package at.techbee.jtx.ui.reusable.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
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
 */
@Composable
fun InteractiveMarkdown(
    content: String,
    onContentChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    source: ObsidianSource = ObsidianSource(),
    onOpenEntry: (Long) -> Unit = { }
) = WikiLinkHandler(source, onOpenEntry) {
    val locale = LocalConfiguration.current.locales[0]
    val segments = remember(content, locale) {
        moveCheckedCheckboxesToBottom(parseMarkdownSegments(content), locale)
    }

    val checkboxStates = remember(segments) {
        segments.mapNotNull { segment ->
            (segment as? MarkdownSegment.CheckboxItem)?.let { mutableStateOf(it.isChecked) }
        }.toMutableList()
    }

    Column(modifier = modifier.fillMaxWidth()) {
        var checkboxIndex = 0

        segments.forEach { segment ->
            when (segment) {
                is MarkdownSegment.MarkdownText -> {
                    if (segment.content.isNotBlank()) {
                        ObsidianMarkdown(
                            markdown = segment.content,
                            source = source
                        )
                    }
                }

                is MarkdownSegment.CheckboxItem -> {
                    val currentCheckboxIndex = checkboxIndex++
                    InteractiveCheckboxItem(
                        isChecked = checkboxStates[currentCheckboxIndex].value,
                        text = segment.text,
                        onCheckedChange = { newState ->
                            checkboxStates[currentCheckboxIndex].value = newState
                            onContentChange(updateCheckboxState(content, segment.lineIndex, newState))
                        }
                    )
                }
            }
        }
    }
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
): String {
    val lines = originalContent.lines().toMutableList()
    if (lineIndex !in lines.indices) return originalContent

    val match = checkboxLineRegex.matchEntire(lines[lineIndex]) ?: return originalContent
    val indentation = match.groupValues[1]
    val marker = match.groupValues[2]
    val textContent = match.groupValues[4]
    lines[lineIndex] = "$indentation$marker [${if (newState) "x" else " "}] $textContent"

    return lines.joinToString("\n")
}

/**
 * Custom composable for rendering interactive checkboxes
 */
@Composable
fun InteractiveCheckboxItem(
    isChecked: Boolean,
    text: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clickable { onCheckedChange(!isChecked) }
            .padding(vertical = 4.dp, horizontal = 8.dp)
            .fillMaxWidth()
    ) {
        Icon(
            imageVector = if (isChecked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
            contentDescription = if (isChecked) "Checked" else "Unchecked",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = obsidianInlineText(text),
            style = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface
            )
        )
    }
}
