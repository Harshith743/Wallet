package com.ivy.ui.a11y

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex

private const val BeforeSiblings = -1f

/**
 * Accessibility services read this node (and its children) before its siblings: for an overlay
 * header drawn over a list, the header comes first instead of the rows scrolled beneath it.
 */
fun Modifier.readFirst(): Modifier = semantics {
    isTraversalGroup = true
    traversalIndex = BeforeSiblings
}
