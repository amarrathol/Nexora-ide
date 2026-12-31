package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Commit
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.data.AppDestination
import com.example.ui.LocalNexoraStrings
import com.example.ui.components.NexoraAnimatedLogo

private data class DrawerMenuItem(
    val label: String,
    val icon: ImageVector,
    val destination: AppDestination,
    val isNewChat: Boolean = false
)

@Composable
fun NexoraDrawerContent(
    currentDestination: AppDestination,
    isAdmin: Boolean,
    onNewChat: () -> Unit,
    onNavigate: (AppDestination) -> Unit
) {
    val s = LocalNexoraStrings.current
    val primaryItems = listOf(
        DrawerMenuItem(s.drawerNewChat, Icons.Rounded.ChatBubbleOutline, AppDestination.HOME, isNewChat = true),
        DrawerMenuItem(s.drawerNewProject, Icons.Rounded.Add, AppDestination.NEW_PROJECT),
        DrawerMenuItem(s.drawerMyProjects, Icons.Rounded.FolderOpen, AppDestination.MY_PROJECTS),
        DrawerMenuItem(s.drawerImportProject, Icons.Rounded.UploadFile, AppDestination.IMPORT_PROJECT)
    )
    val workspaceItems = listOf(
        DrawerMenuItem(s.drawerCodeEditor, Icons.Rounded.Code, AppDestination.CODE_EDITOR),
        DrawerMenuItem(s.drawerTerminal, Icons.Rounded.Terminal, AppDestination.TERMINAL),
        DrawerMenuItem(s.drawerPackages, Icons.Rounded.Inventory2, AppDestination.PACKAGES),
        DrawerMenuItem(s.drawerRuntimes, Icons.Rounded.Memory, AppDestination.RUNTIMES),
        DrawerMenuItem(s.drawerPreview, Icons.Rounded.Preview, AppDestination.PREVIEW),
        DrawerMenuItem(s.drawerBuildManager, Icons.Rounded.Build, AppDestination.BUILD_MANAGER),
        DrawerMenuItem(s.drawerGitControl, Icons.Rounded.Commit, AppDestination.GIT_CONTROL)
    )
    val utilityItems = listOf(
        DrawerMenuItem(s.drawerDownloads, Icons.Rounded.Download, AppDestination.DOWNLOADS),
        DrawerMenuItem(s.drawerHistory, Icons.Rounded.History, AppDestination.HISTORY),
        DrawerMenuItem(s.drawerSettings, Icons.Rounded.Settings, AppDestination.SETTINGS),
        DrawerMenuItem(s.drawerAccount, Icons.Rounded.AccountCircle, AppDestination.ACCOUNT)
    )

    ModalDrawerSheet(
        modifier = Modifier.width(300.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NexoraAnimatedLogo(size = 40.dp, animateSparkle = false)
                Column {
                    Text("Nexora IDE", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Imagine. Code. Build. Deploy.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            primaryItems.forEach { item ->
                NavigationDrawerItem(
                    label = { Text(item.label) },
                    icon = { Icon(item.icon, contentDescription = null) },
                    selected = !item.isNewChat && currentDestination == item.destination,
                    onClick = {
                        if (item.isNewChat) onNewChat() else onNavigate(item.destination)
                    }
                )
            }

            Spacer(Modifier.height(6.dp))
            Text(
                text = s.drawerWorkspaceHeader,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
            workspaceItems.forEach { item ->
                NavigationDrawerItem(
                    label = { Text(item.label) },
                    icon = { Icon(item.icon, contentDescription = null) },
                    selected = currentDestination == item.destination,
                    onClick = { onNavigate(item.destination) }
                )
            }

            Spacer(Modifier.height(6.dp))
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            if (isAdmin) {
                NavigationDrawerItem(
                    label = { Text(s.drawerSuperAdmin) },
                    icon = { Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null) },
                    selected = currentDestination == AppDestination.ADMIN_DASHBOARD,
                    onClick = { onNavigate(AppDestination.ADMIN_DASHBOARD) }
                )
            }

            utilityItems.forEach { item ->
                NavigationDrawerItem(
                    label = { Text(item.label) },
                    icon = { Icon(item.icon, contentDescription = null) },
                    selected = currentDestination == item.destination,
                    onClick = { onNavigate(item.destination) }
                )
            }
        }
    }
}
