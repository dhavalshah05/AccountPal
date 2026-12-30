package dev.cwd.accountpal.ui.reports

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.cwd.accountpal.R
import dev.cwd.accountpal.api.common.ReportAmount
import dev.cwd.accountpal.ui.components.AccountAvatar
import dev.cwd.accountpal.ui.formatting.formatMagnitude
import dev.cwd.accountpal.ui.formatting.formatMoney

@Composable
internal fun ReportAccountRow(
    name: String,
    amount: ReportAmount,
    calculation: String? = null,
    showMagnitude: Boolean = false,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccountAvatar(name)
            Column(Modifier.weight(1f)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (showMagnitude) formatMagnitude(amount) else formatMoney(amount),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (!showMagnitude && amount.isNegative) colors.error else colors.primary,
                    )
                }
                if (calculation != null) {
                    Text(
                        calculation, Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    )
                }
            }
            ReportChevron(colors.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ReportChevron(color: Color) {
    Icon(painterResource(R.drawable.ic_dropdown), null, Modifier.size(18.dp).rotate(-90f), tint = color)
}
