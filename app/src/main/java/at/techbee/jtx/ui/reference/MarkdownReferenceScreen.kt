/*
 * Copyright (c) Techbee e.U.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v3.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/gpl.html
 */

package at.techbee.jtx.ui.reference

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import at.techbee.jtx.R
import at.techbee.jtx.ui.reusable.appbars.JtxNavigationDrawer
import at.techbee.jtx.ui.reusable.appbars.JtxTopAppBar
import at.techbee.jtx.ui.reusable.components.InteractiveMarkdown
import at.techbee.jtx.ui.reusable.components.ObsidianSource

/**
 * The Markdown reference in the language of the app (German or English). It shows the Obsidian
 * syntax that jtx Board can display, each example with its source.
 */
fun markdownReference(context: Context): String {
    val language = context.resources.configuration.locales[0].language
    val file = if (language == "de") "reference/markdown-reference-de.md" else "reference/markdown-reference-en.md"
    return context.assets.open(file).bufferedReader().use { it.readText() }
}

/** The title of the reference, also used for the note that is created on the first start */
fun markdownReferenceTitle(context: Context): String = context.getString(R.string.navigation_drawer_markdown_reference)

@Composable
fun MarkdownReferenceScreen(navController: NavHostController) {
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    Scaffold(
        topBar = {
            JtxTopAppBar(
                drawerState = drawerState,
                title = stringResource(id = R.string.navigation_drawer_markdown_reference)
            )
        },
        content = { paddingValues ->
            JtxNavigationDrawer(
                drawerState = drawerState,
                mainContent = { MarkdownReferenceContent() },
                navController = navController,
                paddingValues = paddingValues
            )
        }
    )
}

@Composable
fun MarkdownReferenceContent(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // tasks can be ticked to try them out, the changes are not saved
    var content by remember { mutableStateOf(markdownReference(context)) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        InteractiveMarkdown(
            content = content,
            onContentChange = { content = it },
            source = ObsidianSource(ownContent = content)
        )
    }
}
