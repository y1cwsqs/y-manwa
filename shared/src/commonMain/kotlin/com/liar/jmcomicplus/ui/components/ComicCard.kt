package com.liar.jmcomicplus.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.data.model.JmComic
import com.liar.jmcomicplus.data.model.ManwaViewMode
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.comic_unknown_author
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ComicCard(
    comic: JmComic,
    onClick: (JmComic, Rect?) -> Unit,
    modifier: Modifier = Modifier,
    overlay: (@Composable BoxScope.() -> Unit)? = null,
    selected: Boolean = false,
    onLongClick: (() -> Unit)? = null,
    coverRatio: Float = 3f / 4f,
    viewMode: ManwaViewMode = ManwaViewMode.TitleAndCover,
    onTitleLongClick: (() -> Unit)? = null,
    titleLongClickLabel: String? = null,
) {
    var coverBounds by remember(comic.id) { mutableStateOf(Rect.Zero) }
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    val hoverScale by animateFloatAsState(
        targetValue = if (hovered) 1.02f else 1f,
        label = "comicCardHover",
    )

    val cardShape = RoundedCornerShape(12.dp)
    val openComic = { onClick(comic, coverBounds.takeIf { it.width > 0f && it.height > 0f }) }
    val clickableModifier = if (onLongClick != null) {
        Modifier.combinedClickable(
            onClick = openComic,
            onLongClick = onLongClick,
        )
    } else {
        Modifier.combinedClickable(onClick = openComic)
    }
    val titleGesture = if (onTitleLongClick != null) {
        Modifier.combinedClickable(onClick = openComic, onLongClick = onTitleLongClick, onLongClickLabel = titleLongClickLabel)
    } else Modifier

    val title = comic.name
    val author = comic.authorList.joinToString(",")
        .ifBlank { stringResource(Res.string.comic_unknown_author) }

    Column(
        modifier = modifier
            .hoverable(interactionSource)
            .graphicsLayer {
                scaleX = hoverScale
                scaleY = hoverScale
            }
            .clip(cardShape)
            .then(clickableModifier)
            .then(
                if (selected) {
                    Modifier.border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = cardShape,
                    )
                } else Modifier,
            ),
    ) {
        if (viewMode == ManwaViewMode.TitleInCover) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(coverRatio)
                    .onGloballyPositioned { coordinates ->
                        coverBounds = coordinates.boundsInWindow()
                    },
            ) {
                ComicCover(comic = comic)
                overlay?.invoke(this)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)),
                            ),
                        ),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(coverRatio)
                    .onGloballyPositioned { coordinates ->
                        coverBounds = coordinates.boundsInWindow()
                    },
            ) {
                ComicCover(comic = comic)
                overlay?.invoke(this)
            }
            if (viewMode == ManwaViewMode.TitleAndCover || viewMode == ManwaViewMode.Info) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = title,
                    modifier = titleGesture,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (viewMode == ManwaViewMode.Info) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = comic.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
