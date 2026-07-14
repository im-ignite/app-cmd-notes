package com.example

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Command
import com.example.ui.MainViewModel
import com.example.ui.theme.CmdNotesTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CmdNotesTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppContent()
                }
            }
        }
    }
}

@Composable
fun AppContent() {
    val viewModel: MainViewModel = viewModel()
    val commands by viewModel.filteredCommands.collectAsStateWithLifecycle()
    val allCommandsRaw by viewModel.allCommands.collectAsStateWithLifecycle()
    val tags by viewModel.allTags.collectAsStateWithLifecycle()
    val activeTag by viewModel.activeTag.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val aiLoadingStates by viewModel.aiLoadingStates.collectAsStateWithLifecycle()
    val aiErrors by viewModel.aiErrors.collectAsStateWithLifecycle()
    val geminiKey by viewModel.geminiKey.collectAsStateWithLifecycle()
    val geminiModel by viewModel.geminiModel.collectAsStateWithLifecycle()

    var showCommandDialog by remember { mutableStateOf<Command?>(null) } // if not null, opens Edit or New Dialog
    var showSettingsDialog by remember { mutableStateOf(false) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun triggerToast(msg: String) {
        scope.launch {
            toastMessage = msg
            delay(1500)
            if (toastMessage == msg) {
                toastMessage = null
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
        ) {
            // Sidebar for wide layout
            if (isWide) {
                Sidebar(
                    allCommandsCount = allCommandsRaw.size,
                    tags = tags,
                    activeTag = activeTag,
                    onTagSelect = { viewModel.setActiveTag(it) },
                    onSettingsClick = { showSettingsDialog = true },
                    modifier = Modifier
                        .width(240.dp)
                        .fillMaxHeight()
                )
                
                // Vertical Divider
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(1.dp)
                        .background(MaterialTheme.colorScheme.outline)
                )
            }

            // Main Content Area
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = if (isWide) 24.dp else 16.dp)
            ) {
                // Top Bar / Header
                Header(
                    isWide = isWide,
                    allCommandsCount = allCommandsRaw.size,
                    tags = tags,
                    activeTag = activeTag,
                    onTagSelect = { viewModel.setActiveTag(it) },
                    onSettingsClick = { showSettingsDialog = true },
                    onNewCommandClick = { showCommandDialog = Command(title = "", command = "", description = "", tags = emptyList(), titleIsAuto = true) }
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Search Bar Row
                SearchBarRow(
                    searchQuery = searchQuery,
                    onSearchQueryChange = { viewModel.setSearchQuery(it) },
                    onNewCommandClick = { showCommandDialog = Command(title = "", command = "", description = "", tags = emptyList(), titleIsAuto = true) }
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Filter status label (e.g., "15 commands")
                val countText = if (commands.isEmpty()) {
                    ""
                } else {
                    "${commands.size} command${if (commands.size == 1) "" else "s"}"
                }
                if (countText.isNotEmpty()) {
                    Text(
                        text = countText,
                        color = MaterialTheme.colorScheme.secondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                }

                // List or Empty State
                if (allCommandsRaw.isEmpty()) {
                    EmptyState(
                        onAddFirstClick = { showCommandDialog = Command(title = "", command = "", description = "", tags = emptyList(), titleIsAuto = true) }
                    )
                } else if (commands.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No commands match your search.",
                            color = MaterialTheme.colorScheme.secondary,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.SansSerif
                        )
                    }
                } else {
                    CommandsList(
                        commands = commands,
                        aiLoadingStates = aiLoadingStates,
                        aiErrors = aiErrors,
                        hasGeminiKey = geminiKey.isNotEmpty(),
                        onCopyClick = { cmdText ->
                            triggerToast("Command copied")
                        },
                        onEditClick = { cmd ->
                            showCommandDialog = cmd
                        },
                        onDeleteClick = { id ->
                            viewModel.deleteCommand(id)
                            triggerToast("Command deleted")
                        },
                        onAddKeyClick = {
                            showSettingsDialog = true
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }

        // Custom Floating Toast Alert
        AnimatedVisibility(
            visible = toastMessage != null,
            enter = fadeIn(animationSpec = tween(150)),
            exit = fadeOut(animationSpec = tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
        ) {
            toastMessage?.let { msg ->
                ToastMessage(message = msg)
            }
        }
    }

    // Command Creation / Editing Modal
    if (showCommandDialog != null) {
        val targetCommand = showCommandDialog!!
        val isEdit = targetCommand.command.isNotEmpty()
        CommandDialog(
            command = targetCommand,
            isEdit = isEdit,
            onDismiss = { showCommandDialog = null },
            onSave = { cmdText, titleText, descText, tagsList ->
                if (isEdit) {
                    viewModel.updateCommand(targetCommand.id, cmdText, titleText, descText, tagsList)
                } else {
                    viewModel.addCommand(cmdText, titleText, descText, tagsList)
                }
                showCommandDialog = null
                triggerToast("Command saved")
            }
        )
    }

    // AI Settings Modal
    if (showSettingsDialog) {
        SettingsDialog(
            currentKey = geminiKey,
            currentModel = geminiModel,
            onDismiss = { showSettingsDialog = false },
            onSave = { key, model ->
                viewModel.saveGeminiSettings(key, model)
                showSettingsDialog = false
                triggerToast(if (key.isNotEmpty()) "API key saved" else "API key cleared")
            }
        )
    }
}

@Composable
fun Sidebar(
    allCommandsCount: Int,
    tags: List<Pair<String, Int>>,
    activeTag: String,
    onTagSelect: (String) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(Color(0xFF0C1220))
            .padding(16.dp)
    ) {
        // Brand logo
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.width(9.dp))
            Text(
                text = "pwsh",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                fontFamily = FontFamily.SansSerif
            )
            Text(
                text = "notes",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                fontFamily = FontFamily.SansSerif
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier
                    .size(28.dp)
                    .testTag("settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "AI Settings",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        // Tag filter list header
        Text(
            text = "FILTER",
            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
        )

        // Tags List Scrollable
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // "All Commands" special tag
            TagItem(
                label = "All commands",
                count = allCommandsCount,
                isActive = activeTag == "all",
                onClick = { onTagSelect("all") }
            )

            // Dynamic tags
            tags.forEach { (tag, count) ->
                TagItem(
                    label = tag,
                    count = count,
                    isActive = activeTag == tag,
                    onClick = { onTagSelect(tag) }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Sidebar Footer
        Text(
            text = "Saved locally in Room DB.\nHover/Select a command for an AI insight.",
            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(start = 6.dp)
        )
    }
}

@Composable
fun TagItem(
    label: String,
    count: Int,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val backgroundColor = if (isActive) Color(0xFF12253A) else Color.Transparent
    val textColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundColor)
            .then(
                if (isActive) {
                    Modifier.border(1.dp, Color(0xFF1E3A52), RoundedCornerShape(8.dp))
                } else {
                    Modifier
                }
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f),
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = count.toString(),
            color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun Header(
    isWide: Boolean,
    allCommandsCount: Int,
    tags: List<Pair<String, Int>>,
    activeTag: String,
    onTagSelect: (String) -> Unit,
    onSettingsClick: () -> Unit,
    onNewCommandClick: () -> Unit
) {
    // Top bar shown on mobile screen sizes
    if (!isWide) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp, bottom = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(modifier = Modifier.width(9.dp))
                Text(
                    text = "pwsh",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.SansSerif
                )
                Text(
                    text = "notes",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.SansSerif
                )
                Spacer(modifier = Modifier.weight(1f))
                
                // Add Setting Button
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .size(32.dp)
                        .testTag("settings_button_mobile")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "AI Settings",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Horizontally scrolling tag bar on Mobile
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    MobileTagChip(
                        label = "All commands",
                        count = allCommandsCount,
                        isActive = activeTag == "all",
                        onClick = { onTagSelect("all") }
                    )
                }
                items(tags) { (tag, count) ->
                    MobileTagChip(
                        label = tag,
                        count = count,
                        isActive = activeTag == tag,
                        onClick = { onTagSelect(tag) }
                    )
                }
            }
        }
    } else {
        // Clean offset top banner for wide desktop view
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun MobileTagChip(
    label: String,
    count: Int,
    isActive: Boolean,
    onClick: () -> Unit
) {
    val backgroundColor = if (isActive) Color(0xFF12253A) else MaterialTheme.colorScheme.surface
    val borderColor = if (isActive) Color(0xFF1E3A52) else MaterialTheme.colorScheme.outline
    val textColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(backgroundColor)
            .border(1.dp, borderColor, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = count.toString(),
            color = if (isActive) textColor.copy(alpha = 0.7f) else MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun SearchBarRow(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onNewCommandClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Search text field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = {
                Text(
                    text = "Search commands, tags, descriptions...",
                    fontSize = 13.5.sp,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                    modifier = Modifier.size(16.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            },
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedTextColor = MaterialTheme.colorScheme.onBackground,
                unfocusedTextColor = MaterialTheme.colorScheme.onBackground
            ),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("search_input"),
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.5.sp)
        )

        // New command button
        Button(
            onClick = onNewCommandClick,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color(0xFF052033)
            ),
            modifier = Modifier
                .height(48.dp)
                .testTag("new_command_button"),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "New command",
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
            )
        }
    }
}

@Composable
fun EmptyState(
    onAddFirstClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.8f)
            .padding(24.dp)
    ) {
        // Shell mock title block
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF060A12))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Text(
                text = "PS C:\\> ",
                color = MaterialTheme.colorScheme.primary,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            )
            // Cursor blink block mimicking prompt blinking
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(16.dp)
                    .background(MaterialTheme.colorScheme.primary)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "No commands saved yet. Paste the one you'll forget next.",
            color = MaterialTheme.colorScheme.secondary,
            fontSize = 13.5.sp,
            fontFamily = FontFamily.SansSerif
        )

        Spacer(modifier = Modifier.height(20.dp))

        Button(
            onClick = onAddFirstClick,
            shape = RoundedCornerShape(10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color(0xFF052033)
            ),
            modifier = Modifier.testTag("empty_add_first_button")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Add your first command",
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp
            )
        }
    }
}

