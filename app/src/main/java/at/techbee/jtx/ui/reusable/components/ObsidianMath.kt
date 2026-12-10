/*
 * Copyright (c) Techbee e.U.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v3.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/gpl.html
 */

package at.techbee.jtx.ui.reusable.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.hrm.latex.renderer.Latex
import com.hrm.latex.renderer.measure.rememberLatexMeasurer
import com.hrm.latex.renderer.model.LatexConfig
import com.hrm.latex.renderer.model.LatexTheme

/*
 * Formulas in LaTeX like in Obsidian: $inline$ within the text and $$display$$ on its own lines.
 * They are drawn natively, see https://github.com/huarangmeng/latex
 */

/** The id of the inline content that draws [latex], see [rememberMathInlineContent] */
fun mathInlineContentId(latex: String) = "$MATH_TAG:$latex"

@Composable
private fun latexConfig(fontSize: TextUnit): LatexConfig {
    val color = MaterialTheme.colorScheme.onSurface
    val size = if (fontSize.isSpecified) fontSize else MaterialTheme.typography.bodyLarge.fontSize
    return remember(color, size) { LatexConfig(fontSize = size, theme = LatexTheme.light(color = color)) }
}

/**
 * The content that draws the inline formulas of [markdown] (Markdown prepared by
 * [obsidianInlineMarkdown]). Formulas that cannot be read are shown as their source text.
 */
@Composable
fun rememberMathInlineContent(markdown: String, fontSize: TextUnit): Map<String, InlineTextContent> {
    val formulas = remember(markdown) { inlineMathFormulas(markdown) }
    if (formulas.isEmpty()) return emptyMap()
    val config = latexConfig(fontSize)
    val measurer = rememberLatexMeasurer(config)
    return remember(formulas, measurer, config) {
        formulas.mapNotNull { latex ->
            measurer.inlineContent(latex, config, isDarkTheme = false)?.let { mathInlineContentId(latex) to it }
        }.toMap()
    }
}

/** A formula on its own, centered and scrollable if it is wider than the screen */
@Composable
fun MathBlock(latex: String, fontSize: TextUnit = 0.sp) {
    val base = if (fontSize.isSpecified && fontSize.value > 0f) fontSize else MaterialTheme.typography.bodyLarge.fontSize
    val config = latexConfig(base * 1.15f)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        val width = maxWidth
        Box(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Box(modifier = Modifier.widthIn(min = width), contentAlignment = Alignment.Center) {
                Latex(latex = latex, config = config, isDarkTheme = false)
            }
        }
    }
}
