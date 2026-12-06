package com.liar.jmcomicplus.ui.widget.other

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.zIndex
import com.liar.jmcomicplus.ui.widget.IconShapeContainer
import com.liar.jmcomicplus.ui.widget.LocalSettingsState
import com.liar.jmcomicplus.ui.widget.shape.AutoCornersShape
import com.liar.jmcomicplus.ui.widget.theme.blend
import com.liar.jmcomicplus.ui.widget.theme.harmonizeWithPrimary
import com.liar.jmcomicplus.ui.widget.theme.outlineVariant
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@Composable
fun ToastHost(
    hostState: ToastHostState,
    modifier: Modifier = Modifier.fillMaxSize(),
    alignment: Alignment = Alignment.BottomCenter,
    transitionSpec: AnimatedContentTransitionScope<ToastData?>.() -> ContentTransform = { ToastDefaults.transition },
    toast: @Composable (ToastData) -> Unit = { Toast(it) },
    enableSwipes: Boolean = true,
) {
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val sizeMin = with(density) {
        minOf(windowInfo.containerSize.width, windowInfo.containerSize.height).toDp()
    }

    val currentToastData = hostState.currentToastData
    LaunchedEffect(currentToastData, hostState.timeoutRestartKey) {
        if (currentToastData != null) {
            delay(currentToastData.visuals.duration.time)
            currentToastData.dismiss()
        }
    }

    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }
    val alpha = remember { Animatable(1f) }
    val threshold = 300f

    Box(modifier = modifier) {
        AnimatedContent(
            modifier = Modifier.zIndex(100f),
            targetState = currentToastData,
            transitionSpec = transitionSpec,
        ) { data ->
            if (enableSwipes) {
                val reset: CoroutineScope.() -> Unit = {
                    launch {
                        alpha.animateTo(
                            targetValue = 1f,
                            animationSpec = lessSpringySpec(),
                        )
                    }
                    launch {
                        offsetX.animateTo(
                            targetValue = 0f,
                            animationSpec = lessSpringySpec(),
                        )
                    }
                }

                LaunchedEffect(data) {
                    reset()
                }

                Box(modifier = modifier) {
                    data?.let { toastData ->
                        Box(
                            modifier = Modifier
                                .align(alignment)
                                .padding(
                                    bottom = sizeMin * 0.2f,
                                    top = 24.dp,
                                    start = 12.dp,
                                    end = 12.dp,
                                )
                                .imePadding()
                                .systemBarsPadding()
                                .graphicsLayer {
                                    compositingStrategy = CompositingStrategy.Offscreen
                                    this.alpha = alpha.value
                                    translationX = offsetX.value
                                }
                                .pointerInput(toastData) {
                                    detectHorizontalDragGestures(
                                        onHorizontalDrag = { _, drag ->
                                            scope.launch {
                                                val new = offsetX.value + drag

                                                launch {
                                                    offsetX.snapTo(
                                                        targetValue = new,
                                                    )
                                                }

                                                launch {
                                                    alpha.snapTo(
                                                        targetValue = lerp(
                                                            start = 1f,
                                                            stop = 0.35f,
                                                            fraction = (abs(new) / threshold).fastCoerceIn(0f, 1f),
                                                        ),
                                                    )
                                                }
                                            }
                                        },
                                        onDragEnd = {
                                            scope.launch {
                                                if (abs(offsetX.value) > threshold) {
                                                    toastData.dismiss()
                                                    reset()
                                                } else {
                                                    reset()
                                                }
                                            }
                                        },
                                    )
                                },
                        ) {
                            toast(toastData)
                        }
                    }
                }
            } else {
                Box(modifier = modifier) {
                    Box(modifier = Modifier.align(alignment)) {
                        data?.let { toast(it) }
                    }
                }
            }
        }
    }
}

