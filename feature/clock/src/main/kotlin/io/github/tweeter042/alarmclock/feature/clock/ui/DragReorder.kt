package io.github.tweeter042.alarmclock.feature.clock.ui

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex

/**
 * Drag-to-reorder for a LazyColumn: drag an item by its handle ([dragHandle]); when its middle
 * crosses a neighbour that [canMove], [onMove] swaps them (update the list right away) and the
 * item stays under the finger. [onDragEnd] is the moment to persist the new order.
 */
@Stable
internal class DragReorderState(
    private val listState: LazyListState,
    private val onMove: (fromKey: Any, toKey: Any) -> Unit,
    private val canMove: (key: Any) -> Boolean,
) {
    var draggingKey: Any? by mutableStateOf(null)
        private set

    /** Translation of the dragged item from its laid-out position. */
    var offset: Float by mutableFloatStateOf(0f)
        private set

    fun start(key: Any) {
        draggingKey = key
        offset = 0f
    }

    fun drag(delta: Float) {
        val key = draggingKey ?: return
        offset += delta
        val items = listState.layoutInfo.visibleItemsInfo
        val current = items.firstOrNull { it.key == key } ?: return
        val middle = current.offset + offset + current.size / 2f
        val target = items.firstOrNull { item ->
            item.key != key && canMove(item.key) && middle >= item.offset && middle < item.offset + item.size
        } ?: return
        onMove(key, target.key)
        // After the swap the item is laid out where the target was: keep it under the finger.
        offset += (current.offset - target.offset).toFloat()
    }

    fun end() {
        draggingKey = null
        offset = 0f
    }
}

@Composable
internal fun rememberDragReorderState(
    listState: LazyListState,
    onMove: (fromKey: Any, toKey: Any) -> Unit,
    canMove: (key: Any) -> Boolean,
): DragReorderState {
    val move by rememberUpdatedState(onMove)
    val movable by rememberUpdatedState(canMove)
    return remember(listState) { DragReorderState(listState, { a, b -> move(a, b) }, { movable(it) }) }
}

/** Lifts the dragged item above the others and moves it with the finger. */
internal fun Modifier.draggedItem(state: DragReorderState, key: Any): Modifier =
    if (state.draggingKey == key) zIndex(1f).graphicsLayer { translationY = state.offset } else this

/**
 * Makes this element the drag handle of the item [key]. [onDragEnd] is captured once per
 * ([state], [key]): read values that change through `State` (e.g. `rememberUpdatedState`).
 */
internal fun Modifier.dragHandle(state: DragReorderState, key: Any, onDragEnd: () -> Unit): Modifier =
    pointerInput(state, key) {
        detectVerticalDragGestures(
            onDragStart = { state.start(key) },
            onDragEnd = {
                state.end()
                onDragEnd()
            },
            onDragCancel = {
                state.end()
                onDragEnd()
            },
            onVerticalDrag = { change, amount ->
                change.consume()
                state.drag(amount)
            },
        )
    }
