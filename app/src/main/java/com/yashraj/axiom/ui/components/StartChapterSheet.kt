package com.yashraj.axiom.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.yashraj.axiom.data.ChapterItem
import com.yashraj.axiom.data.StartMode
import com.yashraj.axiom.ui.theme.AxiomAmber
import com.yashraj.axiom.ui.theme.AxiomCyan
import com.yashraj.axiom.ui.theme.AxiomViolet
import com.yashraj.axiom.ui.theme.subjectAccentColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StartChapterSheet(
    chapter: ChapterItem,
    onDismiss: () -> Unit,
    onSelectMode: (StartMode) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val subjectColor = subjectAccentColor(chapter.subject)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Surface(
                color = subjectColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = chapter.subject.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = subjectColor,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            Spacer(Modifier.height(10.dp))

            Text(
                text = "Start ${chapter.title}?",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(4.dp))

            Text(
                text = "Choose how you want to tackle this chapter.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(20.dp))

            ModeOptionCard(
                mode = StartMode.ALL_OVER,
                icon = Icons.Rounded.RocketLaunch,
                accent = AxiomCyan,
                isLastUsed = chapter.lastMode == StartMode.ALL_OVER,
                onClick = { onSelectMode(StartMode.ALL_OVER) }
            )

            Spacer(Modifier.height(12.dp))

            ModeOptionCard(
                mode = StartMode.REVISE_COMPLETELY,
                icon = Icons.Rounded.AutoStories,
                accent = AxiomViolet,
                isLastUsed = chapter.lastMode == StartMode.REVISE_COMPLETELY,
                onClick = { onSelectMode(StartMode.REVISE_COMPLETELY) }
            )

            Spacer(Modifier.height(12.dp))

            ModeOptionCard(
                mode = StartMode.SMART_FOCUS,
                icon = Icons.Rounded.Bolt,
                accent = AxiomAmber,
                isLastUsed = chapter.lastMode == StartMode.SMART_FOCUS,
                onClick = { onSelectMode(StartMode.SMART_FOCUS) }
            )
        }
    }
}

@Composable
private fun ModeOptionCard(
    mode: StartMode,
    icon: ImageVector,
    accent: Color,
    isLastUsed: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (isLastUsed) 1.5.dp else 1.dp,
            color = if (isLastUsed) accent.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = mode.title,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = mode.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isLastUsed) {
                        Surface(
                            color = accent.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "Last used",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = mode.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
