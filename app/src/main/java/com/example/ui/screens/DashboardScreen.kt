package com.example.ui.screens

import android.content.Intent

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.HubConfigEntity
import com.example.data.HubLogEntity
import com.example.data.LogLevel
import com.example.data.LuaScriptEntity
import com.example.server.HubRuntimeSnapshot
import com.example.server.NmdcProtocol
import com.example.server.ServerStatus
import com.example.ui.components.MetricTile
import com.example.ui.components.NocCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SignalCyan
import com.example.ui.theme.TerminalEmerald
import com.example.ui.theme.VioletLua
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    snapshot: HubRuntimeSnapshot,
    config: HubConfigEntity,
    scripts: List<LuaScriptEntity>,
    recentLogs: List<HubLogEntity>,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onRefreshIps: () -> Unit,
    onCopyAddress: (String) -> Unit,
    onOpenScripts: () -> Unit,
    onOpenConsole: () -> Unit,
    onOpenUsers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRunning = snapshot.status == ServerStatus.RUNNING
    val isTransition = snapshot.status == ServerStatus.STARTING || snapshot.status == ServerStatus.STOPPING
    var selectedIpIndex by remember { mutableIntStateOf(0) }
    val ips = snapshot.localIps.ifEmpty { listOf("127.0.0.1") }
    val activeIp = ips.getOrElse(selectedIpIndex.coerceIn(0, ips.lastIndex)) { "127.0.0.1" }
    val activePort = snapshot.activePorts.firstOrNull() ?: config.primaryPort
    val hubUrl = if (config.hubAddress.isNotBlank()) {
        val raw = config.hubAddress.trim()
        if (raw.startsWith("dchub://")) raw else "dchub://$raw"
    } else {
        "dchub://$activeIp:$activePort"
    }

    val statusColor = when (snapshot.status) {
        ServerStatus.RUNNING -> TerminalEmerald
        ServerStatus.STARTING, ServerStatus.STOPPING -> AmberGold
        ServerStatus.ERROR -> CrimsonAlert
        ServerStatus.STOPPED -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabel = when (snapshot.status) {
        ServerStatus.RUNNING -> stringResource(R.string.status_online)
        ServerStatus.STARTING -> stringResource(R.string.status_starting)
        ServerStatus.STOPPING -> stringResource(R.string.status_stopping)
        ServerStatus.ERROR -> "ОШИБКА"
        ServerStatus.STOPPED -> stringResource(R.string.status_offline)
    }

    val enabledScriptsCount = scripts.count { it.enabled }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = config.hubName.ifBlank { "PtokaX Hub" },
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${config.hubDescription.ifBlank { "Локальный NMDC сервер • Lua 5.2" }} • by DCBEELINEKZ",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                StatusPill(
                    label = statusLabel,
                    dotColor = statusColor,
                    backgroundColor = statusColor.copy(alpha = 0.14f)
                )
            }
        }

        // Hero Server Control Card with animated Canvas ring
        item {
            HeroControlCard(
                isRunning = isRunning,
                isTransition = isTransition,
                statusColor = statusColor,
                portLabel = "Порт $activePort",
                onlineCount = snapshot.onlineUsers.size,
                maxUsers = config.maxUsers,
                errorMessage = snapshot.errorMessage,
                onToggle = { if (isRunning) onStop() else onStart() },
                onRestart = onRestart
            )
        }

        // Copyable Hub Address Card
        item {
            NocCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Hub,
                                contentDescription = null,
                                tint = SignalCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Адрес для подключения (DC++)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "Подключайся к хабу ${config.hubName}: $hubUrl")
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Поделиться адресом хаба"))
                                },
                                modifier = Modifier.testTag("share_hub_url_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = "Поделиться адресом",
                                    tint = SignalCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onRefreshIps,
                                modifier = Modifier.testTag("refresh_ip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Обновить IP",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .clickable { onCopyAddress(hubUrl) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = hubUrl,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                color = SignalCyan
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_hub_url),
                            tint = SignalCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (ips.size > 1) {
                        Spacer(Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ips.indices.toList()) { idx ->
                                FilterChip(
                                    selected = selectedIpIndex == idx,
                                    onClick = { selectedIpIndex = idx },
                                    label = {
                                        Text(
                                            text = ips[idx],
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // KPI Grid (2 columns x 3 rows)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        title = "Онлайн",
                        value = "${snapshot.onlineUsers.size} / ${config.maxUsers}",
                        subtitle = "Пик: ${snapshot.peakUsers}",
                        icon = Icons.Rounded.Group,
                        accentColor = SignalCyan,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenUsers() }
                    )
                    MetricTile(
                        title = "Общая шара",
                        value = NmdcProtocol.formatShare(snapshot.totalShareBytes),
                        subtitle = "${snapshot.messagesCount} сообщ.",
                        icon = Icons.Rounded.Storage,
                        accentColor = TerminalEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        title = "Аптайм",
                        value = NmdcProtocol.formatUptime(snapshot.uptimeSeconds),
                        subtitle = if (snapshot.activePorts.isNotEmpty()) "Порты: ${snapshot.activePorts.joinToString(",")}" else "Порт: ${config.primaryPort}",
                        icon = Icons.Rounded.Schedule,
                        accentColor = AmberGold,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        title = "Lua-скрипты",
                        value = if (isRunning) "${snapshot.activeScriptsCount} / ${scripts.size}" else "$enabledScriptsCount / ${scripts.size}",
                        subtitle = if (snapshot.scriptErrorsCount > 0) "Ошибок: ${snapshot.scriptErrorsCount}" else "Все стабильны",
                        icon = Icons.Rounded.Code,
                        accentColor = VioletLua,
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenScripts() }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        title = "Трафик IN",
                        value = NmdcProtocol.formatShare(snapshot.bytesIn),
                        subtitle = "Входящий NMDC",
                        icon = Icons.Rounded.TrendingUp,
                        accentColor = SignalCyan,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        title = "Трафик OUT",
                        value = NmdcProtocol.formatShare(snapshot.bytesOut),
                        subtitle = "Исходящий NMDC",
                        icon = Icons.Rounded.SwapVert,
                        accentColor = TerminalEmerald,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Mini Console Preview
        item {
            SectionHeader(
                title = "Последние события",
                trailing = {
                    FilledTonalButton(
                        onClick = onOpenConsole,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("open_console_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Terminal,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Консоль", style = MaterialTheme.typography.labelLarge)
                    }
                }
            )
            Spacer(Modifier.height(6.dp))
            NocCard(
                containerColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val preview = recentLogs.take(5)
                    if (preview.isEmpty()) {
                        Text(
                            text = "Событий пока нет. Нажмите «Запустить хаб», чтобы открыть TCP-сокет.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        preview.forEach { log ->
                            val color = when (log.level) {
                                LogLevel.ERROR.name -> CrimsonAlert
                                LogLevel.WARN.name -> AmberGold
                                LogLevel.LUA.name -> VioletLua
                                LogLevel.CHAT.name -> TerminalEmerald
                                LogLevel.NET.name -> SignalCyan
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = timeFormatter.format(Date(log.timestampMillis)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                )
                                Text(
                                    text = "[${log.tag}]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = log.message,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun HeroControlCard(
    isRunning: Boolean,
    isTransition: Boolean,
    statusColor: Color,
    portLabel: String,
    onlineCount: Int,
    maxUsers: Int,
    errorMessage: String?,
    onToggle: () -> Unit,
    onRestart: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "pulse")
    val pulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_radius"
    )

    NocCard(
        borderColor = statusColor.copy(alpha = if (isRunning) 0.55f else 0.35f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            statusColor.copy(alpha = if (isRunning) 0.16f else 0.06f),
                            Color.Transparent
                        ),
                        radius = 460f
                    )
                )
                .padding(18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .testTag("server_power_button")
                        .clip(CircleShape)
                        .clickable(enabled = !isTransition, onClick = onToggle),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val baseR = size.minDimension * 0.34f
                        if (isRunning) {
                            val r1 = baseR + (size.minDimension * 0.15f) * pulse
                            drawCircle(
                                color = statusColor.copy(alpha = (1f - pulse) * 0.45f),
                                radius = r1,
                                center = center,
                                style = Stroke(width = 3.dp.toPx())
                            )
                        }
                        drawCircle(
                            color = statusColor.copy(alpha = 0.18f),
                            radius = baseR + 10.dp.toPx(),
                            center = center
                        )
                        drawCircle(
                            brush = Brush.linearGradient(
                                listOf(
                                    statusColor.copy(alpha = 0.95f),
                                    statusColor.copy(alpha = 0.65f)
                                )
                            ),
                            radius = baseR,
                            center = center
                        )
                    }
                    Icon(
                        imageVector = if (isRunning) Icons.Rounded.PowerSettingsNew else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(R.string.cd_toggle_server),
                        tint = Color(0xFF061116),
                        modifier = Modifier.size(38.dp)
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (isRunning) "$portLabel • Подключено: $onlineCount / $maxUsers" else "Сервер готов к запуску ($portLabel)",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CrimsonAlert.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = CrimsonAlert,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonAlert
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onToggle,
                        enabled = !isTransition,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRunning) CrimsonAlert else TerminalEmerald,
                            contentColor = if (isRunning) Color.White else Color(0xFF041D14)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("toggle_hub_button")
                    ) {
                        Text(
                            text = if (isRunning) stringResource(R.string.action_stop_hub) else stringResource(R.string.action_start_hub),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    if (isRunning) {
                        FilledTonalButton(
                            onClick = onRestart,
                            enabled = !isTransition,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("restart_hub_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_restart_hub),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}
