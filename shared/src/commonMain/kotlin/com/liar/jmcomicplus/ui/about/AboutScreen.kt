package com.liar.jmcomicplus.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.liar.jmcomicplus.AppMeta
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.about_app_icon
import com.liar.jmcomicplus.generated.resources.about_issues
import com.liar.jmcomicplus.generated.resources.about_issues_subtitle
import com.liar.jmcomicplus.generated.resources.about_license
import com.liar.jmcomicplus.generated.resources.about_licenses
import com.liar.jmcomicplus.generated.resources.about_licenses_subtitle
import com.liar.jmcomicplus.generated.resources.about_open_github
import com.liar.jmcomicplus.generated.resources.about_open_issues
import com.liar.jmcomicplus.generated.resources.about_project_info
import com.liar.jmcomicplus.generated.resources.about_project_url
import com.liar.jmcomicplus.generated.resources.about_version_format
import com.liar.jmcomicplus.generated.resources.about_view_licenses
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.data.network.appVersion
import com.liar.jmcomicplus.generated.resources.app
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem
import com.liar.jmcomicplus.ui.widget.text.TitleItem
import org.jetbrains.compose.resources.painterResource

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
private const val GITHUB_REPO_URL = "https://github.com/1wc10086/JMComicPlus"

private const val GITHUB_ISSUES_URL = "$GITHUB_REPO_URL/issues"

private const val PROJECT_LICENSE = "AGPL-3.0"

@Composable
fun AboutScreen(
    onNavigateToLicenses: () -> Unit,
) {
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
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {

        item(key = "about-identity") {
            AppIdentityHeader()
        }

        item(key = "about-rows") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TitleItem(
                    icon = Icons.Outlined.Public,
                    text = stringResource(Res.string.about_project_info),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    PreferenceItem(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        title = stringResource(Res.string.about_project_url),
                        subtitle = GITHUB_REPO_URL.removePrefix("https://"),
                        startIcon = Icons.Outlined.Public,
                        shape = ShapeDefaults.byIndex(0, 4),
                        containerColor = containerColor,
                        onClick = { uriHandler.openUri(GITHUB_REPO_URL) },
                        endContent = {
                            Icon(
                                imageVector = Icons.Outlined.OpenInNew,
                                contentDescription = stringResource(Res.string.about_open_github),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                    PreferenceItem(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        title = stringResource(Res.string.about_issues),
                        subtitle = stringResource(Res.string.about_issues_subtitle),
                        startIcon = Icons.Outlined.BugReport,
                        shape = ShapeDefaults.byIndex(1, 4),
                        containerColor = containerColor,
                        onClick = { uriHandler.openUri(GITHUB_ISSUES_URL) },
                        endContent = {
                            Icon(
                                imageVector = Icons.Outlined.OpenInNew,
                                contentDescription = stringResource(Res.string.about_open_issues),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                    PreferenceItem(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        title = stringResource(Res.string.about_license),
                        subtitle = PROJECT_LICENSE,
                        startIcon = Icons.Outlined.Description,
                        shape = ShapeDefaults.byIndex(2, 4),
                        containerColor = containerColor,
                        onClick = null,
                    )
                    PreferenceItem(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        title = stringResource(Res.string.about_licenses),
                        subtitle = stringResource(Res.string.about_licenses_subtitle),
                        startIcon = Icons.Outlined.Code,
                        shape = ShapeDefaults.byIndex(3, 4),
                        containerColor = containerColor,
                        onClick = onNavigateToLicenses,
                        endContent = {
                            Icon(
                                imageVector = Icons.Outlined.OpenInNew,
                                contentDescription = stringResource(Res.string.about_view_licenses),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppIdentityHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 36.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Image(
            painter = painterResource(Res.drawable.app),
            contentDescription = stringResource(Res.string.about_app_icon),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(18.dp)),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = AppMeta.APP_NAME,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(Res.string.about_version_format, appVersion()),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
