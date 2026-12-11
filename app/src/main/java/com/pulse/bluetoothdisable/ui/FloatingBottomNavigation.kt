package com.pulse.bluetoothdisable.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Block
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.ui.tour.MainTourTarget
import com.pulse.bluetoothdisable.updates.UpdateIcon

internal enum class BottomDestination { THEME, LANGUAGE, ABOUT, COVER_MODE, UPDATES, DOMAIN_BLOCKING }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MainNavigationSheet(
    onDismiss: () -> Unit,
    onSelect: (BottomDestination) -> Unit,
    showDragHandle: Boolean = true,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("main_navigation_drawer"),
        dragHandle = if (showDragHandle) {
            { BottomSheetDefaults.DragHandle(Modifier.testTag("main_navigation_drag_handle")) }
        } else null,
    ) {
        NavigationRows(enabled = true, onSelect = onSelect, targetModifier = { Modifier })
    }
}

/** In-root replica for the existing guided tour: no actions can fire beneath the spotlight. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TourNavigationSheet(
    targetModifier: (MainTourTarget) -> Modifier,
    modifier: Modifier = Modifier,
    showDragHandle: Boolean = true,
) {
    Surface(
        modifier = modifier.fillMaxWidth().fillMaxHeight(0.58f),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.navigationBarsPadding()) {
            if (showDragHandle) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    BottomSheetDefaults.DragHandle(Modifier.testTag("main_navigation_drag_handle"))
                }
            }
            NavigationRows(enabled = false, onSelect = {}, targetModifier = targetModifier)
        }
    }
}

@Composable
private fun NavigationRows(
    enabled: Boolean,
    onSelect: (BottomDestination) -> Unit,
    targetModifier: (MainTourTarget) -> Modifier,
) {
    val itemColor = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f)
        Color(0xFF64B5F6) else Color(0xFF1565C0)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
        BottomDestination.entries.filter { enabled || it != BottomDestination.DOMAIN_BLOCKING }.forEachIndexed { index, destination ->
            val target = when (destination) {
                BottomDestination.THEME -> MainTourTarget.THEME
                BottomDestination.LANGUAGE -> MainTourTarget.LANGUAGE
                BottomDestination.ABOUT -> MainTourTarget.ABOUT
                BottomDestination.COVER_MODE -> MainTourTarget.COVER_MODE
                BottomDestination.UPDATES -> MainTourTarget.UPDATES
                BottomDestination.DOMAIN_BLOCKING -> null
            }
            val label = when (destination) {
                BottomDestination.THEME -> stringResource(R.string.navigation_theme)
                BottomDestination.LANGUAGE -> stringResource(R.string.navigation_language)
                BottomDestination.ABOUT -> stringResource(R.string.about_app_title)
                BottomDestination.COVER_MODE -> stringResource(R.string.navigation_cover_mode)
                BottomDestination.UPDATES -> stringResource(R.string.navigation_updates)
                BottomDestination.DOMAIN_BLOCKING -> stringResource(R.string.domain_title)
            }
            if (index != 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)
                    .then(target?.let(targetModifier) ?: Modifier)
                    .then(if (enabled) Modifier.testTag(if (destination == BottomDestination.UPDATES) "check_updates" else "bottom_nav_${destination.name.lowercase()}") else Modifier)
                    .clickable(enabled = enabled, role = Role.Button) { onSelect(destination) }
                    .padding(horizontal = 4.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                    when (destination) {
                        BottomDestination.THEME -> Icon(Icons.Default.Palette, null, tint = itemColor)
                        BottomDestination.LANGUAGE -> Icon(Icons.Default.Language, null, tint = itemColor)
                        BottomDestination.ABOUT -> Icon(Icons.Default.Info, null, tint = itemColor)
                        BottomDestination.COVER_MODE -> Image(painterResource(R.drawable.cover_mode_nav_icon), null,
                            Modifier.size(28.dp), colorFilter = ColorFilter.tint(itemColor))
                        BottomDestination.UPDATES -> Icon(UpdateIcon, null, tint = itemColor)
                        BottomDestination.DOMAIN_BLOCKING -> Icon(Icons.Default.Block, null, tint = itemColor)
                    }
                }
                Spacer(Modifier.width(16.dp))
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
