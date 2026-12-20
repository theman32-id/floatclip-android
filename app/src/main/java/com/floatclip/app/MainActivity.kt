package com.floatclip.app

import android.Manifest
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.floatclip.app.data.FloatClipRepository
import com.floatclip.app.service.FloatingOverlayService
import com.floatclip.app.ui.theme.FloatClipAccent
import com.floatclip.app.ui.theme.FloatClipTheme
import com.floatclip.app.util.FloatClipSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FloatClipTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    FloatClipSetupScreen()
                }
            }
        }
    }
}

@Composable
private fun FloatClipSetupScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { FloatClipRepository(context) }

    var canDrawOverlays by remember {
        mutableStateOf(Settings.canDrawOverlays(context))
    }
    var notificationsGranted by remember {
        mutableStateOf(hasNotificationPermission(context))
    }
    var serviceRunning by remember {
        mutableStateOf(FloatClipSettings.isServiceRunning(context))
    }
    var bubbleSizeDp by remember {
        mutableIntStateOf(FloatClipSettings.bubbleSizeDp(context))
    }
    var bubbleOpacity by remember {
        mutableFloatStateOf(
            FloatClipSettings.bubbleOpacityPercent(context).toFloat()
        )
    }
    var autoSnap by remember {
        mutableStateOf(FloatClipSettings.autoSnap(context))
    }

    fun refreshState() {
        canDrawOverlays = Settings.canDrawOverlays(context)
        notificationsGranted = hasNotificationPermission(context)
        serviceRunning = FloatClipSettings.isServiceRunning(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(Unit) {
        repository.ensureSampleSnippets()
        while (true) {
            serviceRunning = FloatClipSettings.isServiceRunning(context)
            delay(1_000L)
        }
    }

    val overlayLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        refreshState()
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        refreshState()
    }

    fun requestOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        overlayLauncher.launch(intent)
    }

    fun startBubble() {
        if (!Settings.canDrawOverlays(context)) {
            requestOverlayPermission()
            return
        }
        FloatingOverlayService.start(context)
        serviceRunning = true
        Toast.makeText(context, "FloatClip bubble started", Toast.LENGTH_SHORT).show()
    }

    fun stopBubble() {
        FloatingOverlayService.stop(context)
        serviceRunning = false
        Toast.makeText(context, "FloatClip bubble stopped", Toast.LENGTH_SHORT).show()
    }

    fun captureClipboardNow() {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val text = clipboard?.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()

        if (text.isNullOrBlank()) {
            Toast.makeText(
                context,
                "Clipboard is empty or contains no text",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        scope.launch {
            val saved = repository.captureClipboardText(text)
            Toast.makeText(
                context,
                if (saved) "Clipboard captured" else "Nothing to capture",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                modifier = Modifier.size(58.dp),
                shape = CircleShape,
                color = FloatClipAccent
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_bubble_clip),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.padding(14.dp)
                )
            }
            Spacer(modifier = Modifier.size(14.dp))
            Column {
                Text(
                    text = "FloatClip",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Floating clipboard & quick prompts",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        SetupCard(
            title = "1. Overlay permission",
            description = if (canDrawOverlays) {
                "Allowed. FloatClip can draw its bubble over other apps."
            } else {
                "Required so the bubble and panel can float over other apps."
            },
            actionLabel = if (canDrawOverlays) "Review" else "Allow overlay",
            onAction = { requestOverlayPermission() }
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            SetupCard(
                title = "2. Notifications",
                description = if (notificationsGranted) {
                    "Allowed. The foreground-service notification will be visible."
                } else {
                    "Recommended so Android shows the running bubble notification " +
                        "with its Stop button."
                },
                actionLabel = if (notificationsGranted) "Granted" else "Allow notifications",
                actionEnabled = !notificationsGranted,
                onAction = {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            )
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Floating bubble",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (serviceRunning) {
                        "Running now. Drag it anywhere, tap it to open the panel, " +
                            "or drag it to the Close target to stop."
                    } else {
                        "Start the bubble, switch to any app, then tap it whenever " +
                            "you need clipboard history, snippets, or notes."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = { if (serviceRunning) stopBubble() else startBubble() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = if (serviceRunning) {
                            "Stop floating bubble"
                        } else {
                            "Start floating bubble"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                OutlinedButton(
                    onClick = { captureClipboardNow() },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Capture clipboard now")
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            )
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Bubble customization",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Size",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(44, 52, 60).forEach { size ->
                        FilterChip(
                            selected = bubbleSizeDp == size,
                            onClick = {
                                bubbleSizeDp = size
                                FloatClipSettings.setBubbleSizeDp(context, size)
                                FloatingOverlayService.updateSettings(context)
                            },
                            label = { Text("${size}dp") }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Opacity",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${bubbleOpacity.toInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Slider(
                    value = bubbleOpacity,
                    onValueChange = { value ->
                        bubbleOpacity = value
                        FloatClipSettings.setBubbleOpacityPercent(
                            context,
                            value.toInt()
                        )
                        FloatingOverlayService.updateSettings(context)
                    },
                    valueRange = 60f..100f,
                    steps = 7
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-snap to edges",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Glide to the nearest side after dragging.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoSnap,
                        onCheckedChange = { enabled ->
                            autoSnap = enabled
                            FloatClipSettings.setAutoSnap(context, enabled)
                            FloatingOverlayService.updateSettings(context)
                        }
                    )
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Android 10+ clipboard privacy",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Android restricts background clipboard reads. FloatClip " +
                        "therefore refreshes and captures the clipboard when you tap " +
                        "the bubble open, and you can also use “Capture clipboard now” " +
                        "above. History, snippets, and notes stay in local storage " +
                        "on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Tip: snippets can contain {{name}} placeholders. Tap one in " +
                "the floating panel to fill the values before copying.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SetupCard(
    title: String,
    description: String,
    actionLabel: String,
    actionEnabled: Boolean = true,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = onAction,
                enabled = actionEnabled,
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(actionLabel)
            }
        }
    }
}

private fun hasNotificationPermission(context: android.content.Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS
    ) == PackageManager.PERMISSION_GRANTED
}
