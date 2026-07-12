package com.wa.autoreply

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.autoreply.data.AutoReplyRule
import com.wa.autoreply.data.PreferencesManager
import com.wa.autoreply.data.ReplyEngine
import com.wa.autoreply.data.ReplyLog
import com.wa.autoreply.service.WhatsAppNotificationListener
import com.wa.autoreply.ui.theme.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {

    private lateinit var prefsManager: PreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefsManager = PreferencesManager(this)
        enableEdgeToEdge()
        setContent {
            MyWAAutoReplyTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    DashboardScreen(
                        prefsManager = prefsManager,
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(prefsManager: PreferencesManager, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // Preferences states
    var isEnabled by remember { mutableStateOf(prefsManager.isEnabled) }
    var isAiMode by remember { mutableStateOf(prefsManager.isAiMode) }
    var geminiApiKey by remember { mutableStateOf(prefsManager.geminiApiKey) }
    var geminiModel by remember { mutableStateOf(prefsManager.geminiModel) }
    var systemPrompt by remember { mutableStateOf(prefsManager.systemPrompt) }
    var rulesList by remember { mutableStateOf(prefsManager.getRules()) }
    var logsList by remember { mutableStateOf(prefsManager.getLogs()) }

    // App state
    var isPermissionGranted by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(0) }

    // Dialog state
    var showAddRuleDialog by remember { mutableStateOf(false) }

    // Check permission helper
    fun checkPermission() {
        val pkgName = context.packageName
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
        isPermissionGranted = if (!flat.isNullOrEmpty()) {
            flat.split(":").any {
                val cn = ComponentName.unflattenFromString(it)
                cn != null && cn.packageName == pkgName
            }
        } else {
            false
        }
    }

    // Refresh permission on view entry
    LaunchedEffect(Unit) {
        checkPermission()
    }

    // Update permission status periodically when returning from settings
    DisposableEffect(Unit) {
        // Simple listener for service log updates
        WhatsAppNotificationListener.onLogAddedListener = {
            logsList = prefsManager.getLogs()
        }
        onDispose {
            WhatsAppNotificationListener.onLogAddedListener = null
        }
    }

    // Handle activity lifecycle resume to refresh permission
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                checkPermission()
                logsList = prefsManager.getLogs()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header with gradient teal background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            TealPrimary.copy(alpha = 0.15f),
                            Color.Transparent
                        )
                    )
                )
                .padding(horizontal = 20.dp, vertical = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MyWAAutoReply",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "AI-Powered WhatsApp Auto Responder",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                    )
                }

                // Quick stats/indicator badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isEnabled && isPermissionGranted) TealPrimary.copy(alpha = 0.15f) else Color.Transparent)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = if (isEnabled && isPermissionGranted) "LIVE" else "STOPPED",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isEnabled && isPermissionGranted) TealPrimary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Permission status banner if missing
            if (!isPermissionGranted) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = AccentOrange.copy(alpha = 0.1f)),
                        border = BorderStroke(1.dp, AccentOrange.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Warning",
                                    tint = AccentOrange,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Access Required",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = AccentOrange
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "This app intercepts WhatsApp notifications to automatically reply. Please authorize Notification Access in your system settings.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    try {
                                        context.startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Could not open settings", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentOrange),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Authorize Access", color = Color.White)
                            }
                        }
                    }
                }
            }

            // 2. Active Toggle Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isEnabled) TealPrimary.copy(alpha = 0.05f) else MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isEnabled) TealPrimary.copy(alpha = 0.3f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto Reply Active",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = if (isEnabled) "Listening and responding to incoming messages" else "Auto responder is currently paused",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                            )
                        }
                        Switch(
                            checked = isEnabled,
                            onCheckedChange = {
                                isEnabled = it
                                prefsManager.isEnabled = it
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TealPrimary,
                                checkedTrackColor = TealPrimary.copy(alpha = 0.4f)
                            )
                        )
                    }
                }
            }

            // 3. Tab Navigation & Config Details
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = Color.Transparent,
                        contentColor = TealPrimary,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = TealPrimary
                            )
                        }
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("AI Mode", fontWeight = FontWeight.SemiBold) }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Rules", fontWeight = FontWeight.SemiBold) }
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("Test Sandbox", fontWeight = FontWeight.SemiBold) }
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Tab contents
                    when (selectedTab) {
                        0 -> AiConfigTab(
                            prefsManager = prefsManager,
                            isAiMode = isAiMode,
                            apiKey = geminiApiKey,
                            model = geminiModel,
                            prompt = systemPrompt,
                            onModeChange = {
                                isAiMode = it
                                prefsManager.isAiMode = it
                            },
                            onKeyChange = {
                                geminiApiKey = it
                                prefsManager.geminiApiKey = it
                            },
                            onModelChange = {
                                geminiModel = it
                                prefsManager.geminiModel = it
                            },
                            onPromptChange = {
                                systemPrompt = it
                                prefsManager.systemPrompt = it
                            }
                        )
                        1 -> RulesConfigTab(
                            rulesList = rulesList,
                            onAddRuleClick = { showAddRuleDialog = true },
                            onDeleteRule = { rule ->
                                val updated = rulesList.filter { it != rule }
                                rulesList = updated
                                prefsManager.saveRules(updated)
                            }
                        )
                        2 -> SandboxTab(
                            isAiMode = isAiMode,
                            rules = rulesList,
                            apiKey = geminiApiKey,
                            model = geminiModel,
                            systemPrompt = systemPrompt
                        )
                    }
                }
            }

            // 4. Logs Header & Clear Button
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Auto Reply History",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (logsList.isNotEmpty()) {
                        Text(
                            text = "Clear All",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Destructive,
                            modifier = Modifier.clickable {
                                prefsManager.clearLogs()
                                logsList = emptyList()
                            }
                        )
                    }
                }
            }

            // 5. Logs list items
            if (logsList.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Info",
                                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No replies sent yet",
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            } else {
                items(logsList) { log ->
                    LogItemRow(log = log)
                }
            }
        }
    }

    // Add Rule Dialog
    if (showAddRuleDialog) {
        var trigger by remember { mutableStateOf("") }
        var reply by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Add Auto-Reply Rule", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = trigger,
                        onValueChange = { trigger = it },
                        label = { Text("Keyword Trigger") },
                        placeholder = { Text("e.g. price") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TealPrimary),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reply,
                        onValueChange = { reply = it },
                        label = { Text("Auto-Reply Text") },
                        placeholder = { Text("e.g. Our pricing is...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TealPrimary)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (trigger.trim().isNotEmpty() && reply.trim().isNotEmpty()) {
                            val newRule = AutoReplyRule(trigger.trim(), reply.trim())
                            val updated = rulesList + newRule
                            rulesList = updated
                            prefsManager.saveRules(updated)
                            showAddRuleDialog = false
                        } else {
                            Toast.makeText(context, "Please fill in all fields", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary)
                ) {
                    Text("Save Rule")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                }
            }
        )
    }
}

