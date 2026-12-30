package dev.cwd.accountpal.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.ui.formatting.label
import kotlinx.datetime.LocalDate

@Composable
internal fun DateHeader(date: LocalDate, count: Int) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    Row(
        Modifier.fillMaxWidth().background(colors.background).padding(top = 12.dp)
            .background(colors.primaryContainer, shape).padding(horizontal = 16.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(date.label(), Modifier.weight(1f), color = colors.onPrimaryContainer, style = MaterialTheme.typography.titleSmall)
        Text(transactionCount(count), color = colors.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
    }
}

internal fun transactionCount(count: Int) = if (count == 1) "1 transaction" else "$count transactions"
