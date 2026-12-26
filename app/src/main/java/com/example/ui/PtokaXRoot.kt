package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ScriptsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UsersScreen

enum class HubTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD(R.string.nav_hub, Icons.Rounded.Hub, Icons.Outlined.Hub),
    USERS(R.string.nav_users, Icons.Rounded.Group, Icons.Outlined.Group),
    SCRIPTS(R.string.nav_scripts, Icons.Rounded.Code, Icons.Outlined.Code),
    CONSOLE(R.string.nav_console, Icons.Rounded.Terminal, Icons.Outlined.Terminal),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
fun PtokaXRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val snapshot by viewModel.snapshot.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val regUsers by viewModel.registeredUsers.collectAsStateWithLifecycle()
    val bans by viewModel.bans.collectAsStateWithLifecycle()
    val profiles by viewModel.profiles.collectAsStateWithLifecycle()
    val scripts by viewModel.scripts.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(HubTab.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.startHub()
    }

    val startHubWithPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startHub()
            } else {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            viewModel.startHub()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        val mainContent: @Composable (Modifier) -> Unit = { contentMod ->
            Box(
                modifier = contentMod.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 900.dp)
                ) {
                    when (currentTab) {
                        HubTab.DASHBOARD -> DashboardScreen(
                            snapshot = snapshot,
                            config = config,
                            scripts = scripts,
                            recentLogs = logs,
                            onStart = startHubWithPermission,
                            onStop = viewModel::stopHub,
                            onRestart = viewModel::restartHub,
                            onRefreshIps = viewModel::refreshIps,
                            onCopyAddress = { url ->
                                viewModel.copyToClipboard("dchub", url, "Скопировано: $url")
                            },
                            onOpenScripts = { currentTab = HubTab.SCRIPTS },
                            onOpenConsole = { currentTab = HubTab.CONSOLE },
                            onOpenUsers = { currentTab = HubTab.USERS }
                        )
                        HubTab.USERS -> UsersScreen(
                            onlineUsers = snapshot.onlineUsers,
                            registeredUsers = regUsers,
                            bans = bans,
                            profiles = profiles,
                            onKick = viewModel::kickUser,
                            onBan = viewModel::banUser,
                            onRemoveBan = viewModel::removeBan,
                            onClearAllBans = viewModel::clearAllBans,
                            onRedirect = viewModel::redirectUser,
                            onSendPm = viewModel::sendPm,
                            onSaveReg = viewModel::saveRegisteredUser,
                            onDeleteReg = viewModel::deleteRegisteredUser,
                            onSaveProfile = viewModel::saveProfile
                        )
                        HubTab.SCRIPTS -> ScriptsScreen(
                            scripts = scripts,
                            editorState = editorState,
                            luaEnabledGlobal = config.luaScriptingEnabled,
                            onToggleScript = viewModel::toggleScript,
                            onReloadAll = viewModel::reloadAllScripts,
                            onMoveScript = viewModel::moveScript,
                            onDeleteScript = viewModel::deleteScript,
                            onOpenScript = viewModel::openScriptEditor,
                            onCreateNewScript = viewModel::openNewScriptEditor,
                            onImportLua = viewModel::importLuaScript,
                            onReadForExport = viewModel::readScriptForExport,
                            onEditorContentChange = viewModel::updateEditorContent,
                            onEditorCheckSyntax = viewModel::checkEditorSyntax,
                            onEditorSave = viewModel::saveEditorScript,
                            onEditorClose = viewModel::closeScriptEditor
                        )
                        HubTab.CONSOLE -> ConsoleScreen(
                            logs = logs,
                            onSendInput = viewModel::sendConsoleInput,
                            onClearLogs = viewModel::clearLogs,
                            onExportLogsText = viewModel::buildLogsExportText
                        )
                        HubTab.SETTINGS -> SettingsScreen(
                            config = config,
                            themeMode = themeMode,
                            onSaveConfig = viewModel::saveConfig,
                            onThemeModeChange = viewModel::setThemeMode,
                            onExportConfigJson = viewModel::exportConfigJson,
                            onImportConfigJson = viewModel::importConfigJson
                        )
                    }
                }
            }
        }

        if (useRail) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (editorState == null || currentTab != HubTab.SCRIPTS) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            HubTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) }
                                )
                            }
                        }
                    }
                    mainContent(Modifier.weight(1f))
                }
            }
        } else {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (editorState == null || currentTab != HubTab.SCRIPTS) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            HubTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                mainContent(Modifier.padding(innerPadding))
            }
        }
    }
}
