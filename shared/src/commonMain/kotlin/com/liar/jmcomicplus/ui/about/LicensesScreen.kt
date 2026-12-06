package com.liar.jmcomicplus.ui.about

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.licenses_transitive
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.widget.container
import com.liar.jmcomicplus.ui.widget.shapeByInteraction

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
data class LibraryLicense(
    val name: String,
    val version: String,
    val author: String,

    val licenses: List<LicenseRef>,
)

data class LicenseRef(
    val name: String,
    val url: String,
)

private const val TRANSITIVE_MARKER = "transitive"

private const val APACHE_2_0_URL = "https://www.apache.org/licenses/LICENSE-2.0"
private const val MIT_URL = "https://opensource.org/licenses/MIT"

private val libraryLicenses = listOf(
    LibraryLicense(
        "Compose Multiplatform",
        "1.11.1",
        "JetBrains",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "Kotlin Multiplatform",
        "2.4.10",
        "JetBrains",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "androidx Lifecycle / Navigation / Activity",
        "2.11.0 / 2.9.2 / 1.13.0",
        "JetBrains · AndroidX",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "Ktor",
        "3.5.2",
        "JetBrains",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "OkHttp",
        TRANSITIVE_MARKER,
        "Square",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "Coil",
        "3.5.0",
        "coil-kt",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "SQLDelight",
        "2.3.2",
        "Cash App",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "kotlinx.serialization",
        "1.11.0",
        "JetBrains",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "kotlinx.coroutines",
        TRANSITIVE_MARKER,
        "JetBrains",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "cryptography-kotlin",
        "0.6.0",
        "whyoleg",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
    LibraryLicense(
        "material-kolor",
        "5.0.0",
        "jordond",
        listOf(LicenseRef("MIT", MIT_URL)),
    ),
    LibraryLicense(
        "Material Icons",
        "1.7.3",
        "Google · JetBrains",
        listOf(LicenseRef("Apache-2.0", APACHE_2_0_URL)),
    ),
)

@Composable
fun LicensesScreen() {
    val uriHandler = LocalUriHandler.current
    val containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    val listState = rememberLazyListState()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .mouseDragScroll(Orientation.Vertical, listState),
        state = listState,
        contentPadding = PaddingValues(
            start = 8.dp,
            end = 8.dp,
            top = 8.dp,
            bottom = 18.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        itemsIndexed(libraryLicenses, key = { _, library -> library.name }) { index, library ->
            LibraryCard(
                library = library,
                shape = ShapeDefaults.byIndex(index, libraryLicenses.size),
                containerColor = containerColor,
                onClick = {

                    library.licenses.firstOrNull()?.url?.let { url ->
                        runCatching { uriHandler.openUri(url) }
                    }
                },
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
    }
}

@Composable
private fun LibraryCard(
    library: LibraryLicense,
    shape: androidx.compose.ui.graphics.Shape,
    containerColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val animatedShape = shapeByInteraction(
        shape = shape,
        pressedShape = ShapeDefaults.pressed,
        interactionSource = interactionSource,
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .container(
                shape = animatedShape,
                color = containerColor,
                autoShadowElevation = 0.dp,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = library.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            VersionChip(
                version = if (library.version == TRANSITIVE_MARKER) {
                    stringResource(Res.string.licenses_transitive)
                } else {
                    library.version
                },
            )
        }

        Row(verticalAlignment = Alignment.Bottom) {
            LicenseBadges(
                licenses = library.licenses,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(end = 8.dp),
            )
            Text(
                text = library.author,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(0.9f),
            )
        }
    }
}

@Composable
private fun VersionChip(version: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = version,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LicenseBadges(
    licenses: List<LicenseRef>,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        licenses.forEach { license ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = license.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
