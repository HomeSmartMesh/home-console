package io.github.homesmartmesh.homeconsole

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.flow.first

internal val LocalPanelScroll = compositionLocalOf<ScrollState?> { null }

/** Attach to the entire card, including its header and details. Reveals it once on expansion. */
@Composable
internal fun Modifier.revealOnExpand(expanded: Boolean): Modifier {
    if (!expanded) return this
    val scroll = LocalPanelScroll.current ?: return this
    val requester = remember { BringIntoViewRequester() }
    var panelSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(scroll, requester) {
        val (size, viewport) = snapshotFlow { panelSize to scroll.viewportSize }
            .first { (size, viewport) -> size.width > 0 && size.height > 0 && viewport > 0 }
        // Request the whole card when it fits, or its first viewport when it doesn't.
        requester.bringIntoView(Rect(0f, 0f, size.width.toFloat(), minOf(size.height, viewport).toFloat()))
    }

    return bringIntoViewRequester(requester).onSizeChanged { panelSize = it }
}
