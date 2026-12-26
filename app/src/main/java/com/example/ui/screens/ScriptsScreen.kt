package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.LuaScriptEntity
import com.example.data.StarterScripts
import com.example.ui.ScriptEditorState
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.NocCard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.TerminalEmerald
import com.example.ui.theme.VioletLua
import kotlinx.coroutines.launch

@Composable
fun ScriptsScreen(
    scripts: List<LuaScriptEntity>,
    editorState: ScriptEditorState?,
    luaEnabledGlobal: Boolean,
    onToggleScript: (LuaScriptEntity, Boolean) -> Unit,
    onReloadAll: () -> Unit,
    onMoveScript: (String, Boolean) -> Unit,
    onDeleteScript: (String) -> Unit,
    onOpenScript: (LuaScriptEntity) -> Unit,
    onCreateNewScript: (fileName: String, displayName: String, description: String) -> Unit,
    onImportLua: (fileName: String, content: String) -> Unit,
    onReadForExport: suspend (String) -> String,
    onEditorContentChange: (String) -> Unit,
    onEditorCheckSyntax: () -> Unit,
    onEditorSave: (Boolean) -> Unit,
    onEditorClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingExportName by remember { mutableStateOf<String?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val name = queryFileName(context, uri) ?: "imported_${System.currentTimeMillis()}.lua"
                val content = context.contentResolver.openInputStream(uri)
                    ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                if (content.isNotBlank()) onImportLua(name, content)
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        val fileName = pendingExportName
        pendingExportName = null
        if (uri != null && fileName != null) {
            scope.launch {
                runCatching {
                    val content = onReadForExport(fileName)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    }
                }
            }
        }
    }

    // Full-screen Lua code editor when a script is opened
    if (editorState != null) {
        LuaEditorView(
            state = editorState,
            onBack = onEditorClose,
            onContentChange = onEditorContentChange,
            onCheckSyntax = onEditorCheckSyntax,
            onSave = { onEditorSave(true) },
            onExport = {
                pendingExportName = editorState.fileName
                exportLauncher.launch(editorState.fileName)
            },
            modifier = modifier
        )
        return
    }

    var selectedCategory by remember { mutableStateOf("Все") }
    var searchQuery by remember { mutableStateOf("") }
    val categories = listOf("Все", "Вкл", "Выкл", "Инфо", "Модерация", "Админ", "Игры")

    val filteredScripts = remember(scripts, selectedCategory, searchQuery) {
        scripts.filter { script ->
            val matchCat = when (selectedCategory) {
                "Все" -> true
                "Вкл" -> script.enabled
                "Выкл" -> !script.enabled
                else -> script.description.contains("[$selectedCategory]", ignoreCase = true)
            }
            val matchQuery = searchQuery.isBlank() ||
                script.displayName.contains(searchQuery, ignoreCase = true) ||
                script.fileName.contains(searchQuery, ignoreCase = true) ||
                script.description.contains(searchQuery, ignoreCase = true)
            matchCat && matchQuery
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = VioletLua,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("new_lua_script_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_add_script))
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lua-скрипты",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (luaEnabledGlobal) "Lua 5.2 (LuaJ) • Активно: ${scripts.count { it.enabled }} из ${scripts.size}"
                                else "Скриптинг отключён в настройках",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (luaEnabledGlobal) MaterialTheme.colorScheme.onSurfaceVariant else CrimsonAlert
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_lua_button")
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.lua_import), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = onReloadAll,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("reload_lua_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Перезапуск", maxLines = 1)
                        }
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Поиск среди ${scripts.size} скриптов…") },
                        singleLine = true,
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Очистить поиск", modifier = Modifier.size(18.dp))
                                }
                            }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            if (filteredScripts.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Rounded.Code,
                        title = if (scripts.isEmpty()) "Скриптов пока нет" else "Ничего не найдено",
                        subtitle = if (scripts.isEmpty()) "Импортируйте готовый файл .lua или создайте новый скрипт из шаблона PtokaX."
                        else "Попробуйте выбрать другую категорию или очистить поиск.",
                        action = {
                            if (scripts.isEmpty()) {
                                Button(onClick = { showCreateDialog = true }) {
                                    Text(stringResource(R.string.lua_new))
                                }
                            }
                        }
                    )
                }
            } else {
                items(filteredScripts, key = { it.fileName }) { script ->
                    ScriptCard(
                        script = script,
                        onToggle = { onToggleScript(script, it) },
                        onEdit = { onOpenScript(script) },
                        onMoveUp = { onMoveScript(script.fileName, true) },
                        onMoveDown = { onMoveScript(script.fileName, false) },
                        onExport = {
                            pendingExportName = script.fileName
                            exportLauncher.launch(script.fileName)
                        },
                        onDelete = { onDeleteScript(script.fileName) }
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateScriptDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { fileName, title, desc ->
                showCreateDialog = false
                onCreateNewScript(fileName, title, desc)
            }
        )
    }
}

