package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.InstalledAppItem
import com.example.ui.AppFilter
import com.example.ui.MainUiState
import com.example.ui.components.AppIconThumbnail
import com.example.ui.components.StatusPill

@Composable
fun AppsScreen(
    state: MainUiState,
    onSearchChange: (String) -> Unit,
    onFilterChange: (AppFilter) -> Unit,
    onToggleApp: (InstalledAppItem) -> Unit,
    onSelectAllSocial: () -> Unit,
    onClearSelection: () -> Unit,
    onRefreshApps: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLockedActive = state.activeSnapshot != null

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.apps_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "${state.selectedCount} selected · ${state.installedApps.size} installed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onRefreshApps,
                    modifier = Modifier.testTag("refresh_apps_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Rescan installed apps",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(stringResource(R.string.apps_search_hint)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = "Clear search",
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("apps_search_input"),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    AppFilterChip("All", state.appFilter == AppFilter.ALL) {
                        onFilterChange(AppFilter.ALL)
                    }
                }
                item {
                    AppFilterChip("Social (${state.socialCount})", state.appFilter == AppFilter.SOCIAL) {
                        onFilterChange(AppFilter.SOCIAL)
                    }
                }
                item {
                    AppFilterChip("Selected (${state.selectedCount})", state.appFilter == AppFilter.SELECTED) {
                        onFilterChange(AppFilter.SELECTED)
                    }
                }
                if (isLockedActive) {
                    item {
                        AppFilterChip(
                            "Sealed (${state.activeSnapshot?.lockedPackages?.size ?: 0})",
                            state.appFilter == AppFilter.LOCKED,
                        ) {
                            onFilterChange(AppFilter.LOCKED)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onSelectAllSocial,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("select_all_social_button"),
                ) {
                    Text(stringResource(R.string.apps_select_social))
                }
                if (!isLockedActive && state.selectedCount > 0) {
                    TextButton(
                        onClick = onClearSelection,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("clear_selection_button"),
                    ) {
                        Text(stringResource(R.string.apps_clear_selection))
                    }
                }
                if (isLockedActive) {
                    Spacer(modifier = Modifier.weight(1f))
                    StatusPill(
                        text = "ADD-ONLY",
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        dotColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        val list = state.filteredApps
        if (list.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = if (state.isSyncingApps) "Scanning installed apps…" else "No matching apps found",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(list, key = { it.packageName }) { app ->
                    AppRuleRow(
                        item = app,
                        onToggle = { onToggleApp(app) },
                    )
                }
                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}

@Composable
private fun AppFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelLarge) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.testTag("filter_${label.lowercase().substringBefore(" ")}"),
    )
}

@Composable
private fun AppRuleRow(
    item: InstalledAppItem,
    onToggle: () -> Unit,
) {
    val borderColor = when {
        item.isLockedInActiveSession -> MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        item.isSelected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .testTag("app_row_${item.packageName}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppIconThumbnail(
                packageName = item.packageName,
                appName = item.appName,
                size = 46.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.appName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.isSocialMedia) {
                        Spacer(modifier = Modifier.width(6.dp))
                        StatusPill(
                            text = "SOCIAL",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            dotColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = buildString {
                        if (item.isLockedInActiveSession) {
                            append("Sealed until timer ends")
                        } else {
                            append(item.packageName)
                        }
                        if (item.totalBlockedAttempts > 0) {
                            append(" · ${item.totalBlockedAttempts} blocked")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.isLockedInActiveSession) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (item.isLockedInActiveSession) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Sealed until timer expires",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Switch(
                    checked = item.isSelected,
                    onCheckedChange = { onToggle() },
                    modifier = Modifier.testTag("switch_${item.packageName}"),
                )
            }
        }
    }
}
