/*
 * Copyright (c) Techbee e.U.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v3.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/gpl.html
 */

package at.techbee.jtx.database

/** The fields of an entry that are needed to resolve a [[wikilink]] */
data class WikiLinkCandidate(
    val id: Long,
    val summary: String?,
    val collectionId: Long,
    val module: String
)

/**
 * A link points to the entry whose summary equals the link target (ignoring case). If there is more
 * than one, entries of the same collection are preferred, then journals and notes over tasks,
 * then the newest entry. [candidates] must be sorted by last modification, newest first.
 */
fun pickWikiLinkMatch(
    candidates: List<WikiLinkCandidate>,
    name: String,
    currentCollectionId: Long?,
    currentId: Long?
): WikiLinkCandidate? = candidates
    .filter { it.id != currentId && it.summary?.trim().equals(name.trim(), ignoreCase = true) }
    .sortedWith(
        compareByDescending<WikiLinkCandidate> { it.collectionId == currentCollectionId }
            .thenByDescending { it.module != Module.TODO.name }
    )
    .firstOrNull()
