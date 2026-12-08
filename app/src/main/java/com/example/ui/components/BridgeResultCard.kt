package com.example.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.config.BridgeConfig
import com.example.model.AnalysisUiState
import com.example.model.BridgeResult
import com.example.model.GroundingSource
import com.example.model.UrgencyLevel
import com.example.ui.theme.LocalBridgeColors

@Composable
fun BridgeResultCard(
    analysisState: AnalysisUiState,
    onRetryClick: () -> Unit,
    onViewSampleClick: () -> Unit,
    onClearResultClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bridgeColors = LocalBridgeColors.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(1.2.dp, bridgeColors.cardBorder, MaterialTheme.shapes.large)
            .testTag("result_card"),
        shape = MaterialTheme.shapes.large,
        color = bridgeColors.translucentCard,
        tonalElevation = 1.dp,
        shadowElevation = 4.dp
    ) {
        when (analysisState) {
            AnalysisUiState.Empty -> EmptyResultContent(onViewSampleClick = onViewSampleClick)
            AnalysisUiState.Loading -> LoadingResultContent()
            is AnalysisUiState.Error -> ErrorResultContent(
                error = analysisState,
                onRetryClick = onRetryClick
            )
            is AnalysisUiState.Success -> SuccessResultContent(
                result = analysisState.result,
                onClearResultClick = onClearResultClick
            )
        }
    }
}

@Composable
private fun EmptyResultContent(
    onViewSampleClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp)
            .testTag("result_empty_state"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                BridgeLogoMark(modifier = Modifier.size(28.dp))
            }
        }
        Text(
            text = "Ready when you are",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = "Describe what is going on, attach a photograph or PDF/Office document, or record a voice note. " +
                "ClearMind will return a plain-language summary, observed facts, calibrated scores, and practical next steps.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            onClick = onViewSampleClick,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("demo_sample_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Visibility,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "View sample clarity card")
        }
    }
}

