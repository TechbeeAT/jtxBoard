/*
 * Copyright (c) Techbee e.U.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v3.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/gpl.html
 */

package at.techbee.jtx.ui.reusable.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.MarkdownTypography

/** Devices whose shorter side is at least this wide are treated as tablets */
private const val TABLET_MIN_WIDTH_DP = 600

/** Font sizes in sp for the headings # to ###### */
private val phoneHeadingSizes = listOf(24, 21, 19, 17, 16, 15)
private val tabletHeadingSizes = listOf(32, 28, 24, 21, 18, 16)

private fun headingSizes(smallestScreenWidthDp: Int): List<Int> =
    if (smallestScreenWidthDp >= TABLET_MIN_WIDTH_DP) tabletHeadingSizes else phoneHeadingSizes

/** Links in the color of the theme, like in Obsidian. Bold and underlined text stays distinguishable. */
@Composable
fun obsidianLinkStyles() = TextLinkStyles(
    style = SpanStyle(color = MaterialTheme.colorScheme.primary),
    pressedStyle = SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
)

/**
 * The typography for rendered Markdown. The defaults of the library use the display styles for
 * headings (57sp for #), which is far too big on a phone. The sizes are given in sp, so the font
 * size setting of the device still applies.
 */
@Composable
fun deviceMarkdownTypography(): MarkdownTypography {
    val sizes = headingSizes(LocalConfiguration.current.smallestScreenWidthDp)
    val base = MaterialTheme.typography.bodyLarge
    val headings = sizes.map { size ->
        base.copy(
            fontSize = size.sp,
            lineHeight = (size * 1.3f).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.sp
        )
    }
    return markdownTypography(
        textLink = obsidianLinkStyles(),
        h1 = headings[0],
        h2 = headings[1],
        h3 = headings[2],
        h4 = headings[3],
        h5 = headings[4],
        h6 = headings[5]
    )
}
