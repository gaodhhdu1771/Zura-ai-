package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.CharacterId
import com.example.ui.components.GlassCard
import com.example.ui.theme.JaraDangerRed
import com.example.ui.theme.JaraSuccessGreen
import com.example.ui.theme.JaraWarningAmber
import com.example.ui.theme.LocalJaraTokens
import com.example.ui.viewmodel.TriviaState
import kotlinx.coroutines.delay
import kotlin.random.Random

@Composable
fun ArcadeGamesSection(
    triviaState: TriviaState,
    onLoadTrivia: (String) -> Unit
) {
    var selectedGame by remember { mutableIntStateOf(0) }
    val games = listOf("AI Trivia Quiz", "Neural Reflex", "ULTRON Grid")

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            games.forEachIndexed { idx, name ->
                FilterChip(
                    selected = selectedGame == idx,
                    onClick = { selectedGame = idx },
                    label = { Text(name, maxLines = 1) },
                    modifier = Modifier.testTag("game_tab_$idx")
                )
            }
        }

        when (selectedGame) {
            0 -> AiTriviaGame(triviaState, onLoadTrivia)
            1 -> NeuralReflexGame()
            2 -> UltronGridGame()
        }
    }
}

@Composable
private fun AiTriviaGame(
    state: TriviaState,
    onLoadTrivia: (String) -> Unit
) {
    val topics = listOf("বিজ্ঞান ও মহাকাশ", "বাংলাদেশের ইতিহাস", "কোডিং ও টেকনোলজি", "সাধারণ জ্ঞান")
    var selectedTopic by remember { mutableStateOf(topics.first()) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }
    var chosenOption by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(state) {
        if (state is TriviaState.Ready) {
            currentIndex = 0
            score = 0
            chosenOption = null
        }
    }

    GlassCard {
        Text("AI Trivia Quiz", style = MaterialTheme.typography.titleLarge)
        Text(
            "Gemini থেকে সরাসরি তৈরি লাইভ বাংলা কুইজ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            topics.take(2).forEach { topic ->
                FilterChip(selected = selectedTopic == topic, onClick = { selectedTopic = topic }, label = { Text(topic) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            topics.drop(2).forEach { topic ->
                FilterChip(selected = selectedTopic == topic, onClick = { selectedTopic = topic }, label = { Text(topic) })
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = { onLoadTrivia(selectedTopic) },
            modifier = Modifier.fillMaxWidth().testTag("trivia_start_button")
        ) {
            Text(if (state is TriviaState.Ready) "নতুন কুইজ তৈরি করুন" else "কুইজ শুরু করুন")
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (state) {
            is TriviaState.Idle -> Text("একটি বিষয় বেছে 'কুইজ শুরু করুন' চাপুন।", style = MaterialTheme.typography.bodyMedium)
            is TriviaState.Loading -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            is TriviaState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
            is TriviaState.Ready -> {
                if (state.questions.isEmpty()) return@GlassCard
                if (currentIndex >= state.questions.size) {
                    Text(
                        text = "অভিনন্দন! আপনার স্কোর: $score / ${state.questions.size}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = JaraSuccessGreen
                    )
                } else {
                    val q = state.questions[currentIndex]
                    Text(
                        text = "প্রশ্ন ${currentIndex + 1}/${state.questions.size} • স্কোর: $score",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(q.question, style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(10.dp))

                    q.options.forEachIndexed { idx, opt ->
                        val isAnswered = chosenOption != null
                        val isCorrect = idx == q.correctIndex
                        val isSelected = idx == chosenOption
                        val bgColor = when {
                            isAnswered && isCorrect -> JaraSuccessGreen.copy(alpha = 0.25f)
                            isAnswered && isSelected && !isCorrect -> JaraDangerRed.copy(alpha = 0.25f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Surface(
                            onClick = {
                                if (!isAnswered) {
                                    chosenOption = idx
                                    if (isCorrect) score++
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = bgColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = opt,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }

                    if (chosenOption != null) {
                        if (q.explanation.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("ব্যাখ্যা: ${q.explanation}", style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(onClick = {
                            chosenOption = null
                            currentIndex++
                        }) {
                            Text("পরের প্রশ্ন")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NeuralReflexGame() {
    // 0: idle, 1: waiting, 2: GO!, 3: result, 4: too early
    var phase by remember { mutableIntStateOf(0) }
    var startTimeMs by remember { mutableLongStateOf(0L) }
    var lastMs by remember { mutableLongStateOf(0L) }
    var bestMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(phase) {
        if (phase == 1) {
            delay(Random.nextLong(1400L, 3800L))
            startTimeMs = System.currentTimeMillis()
            phase = 2
        }
    }

    val panelColor = when (phase) {
        1 -> JaraWarningAmber.copy(alpha = 0.28f)
        2 -> JaraSuccessGreen.copy(alpha = 0.38f)
        4 -> JaraDangerRed.copy(alpha = 0.28f)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }

    GlassCard {
        Text("Neural Reflex", style = MaterialTheme.typography.titleLarge)
        Text(
            "রঙ সবুজ হওয়ামাত্র ট্যাপ করুন—আপনার রিফ্লেক্স স্পিড মাপুন!",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            color = panelColor,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = Modifier
                .fillMaxWidth()
                .height(180.dp)
                .clickable {
                    when (phase) {
                        0, 3, 4 -> phase = 1
                        1 -> phase = 4
                        2 -> {
                            val diff = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(1L)
                            lastMs = diff
                            if (bestMs == 0L || diff < bestMs) bestMs = diff
                            phase = 3
                        }
                    }
                }
                .testTag("reflex_tap_area")
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Text(
                    text = when (phase) {
                        0 -> "শুরু করতে ট্যাপ করুন"
                        1 -> "অপেক্ষা করুন... সবুজ হলে ট্যাপ!"
                        2 -> "এখনই ট্যাপ করুন! ⚡"
                        3 -> "আপনার রিফ্লেক্স: ${lastMs} ms\nআবার খেলতে ট্যাপ করুন"
                        else -> "খুব তাড়াতাড়ি ট্যাপ করেছেন! আবার চেষ্টা করুন"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (bestMs > 0L) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("সেরা রেকর্ড: ${bestMs} ms", style = MaterialTheme.typography.labelLarge, color = JaraSuccessGreen)
        }
    }
}

@Composable
private fun UltronGridGame() {
    val tokens = LocalJaraTokens.current
    var board by remember { mutableStateOf(List(9) { "" }) }
    var status by remember { mutableStateOf("তোর চাল! 'X' বসা।") }
    var gameOver by remember { mutableStateOf(false) }

    fun checkWinner(b: List<String>): String? {
        val lines = listOf(
            listOf(0, 1, 2), listOf(3, 4, 5), listOf(6, 7, 8),
            listOf(0, 3, 6), listOf(1, 4, 7), listOf(2, 5, 8),
            listOf(0, 4, 8), listOf(2, 4, 6)
        )
        for (l in lines) {
            if (b[l[0]].isNotEmpty() && b[l[0]] == b[l[1]] && b[l[1]] == b[l[2]]) return b[l[0]]
        }
        return if (b.all { it.isNotEmpty() }) "DRAW" else null
    }

    fun ultronMove(current: List<String>): Int {
        // Simple smart AI: win if possible, block user win, else center/corner/random
        val empties = current.indices.filter { current[it].isEmpty() }
        for (i in empties) {
            val test = current.toMutableList().apply { this[i] = "O" }
            if (checkWinner(test) == "O") return i
        }
        for (i in empties) {
            val test = current.toMutableList().apply { this[i] = "X" }
            if (checkWinner(test) == "X") return i
        }
        if (4 in empties) return 4
        return empties.random()
    }

    GlassCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("ULTRON Grid", style = MaterialTheme.typography.titleLarge)
                Text(status, style = MaterialTheme.typography.bodySmall, color = CharacterId.ULTRON.primaryColor)
            }
            Button(
                onClick = {
                    board = List(9) { "" }
                    status = "আবার শুরু! দেখি এবার কেমন খেলিস!"
                    gameOver = false
                },
                colors = ButtonDefaults.buttonColors(containerColor = CharacterId.ULTRON.primaryColor)
            ) {
                Text("রিসেট")
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        for (row in 0..2) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            ) {
                for (col in 0..2) {
                    val idx = row * 3 + col
                    val cell = board[idx]
                    Surface(
                        onClick = {
                            if (gameOver || cell.isNotEmpty()) return@Surface
                            val afterUser = board.toMutableList().apply { this[idx] = "X" }
                            val win1 = checkWinner(afterUser)
                            if (win1 == "X") {
                                board = afterUser
                                status = "বাহ ভেন্ডি! তুই তো আজ আমাকে হারিয়ে দিলি!"
                                gameOver = true
                            } else if (win1 == "DRAW") {
                                board = afterUser
                                status = "ড্র! মাথা তোর ভালোই কাজ করে!"
                                gameOver = true
                            } else {
                                val aiIdx = ultronMove(afterUser)
                                val afterAi = afterUser.toMutableList().apply { this[aiIdx] = "O" }
                                board = afterAi
                                when (checkWinner(afterAi)) {
                                    "O" -> {
                                        status = "হা হা! ULTRON জিতে গেল!"
                                        gameOver = true
                                    }
                                    "DRAW" -> {
                                        status = "ড্র! আরেক ম্যাচ হয়ে যাক!"
                                        gameOver = true
                                    }
                                    else -> status = "তোর চাল! 'X' বসা।"
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = tokens.glassSurface,
                        border = BorderStroke(
                            1.dp,
                            when (cell) {
                                "X" -> MaterialTheme.colorScheme.primary
                                "O" -> CharacterId.ULTRON.primaryColor
                                else -> tokens.cardBorder
                            }
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = cell,
                                style = MaterialTheme.typography.displaySmall.copy(fontSize = 34.sp),
                                color = if (cell == "X") MaterialTheme.colorScheme.primary else CharacterId.ULTRON.primaryColor
                            )
                        }
                    }
                }
            }
        }
    }
}
