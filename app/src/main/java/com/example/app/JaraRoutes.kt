package com.example.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.ui.graphics.vector.ImageVector

enum class JaraRoute(
    val route: String,
    val labelBn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("home", "হোম", Icons.Rounded.Home, Icons.Outlined.Home),
    CHAT("chat", "চ্যাট", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    TASKS("tasks", "টাস্ক", Icons.Rounded.TaskAlt, Icons.Outlined.TaskAlt),
    LAB("lab", "ল্যাব", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome),
    SETTINGS("settings", "সেটিংস", Icons.Rounded.Settings, Icons.Outlined.Settings)
}
