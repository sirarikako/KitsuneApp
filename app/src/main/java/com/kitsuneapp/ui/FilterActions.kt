package com.kitsuneapp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.kitsuneapp.R

@Composable
internal fun StatefulIconButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val buttonShape = if (compact) Modifier.clip(CircleShape) else Modifier
    val background = if (compact) Modifier else {
        Modifier.size(44.dp).clip(ControlShape)
            .background(if (active) colors.primaryContainer else colors.surface)
            .border(1.dp, if (active) colors.primary else colors.outlineVariant, ControlShape)
    }
    val ink = when {
        active -> colors.primary
        compact -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    Box(
        modifier.size(48.dp).then(buttonShape)
            .semantics { selected = active }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(background, contentAlignment = Alignment.Center) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, label, Modifier.size(18.dp), tint = ink)
                if (active) {
                    Box(
                        Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp)
                            .size(6.dp).clip(CircleShape).background(colors.primary),
                    )
                }
            }
        }
    }
}

@Composable
internal fun ClearFilterAction(onClick: () -> Unit) {
    TextAction("清除筛选", onClick, leading = designIcon(R.drawable.ks_x), singleLine = true)
}
