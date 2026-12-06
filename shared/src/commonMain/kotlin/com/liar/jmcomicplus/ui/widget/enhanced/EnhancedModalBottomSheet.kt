package com.liar.jmcomicplus.ui.widget.enhanced

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.ui.widget.LocalContainerColor
import com.liar.jmcomicplus.ui.widget.modifier.drawHorizontalStroke
import com.liar.jmcomicplus.ui.widget.theme.blend
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EnhancedModalBottomSheet(
    visible: Boolean,
    onDismiss: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    cancelable: Boolean = true,
    dragHandle: (@Composable () -> Unit)? = { EnhancedModalSheetDragHandle() },
    confirmButton: (@Composable RowScope.() -> Unit)? = null,
    title: (@Composable RowScope.() -> Unit)? = null,
    sheetContent: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var isAnimating by remember { mutableStateOf(false) }
    var animationJob by remember { mutableStateOf<Job?>(null) }
    var animationTargetVisible by remember { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(visible) {
        val previousJob = animationJob
        val isInterruptingHide = visible &&
            animationTargetVisible == false &&
            previousJob?.isActive == true
        previousJob?.cancelAndJoin()

        isAnimating = true
        animationTargetVisible = visible

        val newJob = scope.launch {
            if (isInterruptingHide) {
                delay(32L)
            }
            if (visible) {
                sheetState.show()
            } else {
                sheetState.hide()
            }
        }
        animationJob = newJob
        newJob.invokeOnCompletion {
            if (animationJob === newJob) {
                isAnimating = false
                animationJob = null
                animationTargetVisible = null
            }
        }
    }

    if (!visible && !sheetState.isVisible && !sheetState.isAnimationRunning && !isAnimating) return

    ModalBottomSheet(
        onDismissRequest = { onDismiss(false) },
        modifier = modifier,
        sheetState = sheetState,
        shape = EnhancedBottomSheetDefaults.shape,
        containerColor = EnhancedBottomSheetDefaults.containerColor,
        contentColor = contentColorFor(EnhancedBottomSheetDefaults.containerColor),
        tonalElevation = 0.dp,
        scrimColor = EnhancedBottomSheetDefaults.scrimColor,
        dragHandle = dragHandle,
        contentWindowInsets = { WindowInsets() },
    ) {
        CompositionLocalProvider(
            LocalContainerColor provides EnhancedBottomSheetDefaults.contentContainerColor,
        ) {
            Column(
                modifier = Modifier.weight(1f, fill = false),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = sheetContent,
            )
            if (confirmButton != null && title != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawHorizontalStroke()
                        .background(EnhancedBottomSheetDefaults.barContainerColor)
                        .navigationBarsPadding()
                        .padding(8.dp)
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(modifier = Modifier.weight(1f)) {
                        title()
                    }
                    confirmButton()
                }
            }
        }
    }
}

object EnhancedBottomSheetDefaults {

    val shape: Shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    val barContainerColor: Color
        @Composable
        get() = MaterialTheme.colorScheme.surfaceContainerHigh

    val containerColor: Color
        @Composable
        get() = MaterialTheme.colorScheme.surfaceContainerLow

    val contentContainerColor: Color
        @Composable
        get() = MaterialTheme.colorScheme.surfaceContainer.blend(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            fraction = 0.3f,
        )

    val scrimColor: Color
        @Composable
        get() = MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)

    val dragHandleHeight: Dp = 4.dp
}