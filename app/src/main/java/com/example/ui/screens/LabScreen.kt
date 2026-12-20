package com.example.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.data.local.MemoryEntity
import com.example.core.model.AppThemeId
import com.example.phone.WallpaperTarget
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalJaraTokens
import com.example.ui.viewmodel.ThemeGenState
import com.example.ui.viewmodel.TriviaState
import kotlinx.coroutines.launch

@Composable
fun LabScreen(
    initialTab: Int = 0,
    activeTheme: AppThemeId,
    themeGenState: ThemeGenState,
    memories: List<MemoryEntity>,
    visionLoading: Boolean,
    visionResult: String?,
    triviaState: TriviaState,
    onSelectTheme: (AppThemeId) -> Unit,
    onGenerateTheme: (String, Boolean) -> Unit,
    onApplyGeneratedWallpaper: (Bitmap, WallpaperTarget) -> Unit,
    onApplyBundledWallpaper: (Int, WallpaperTarget) -> Unit,
    onDecodeUri: suspend (Uri) -> Bitmap?,
    onAnalyzeImage: (Bitmap, String) -> Unit,
    onAddMemory: (String, String, String) -> Unit,
    onUpdateMemory: (MemoryEntity) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onLoadTrivia: (String) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    val tabs = listOf("থিম ও ওয়ালপেপার", "ভিশন", "মেমোরি", "গেমস")

    Column(modifier = Modifier.fillMaxSize()) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(tabs.indices.toList()) { idx ->
                FilterChip(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    label = { Text(tabs[idx]) },
                    modifier = Modifier.testTag("lab_tab_$idx")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (selectedTab) {
                0 -> item {
                    ThemeWallpaperStudio(
                        activeTheme = activeTheme,
                        themeGenState = themeGenState,
                        onSelectTheme = onSelectTheme,
                        onGenerateTheme = onGenerateTheme,
                        onApplyGeneratedWallpaper = onApplyGeneratedWallpaper,
                        onApplyBundledWallpaper = onApplyBundledWallpaper
                    )
                }
                1 -> item {
                    VisionScannerSection(
                        loading = visionLoading,
                        result = visionResult,
                        onDecodeUri = onDecodeUri,
                        onAnalyzeImage = onAnalyzeImage
                    )
                }
                2 -> item {
                    MemoryCenterSection(
                        memories = memories,
                        onAddMemory = onAddMemory,
                        onUpdateMemory = onUpdateMemory,
                        onDeleteMemory = onDeleteMemory
                    )
                }
                3 -> item {
                    ArcadeGamesSection(
                        triviaState = triviaState,
                        onLoadTrivia = onLoadTrivia
                    )
                }
            }
            item { Spacer(modifier = Modifier.height(14.dp)) }
        }
    }
}

