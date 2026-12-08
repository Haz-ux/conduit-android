package io.github.hasid111.conduit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.data.network.ClarifyQuestion
import io.github.hasid111.conduit.data.network.NeedsYouKind
import io.github.hasid111.conduit.data.network.PendingNeedsYouItem
import io.github.hasid111.conduit.ui.theme.ConduitCodeTextStyle
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NeedsYouPane(
    items: List<PendingNeedsYouItem>,
    onApprove: (PendingNeedsYouItem, String) -> Unit,
    onAnswerClarifyQuestion: (PendingNeedsYouItem, String, String?) -> Unit,
    onSkipAllClarify: (PendingNeedsYouItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.listSurface)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = "Needs you",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
        )
        Text(
            text = "Pending command approvals and interactive question forms",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
        )

        Spacer(Modifier.height(14.dp))

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "All clear — nothing waiting on you.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textTertiary,
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    val shape = RoundedCornerShape(ConduitRadii.Card)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(palette.warning.copy(alpha = 0.09f))
                            .border(1.dp, palette.warning.copy(alpha = 0.34f), shape)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(palette.warning.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (item.kind == NeedsYouKind.Approval) {
                                            Icons.Rounded.Shield
                                        } else {
                                            Icons.Rounded.HelpOutline
                                        },
                                        contentDescription = null,
                                        tint = palette.warning,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Text(
                                    text = if (item.kind == NeedsYouKind.Approval) {
                                        "APPROVAL NEEDED"
                                    } else {
                                        item.title.uppercase()
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.warning,
                                )
                            }

                            if (item.kind == NeedsYouKind.Clarify) {
                                TextButton(onClick = { onSkipAllClarify(item) }) {
                                    Text("Skip all", color = palette.textTertiary)
                                }
                            }
                        }

                        if (item.kind == NeedsYouKind.Approval) {
                            Text(
                                text = item.summary,
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.textPrimary,
                            )

                            item.command?.takeIf { it.isNotBlank() }?.let { cmd ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(ConduitRadii.CodeBlock))
                                        .background(palette.codeBg)
                                        .padding(12.dp),
                                ) {
                                    Text(
                                        text = cmd,
                                        style = ConduitCodeTextStyle,
                                        color = palette.textPrimary,
                                    )
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                item.choices.forEach { choice ->
                                    when (choice) {
                                        "once" -> Button(
                                            onClick = { onApprove(item, choice) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = palette.bubbleTop,
                                                contentColor = palette.bubbleInk,
                                            ),
                                            shape = RoundedCornerShape(999.dp),
                                        ) { Text("Run") }

                                        "deny" -> Button(
                                            onClick = { onApprove(item, choice) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = palette.danger,
                                                contentColor = Color.White,
                                            ),
                                            shape = RoundedCornerShape(999.dp),
                                        ) { Text("Reject") }

                                        else -> OutlinedButton(
                                            onClick = { onApprove(item, choice) },
                                            shape = RoundedCornerShape(999.dp),
                                        ) {
                                            Text(
                                                when (choice) {
                                                    "session" -> "Allow session"
                                                    "always" -> "Always allow"
                                                    else -> choice
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            val questions = item.questions.ifEmpty {
                                listOf(
                                    ClarifyQuestion(
                                        qid = "0",
                                        question = item.summary,
                                        choices = item.choices,
                                    )
                                )
                            }
                            questions.forEachIndexed { idx, q ->
                                if (idx > 0) {
                                    HorizontalDivider(color = palette.line)
                                }
                                ClarifyQuestionBlock(
                                    question = q,
                                    onSubmit = { ans -> onAnswerClarifyQuestion(item, q.qid, ans) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClarifyQuestionBlock(
    question: ClarifyQuestion,
    onSubmit: (String?) -> Unit,
) {
    val palette = LocalConduitPalette.current
    var customAnswer by remember(question.qid) { mutableStateOf("") }
    var multiSelected by remember(question.qid) { mutableStateOf(setOf<String>()) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = question.question,
            style = MaterialTheme.typography.titleSmall,
            color = palette.textPrimary,
        )

        if (question.lockedAnswer != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = palette.success,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Answered: ${question.lockedAnswer}",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.success,
                )
            }
            return@Column
        }

        if (question.choices.isNotEmpty()) {
            if (question.multiSelect) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    question.choices.forEach { option ->
                        val selected = option in multiSelected
                        FilterChip(
                            selected = selected,
                            onClick = {
                                multiSelected = if (selected) multiSelected - option else multiSelected + option
                            },
                            label = { Text(option) },
                        )
                    }
                }
                Button(
                    onClick = { onSubmit(multiSelected.joinToString(", ")) },
                    enabled = multiSelected.isNotEmpty(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.bubbleTop,
                        contentColor = palette.bubbleInk,
                    ),
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Text("Submit selected (${multiSelected.size})")
                }
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    question.choices.forEach { option ->
                        OutlinedButton(
                            onClick = { onSubmit(option) },
                            shape = RoundedCornerShape(999.dp),
                        ) { Text(option) }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = customAnswer,
                onValueChange = { customAnswer = it },
                placeholder = { Text("Type a custom answer…") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = { onSubmit(customAnswer.trim()) },
                enabled = customAnswer.isNotBlank(),
                shape = RoundedCornerShape(999.dp),
            ) { Text("Send") }
            TextButton(onClick = { onSubmit(null) }) {
                Text("Skip", color = palette.textTertiary)
            }
        }
    }
}
