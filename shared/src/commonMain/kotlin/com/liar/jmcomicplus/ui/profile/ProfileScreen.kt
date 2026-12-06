package com.liar.jmcomicplus.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.SubcomposeAsyncImage
import com.liar.jmcomicplus.data.model.AppSettings
import com.liar.jmcomicplus.data.model.UserProfile
import com.liar.jmcomicplus.di.AppContainer
import com.liar.jmcomicplus.generated.resources.Res
import com.liar.jmcomicplus.generated.resources.login_button
import com.liar.jmcomicplus.generated.resources.nav_about
import com.liar.jmcomicplus.generated.resources.nav_daily_check
import com.liar.jmcomicplus.generated.resources.nav_download
import com.liar.jmcomicplus.generated.resources.profile_download_subtitle
import com.liar.jmcomicplus.generated.resources.nav_favorites
import com.liar.jmcomicplus.generated.resources.nav_history
import com.liar.jmcomicplus.generated.resources.nav_settings
import com.liar.jmcomicplus.generated.resources.profile_about_subtitle
import com.liar.jmcomicplus.generated.resources.profile_avatar
import com.liar.jmcomicplus.generated.resources.profile_daily_subtitle
import com.liar.jmcomicplus.generated.resources.profile_fav_capacity
import com.liar.jmcomicplus.generated.resources.profile_favorites
import com.liar.jmcomicplus.generated.resources.profile_favorites_subtitle
import com.liar.jmcomicplus.generated.resources.profile_history_subtitle
import com.liar.jmcomicplus.generated.resources.profile_level
import com.liar.jmcomicplus.generated.resources.profile_logged_in
import com.liar.jmcomicplus.generated.resources.profile_logout
import com.liar.jmcomicplus.generated.resources.profile_menu
import com.liar.jmcomicplus.generated.resources.profile_not_logged_in
import com.liar.jmcomicplus.generated.resources.profile_settings_subtitle
import com.liar.jmcomicplus.generated.resources.profile_xp
import org.jetbrains.compose.resources.stringResource
import com.liar.jmcomicplus.ui.widget.ShapeDefaults
import com.liar.jmcomicplus.ui.widget.preferences.PreferenceItem
import com.liar.jmcomicplus.ui.widget.text.TitleItem

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.Orientation
import com.liar.jmcomicplus.ui.adaptive.mouseDragScroll
@Composable
fun ProfileScreen(
    onNavigateToSettings: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToFavorites: () -> Unit,
    onNavigateToDailyCheck: () -> Unit,
    onNavigateToDownload: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onNavigateToLogin: () -> Unit,
    viewModel: ProfileViewModel = viewModel { ProfileViewModel(AppContainer.repository) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = uiState.settings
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
        item(key = "profile-header") {
            ProfileHeader(
                settings = settings,
                imageHost = uiState.imageHost,
                onLogin = onNavigateToLogin,
            )
        }
        item(key = "profile-account-overview") {
            AccountOverviewCard(profile = settings.userProfile)
        }
        item(key = "profile-menu") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TitleItem(
                    icon = Icons.Outlined.Person,
                    text = stringResource(Res.string.profile_menu),
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(bottom = 8.dp),
                ) {
                    ProfileMenuItem(
                        icon = Icons.Outlined.Favorite,
                        title = stringResource(Res.string.nav_favorites),
                        subtitle = stringResource(Res.string.profile_favorites_subtitle),
                        shape = ShapeDefaults.byIndex(0, 6),
                        containerColor = containerColor,
                        onClick = onNavigateToFavorites,
                    )
                    ProfileMenuItem(
                        icon = Icons.Outlined.History,
                        title = stringResource(Res.string.nav_history),
                        subtitle = stringResource(Res.string.profile_history_subtitle),
                        shape = ShapeDefaults.byIndex(1, 6),
                        containerColor = containerColor,
                        onClick = onNavigateToHistory,
                    )
                    ProfileMenuItem(
                        icon = Icons.Outlined.Today,
                        title = stringResource(Res.string.nav_daily_check),
                        subtitle = stringResource(Res.string.profile_daily_subtitle),
                        shape = ShapeDefaults.byIndex(2, 6),
                        containerColor = containerColor,
                        onClick = onNavigateToDailyCheck,
                    )
                    ProfileMenuItem(
                        icon = Icons.Outlined.CloudDownload,
                        title = stringResource(Res.string.nav_download),
                        subtitle = stringResource(Res.string.profile_download_subtitle),
                        shape = ShapeDefaults.byIndex(3, 6),
                        containerColor = containerColor,
                        onClick = onNavigateToDownload,
                    )
                    ProfileMenuItem(
                        icon = Icons.Outlined.Settings,
                        title = stringResource(Res.string.nav_settings),
                        subtitle = stringResource(Res.string.profile_settings_subtitle),
                        shape = ShapeDefaults.byIndex(4, 6),
                        containerColor = containerColor,
                        onClick = onNavigateToSettings,
                    )
                    ProfileMenuItem(
                        icon = Icons.Outlined.Info,
                        title = stringResource(Res.string.nav_about),
                        subtitle = stringResource(Res.string.profile_about_subtitle),
                        shape = ShapeDefaults.byIndex(5, 6),
                        containerColor = containerColor,
                        onClick = onNavigateToAbout,
                    )
                }
            }
        }
        if (settings.isLoggedIn) {
            item(key = "profile-logout") {
                TextButton(
                    onClick = viewModel::logout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Logout,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(Res.string.profile_logout), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun ProfileMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    shape: androidx.compose.ui.graphics.Shape,
    containerColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    PreferenceItem(
        modifier = Modifier.padding(horizontal = 8.dp),
        onClick = onClick,
        title = title,
        subtitle = subtitle,
        startIcon = icon,
        shape = shape,
        containerColor = containerColor,
    )
}

@Composable
private fun ProfileHeader(
    settings: AppSettings,
    imageHost: String,
    onLogin: () -> Unit,
) {
    val profile = settings.userProfile
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !settings.isLoggedIn, onClick = onLogin)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(
            avatar = profile?.avatar.orEmpty(),
            imageHost = imageHost,
        )
        Spacer(modifier = Modifier.width(16.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = if (settings.isLoggedIn) {
                    profile?.username?.ifBlank { settings.username } ?: settings.username
                } else {
                    stringResource(Res.string.profile_not_logged_in)
                },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (settings.isLoggedIn) {
                Text(
                    text = profile?.levelName?.ifBlank { stringResource(Res.string.profile_logged_in) }
                        ?: stringResource(Res.string.profile_logged_in),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (!settings.isLoggedIn) {

            TextButton(onClick = onLogin) {
                Text(stringResource(Res.string.login_button))
            }
        }
    }
}

@Composable
private fun ProfileAvatar(avatar: String, imageHost: String) {
    val url = when {
        avatar.startsWith("http://") || avatar.startsWith("https://") -> avatar
        avatar.isNotBlank() && imageHost.isNotBlank() -> "${imageHost.trimEnd('/')}/media/users/${avatar.trimStart('/')}"
        else -> ""
    }
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isBlank()) {

            Icon(
                imageVector = Icons.Outlined.Person,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            SubcomposeAsyncImage(
                model = url,
                contentDescription = stringResource(Res.string.profile_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
        }
    }
}

@Composable
private fun AccountOverviewCard(profile: UserProfile?) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                AccountStat(stringResource(Res.string.profile_level), profile?.level?.let { "LV $it" } ?: "-")
                AccountStat("Jcoins", profile?.jCoins?.toString() ?: "-")
                AccountStat(stringResource(Res.string.profile_favorites), profile?.favoriteCount?.toString() ?: "-")
            }
            AccountProgress(
                title = stringResource(Res.string.profile_xp),
                value = profile?.experience,
                maximum = profile?.nextLevelExperience,
                progress = profile?.experiencePercent ?: 0f,
            )
            AccountProgress(
                title = stringResource(Res.string.profile_fav_capacity),
                value = profile?.favoriteCount,
                maximum = profile?.favoriteCapacity,
                progress = if (profile == null || profile.favoriteCapacity <= 0) {
                    0f
                } else {
                    profile.favoriteCount.toFloat() / profile.favoriteCapacity
                },
            )
        }
    }
}

@Composable
private fun AccountStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AccountProgress(
    title: String,
    value: Int?,
    maximum: Int?,
    progress: Float,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = if (value != null && maximum != null && maximum > 0) "$value/$maximum" else "-",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