@Composable
private fun ThemeWallpaperStudio(
    activeTheme: AppThemeId,
    themeGenState: ThemeGenState,
    onSelectTheme: (AppThemeId) -> Unit,
    onGenerateTheme: (String, Boolean) -> Unit,
    onApplyGeneratedWallpaper: (Bitmap, WallpaperTarget) -> Unit,
    onApplyBundledWallpaper: (Int, WallpaperTarget) -> Unit
) {
    val tokens = LocalJaraTokens.current
    var prompt by remember { mutableStateOf("") }
    var confirmWallpaperBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var confirmBundledResId by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // AI Theme & Wallpaper Generator
        GlassCard {
            SectionHeader(
                title = "AI থিম ও ওয়ালপেপার জেনারেটর",
                subtitle = "লিখে বলুন—ম্যাচিং রঙ ও হাই-রেজ ওয়ালপেপার বানিয়ে দেবে",
                icon = Icons.Rounded.AutoAwesome
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                placeholder = { Text("যেমন: ডার্ক নিয়ন গ্যালাক্সি / কিউট পিঙ্ক ক্লাউড") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("theme_prompt_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = { onGenerateTheme(prompt.ifBlank { "Dark neon galaxy theme" }, true) },
                    enabled = themeGenState !is ThemeGenState.Generating,
                    modifier = Modifier.weight(1f).testTag("generate_theme_wallpaper_btn")
                ) {
                    Text("থিম + ওয়ালপেপার")
                }
                OutlinedButton(
                    onClick = { onGenerateTheme(prompt.ifBlank { "Cute pastel aurora" }, false) },
                    enabled = themeGenState !is ThemeGenState.Generating
                ) {
                    Text("শুধু থিম")
                }
            }

            when (themeGenState) {
                is ThemeGenState.Generating -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("থিম ও ওয়ালপেপার তৈরি হচ্ছে (৩০-৬০ সেকেন্ড লাগতে পারে)...", style = MaterialTheme.typography.bodySmall)
                    }
                }
                is ThemeGenState.Error -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(themeGenState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                is ThemeGenState.Preview -> {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("তৈরি হয়েছে: ${themeGenState.bundle.palette.name}", style = MaterialTheme.typography.titleMedium)
                    themeGenState.bundle.wallpaperBitmap?.let { bmp ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Generated AI Wallpaper",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(18.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = { confirmWallpaperBitmap = bmp },
                            modifier = Modifier.fillMaxWidth().testTag("apply_generated_wallpaper_btn")
                        ) {
                            Icon(Icons.Rounded.Wallpaper, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ফোনের ওয়ালপেপার হিসেবে সেট করুন")
                        }
                    }
                    themeGenState.bundle.wallpaperError?.let { err ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("ওয়ালপেপার নোট: $err", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
                ThemeGenState.Idle -> Unit
            }
        }

        // 6 Built-in Themes
        SectionHeader(
            title = "৬টি বিল্ট-ইন প্রিমিয়াম থিম",
            subtitle = "ডার্ক ও লাইট মোডে নিখুঁত কনট্রাস্টসহ"
        )

        AppThemeId.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { theme ->
                    val isSelected = theme == activeTheme
                    val resId = when (theme) {
                        AppThemeId.CYBERPUNK_DHAKA -> R.drawable.img_theme_cyberpunk_dhaka
                        AppThemeId.STUDIO_GHIBLI -> R.drawable.img_theme_studio_ghibli
                        AppThemeId.CRYSTAL_GLASS -> R.drawable.img_theme_crystal_glass
                        else -> null
                    }
                    Surface(
                        onClick = { onSelectTheme(theme) },
                        shape = RoundedCornerShape(20.dp),
                        color = tokens.glassSurface,
                        border = BorderStroke(
                            if (isSelected) 2.dp else 1.dp,
                            if (isSelected) theme.primary else tokens.cardBorder
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(82.dp)
                                    .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
                                    .background(Brush.linearGradient(listOf(theme.primary, theme.secondary, theme.tertiary)))
                            ) {
                                if (resId != null) {
                                    Image(
                                        painter = painterResource(id = resId),
                                        contentDescription = theme.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(theme.title, style = MaterialTheme.typography.titleSmall)
                                Text(theme.subtitleBn, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                if (resId != null) {
                                    TextButton(onClick = { confirmBundledResId = resId }) {
                                        Text("ওয়ালপেপার সেট")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmWallpaperBitmap != null || confirmBundledResId != null) {
        AlertDialog(
            onDismissRequest = {
                confirmWallpaperBitmap = null
                confirmBundledResId = null
            },
            title = { Text("ওয়ালপেপার কোথায় সেট করবেন?") },
            text = { Text("অনুমোদন দিলে আপনার ফোনের ওয়ালপেপার আপডেট হবে।") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        confirmWallpaperBitmap?.let { onApplyGeneratedWallpaper(it, WallpaperTarget.HOME) }
                        confirmBundledResId?.let { onApplyBundledWallpaper(it, WallpaperTarget.HOME) }
                        confirmWallpaperBitmap = null
                        confirmBundledResId = null
                    }) { Text("হোম") }
                    TextButton(onClick = {
                        confirmWallpaperBitmap?.let { onApplyGeneratedWallpaper(it, WallpaperTarget.LOCK) }
                        confirmBundledResId?.let { onApplyBundledWallpaper(it, WallpaperTarget.LOCK) }
                        confirmWallpaperBitmap = null
                        confirmBundledResId = null
                    }) { Text("লক") }
                    Button(onClick = {
                        confirmWallpaperBitmap?.let { onApplyGeneratedWallpaper(it, WallpaperTarget.BOTH) }
                        confirmBundledResId?.let { onApplyBundledWallpaper(it, WallpaperTarget.BOTH) }
                        confirmWallpaperBitmap = null
                        confirmBundledResId = null
                    }) { Text("উভয়ই") }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmWallpaperBitmap = null
                    confirmBundledResId = null
                }) { Text("বাতিল") }
            }
        )
    }
}

@Composable
private fun VisionScannerSection(
    loading: Boolean,
    result: String?,
    onDecodeUri: suspend (Uri) -> Bitmap?,
    onAnalyzeImage: (Bitmap, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var question by remember { mutableStateOf("") }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch { previewBitmap = onDecodeUri(uri) }
        }
    }
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bmp ->
        if (bmp != null) previewBitmap = bmp
    }

    GlassCard {
        SectionHeader(
            title = "AI Camera Scan ও Vision বিশ্লেষণ",
            subtitle = "ছবি, টেক্সট, কোড ও অংক বিশ্লেষণ (Zero-permission Photo Picker)",
            icon = Icons.Rounded.CameraAlt
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { cameraLauncher.launch(null) },
                modifier = Modifier.weight(1f).testTag("vision_camera_btn")
            ) {
                Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("ক্যামেরা")
            }
            OutlinedButton(
                onClick = {
                    galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                modifier = Modifier.weight(1f).testTag("vision_gallery_btn")
            ) {
                Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("গ্যালারি")
            }
        }

        previewBitmap?.let { bmp ->
            Spacer(modifier = Modifier.height(12.dp))
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Selected vision photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text("কী জানতে চান? (ঐচ্ছিক)") },
                placeholder = { Text("যেমন: এই অংকটা সমাধান করো বা কোডের বাগ খুঁজে দাও") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = { onAnalyzeImage(bmp, question) },
                enabled = !loading,
                modifier = Modifier.fillMaxWidth().testTag("vision_analyze_btn")
            ) {
                Text("AI দিয়ে বিশ্লেষণ করুন")
            }
        }

        if (loading) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text("ছবি বিশ্লেষণ চলছে...")
            }
        }

        if (!result.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(result, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(14.dp))
            }
        }
    }
}