@Composable
private fun LoadingResultContent() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(28.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("result_loading_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = 3.dp
        )
        Text(
            text = "Finding clarity\u2026",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Reviewing your input and organizing what is clear, uncertain, and actionable.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ErrorResultContent(
    error: AnalysisUiState.Error,
    onRetryClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(22.dp)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("result_error_state"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Text(
                text = error.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }
        Text(
            text = error.message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = error.actionHint,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
        Button(
            onClick = onRetryClick,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("retry_clarity_button")
        ) {
            Icon(
                imageVector = Icons.Outlined.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(text = "Try again")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuccessResultContent(
    result: BridgeResult,
    onClearResultClick: () -> Unit
) {
    val bridgeColors = LocalBridgeColors.current

    // Note: No Copy button is rendered. SelectionContainer allows users to select and copy text natively.
    SelectionContainer {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp)
                .testTag("result_success_state"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (result.isSampleDemo) {
                    StatusBadge(
                        icon = Icons.Outlined.Visibility,
                        text = BridgeConfig.Labels.DEMO_BADGE,
                        backgroundColor = bridgeColors.demoBadgeBg,
                        foregroundColor = bridgeColors.demoBadgeFg,
                        modifier = Modifier.testTag("demo_badge")
                    )
                } else {
                    StatusBadge(
                        icon = Icons.Outlined.AutoAwesome,
                        text = BridgeConfig.Labels.LIVE_BADGE,
                        backgroundColor = MaterialTheme.colorScheme.primaryContainer,
                        foregroundColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("live_ai_badge")
                    )
                }

                if (result.urgency != UrgencyLevel.NOT_APPLICABLE) {
                    val (bg, fg, icon) = when (result.urgency) {
                        UrgencyLevel.LOW -> Triple(
                            bridgeColors.urgencyLowBg,
                            bridgeColors.urgencyLowFg,
                            Icons.Outlined.CheckCircle
                        )
                        UrgencyLevel.MEDIUM -> Triple(
                            bridgeColors.urgencyMediumBg,
                            bridgeColors.urgencyMediumFg,
                            Icons.Outlined.Schedule
                        )
                        UrgencyLevel.HIGH -> Triple(
                            bridgeColors.urgencyHighBg,
                            bridgeColors.urgencyHighFg,
                            Icons.Outlined.PriorityHigh
                        )
                        UrgencyLevel.NOT_APPLICABLE -> Triple(
                            bridgeColors.urgencyLowBg,
                            bridgeColors.urgencyLowFg,
                            Icons.Outlined.Info
                        )
                    }
                    StatusBadge(
                        icon = icon,
                        text = result.urgency.label,
                        backgroundColor = bg,
                        foregroundColor = fg,
                        modifier = Modifier.testTag("urgency_badge")
                    )
                }
            }

            if (result.isSampleDemo) {
                Surface(
                    color = bridgeColors.demoBadgeBg.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Sample preview \u2014 this example was not generated from your input.",
                        style = MaterialTheme.typography.bodySmall,
                        color = bridgeColors.demoBadgeFg,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Text(
                text = result.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .semantics { heading() }
                    .testTag("result_title")
            )

            // Decision Rubric Verdict & 0-100 Score Banner
            if (result.verdict != null || result.score != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, bridgeColors.cardBorder, MaterialTheme.shapes.medium)
                        .testTag("decision_score_banner")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = result.verdict ?: "Decision evaluation",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            result.score?.let { sc ->
                                Text(
                                    text = "$sc / 100",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        result.score?.let { sc ->
                            LinearProgressIndicator(
                                progress = { (sc.coerceIn(0, 100)) / 100f },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }

            // Clear Summary / Explanation
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = BridgeConfig.Labels.SUMMARY_SECTION,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = result.summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("result_summary")
                )
            }

            if (result.urgency == UrgencyLevel.HIGH) {
                Surface(
                    color = bridgeColors.urgencyHighBg,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("high_urgency_disclaimer")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PriorityHigh,
                            contentDescription = null,
                            tint = bridgeColors.urgencyHighFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "ClearMind is an AI assistant, not a doctor, lawyer, or emergency dispatcher. If there appears to be immediate danger, seek local emergency assistance and verify critical details with a qualified professional.",
                            style = MaterialTheme.typography.bodySmall,
                            color = bridgeColors.urgencyHighFg
                        )
                    }
                }
            }

            if (result.criteriaBreakdown.isNotEmpty()) {
                HorizontalDivider(color = bridgeColors.cardBorder)
                ResultBulletSection(
                    heading = BridgeConfig.Labels.CRITERIA_SECTION,
                    icon = Icons.Outlined.Assessment,
                    items = result.criteriaBreakdown,
                    numbered = false,
                    sectionTag = "result_criteria_section"
                )
            }

            if (result.steps.isNotEmpty()) {
                HorizontalDivider(color = bridgeColors.cardBorder)
                ResultBulletSection(
                    heading = BridgeConfig.Labels.STEPS_SECTION,
                    icon = Icons.Outlined.CheckCircle,
                    items = result.steps,
                    numbered = true,
                    sectionTag = "result_steps_section"
                )
            }

            if (result.facts.isNotEmpty()) {
                HorizontalDivider(color = bridgeColors.cardBorder)
                ResultBulletSection(
                    heading = BridgeConfig.Labels.FACTS_SECTION,
                    icon = Icons.Outlined.FactCheck,
                    items = result.facts,
                    numbered = false,
                    sectionTag = "result_facts_section"
                )
            }

            if (result.questions.isNotEmpty()) {
                HorizontalDivider(color = bridgeColors.cardBorder)
                ResultBulletSection(
                    heading = BridgeConfig.Labels.QUESTIONS_SECTION,
                    icon = Icons.AutoMirrored.Outlined.HelpOutline,
                    items = result.questions,
                    numbered = false,
                    sectionTag = "result_questions_section"
                )
            }

            if (result.groundingSources.isNotEmpty()) {
                HorizontalDivider(color = bridgeColors.cardBorder)
                GroundingSourcesRow(sources = result.groundingSources)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(
                    onClick = onClearResultClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("clear_result_button")
                ) {
                    Text(text = "Clear result")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroundingSourcesRow(
    sources: List<GroundingSource>,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = BridgeConfig.Labels.SOURCES_SECTION,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            sources.forEach { source ->
                AssistChip(
                    onClick = { runCatching { uriHandler.openUri(source.url) } },
                    label = {
                        Text(
                            text = source.title,
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.OpenInNew,
                            contentDescription = "Open source",
                            modifier = Modifier.size(14.dp)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusBadge(
    icon: ImageVector,
    text: String,
    backgroundColor: Color,
    foregroundColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = backgroundColor,
        shape = RoundedCornerShape(999.dp),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = foregroundColor,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = foregroundColor
            )
        }
    }
}

@Composable
private fun ResultBulletSection(
    heading: String,
    icon: ImageVector,
    items: List<String>,
    numbered: Boolean,
    sectionTag: String
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(sectionTag),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = heading,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
        }

        items.forEachIndexed { index, item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = if (numbered) "${index + 1}." else "\u2022",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = item,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
