package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BanEntity
import com.example.data.ProfileEntity
import com.example.data.RegisteredUserEntity
import com.example.server.NmdcProtocol
import com.example.server.OnlineUser
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NocCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.TerminalEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun UsersScreen(
    onlineUsers: List<OnlineUser>,
    registeredUsers: List<RegisteredUserEntity>,
    bans: List<BanEntity>,
    profiles: List<ProfileEntity>,
    onKick: (String, String) -> Unit,
    onBan: (ip: String, nick: String, reason: String, durationMinutes: Long?) -> Unit,
    onRemoveBan: (Long) -> Unit,
    onClearAllBans: () -> Unit,
    onRedirect: (String, String, String) -> Unit,
    onSendPm: (String, String) -> Unit,
    onSaveReg: (String, String, Int) -> Unit,
    onDeleteReg: (String) -> Unit,
    onSaveProfile: (ProfileEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var selectedOnlineUser by remember { mutableStateOf<OnlineUser?>(null) }
    var editingReg by remember { mutableStateOf<RegisteredUserEntity?>(null) }
    var showAddReg by remember { mutableStateOf(false) }
    var showAddBan by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<ProfileEntity?>(null) }

    val dateFormat = remember { SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            when (selectedTab) {
                1 -> FloatingActionButton(
                    onClick = { showAddReg = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_reg_fab")
                ) {
                    Icon(Icons.Rounded.PersonAdd, contentDescription = stringResource(R.string.cd_add_user))
                }
                2 -> FloatingActionButton(
                    onClick = { showAddBan = true },
                    containerColor = CrimsonAlert,
                    contentColor = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.testTag("add_ban_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_add_ban))
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Text(
                text = "Пользователи и права",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
            )

            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                listOf(
                    "${stringResource(R.string.tab_online)} (${onlineUsers.size})",
                    "${stringResource(R.string.tab_registered)} (${registeredUsers.size})",
                    "${stringResource(R.string.tab_bans)} (${bans.size})",
                    stringResource(R.string.tab_profiles)
                ).forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = title,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (onlineUsers.isEmpty()) {
                            item {
                                EmptyStatePanel(
                                    icon = Icons.Rounded.Group,
                                    title = "Нет подключённых пользователей",
                                    subtitle = "Запустите хаб и подключитесь с DC++ клиента (ApexDC++, FlylinkDC++, AirDC++)."
                                )
                            }
                        } else {
                            items(onlineUsers, key = { it.nick.lowercase() }) { user ->
                                OnlineUserCard(user = user, onClick = { selectedOnlineUser = user })
                            }
                        }
                    }
                }
                1 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (registeredUsers.isEmpty()) {
                            item {
                                EmptyStatePanel(
                                    icon = Icons.Rounded.VerifiedUser,
                                    title = "Нет зарегистрированных аккаунтов",
                                    subtitle = "Добавьте операторов, VIP или постоянных пользователей с защитой паролем."
                                )
                            }
                        } else {
                            items(registeredUsers, key = { it.nick }) { reg ->
                                val profName = profiles.firstOrNull { it.index == reg.profileIndex }?.name ?: "Профиль #${reg.profileIndex}"
                                NocCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { editingReg = reg }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    (if (reg.profileIndex <= 1) AmberGold else SignalCyan).copy(alpha = 0.16f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.VerifiedUser,
                                                contentDescription = null,
                                                tint = if (reg.profileIndex <= 1) AmberGold else SignalCyan,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = reg.nick,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "$profName • Пароль: SHA-256",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { editingReg = reg }) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Изменить", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = { onDeleteReg(reg.nick) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (bans.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = onClearAllBans) {
                                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Очистить все баны")
                                    }
                                }
                            }
                        }
                        if (bans.isEmpty()) {
                            item {
                                EmptyStatePanel(
                                    icon = Icons.Rounded.Block,
                                    title = "Список банов пуст",
                                    subtitle = "Здесь отображаются постоянные и временные блокировки по IP и нику."
                                )
                            }
                        } else {
                            items(bans, key = { it.id }) { ban ->
                                NocCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = ban.nick.ifBlank { ban.ip },
                                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                StatusPill(
                                                    label = if (ban.isPermanent) "НАВСЕГДА" else "ДО ${dateFormat.format(Date(ban.expiresAtMillis!!))}",
                                                    dotColor = if (ban.isPermanent) CrimsonAlert else AmberGold,
                                                    backgroundColor = (if (ban.isPermanent) CrimsonAlert else AmberGold).copy(alpha = 0.14f)
                                                )
                                            }
                                            if (ban.ip.isNotBlank() && ban.nick.isNotBlank()) {
                                                Text(
                                                    text = "IP: ${ban.ip}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "Причина: ${ban.reason} • Выдал: ${ban.bannedBy}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { onRemoveBan(ban.id) }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Снять бан", tint = TerminalEmerald, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                3 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(profiles, key = { it.index }) { profile ->
                            val permsCount = listOf(
                                profile.isOperator, profile.canKick, profile.canBan,
                                profile.canTempBan, profile.canUnban, profile.canRedirect,
                                profile.canManageRegs, profile.canManageScripts, profile.canChangeTopic,
                                profile.canSeeUserIp, profile.bypassLimits, profile.bypassAntiFlood,
                                profile.bypassHubFull, profile.canSendOpChat
                            ).count { it }
                            NocCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { editingProfile = profile }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background((if (profile.isOperator) AmberGold else SignalCyan).copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Shield,
                                            contentDescription = null,
                                            tint = if (profile.isOperator) AmberGold else SignalCyan,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "#${profile.index} ${profile.name}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${if (profile.isOperator) "Оператор" else "Пользователь"} • Активных прав: $permsCount/14",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Настроить права",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Online user action dialog
    selectedOnlineUser?.let { user ->
        OnlineUserActionDialog(
            user = user,
            onDismiss = { selectedOnlineUser = null },
            onSendPm = { msg -> onSendPm(user.nick, msg); selectedOnlineUser = null },
            onKick = { reason -> onKick(user.nick, reason); selectedOnlineUser = null },
            onBan = { reason, mins -> onBan(user.ip, user.nick, reason, mins); selectedOnlineUser = null },
            onRedirect = { addr -> onRedirect(user.nick, addr, "Перенаправлен оператором"); selectedOnlineUser = null }
        )
    }

    // Add/Edit Registered User
    if (showAddReg || editingReg != null) {
        RegUserDialog(
            existing = editingReg,
            profiles = profiles,
            onDismiss = { showAddReg = false; editingReg = null },
            onSave = { nick, pass, profIdx ->
                onSaveReg(nick, pass, profIdx)
                showAddReg = false
                editingReg = null
            }
        )
    }

    // Add Ban dialog
    if (showAddBan) {
        AddBanDialog(
            onDismiss = { showAddBan = false },
            onConfirm = { ip, nick, reason, mins ->
                onBan(ip, nick, reason, mins)
                showAddBan = false
            }
        )
    }

    // Edit Profile permissions dialog
    editingProfile?.let { prof ->
        EditProfileDialog(
            profile = prof,
            onDismiss = { editingProfile = null },
            onSave = { updated ->
                onSaveProfile(updated)
                editingProfile = null
            }
        )
    }
}

@Composable
private fun OnlineUserCard(user: OnlineUser, onClick: () -> Unit) {
    NocCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background((if (user.isOperator) AmberGold else TerminalEmerald).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = user.nick.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = if (user.isOperator) AmberGold else TerminalEmerald,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = user.nick,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusPill(
                        label = user.profileName.uppercase(),
                        dotColor = if (user.isOperator) AmberGold else SignalCyan,
                        backgroundColor = (if (user.isOperator) AmberGold else SignalCyan).copy(alpha = 0.14f)
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${user.ip} • Шара: ${NmdcProtocol.formatShare(user.shareBytes)} • Слотов: ${user.slots} • ${if (user.isActive) "Актив" else "Пассив"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun OnlineUserActionDialog(
    user: OnlineUser,
    onDismiss: () -> Unit,
    onSendPm: (String) -> Unit,
    onKick: (String) -> Unit,
    onBan: (String, Long?) -> Unit,
    onRedirect: (String) -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${user.nick} (${user.ip})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Профиль: ${user.profileName}\nШара: ${NmdcProtocol.formatShare(user.shareBytes)}\nТег: ${user.tag.ifBlank { "—" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Причина / текст ЛС / адрес редиректа") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onSendPm(inputText.ifBlank { "Привет от администратора!" }) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ЛС")
                    }
                    Button(
                        onClick = { onKick(inputText.ifBlank { "Кик администратором" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ExitToApp, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Кик")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onBan(inputText.ifBlank { "Временный бан" }, 30L) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert.copy(alpha = 0.8f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Бан 30м")
                    }
                    Button(
                        onClick = { onBan(inputText.ifBlank { "Постоянный бан" }, null) },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Бан")
                    }
                }
                if (inputText.contains('.') || inputText.startsWith("dchub://")) {
                    TextButton(
                        onClick = { onRedirect(inputText.trim()) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Редирект на ${inputText.trim()}")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@Composable
private fun RegUserDialog(
    existing: RegisteredUserEntity?,
    profiles: List<ProfileEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, Int) -> Unit
) {
    var nick by remember { mutableStateOf(existing?.nick.orEmpty()) }
    var password by remember { mutableStateOf("") }
    var profileIdx by remember { mutableIntStateOf(existing?.profileIndex ?: 3) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Новый пользователь" else "Редактирование: ${existing.nick}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = nick,
                    onValueChange = { nick = it },
                    enabled = existing == null,
                    label = { Text("Ник") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(if (existing == null) "Пароль" else "Новый пароль (необязательно)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Профиль прав:", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    profiles.forEach { p ->
                        FilterChip(
                            selected = profileIdx == p.index,
                            onClick = { profileIdx = p.index },
                            label = { Text(p.name, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(nick, password, profileIdx) },
                enabled = nick.isNotBlank() && (existing != null || password.isNotBlank())
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun AddBanDialog(
    onDismiss: () -> Unit,
    onConfirm: (ip: String, nick: String, reason: String, durationMinutes: Long?) -> Unit
) {
    var nick by remember { mutableStateOf("") }
    var ip by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("Нарушение правил хаба") }
    var minutesStr by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить бан") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = nick, onValueChange = { nick = it }, label = { Text("Ник (опционально)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = ip, onValueChange = { ip = it }, label = { Text("IP-адрес (опционально)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Причина") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = minutesStr, onValueChange = { minutesStr = it.filter(Char::isDigit) }, label = { Text("Срок в минутах (пусто = навсегда)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(ip, nick, reason, minutesStr.toLongOrNull()) },
                enabled = nick.isNotBlank() || ip.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert)
            ) { Text("Забанить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun EditProfileDialog(
    profile: ProfileEntity,
    onDismiss: () -> Unit,
    onSave: (ProfileEntity) -> Unit
) {
    var p by remember { mutableStateOf(profile) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Права: ${profile.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                PermCheck("Оператор (OpList)", p.isOperator) { p = p.copy(isOperator = it) }
                PermCheck("Кик пользователей", p.canKick) { p = p.copy(canKick = it) }
                PermCheck("Постоянный бан", p.canBan) { p = p.copy(canBan = it) }
                PermCheck("Временный бан", p.canTempBan) { p = p.copy(canTempBan = it) }
                PermCheck("Снятие банов", p.canUnban) { p = p.copy(canUnban = it) }
                PermCheck("Редирект пользователей", p.canRedirect) { p = p.copy(canRedirect = it) }
                PermCheck("Управление регистрациями", p.canManageRegs) { p = p.copy(canManageRegs = it) }
                PermCheck("Управление Lua-скриптами", p.canManageScripts) { p = p.copy(canManageScripts = it) }
                PermCheck("Смена топика хаба", p.canChangeTopic) { p = p.copy(canChangeTopic = it) }
                PermCheck("Видеть IP пользователей", p.canSeeUserIp) { p = p.copy(canSeeUserIp = it) }
                PermCheck("Обход лимитов шары/слотов", p.bypassLimits) { p = p.copy(bypassLimits = it) }
                PermCheck("Обход антифлуда", p.bypassAntiFlood) { p = p.copy(bypassAntiFlood = it) }
                PermCheck("Вход на полный хаб", p.bypassHubFull) { p = p.copy(bypassHubFull = it) }
                PermCheck("Доступ к OpChat", p.canSendOpChat) { p = p.copy(canSendOpChat = it) }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(p) }) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun PermCheck(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Spacer(Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}