private fun lessSpringySpec() = spring<Float>(
    dampingRatio = Spring.DampingRatioLowBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    (1 - fraction) * start + fraction * stop

@Composable
fun Toast(
    toastData: ToastData,
    modifier: Modifier = Modifier,
    shape: Shape = ToastDefaults.shape,
    containerColor: Color = ToastDefaults.color,
    contentColor: Color = ToastDefaults.contentColor,
) {
    val windowInfo = LocalWindowInfo.current
    val density = LocalDensity.current
    val sizeMin = with(density) {
        minOf(windowInfo.containerSize.width, windowInfo.containerSize.height).toDp()
    }
    val borderColor = MaterialTheme.colorScheme
        .outlineVariant(0.3f, contentColor)
        .copy(alpha = 0.92f)
    val autoElevation = animateDpAsState(
        if (LocalSettingsState.current.drawContainerShadows) 6.dp else 0.dp,
    ).value

    Card(
        colors = CardDefaults.cardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .widthIn(min = 0.dp, max = sizeMin * 0.7f)
            .shadow(
                elevation = autoElevation,
                shape = shape,
                clip = false,
            )
            .alpha(0.95f),
        shape = shape,
        border = BorderStroke(width = 1.dp, color = borderColor),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            toastData.visuals.icon?.let { icon ->
                IconShapeContainer(
                    containerColor = containerColor
                        .blend(MaterialTheme.colorScheme.secondary, 0.5f)
                        .blend(MaterialTheme.colorScheme.primaryContainer, 0.05f),
                    contentColor = contentColor,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                style = MaterialTheme.typography.bodySmall,
                text = toastData.visuals.message,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Stable
open class ToastHostState {

    private val mutex = Mutex()

    var currentToastData by mutableStateOf<ToastData?>(null)
        private set

    internal var timeoutRestartKey by mutableLongStateOf(0L)
        private set

    suspend fun showToast(
        message: String,
        icon: ImageVector? = null,
        duration: ToastDuration = ToastDuration.Short,
    ) = showToast(ToastVisualsImpl(message, icon, duration))

    suspend fun showToast(visuals: ToastVisuals) {
        if (restartTimeoutIfDuplicate(visuals)) return

        mutex.withLock {
            try {
                suspendCancellableCoroutine { continuation ->
                    currentToastData = ToastDataImpl(visuals, continuation)
                }
            } finally {
                currentToastData = null
            }
        }
    }

    private fun restartTimeoutIfDuplicate(visuals: ToastVisuals): Boolean {
        return if (currentToastData?.visuals?.hasSameContentAs(visuals) == true) {
            timeoutRestartKey++
            true
        } else {
            false
        }
    }

    private class ToastVisualsImpl(
        override val message: String,
        override val icon: ImageVector? = null,
        override val duration: ToastDuration,
    ) : ToastVisuals {

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            other as ToastVisualsImpl
            if (message != other.message) return false
            if (icon != other.icon) return false
            return duration == other.duration
        }

        override fun hashCode(): Int {
            var result = message.hashCode()
            result = 31 * result + (icon?.hashCode() ?: 0)
            result = 31 * result + duration.hashCode()
            return result
        }
    }

    private class ToastDataImpl(
        override val visuals: ToastVisuals,
        private val continuation: CancellableContinuation<Unit>,
    ) : ToastData {

        override fun dismiss() {
            if (continuation.isActive) continuation.resume(Unit)
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false
            other as ToastDataImpl
            if (visuals != other.visuals) return false
            return continuation == other.continuation
        }

        override fun hashCode(): Int {
            var result = visuals.hashCode()
            result = 31 * result + continuation.hashCode()
            return result
        }
    }
}

private fun ToastVisuals.hasSameContentAs(other: ToastVisuals): Boolean =
    message == other.message && icon == other.icon

@Stable
@Immutable
interface ToastData {
    val visuals: ToastVisuals
    fun dismiss()
}

@Stable
@Immutable
interface ToastVisuals {
    val message: String
    val icon: ImageVector?
    val duration: ToastDuration
}

@Stable
@Immutable
open class ToastDuration(val time: kotlin.Long) {
    object Short : ToastDuration(3500L)
    object Medium : ToastDuration(5000L)
    object Long : ToastDuration(6500L)
}

@Stable
@Immutable
object ToastDefaults {
    val transition: ContentTransform
        get() = fadeIn(tween(300)) + scaleIn(
            animationSpec = spring(
                dampingRatio = 0.65f,
                stiffness = Spring.StiffnessMediumLow,
            ),
            transformOrigin = TransformOrigin(0.5f, 1f),
        ) + slideInVertically(
            spring(
                stiffness = Spring.StiffnessHigh,
            ),
        ) { it / 2 } togetherWith fadeOut(tween(250)) + slideOutVertically(
            tween(500),
        ) { it / 2 } + scaleOut(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
            transformOrigin = TransformOrigin(0.5f, 1f),
        )

    val contentColor: Color
        @Composable
        get() = MaterialTheme.colorScheme.inverseOnSurface.harmonizeWithPrimary()

    val color: Color
        @Composable
        get() = MaterialTheme.colorScheme.inverseSurface.harmonizeWithPrimary()

    val shape: Shape
        @Composable
        get() = AutoCornersShape(32.dp)
}

val LocalToastHost = compositionLocalOf<ToastHostState> { error("ToastHostState not provided") }

@Composable
fun rememberToastHostState(): ToastHostState = remember { ToastHostState() }

suspend fun ToastHostState.showMessage(
    message: String,
    icon: ImageVector? = null,
    duration: ToastDuration = ToastDuration.Short,
) = showToast(message, icon, duration)

suspend fun ToastHostState.showFailureToast(throwable: Throwable) {
    if (throwable.hasCause<CancellationException>()) return
    showToast(
        message = throwable.message ?: "操作失败",
        icon = null,
        duration = ToastDuration.Medium,
    )
}

suspend fun ToastHostState.showFailureToast(
    message: String,
    icon: ImageVector? = null,
) {
    if (message.contains("cancel", true)) return
    showToast(
        message = message,
        icon = icon,
        duration = ToastDuration.Medium,
    )
}

private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        if (current is T) return true
        current = current.cause
    }
    return false
}