@Composable
private fun MemoryCenterSection(
    memories: List<MemoryEntity>,
    onAddMemory: (String, String, String) -> Unit,
    onUpdateMemory: (MemoryEntity) -> Unit,
    onDeleteMemory: (Long) -> Unit
) {
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MemoryEntity?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader(
                title = "Memory Center",
                subtitle = "ইউজারের পছন্দ, অভ্যাস ও গুরুত্বপূর্ণ তথ্য AI মনে রাখে",
                icon = Icons.Rounded.Psychology,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(onClick = { showAdd = true }, modifier = Modifier.testTag("add_memory_btn")) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("যোগ")
            }
        }

        if (memories.isEmpty()) {
            GlassCard {
                Text(
                    "এখনো কোনো মেমোরি সেভ করা নেই। তোমার পছন্দ, নাম, প্রজেক্ট বা অভ্যাস যোগ করলে সব ক্যারেক্টার সেটা মনে রাখবে।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            memories.forEach { mem ->
                GlassCard {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(mem.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(mem.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(mem.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row {
                            IconButton(onClick = { editing = mem }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "এডিট করুন")
                            }
                            IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                Icon(Icons.Rounded.Delete, contentDescription = "ডিলিট করুন")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAdd || editing != null) {
        val current = editing
        var category by remember(current) { mutableStateOf(current?.category ?: "পছন্দ") }
        var title by remember(current) { mutableStateOf(current?.title ?: "") }
        var content by remember(current) { mutableStateOf(current?.content ?: "") }
        AlertDialog(
            onDismissRequest = {
                showAdd = false
                editing = null
            },
            title = { Text(if (current == null) "নতুন মেমোরি যোগ করুন" else "মেমোরি এডিট করুন") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("ক্যাটাগরি") })
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("শিরোনাম") })
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("তথ্য") }, minLines = 2)
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (current == null) onAddMemory(category, title, content)
                    else onUpdateMemory(current.copy(category = category, title = title, content = content))
                    showAdd = false
                    editing = null
                }) { Text("সেভ") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showAdd = false
                    editing = null
                }) { Text("বাতিল") }
            }
        )
    }
}
