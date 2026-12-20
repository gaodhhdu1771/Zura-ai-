package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.data.local.CustomTaskEntity
import com.example.core.data.local.MacroEntity
import com.example.core.data.local.SavedArtifactEntity
import com.example.core.model.AutonomousTaskState
import com.example.ui.components.AutonomousProgressCard
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import java.io.File

@Composable
fun TasksScreen(
    autonomousTask: AutonomousTaskState?,
    customTasks: List<CustomTaskEntity>,
    macros: List<MacroEntity>,
    artifacts: List<SavedArtifactEntity>,
    onStartAutonomousTask: (String) -> Unit,
    onSaveTaskOutput: (AutonomousTaskState) -> Unit,
    onShareTaskOutput: (AutonomousTaskState) -> Unit,
    onAddCustomTask: (String, String, String, String) -> Unit,
    onRunCustomTask: (CustomTaskEntity) -> Unit,
    onDeleteCustomTask: (Long) -> Unit,
    onAddMacro: (String, String, List<String>) -> Unit,
    onRunMacro: (MacroEntity) -> Unit,
    onDeleteMacro: (Long) -> Unit,
    onShareArtifact: (SavedArtifactEntity) -> Unit
) {
    var autoPrompt by remember { mutableStateOf("") }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showAddMacroDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Big Autonomous Task Runner
        item {
            GlassCard {
                SectionHeader(
                    title = "বড় টাস্ক অটোনোমাস মোড",
                    subtitle = "ফাইল তৈরি, অ্যাপ ডিজাইন, কোডিং বা স্ক্রিপ্ট ধাপে ধাপে সম্পন্ন করুন",
                    icon = Icons.Rounded.AutoAwesome
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = autoPrompt,
                    onValueChange = { autoPrompt = it },
                    label = { Text("বড় কাজের নির্দেশ লিখুন") },
                    placeholder = { Text("যেমন: একটি YouTube ভিডিওর পূর্ণাঙ্গ স্ক্রিপ্ট ও হুক তৈরি করো") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_task_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        if (autoPrompt.isNotBlank()) {
                            onStartAutonomousTask(autoPrompt)
                            autoPrompt = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("start_auto_task_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ধাপে ধাপে কাজ শুরু করুন")
                }
            }
        }

        if (autonomousTask != null) {
            item {
                AutonomousProgressCard(
                    task = autonomousTask,
                    onSave = onSaveTaskOutput,
                    onShare = onShareTaskOutput
                )
            }
        }

        // Custom Task Manager
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "Custom Task Manager",
                    subtitle = "App, Phone (tel:) বা URL টার্গেট এক ট্যাপে Run করুন",
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = { showAddTaskDialog = true },
                    modifier = Modifier.testTag("add_custom_task_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("যোগ")
                }
            }
        }

        items(customTasks, key = { "task_${it.id}" }) { task ->
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(task.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${task.actionType} • ${task.targetValue}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(onClick = { onRunCustomTask(task) }) {
                            Text("Run")
                        }
                        IconButton(onClick = { onDeleteCustomTask(task.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "মুছে ফেলুন")
                        }
                    }
                }
            }
        }

        // Multi-action Macros
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SectionHeader(
                    title = "মাল্টি-অ্যাকশন রুটিন / ম্যাক্রো",
                    subtitle = "এক কমান্ডে একাধিক কাজ পরপর চালু করুন",
                    icon = Icons.Rounded.PlaylistPlay,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = { showAddMacroDialog = true },
                    modifier = Modifier.testTag("add_macro_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("নতুন")
                }
            }
        }

        items(macros, key = { "macro_${it.id}" }) { macro ->
            GlassCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(macro.title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            "ভয়েস ট্রিগার: “${macro.triggerPhrase}”",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(onClick = { onRunMacro(macro) }) { Text("চালান") }
                        IconButton(onClick = { onDeleteMacro(macro.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "ম্যাক্রো মুছুন")
                        }
                    }
                }
            }
        }

        // Saved Artifacts
        if (artifacts.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "সেভ করা ফাইল ও কোড",
                    subtitle = "ফোনে সংরক্ষিত আউটপুট এক ট্যাপে শেয়ার করুন",
                    icon = Icons.Rounded.Description
                )
            }
            items(artifacts, key = { "art_${it.id}" }) { art ->
                GlassCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(art.fileName, style = MaterialTheme.typography.titleMedium)
                            Text(art.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { onShareArtifact(art) }) {
                            Icon(Icons.Rounded.Share, contentDescription = "শেয়ার করুন")
                        }
                    }
                }
            }
        }
    }

    if (showAddTaskDialog) {
        AddCustomTaskDialog(
            onDismiss = { showAddTaskDialog = false },
            onSave = { title, type, target, note ->
                onAddCustomTask(title, type, target, note)
                showAddTaskDialog = false
            }
        )
    }

    if (showAddMacroDialog) {
        AddMacroDialog(
            onDismiss = { showAddMacroDialog = false },
            onSave = { trigger, title, steps ->
                onAddMacro(trigger, title, steps)
                showAddMacroDialog = false
            }
        )
    }
}

@Composable
private fun AddCustomTaskDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var actionType by remember { mutableStateOf("APP") }
    val types = listOf("APP", "PHONE", "URL", "FLASHLIGHT", "SETTINGS")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন কাস্টম টাস্ক") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("টাস্কের নাম") })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    types.take(3).forEach { t ->
                        FilterChip(selected = actionType == t, onClick = { actionType = t }, label = { Text(t) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    types.drop(3).forEach { t ->
                        FilterChip(selected = actionType == t, onClick = { actionType = t }, label = { Text(t) })
                    }
                }
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = {
                        Text(
                            when (actionType) {
                                "PHONE" -> "ফোন নম্বর (যেমন: 017...)"
                                "URL" -> "ওয়েব লিংক (https://...)"
                                else -> "অ্যাপের নাম (YouTube, WhatsApp...)"
                            }
                        )
                    }
                )
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("নোট (ঐচ্ছিক)") })
            }
        },
        confirmButton = {
            Button(onClick = { onSave(title, actionType, target.ifBlank { actionType }, note) }) { Text("সেভ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        }
    )
}

@Composable
private fun AddMacroDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, List<String>) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var trigger by remember { mutableStateOf("") }
    val options = listOf(
        "WIFI_PANEL" to "Wi-Fi",
        "BLUETOOTH" to "BT",
        "BRIGHTNESS_50" to "ব্রাইটনেস",
        "FLASHLIGHT_ON" to "টর্চ অন",
        "VOLUME_LOW" to "ভলিউম ৩০%",
        "READ_MORNING_BRIEF" to "ব্রিফিং"
    )
    var selected by remember { mutableStateOf(setOf("WIFI_PANEL", "BRIGHTNESS_50", "READ_MORNING_BRIEF")) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন রুটিন ম্যাক্রো") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("ম্যাক্রোর নাম") })
                OutlinedTextField(value = trigger, onValueChange = { trigger = it }, label = { Text("ভয়েস ট্রিগার (যেমন: ঘুমানোর সময়)") })
                options.chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { (key, label) ->
                            val isOn = key in selected
                            FilterChip(
                                selected = isOn,
                                onClick = {
                                    selected = if (isOn) selected - key else selected + key
                                },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(trigger, title, selected.toList()) }) { Text("সেভ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } }
    )
}
