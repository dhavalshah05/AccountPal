package dev.cwd.accountpal.workspace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.cwd.accountpal.api.auth.User
import dev.cwd.accountpal.navigation.MainTab
import dev.cwd.accountpal.ui.Brand
import dev.cwd.accountpal.ui.components.LocalTabMessages
import dev.cwd.accountpal.ui.haptics.LocalAppHaptics

@Composable
internal fun MainTabs(
    model: WorkspaceViewModel,
    user: User,
    messages: SnackbarHostState,
    content: @Composable (MainTab) -> Unit,
) {
    val tabs = rememberSaveableStateHolder()
    val selected = model.selectedTab
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { WorkspaceHeader(user, model::openProfile) },
        bottomBar = { TabBar(selected, model::selectTab) },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding)) {
            CompositionLocalProvider(LocalTabMessages provides messages) {
                tabs.SaveableStateProvider(selected.name) { content(selected) }
            }
        }
    }
}

@Composable
private fun WorkspaceHeader(user: User, openProfile: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.background(colors.surface)) {
        Row(
            modifier = Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 72.dp)
                .padding(start = 20.dp, end = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Brand(Modifier.weight(1f, fill = false))
            IconButton(onClick = openProfile, modifier = Modifier.semantics { contentDescription = "Open profile" }) {
                Box(Modifier.size(40.dp).background(colors.primaryContainer, CircleShape), Alignment.Center) {
                    Text(user.initial(), color = colors.onPrimaryContainer, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        HorizontalDivider()
    }
}

internal fun User.initial() = email?.trim()?.firstOrNull()?.uppercase() ?: "P"

@Composable
private fun TabBar(selected: MainTab, select: (MainTab) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalAppHaptics.current
    Column {
        HorizontalDivider()
        NavigationBar(containerColor = colors.surface) {
            MainTab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = selected == tab,
                    onClick = {
                        if (tab != selected) haptics.selection()
                        select(tab)
                    },
                    icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                    label = {
                        BasicText(
                            tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(color = LocalContentColor.current),
                            maxLines = 1,
                            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 12.sp),
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.onPrimary,
                        selectedTextColor = colors.primary,
                        indicatorColor = colors.primary,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