@Composable
fun AiConfigTab(
    prefsManager: PreferencesManager,
    isAiMode: Boolean,
    apiKey: String,
    model: String,
    prompt: String,
    onModeChange: (Boolean) -> Unit,
    onKeyChange: (String) -> Unit,
    onModelChange: (String) -> Unit,
    onPromptChange: (String) -> Unit
) {
    var isKeyVisible by remember { mutableStateOf(false) }
    val models = listOf("gemini-2.5-flash", "gemini-2.0-flash", "gemini-2.0-flash-lite")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Toggle AI Mode vs Rules Mode
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isAiMode) TealPrimary else Color.Transparent)
                    .clickable { onModeChange(true) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Gemini AI Responder",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (isAiMode) Color.White else MaterialTheme.colorScheme.onBackground
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (!isAiMode) TealPrimary else Color.Transparent)
                    .clickable { onModeChange(false) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Keyword Rules Mode",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (!isAiMode) Color.White else MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (isAiMode) {
            // API Key
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Gemini API Key",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                )
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = onKeyChange,
                    singleLine = true,
                    visualTransformation = if (isKeyVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { isKeyVisible = !isKeyVisible }) {
                            Icon(
                                imageVector = if (isKeyVisible) Icons.Default.Clear else Icons.Default.Refresh, // Standard toggles
                                contentDescription = "Toggle Visibility",
                                tint = TealPrimary
                            )
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TealPrimary),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Model Selection
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Model Selector (Free Tier July 2026)",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    models.forEach { m ->
                        val selected = m == model
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (selected) TealPrimary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    1.dp,
                                    if (selected) TealPrimary else Color.Transparent,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable { onModelChange(m) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = m.substringAfter("gemini-"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) TealPrimary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
            }

            // System Prompt
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "AI System Prompt Instructions",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = onPromptChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TealPrimary),
                    placeholder = { Text("Define how the AI assistant should speak...") }
                )
            }
        } else {
            Card(
                colors = CardDefaults.cardColors(containerColor = TealSecondary.copy(alpha = 0.05f)),
                border = BorderStroke(1.dp, TealSecondary.copy(alpha = 0.2f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Info",
                        tint = TealPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "Keyword Rules Mode is active. Switch to 'Rules' tab to configure trigger keywords and automatic replies.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
fun RulesConfigTab(
    rulesList: List<AutoReplyRule>,
    onAddRuleClick: () -> Unit,
    onDeleteRule: (AutoReplyRule) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Keyword Rules (${rulesList.size})",
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
            Button(
                onClick = onAddRuleClick,
                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add", tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add Rule", color = Color.White, fontSize = 12.sp)
            }
        }

        if (rulesList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No custom rules configured yet. Click 'Add Rule' above.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            rulesList.forEach { rule ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(AccentOrange.copy(alpha = 0.15f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = rule.trigger,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentOrange
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Trigger Keyword",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = rule.reply,
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        IconButton(onClick = { onDeleteRule(rule) }) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = Destructive.copy(alpha = 0.8f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// Sandbox Chat bubble message model
data class ChatMessage(
    val text: String,
    val isIncoming: Boolean, // True = user input (right), False = app auto reply (left)
    val senderName: String
)

@Composable
fun SandboxTab(
    isAiMode: Boolean,
    rules: List<AutoReplyRule>,
    apiKey: String,
    model: String,
    systemPrompt: String
) {
    val coroutineScope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var chatMessages by remember { mutableStateOf(listOf<ChatMessage>()) }
    var isGenerating by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.1f),
                RoundedCornerShape(12.dp)
            )
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Sandbox Tester Console",
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = TealPrimary
        )

        // Chat conversation bubble list
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(200.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(8.dp)
        ) {
            if (chatMessages.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Type a test message below to simulate WhatsApp notification trigger.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    reverseLayout = true
                ) {
                    // Show messages, reversed so newer are at the bottom
                    items(chatMessages.reversed()) { msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.isIncoming) Arrangement.End else Arrangement.Start
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(
                                        RoundedCornerShape(
                                            topStart = 12.dp,
                                            topEnd = 12.dp,
                                            bottomStart = if (msg.isIncoming) 12.dp else 0.dp,
                                            bottomEnd = if (msg.isIncoming) 0.dp else 12.dp
                                        )
                                    )
                                    .background(
                                        if (msg.isIncoming) TealPrimary.copy(alpha = 0.15f) else TealPrimary
                                    )
                                    .border(
                                        1.dp,
                                        if (msg.isIncoming) TealPrimary.copy(alpha = 0.3f) else Color.Transparent,
                                        RoundedCornerShape(
                                            topStart = 12.dp,
                                            topEnd = 12.dp,
                                            bottomStart = if (msg.isIncoming) 12.dp else 0.dp,
                                            bottomEnd = if (msg.isIncoming) 0.dp else 12.dp
                                        )
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .widthIn(max = 240.dp)
                        ) {
                                Column {
                                    Text(
                                        text = msg.senderName,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (msg.isIncoming) TealPrimary else Color.White.copy(alpha = 0.7f)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = msg.text,
                                        fontSize = 13.sp,
                                        color = if (msg.isIncoming) MaterialTheme.colorScheme.onBackground else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isGenerating) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(TealSecondary.copy(alpha = 0.15f))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "AI is typing...",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TealPrimary
                    )
                }
            }
        }

        // Input send box
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Simulate message...", fontSize = 13.sp) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = TealPrimary),
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    if (inputText.trim().isNotEmpty() && !isGenerating) {
                        val userMsgText = inputText.trim()
                        chatMessages = chatMessages + ChatMessage(userMsgText, isIncoming = true, "Me")
                        inputText = ""
                        isGenerating = true

                        coroutineScope.launch {
                            val reply = if (isAiMode) {
                                withContext(Dispatchers.IO) {
                                    ReplyEngine.getAiReplySync(
                                        sender = "Me",
                                        message = userMsgText,
                                        apiKey = apiKey,
                                        modelName = model,
                                        systemPrompt = systemPrompt
                                    )
                                }
                            } else {
                                val match = ReplyEngine.getRulesReply(userMsgText, rules)
                                match ?: "No rules matched this message."
                            }
                            chatMessages = chatMessages + ChatMessage(reply, isIncoming = false, if (isAiMode) "Gemini AI" else "Rule Bot")
                            isGenerating = false
                        }
                    }
                },
                enabled = inputText.trim().isNotEmpty() && !isGenerating,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (inputText.trim().isNotEmpty() && !isGenerating) TealPrimary else MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Icon(
                    imageVector = Icons.Default.Send,
                    contentDescription = "Send",
                    tint = if (inputText.trim().isNotEmpty() && !isGenerating) Color.White else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun LogItemRow(log: ReplyLog) {
    val formatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    val timeStr = remember(log.timestamp) { formatter.format(Date(log.timestamp)) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.1f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = log.senderName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (log.isAI) TealPrimary.copy(alpha = 0.15f) else AccentOrange.copy(alpha = 0.15f)
                            )
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (log.isAI) "GEMINI AI" else "RULE",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (log.isAI) TealPrimary else AccentOrange
                        )
                    }
                }
                Text(
                    text = timeStr,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                    .padding(8.dp)
            ) {
                Text(
                    text = "Message: ${log.incomingMessage}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Reply: ${log.outgoingReply}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = TealPrimary
                )
            }
        }
    }
}