@Composable
private fun ScriptCard(
    script: LuaScriptEntity,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    NocCard(
        borderColor = when {
            !script.lastError.isNullOrBlank() -> CrimsonAlert.copy(alpha = 0.6f)
            script.enabled -> VioletLua.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
        },
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background((if (script.enabled) VioletLua else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = null,
                        tint = if (script.enabled) VioletLua else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = script.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = script.fileName,
                        style = MaterialTheme.typography.labelSmall,
                        color = VioletLua
                    )
                }
                Switch(
                    checked = script.enabled,
                    onCheckedChange = onToggle
                )
            }

            if (script.description.isNotBlank()) {
                val catMatch = remember(script.description) {
                    Regex("^\\[([^\\]]+)]\\s*(.*)$").find(script.description)
                }
                val category = catMatch?.groupValues?.get(1)
                val cleanDesc = catMatch?.groupValues?.get(2)?.ifBlank { script.description } ?: script.description
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (!category.isNullOrBlank()) {
                        val badgeColor = when (category.lowercase()) {
                            "модерация" -> com.example.ui.theme.AmberGold
                            "админ" -> CrimsonAlert
                            "игры" -> TerminalEmerald
                            else -> VioletLua
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeColor.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = category,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        text = cleanDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (!script.lastError.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(CrimsonAlert.copy(alpha = 0.14f))
                        .padding(8.dp)
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CrimsonAlert, modifier = Modifier.size(16.dp))
                    Text(
                        text = script.lastError,
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonAlert
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onMoveUp) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Выше", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onMoveDown) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Ниже", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onExport) {
                    Icon(Icons.Rounded.Download, contentDescription = "Экспорт .lua", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Удалить", tint = CrimsonAlert, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LuaEditorView(
    state: ScriptEditorState,
    onBack: () -> Unit,
    onContentChange: (String) -> Unit,
    onCheckSyntax: () -> Unit,
    onSave: () -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val lineCount = remember(state.content) { state.content.count { it == '\n' } + 1 }
    val lineNumbers = remember(lineCount) { (1..lineCount).joinToString("\n") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                title = {
                    Column {
                        Text(state.fileName, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily), maxLines = 1)
                        Text(state.displayName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                },
                actions = {
                    IconButton(onClick = onCheckSyntax, modifier = Modifier.testTag("lua_check_syntax_btn")) {
                        Icon(Icons.Rounded.BugReport, contentDescription = stringResource(R.string.lua_check_syntax), tint = VioletLua)
                    }
                    IconButton(onClick = onExport) {
                        Icon(Icons.Rounded.Download, contentDescription = stringResource(R.string.lua_export))
                    }
                    IconButton(onClick = onSave, modifier = Modifier.testTag("lua_save_btn")) {
                        Icon(Icons.Rounded.Save, contentDescription = stringResource(R.string.lua_save), tint = TerminalEmerald)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Syntax status banner
            if (!state.syntaxStatus.isNullOrBlank()) {
                val color = if (state.syntaxIsError) CrimsonAlert else TerminalEmerald
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(color.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.syntaxStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Quick PtokaX API snippets bar
            LazyRow(
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                items(StarterScripts.apiSnippets) { snippet ->
                    AssistChip(
                        onClick = { onContentChange(state.content + "\n" + snippet.code) },
                        label = {
                            Text(
                                text = snippet.label,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    )
                }
            }

            // Code editor area with line numbers
            val vScroll = rememberScrollState()
            val hScroll = rememberScrollState()
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .verticalScroll(vScroll)
                    .padding(vertical = 10.dp)
            ) {
                Text(
                    text = lineNumbers,
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .padding(start = 10.dp, end = 10.dp)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(hScroll)
                        .padding(end = 16.dp)
                ) {
                    BasicTextField(
                        value = state.content,
                        onValueChange = onContentChange,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            lineHeight = 19.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        ),
                        cursorBrush = SolidColor(VioletLua),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("lua_code_editor_field")
                    )
                }
            }
        }
    }
}

@Composable
private fun CreateScriptDialog(
    onDismiss: () -> Unit,
    onCreate: (fileName: String, displayName: String, description: String) -> Unit
) {
    var fileName by remember { mutableStateOf("my_script.lua") }
    var displayName by remember { mutableStateOf("Мой скрипт") }
    var description by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый Lua-скрипт") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Имя файла (.lua)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Описание (опционально)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(fileName, displayName, description) },
                enabled = fileName.isNotBlank()
            ) { Text("Создать") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

private fun queryFileName(context: android.content.Context, uri: Uri): String? {
    return context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (cursor.moveToFirst() && nameIdx >= 0) cursor.getString(nameIdx) else null
    }
}