@Composable
fun CommandsList(
    commands: List<Command>,
    aiLoadingStates: Map<String, Boolean>,
    aiErrors: Map<String, String>,
    hasGeminiKey: Boolean,
    onCopyClick: (String) -> Unit,
    onEditClick: (Command) -> Unit,
    onDeleteClick: (String) -> Unit,
    onAddKeyClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 80.dp),
        modifier = modifier
    ) {
        items(commands, key = { it.id }) { cmd ->
            val isLoading = aiLoadingStates[cmd.id] == true
            val error = aiErrors[cmd.id]
            CommandCard(
                cmd = cmd,
                isLoading = isLoading,
                error = error,
                hasGeminiKey = hasGeminiKey,
                onCopyClick = onCopyClick,
                onEditClick = onEditClick,
                onDeleteClick = onDeleteClick,
                onAddKeyClick = onAddKeyClick
            )
        }
    }
}

@Composable
fun CommandCard(
    cmd: Command,
    isLoading: Boolean,
    error: String?,
    hasGeminiKey: Boolean,
    onCopyClick: (String) -> Unit,
    onEditClick: (Command) -> Unit,
    onDeleteClick: (String) -> Unit,
    onAddKeyClick: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var isCopiedIconVisible by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .testTag("command_card_${cmd.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            
            // Header: Title, Description, and Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cmd.title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (!cmd.description.isNullOrEmpty()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = cmd.description,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.secondary,
                            lineHeight = 17.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Action Buttons Row
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = { onEditClick(cmd) },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("edit_button_${cmd.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit command",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(
                        onClick = { onDeleteClick(cmd.id) },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("delete_button_${cmd.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete command",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.8f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Terminal Code block
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF060A12))
                    .border(1.dp, Color(0xFF1A2540), RoundedCornerShape(8.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 44.dp)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "PS> ",
                        color = MaterialTheme.colorScheme.primary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = cmd.command,
                        color = Color(0xFFD6E4FF),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Copy button on the right
                IconButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(cmd.command))
                        onCopyClick(cmd.command)
                        scope.launch {
                            isCopiedIconVisible = true
                            delay(1400)
                            isCopiedIconVisible = false
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(6.dp))
                        .testTag("copy_button_${cmd.id}")
                ) {
                    Icon(
                        imageVector = if (isCopiedIconVisible) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "Copy command",
                        tint = if (isCopiedIconVisible) Color(0xFF6BCF7F) else MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            // AI Insight box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 6.dp)
                    .padding(horizontal = 16.dp)
            ) {
                when {
                    isLoading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF12253A))
                                .border(1.dp, Color(0xFF1E3A52), RoundedCornerShape(8.dp))
                                .padding(horizontal = 11.dp, vertical = 9.dp)
                        ) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.primary,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Thinking...",
                                fontSize = 12.sp,
                                color = Color(0xFFBFE4FF)
                            )
                        }
                    }
                    error != null -> {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF2A1414))
                                .border(1.dp, Color(0xFF4A2020), RoundedCornerShape(8.dp))
                                .padding(horizontal = 11.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .size(14.dp)
                                    .padding(top = 1.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = error,
                                fontSize = 12.sp,
                                color = Color(0xFFFFB3B3),
                                lineHeight = 16.sp
                            )
                        }
                    }
                    cmd.aiInsight != null -> {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF12253A))
                                .border(1.dp, Color(0xFF1E3A52), RoundedCornerShape(8.dp))
                                .padding(horizontal = 11.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome, // beautiful M3 Sparks/Stars icon
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .padding(top = 1.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = cmd.aiInsight,
                                fontSize = 12.sp,
                                color = Color(0xFFBFE4FF),
                                lineHeight = 16.sp
                            )
                        }
                    }
                    !hasGeminiKey -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF12253A))
                                .border(1.dp, Color(0xFF1E3A52), RoundedCornerShape(8.dp))
                                .padding(horizontal = 11.dp, vertical = 9.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Add a Gemini API key to see typical command usage. ",
                                fontSize = 12.sp,
                                color = Color(0xFFBFE4FF),
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "Add key",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { onAddKeyClick() }
                                    .testTag("add_key_card_link")
                            )
                        }
                    }
                }
            }

            // Tags row (styled yellow/orange background)
            if (cmd.tags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cmd.tags.forEach { tag ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(Color(0xFF2E2416))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = tag,
                                color = Color(0xFFFFB454),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommandDialog(
    command: Command,
    isEdit: Boolean,
    onDismiss: () -> Unit,
    onSave: (cmdText: String, titleText: String, descText: String?, tagsList: List<String>) -> Unit
) {
    var cmdText by remember { mutableStateOf(command.command) }
    var titleText by remember { mutableStateOf(if (command.titleIsAuto) "" else command.title) }
    var descText by remember { mutableStateOf(command.description ?: "") }
    var tagsInput by remember { mutableStateOf(command.tags.joinToString(", ")) }

    var showExtras by remember { mutableStateOf(!command.titleIsAuto || !command.description.isNullOrEmpty() || command.tags.isNotEmpty()) }
    var isError by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 640.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                .padding(4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                // Dialog Title
                Text(
                    text = if (isEdit) "Edit command" else "New command",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // Command Text Input field
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Command",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    OutlinedTextField(
                        value = cmdText,
                        onValueChange = {
                            cmdText = it
                            if (isError && it.trim().isNotEmpty()) {
                                isError = false
                            }
                        },
                        placeholder = {
                            Text(
                                text = "Get-ChildItem | Where-Object { \$_.LastWriteTime -gt (Get-Date).AddDays(-1) }",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                            )
                        },
                        isError = isError,
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFF0C1424),
                            unfocusedContainerColor = Color(0xFF0C1424),
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                            focusedTextColor = Color(0xFFD6E4FF),
                            unfocusedTextColor = Color(0xFFD6E4FF)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 100.dp)
                            .testTag("command_textarea"),
                        maxLines = 6,
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.5.sp, lineHeight = 18.sp)
                    )
                    if (isError) {
                        Text(
                            text = "Add a command first",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Toggle for optional fields
                Text(
                    text = if (showExtras) "− Hide title, description and tags" else "+ Add a title, description or tags",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clickable { showExtras = !showExtras }
                        .padding(vertical = 4.dp)
                        .testTag("toggle_extras_btn")
                )

                // Optional Fields Block
                AnimatedVisibility(visible = showExtras) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                    ) {
                        // Title Field
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = "Title (optional)",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            val placeholderText = if (isEdit && command.titleIsAuto) {
                                "${command.title} (AI-managed — leave blank to keep auto)"
                            } else {
                                "e.g. List files modified today"
                            }
                            OutlinedTextField(
                                value = titleText,
                                onValueChange = { titleText = it },
                                placeholder = {
                                    Text(
                                        text = placeholderText,
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color(0xFF0C1424),
                                    unfocusedContainerColor = Color(0xFF0C1424),
                                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("title_input"),
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 13.5.sp)
                            )
                        }

                        // Description Field
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp)
                        ) {
                            Text(
                                text = "Description (optional)",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            OutlinedTextField(
                                value = descText,
                                onValueChange = { descText = it },
                                placeholder = {
                                    Text(
                                        text = "What this does, or when you'd use it",
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color(0xFF0C1424),
                                    unfocusedContainerColor = Color(0xFF0C1424),
                                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("desc_input"),
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 13.5.sp)
                            )
                        }

                        // Tags Field
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Tags (optional)",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            OutlinedTextField(
                                value = tagsInput,
                                onValueChange = { tagsInput = it },
                                placeholder = {
                                    Text(
                                        text = "files, filesystem, date",
                                        fontSize = 13.5.sp,
                                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                                    )
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color(0xFF0C1424),
                                    unfocusedContainerColor = Color(0xFF0C1424),
                                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tags_input"),
                                singleLine = true,
                                textStyle = TextStyle(fontSize = 13.5.sp)
                            )
                            Text(
                                text = "Comma-separated.",
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 5.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Actions buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cancel_command_btn")
                    ) {
                        Text(
                            text = "Cancel",
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (cmdText.trim().isEmpty()) {
                                isError = true
                            } else {
                                val cleanTags = tagsInput.split(",")
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                onSave(cmdText, titleText, descText, cleanTags)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color(0xFF052033)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("save_command_btn")
                    ) {
                        Text(
                            text = "Save command",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDialog(
    currentKey: String,
    currentModel: String,
    onDismiss: () -> Unit,
    onSave: (key: String, model: String) -> Unit
) {
    var apiKey by remember { mutableStateOf(currentKey) }
    var modelName by remember { mutableStateOf(currentModel) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                .padding(4.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp)
            ) {
                // Title
                Text(
                    text = "AI insight settings",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    fontFamily = FontFamily.SansSerif,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // Gemini API key field
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                ) {
                    Text(
                        text = "Gemini API key",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        placeholder = {
                            Text(
                                text = "AIza...",
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFF0C1424),
                            unfocusedContainerColor = Color(0xFF0C1424),
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("api_key_input"),
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.5.sp)
                    )
                    Text(
                        text = "Stored only in your account, sent directly from your device to Google — never through us. Get a free key at aistudio.google.com/apikey.",
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                }

                // Model field
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Model",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    OutlinedTextField(
                        value = modelName,
                        onValueChange = { modelName = it },
                        placeholder = {
                            Text(
                                text = "gemini-3.5-flash",
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
                            )
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color(0xFF0C1424),
                            unfocusedContainerColor = Color(0xFF0C1424),
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("model_input"),
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.5.sp)
                    )
                    Text(
                        text = "Leave as-is unless Google renames or deprecates the default model.",
                        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        modifier = Modifier.padding(top = 5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("cancel_settings_btn")
                    ) {
                        Text(
                            text = "Cancel",
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onSave(apiKey, modelName) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color(0xFF052033)
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.testTag("save_settings_btn")
                    ) {
                        Text(
                            text = "Save key",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ToastMessage(
    message: String
) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Text(
            text = message,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
