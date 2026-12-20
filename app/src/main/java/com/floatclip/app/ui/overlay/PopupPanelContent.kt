package com.floatclip.app.ui.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.floatclip.app.data.ClipItem
import com.floatclip.app.data.FloatClipRepository
import com.floatclip.app.data.SnippetItem
import com.floatclip.app.ui.theme.FloatClipAccent
import com.floatclip.app.util.FloatClipSettings
import com.floatclip.app.util.TextDetector
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private enum class PopupTab(val title: String) {
    Clipboard("Clipboard"),
    Snippets("Snippets"),
    Scratchpad("Notes")
}

@Composable
fun PopupPanelContent(
    repository: FloatClipRepository,
    onClose: () -> Unit,
    onRequestKeyboardFocus: (Boolean) -> Unit,
    onCopyText: (text: String, label: String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clips by repository.observeClips().collectAsState(initial = emptyList())
    val snippets by repository.observeSnippets().collectAsState(initial = emptyList())

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var scratchpad by remember { mutableStateOf(FloatClipSettings.scratchpadText(context)) }

    var editingSnippetId by remember { mutableStateOf<Long?>(null) }
    var editorTitle by remember { mutableStateOf("") }
    var editorContent by remember { mutableStateOf("") }
    var showSnippetEditor by remember { mutableStateOf(false) }

    var variableSnippet by remember { mutableStateOf<SnippetItem?>(null) }
    var variableValues by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    LaunchedEffect(repository) {
        repository.ensureSampleSnippets()
    }

    val filteredClips = remember(clips, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) clips
        else clips.filter { it.text.contains(query, ignoreCase = true) }
    }
    val filteredSnippets = remember(snippets, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) snippets
        else snippets.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.content.contains(query, ignoreCase = true)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FloatClip",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Clipboard • Snippets • Notes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onClose) {
                    Text("Close")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (selectedTab != PopupTab.Scratchpad.ordinal) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .keyboardFocusOnTouch(onRequestKeyboardFocus),
                    label = { Text("Search") },
                    placeholder = { Text("Filter clipboard and snippets") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
            }

            TabRow(selectedTabIndex = selectedTab) {
                PopupTab.values().forEachIndexed { index, tab ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(tab.title) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Box(modifier = Modifier.weight(1f)) {
                when (PopupTab.values()[selectedTab]) {
                    PopupTab.Clipboard -> ClipboardTab(
                        clips = filteredClips,
                        hasUnpinned = clips.any { !it.isPinned },
                        onCopyText = onCopyText,
                        onOpenUrl = onOpenUrl,
                        onTogglePin = { item ->
                            scope.launch {
                                repository.setClipPinned(item, !item.isPinned)
                            }
                        },
                        onDelete = { item ->
                            scope.launch { repository.deleteClip(item) }
                        },
                        onClearUnpinned = {
                            scope.launch { repository.clearUnpinnedClips() }
                        }
                    )

                    PopupTab.Snippets -> SnippetsTab(
                        snippets = filteredSnippets,
                        showEditor = showSnippetEditor,
                        editorTitle = editorTitle,
                        editorContent = editorContent,
                        onEditorTitleChange = { editorTitle = it },
                        onEditorContentChange = { editorContent = it },
                        onNewSnippet = {
                            editingSnippetId = null
                            editorTitle = ""
                            editorContent = ""
                            showSnippetEditor = true
                            variableSnippet = null
                        },
                        onEditSnippet = { snippet ->
                            editingSnippetId = snippet.id
                            editorTitle = snippet.title
                            editorContent = snippet.content
                            showSnippetEditor = true
                            variableSnippet = null
                        },
                        onCancelEditor = { showSnippetEditor = false },
                        onSaveSnippet = {
                            val content = editorContent.trim()
                            if (content.isNotEmpty()) {
                                val title = editorTitle.trim().ifEmpty {
                                    content.lineSequence().firstOrNull()
                                        ?.take(42)
                                        .orEmpty()
                                        .ifEmpty { "Untitled snippet" }
                                }
                                scope.launch {
                                    repository.saveSnippet(
                                        SnippetItem(
                                            id = editingSnippetId ?: 0L,
                                            title = title,
                                            content = content
                                        )
                                    )
                                }
                                showSnippetEditor = false
                            }
                        },
                        onDeleteSnippet = { snippet ->
                            scope.launch { repository.deleteSnippet(snippet) }
                            if (variableSnippet?.id == snippet.id) {
                                variableSnippet = null
                            }
                        },
                        onUseSnippet = { snippet ->
                            val variables = TextDetector.variablesIn(snippet.content)
                            if (variables.isEmpty()) {
                                onCopyText(snippet.content, "Snippet copied")
                            } else {
                                variableSnippet = snippet
                                variableValues = variables.associateWith { "" }
                                showSnippetEditor = false
                            }
                        },
                        variableSnippet = variableSnippet,
                        variableValues = variableValues,
                        onVariableValueChange = { name, value ->
                            variableValues = variableValues + (name to value)
                        },
                        onCancelVariables = { variableSnippet = null },
                        onInsertVariables = {
                            variableSnippet?.let { snippet ->
                                val filled = TextDetector.fillVariables(
                                    snippet.content,
                                    variableValues
                                )
                                onCopyText(filled, "Snippet copied")
                                variableSnippet = null
                            }
                        },
                        onRequestKeyboardFocus = onRequestKeyboardFocus
                    )

                    PopupTab.Scratchpad -> ScratchpadTab(
                        text = scratchpad,
                        onTextChange = { value ->
                            scratchpad = value
                            FloatClipSettings.setScratchpadText(context, value)
                        },
                        onCopyAll = {
                            if (scratchpad.isNotEmpty()) {
                                onCopyText(scratchpad, "Notes copied")
                            }
                        },
                        onClear = {
                            scratchpad = ""
                            FloatClipSettings.setScratchpadText(context, "")
                        },
                        onRequestKeyboardFocus = onRequestKeyboardFocus
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipboardTab(
    clips: List<ClipItem>,
    hasUnpinned: Boolean,
    onCopyText: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onTogglePin: (ClipItem) -> Unit,
    onDelete: (ClipItem) -> Unit,
    onClearUnpinned: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${clips.size} item${if (clips.size == 1) "" else "s"}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (hasUnpinned) {
                TextButton(onClick = onClearUnpinned) {
                    Text("Clear unpinned")
                }
            }
        }

        if (clips.isEmpty()) {
            EmptyState(
                title = "No clipboard history yet",
                message = "Copy text in any app, then tap the FloatClip bubble. " +
                    "Android 10+ only lets FloatClip read the clipboard when " +
                    "the panel opens or from the main app."
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(clips, key = { it.id }) { item ->
                    ClipCard(
                        item = item,
                        onCopyText = onCopyText,
                        onOpenUrl = onOpenUrl,
                        onTogglePin = { onTogglePin(item) },
                        onDelete = { onDelete(item) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ClipCard(
    item: ClipItem,
    onCopyText: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit
) {
    val url = remember(item.text) { TextDetector.firstUrl(item.text) }
    val otp = remember(item.text) { TextDetector.extractOtp(item.text) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (item.isPinned) 1.5.dp else 1.dp,
            color = if (item.isPinned) {
                FloatClipAccent
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (item.isPinned) Badge("PINNED")
                if (url != null) Badge("URL")
                if (otp != null) Badge("CODE $otp")
                Text(
                    text = formatTime(item.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = item.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(onClick = { onCopyText(item.text, "Copied") }) {
                    Text("Copy")
                }
                if (url != null) {
                    OutlinedButton(onClick = { onOpenUrl(url) }) {
                        Text("Open")
                    }
                }
                if (otp != null) {
                    OutlinedButton(onClick = { onCopyText(otp, "Code copied") }) {
                        Text("Copy code")
                    }
                }
                TextButton(onClick = onTogglePin) {
                    Text(if (item.isPinned) "Unpin" else "Pin")
                }
                TextButton(onClick = onDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun SnippetsTab(
    snippets: List<SnippetItem>,
    showEditor: Boolean,
    editorTitle: String,
    editorContent: String,
    onEditorTitleChange: (String) -> Unit,
    onEditorContentChange: (String) -> Unit,
    onNewSnippet: () -> Unit,
    onEditSnippet: (SnippetItem) -> Unit,
    onCancelEditor: () -> Unit,
    onSaveSnippet: () -> Unit,
    onDeleteSnippet: (SnippetItem) -> Unit,
    onUseSnippet: (SnippetItem) -> Unit,
    variableSnippet: SnippetItem?,
    variableValues: Map<String, String>,
    onVariableValueChange: (String, String) -> Unit,
    onCancelVariables: () -> Unit,
    onInsertVariables: () -> Unit,
    onRequestKeyboardFocus: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        when {
            variableSnippet != null -> {
                VariableForm(
                    snippet = variableSnippet,
                    values = variableValues,
                    onValueChange = onVariableValueChange,
                    onCancel = onCancelVariables,
                    onInsert = onInsertVariables,
                    onRequestKeyboardFocus = onRequestKeyboardFocus
                )
            }

            showEditor -> {
                SnippetEditor(
                    title = editorTitle,
                    content = editorContent,
                    onTitleChange = onEditorTitleChange,
                    onContentChange = onEditorContentChange,
                    onCancel = onCancelEditor,
                    onSave = onSaveSnippet,
                    onRequestKeyboardFocus = onRequestKeyboardFocus
                )
            }

            else -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Reusable text & prompts",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Button(onClick = onNewSnippet) {
                        Text("New")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                if (snippets.isEmpty()) {
                    EmptyState(
                        title = "No snippets found",
                        message = "Create one with the New button. " +
                            "Use {{name}} style placeholders for fill-in values."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(snippets, key = { it.id }) { snippet ->
                            SnippetCard(
                                snippet = snippet,
                                onUse = { onUseSnippet(snippet) },
                                onEdit = { onEditSnippet(snippet) },
                                onDelete = { onDeleteSnippet(snippet) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnippetCard(
    snippet: SnippetItem,
    onUse: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val variables = remember(snippet.content) {
        TextDetector.variablesIn(snippet.content)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = snippet.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = snippet.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (variables.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    variables.forEach { variable ->
                        Badge("{{$variable}}")
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Button(onClick = onUse) {
                    Text(if (variables.isEmpty()) "Copy" else "Fill & copy")
                }
                TextButton(onClick = onEdit) { Text("Edit") }
                TextButton(onClick = onDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun SnippetEditor(
    title: String,
    content: String,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onRequestKeyboardFocus: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = "Snippet editor",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            modifier = Modifier
                .fillMaxWidth()
                .keyboardFocusOnTouch(onRequestKeyboardFocus),
            label = { Text("Title") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = content,
            onValueChange = onContentChange,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .keyboardFocusOnTouch(onRequestKeyboardFocus),
            label = { Text("Content") },
            placeholder = {
                Text("Hi {{name}}, let's talk about {{topic}}")
            },
            shape = RoundedCornerShape(14.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onSave,
                enabled = content.isNotBlank()
            ) {
                Text("Save snippet")
            }
        }
    }
}

@Composable
private fun VariableForm(
    snippet: SnippetItem,
    values: Map<String, String>,
    onValueChange: (String, String) -> Unit,
    onCancel: () -> Unit,
    onInsert: () -> Unit,
    onRequestKeyboardFocus: (Boolean) -> Unit
) {
    val variables = remember(snippet.content) {
        TextDetector.variablesIn(snippet.content)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = snippet.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "Fill the placeholders, then copy the finished text.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(variables, key = { it }) { variable ->
                OutlinedTextField(
                    value = values[variable].orEmpty(),
                    onValueChange = { onValueChange(variable, it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .keyboardFocusOnTouch(onRequestKeyboardFocus),
                    label = { Text(variable.replace('_', ' ')) },
                    singleLine = false,
                    shape = RoundedCornerShape(14.dp)
                )
            }
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(
                        text = TextDetector.fillVariables(snippet.content, values),
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onCancel) { Text("Cancel") }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onInsert) {
                Text("Insert & copy")
            }
        }
    }
}

@Composable
private fun ScratchpadTab(
    text: String,
    onTextChange: (String) -> Unit,
    onCopyAll: () -> Unit,
    onClear: () -> Unit,
    onRequestKeyboardFocus: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Scratchpad",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Auto-saved on this device",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onClear,
                enabled = text.isNotEmpty()
            ) {
                Text("Clear")
            }
            Button(
                onClick = onCopyAll,
                enabled = text.isNotEmpty()
            ) {
                Text("Copy all")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .keyboardFocusOnTouch(onRequestKeyboardFocus),
            placeholder = { Text("Jot something down while another app stays open…") },
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
private fun EmptyState(
    title: String,
    message: String
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Badge(text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = FloatClipAccent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, FloatClipAccent.copy(alpha = 0.45f))
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            color = FloatClipAccent,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun Modifier.keyboardFocusOnTouch(
    onRequestKeyboardFocus: (Boolean) -> Unit
): Modifier {
    return this
        .onFocusChanged { state ->
            if (state.isFocused) onRequestKeyboardFocus(true)
        }
        .pointerInput(onRequestKeyboardFocus) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.any { it.pressed }) {
                        onRequestKeyboardFocus(true)
                    }
                }
            }
        }
}

private fun formatTime(timestamp: Long): String {
    return SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault())
        .format(Date(timestamp))
}
