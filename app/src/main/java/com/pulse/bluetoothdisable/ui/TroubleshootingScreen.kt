package com.pulse.bluetoothdisable.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pulse.bluetoothdisable.R
import com.pulse.bluetoothdisable.ui.theme.BluetoothDisableTheme

/** The UI accepts ordered, localized plain-text entries with unique, stable IDs. */
internal data class TroubleshootingQuestion(
    val id: String,
    val question: String,
    val answer: String,
)

/** Temporary mockup data only. Replace this source when the remote config is implemented. */
@Composable
internal fun troubleshootingPlaceholderQuestions(): List<TroubleshootingQuestion> {
    val answer = stringResource(R.string.troubleshooting_placeholder_answer)
    return (1..5).map { number ->
        TroubleshootingQuestion(
            id = "placeholder_$number",
            question = stringResource(R.string.troubleshooting_placeholder_question, number),
            answer = answer,
        )
    }
}

@Composable
internal fun TroubleshootingScreen(
    questions: List<TroubleshootingQuestion>,
    onBack: () -> Unit,
) {
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    // A changed list may remove the current item; do not reopen it unexpectedly.
    LaunchedEffect(questions, expandedId) {
        if (expandedId != null && questions.none { it.id == expandedId }) {
            expandedId = null
        }
    }

    BackHandler(onBack = onBack)
    TroubleshootingContent(
        questions = questions,
        expandedId = expandedId,
        onToggle = { id -> expandedId = if (expandedId == id) null else id },
        onBack = onBack,
    )
}

@Composable
private fun TroubleshootingContent(
    questions: List<TroubleshootingQuestion>,
    expandedId: String?,
    onToggle: (String) -> Unit,
    onBack: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxSize().testTag("troubleshooting_screen"),
        color = scheme.background,
        contentColor = scheme.onBackground,
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("troubleshooting_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.about_back))
                }
                Text(
                    stringResource(R.string.guide_troubleshooting),
                    modifier = Modifier.weight(1f).padding(start = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            ) {
                if (questions.isEmpty()) {
                    Text(
                        stringResource(R.string.troubleshooting_empty),
                        modifier = Modifier.testTag("troubleshooting_empty"),
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                    )
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth().testTag("troubleshooting_questions"),
                        shape = RoundedCornerShape(16.dp),
                        color = scheme.surfaceContainer,
                        contentColor = scheme.onSurface,
                    ) {
                        Column {
                            questions.forEachIndexed { index, item ->
                                key(item.id) {
                                    if (index != 0) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            color = scheme.outlineVariant.copy(alpha = 0.75f),
                                        )
                                    }
                                    TroubleshootingQuestionRow(
                                        item = item,
                                        expanded = expandedId == item.id,
                                        onToggle = { onToggle(item.id) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TroubleshootingQuestionRow(
    item: TroubleshootingQuestion,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "faq-chevron")
    val stateLabel = stringResource(
        if (expanded) R.string.troubleshooting_expanded else R.string.troubleshooting_collapsed,
    )
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 66.dp)
                .testTag("troubleshooting_question_" + item.id)
                .semantics { stateDescription = stateLabel }
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                item.question,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp),
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.width(12.dp))
            Icon(
                Icons.Default.ExpandMore,
                contentDescription = null,
                modifier = Modifier.size(24.dp).rotate(rotation),
                tint = scheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            Text(
                item.answer,
                modifier = Modifier.fillMaxWidth().testTag("troubleshooting_answer_" + item.id)
                    .padding(start = 16.dp, end = 16.dp, bottom = 18.dp),
                style = MaterialTheme.typography.bodyLarge,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

@Preview(name = "Troubleshooting – dark", locale = "ru", widthDp = 393, heightDp = 800)
@Composable
private fun TroubleshootingDarkPreview() = TroubleshootingPreview(true)

@Preview(name = "Troubleshooting – light", locale = "ru", widthDp = 393, heightDp = 800)
@Composable
private fun TroubleshootingLightPreview() = TroubleshootingPreview(false)

@Composable
private fun TroubleshootingPreview(dark: Boolean) {
    BluetoothDisableTheme(darkTheme = dark) {
        TroubleshootingContent(
            questions = troubleshootingPlaceholderQuestions(),
            expandedId = "placeholder_2",
            onToggle = {},
            onBack = {},
        )
    }
}
