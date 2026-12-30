package dev.cwd.accountpal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

@Composable
internal fun AccountAvatar(name: String) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(40.dp).background(colors.secondaryContainer, MaterialTheme.shapes.small).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = colors.onSecondaryContainer)
    }
}
