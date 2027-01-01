package com.pulse.bluetoothdisable.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pulse.bluetoothdisable.R

/** The caller chooses a scrolling Column or a lazy list and applies its own content padding. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoverSetupScaffold(
    title: String,
    busy: Boolean,
    onBack: () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    BackHandler { if (!busy) onBack() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !busy) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.about_back))
                    }
                },
            )
        },
    ) { padding ->
        content(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding())
    }
}

@Composable
internal fun CoverSetupStep(text: String) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(text, Modifier.padding(horizontal = 16.dp, vertical = 8.dp), textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun CoverSetupInstructions(title: String, text: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text)
        }
    }
}

@Composable
internal fun CoverSetupActions(
    primary: String,
    enabled: Boolean,
    busy: Boolean,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    confirmTag: String,
    cancel: String = stringResource(R.string.cancel),
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
            enabled = enabled && !busy,
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth().testTag(confirmTag),
        ) {
            if (busy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Text(primary, textAlign = TextAlign.Center)
        }
        TextButton(
            enabled = !busy,
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth().testTag("${confirmTag}_cancel"),
        ) { Text(cancel, textAlign = TextAlign.Center) }
    }
}

@Composable
internal fun CoverSetupIcon(icon: ImageVector) {
    Box {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Icon(icon, contentDescription = null, modifier = Modifier.padding(18.dp),
                tint = MaterialTheme.colorScheme.primary)
        }
        Surface(modifier = Modifier.align(Alignment.BottomEnd), shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer) {
            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(22.dp).padding(4.dp))
        }
    }
}

/** Only the body scrolls. A busy operation also blocks back, outside taps and swipe dismissal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoverSetupSheet(
    onDismiss: () -> Unit,
    busy: Boolean,
    confirmLabel: String?,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    testTag: String,
    actionTagPrefix: String,
    confirmColor: Color = MaterialTheme.colorScheme.primary,
    confirmContentColor: Color = contentColorFor(confirmColor),
    confirmTag: String = "${actionTagPrefix}_continue",
    showConfirm: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
        sheetGesturesEnabled = !busy,
        properties = ModalBottomSheetProperties(
            shouldDismissOnBackPress = !busy,
            shouldDismissOnClickOutside = !busy,
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal) },
    ) {
        Column(
            Modifier.fillMaxWidth().testTag(testTag).imePadding().navigationBarsPadding()
                .padding(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !busy,
                    modifier = Modifier.weight(1f).testTag("${actionTagPrefix}_cancel"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                ) { Text(stringResource(R.string.cancel), textAlign = TextAlign.Center) }
                if (showConfirm && confirmLabel != null) {
                    Button(
                        onClick = onConfirm,
                        enabled = confirmEnabled && !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = confirmColor, contentColor = confirmContentColor),
                        modifier = Modifier.weight(1.2f).testTag(confirmTag),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                    ) { Text(confirmLabel, textAlign = TextAlign.Center) }
                }
            }
        }
    }
}
