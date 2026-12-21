Warning: truncated output (original token count: 45398)
Total output lines: 4260

package com.example

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.data.BabyProfile
import com.example.data.GenitoriAiResult
import com.example.data.LogEntry
import com.example.data.RoutineItem
import com.example.data.Milestone
import com.example.data.GrowthRecord
import com.example.data.PhotoEntry
import java.io.File
import androidx.core.content.FileProvider
import android.widget.Toast
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.ui.theme.*
import com.example.ui.AiChatBottomSheet
import com.example.viewmodel.AiUiState
import com.example.viewmodel.BabyViewModel
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.*
import android.content.Intent
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.ui.graphics.graphicsLayer

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                MainScreen()
            }
        }
    }
}

enum class HomeTab {
    DASHBOARD, REGISTRO, COPILOTA, ABBONAMENTO
}

enum class SubScreen {
    NONE, GROWTH, MILESTONES, PHOTO_BOOK, SETTINGS
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: BabyViewModel = viewModel()) {
    var currentTab by remember { mutableStateOf(HomeTab.DASHBOARD) }
    var currentSubScreen by remember { mutableStateOf(SubScreen.NONE) }

    val babyProfile by viewModel.babyProfile.collectAsStateWithLifecycle()
    val logEntries by viewModel.logEntries.collectAsStateWithLifecycle()
    val routineItems by viewModel.routineItems.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()

    val dailyAdvice by viewModel.dailyAdvice.collectAsStateWithLifecycle()
    val patternInsight by viewModel.patternInsight.collectAsStateWithLifecycle()
    val motivationalQuote by viewModel.motivationalQuote.collectAsStateWithLifecycle()

    val milestones by viewModel.milestones.collectAsStateWithLifecycle()
    val growthRecords by viewModel.growthRecords.collectAsStateWithLifecycle()
    val photoEntries by viewModel.photoEntries.collectAsStateWithLifecycle()

    // Hoisted state to control selected tool in CopilotaTab
    var selectedToolInCopilota by remember { mutableStateOf<String?>(null) }

    // Dialog flags
    var showAddLogDialog by remember { mutableStateOf<String?>(null) } // "FEED", "SLEEP", "DIAPER", "PROFILE"
    var selectedLogForDetails by remember { mutableStateOf<LogEntry?>(null) }
    var showAiChatSheet by remember { mutableStateOf(false) }

    if (babyProfile == null) {
        com.example.ui.OnboardingScreen(
            onComplete = { name, bDateMs, isMale, feedingType ->
                viewModel.completeOnboarding(name, bDateMs, isMale, feedingType)
            }
        )
    } else {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
        topBar = {
            val name = babyProfile?.name ?: "Noah"
            val initial = name.firstOrNull()?.uppercase() ?: "N"
            val ageStr = babyProfile?.let { calculateAgeString(it.birthDateTimestamp) } ?: "4 mesi"
            
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Part - Avatar & Profile Info
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(MaterialTheme.colorScheme.secondary, shape = CircleShape)
                            .clickable { currentSubScreen = SubScreen.SETTINGS },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initial,
                            color = MaterialTheme.colorScheme.onSecondary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                    
                    Column {
                        Text(
                            text = name,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$ageStr • GenitoriAI",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Zodiac Badge
                    babyProfile?.let { profile ->
                        val zodiac = getZodiacSign(profile.birthDateTimestamp)
                        Box(
                            modifier = Modifier
                                .background(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = zodiac,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
                
                // Right Part - Quick Actions
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // AI Chat Button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.tertiaryContainer, shape = CircleShape)
                            .clickable { showAiChatSheet = true }
                            .testTag("ai_chat_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Chiedi a GenitoriAI",
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Notification Button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, shape = CircleShape)
                            .clickable { /* Notification click - can be customized */ },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = "Notifiche",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    
                    // Settings Button
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, shape = CircleShape)
                            .clickable { currentSubScreen = SubScreen.SETTINGS }
                            .testTag("profile_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Impostazioni",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("bottom_nav_bar")
            ) {
                NavigationBarItem(
                    selected = currentTab == HomeTab.DASHBOARD,
                    onClick = { currentTab = HomeTab.DASHBOARD },
                    icon = { Icon(Icons.Default.Dashboard, contentDescription = "Dashboard") },
                    label = { Text("Home") },
                    modifier = Modifier.testTag("nav_dashboard")
                )
                NavigationBarItem(
                    selected = currentTab == HomeTab.REGISTRO,
                    onClick = { currentTab = HomeTab.REGISTRO },
                    icon = { Icon(Icons.Default.ListAlt, contentDescription = "Registro") },
                    label = { Text("Registro") },
                    modifier = Modifier.testTag("nav_registro")
                )
                NavigationBarItem(
                    selected = currentTab == HomeTab.COPILOTA,
                    onClick = { currentTab = HomeTab.COPILOTA },
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "Copilota AI") },
                    label = { Text("Copilota AI") },
                    modifier = Modifier.testTag("nav_copilota")
                )
                NavigationBarItem(
                    selected = currentTab == HomeTab.ABBONAMENTO,
                    onClick = { currentTab = HomeTab.ABBONAMENTO },
                    icon = { Icon(Icons.Default.Stars, contentDescription = "Premium") },
                    label = { Text("Premium") },
                    modifier = Modifier.testTag("nav_premium")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = currentTab,
                transitionSpec = {
                    fadeIn() togetherWith fadeOut()
                },
                label = "TabTransition"
            ) { targetTab ->
                when (targetTab) {
                    HomeTab.DASHBOARD -> {
                        when (currentSubScreen) {
                            SubScreen.NONE -> DashboardTab(
                                profile = babyProfile,
                                logs = logEntries,
                                routineItems = routineItems,
                                dailyAdvice = dailyAdvice,
                                patternInsight = patternInsight,
                                motivationalQuote = motivationalQuote,
                                milestones = milestones,
                                growthRecords = growthRecords,
                                photoEntries = photoEntries,
                                onAddLogClick = { showAddLogDialog = it },
                                onNavigateToCopilot = { tool ->
                                    selectedToolInCopilota = tool
                                    currentTab = HomeTab.COPILOTA
                                },
                                onNavigateToSubScreen = { currentSubScreen = it },
                                onAskQuestionClick = { showAiChatSheet = true },
                                viewModel = viewModel
                            )
                            SubScreen.GROWTH -> com.example.ui.GrowthScreen(
                                profile = babyProfile,
                                records = growthRecords,
                                onBackClick = { currentSubScreen = SubScreen.NONE },
                                onAddRecord = { ts, w, h, head, note -> viewModel.addGrowthRecord(ts, w, h, head, note) },
                                onDeleteRecord = { viewModel.deleteGrowthRecord(it) }
                            )
                            SubScreen.MILESTONES -> com.example.ui.MilestoneTimelineScreen(
                                milestones = milestones,
                                onBackClick = { currentSubScreen = SubScreen.NONE },
                                onAddMilestone = { t, d, c, ts, p, isSugg -> viewModel.addMilestone(t, d, c, ts, p, null, null, isSugg) },
                                onDeleteMilestone = { viewModel.deleteMilestone(it) },
                                onUpdateMilestone = { viewModel.updateMilestone(it) }
                            )
                            SubScreen.PHOTO_BOOK -> com.example.ui.PhotoBookScreen(
                                photos = photoEntries,
                                onBackClick = { currentSubScreen = SubScreen.NONE },
                                onAddPhoto = { p, c, t -> viewModel.addPhotoEntry(p, System.currentTimeMillis(), c, null, t) },
                                onDeletePhoto = { viewModel.deletePhotoEntry(it) }
                            )
                            SubScreen.SETTINGS -> com.example.ui.SettingsScreen(
                                profile = babyProfile,
                                onBackClick = { currentSubScreen = SubScreen.NONE },
                                onUpdateProfile = { name, bDateMs, fType, isM ->
                                    viewModel.updateProfile(name, bDateMs, fType, isM)
                                }
                            )
                        }
                    }
                    HomeTab.REGISTRO -> RegistroTab(
                        logs = logEntries,
                        onLogClick = { selectedLogForDetails = it },
                        onDeleteLog = { viewModel.deleteLog(it) },
                        onClearAll = { viewModel.clearAllLogs() }
                    )
                    HomeTab.COPILOTA -> CopilotaTab(
                        viewModel = viewModel,
                        aiState = aiState,
                        selectedTool = selectedToolInCopilota,
                        onSelectedToolChange = { selectedToolInCopilota = it },
                        onResetState = { viewModel.resetAiState() }
                    )
                    HomeTab.ABBONAMENTO -> PremiumTab(
                        logs = logEntries,
                        profile = babyProfile
                    )
                }
            }

            // Dialogs
            val activeSleep = logEntries.currentSleepTimer()
            when (showAddLogDialog) {
                "FEED" -> QuickFeedDialog(
                    onDismiss = { showAddLogDialog = null },
                    onSave = { feedType, ml, mins, notes ->
                        viewModel.addFeed(quantityMl = ml, feedType = feedType, durationMins = mins, notes = notes)
                        showAddLogDialog = null
                    }
                )
                "SLEEP" -> QuickSleepDialog(
                    activeSleep = activeSleep,
                    onDismiss = { showAddLogDialog = null },
                    onStartSleep = { notes ->
                        viewModel.startSleep(notes = notes)
                        showAddLogDialog = null
                    },
                    onStopSleep = {
                        activeSleep?.let { viewModel.stopSleep(expectedId = it.id) }
                        showAddLogDialog = null
                    },
                    onSavePastSleep = { mins, notes ->
                        viewModel.addSleep(mins, notes = notes)
                        showAddLogDialog = null
                    }
                )
                "DIAPER" -> QuickDiaperDialog(
                    onDismiss = { showAddLogDialog = null },
                    onSave = { status, color, notes ->
                        viewModel.addDiaper(status, color, notes)
                        showAddLogDialog = null
                    }
                )
                "SOLID" -> QuickSolidDialog(
                    onDismiss = { showAddLogDialog = null },
                    onSave = { pappaType, ml, notes ->
                        viewModel.addSolid(pappaType = pappaType, quantityMl = ml, notes = notes)
                        showAddLogDialog = null
                    }
                )
                "PROFILE" -> EditProfileDialog(
                    profile = babyProfile,
                    onDismiss = { showAddLogDialog = null },
                    onSave = { name, bDateMs, fType, isM ->
                        viewModel.updateProfile(name, bDateMs, fType, isM)
                        showAddLogDialog = null
                    }
                )
            }

            if (selectedLogForDetails != null) {
                LogDetailsDialog(
                    log = selectedLogForDetails!!,
                    onDismiss = { selectedLogForDetails = null }
                )
            }

            if (showAiChatSheet) {
                AiChatBottomSheet(
                    onDismissRequest = { showAiChatSheet = false },
                    babyName = babyProfile?.name ?: "Noah",
                    viewModel = viewModel
                )
            }
        }
    }
}
}

// ==========================================
// 1. DASHBOARD TAB
// ==========================================
private fun List<LogEntry>.currentSleepTimer(): LogEntry? =
    asSequence().filter { it.type == "SLEEP" && it.isSleepActive }
        .maxWithOrNull(compareBy<LogEntry>({ it.timestamp }, { it.id }))

@Composable
fun ActiveTrackerCard(
    profile: BabyProfile?,
    logs: List<LogEntry>,
    onNavigateToCopilot: () -> Unit,
    onWakeUp: (Long) -> Unit
) {
    val activeSleep = logs.currentSleepTimer()
    val lastSleep = activeSleep ?: logs.firstOrNull { it.type == "SLEEP" }
    val formatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    var elapsedMs by remember { mutableStateOf(0L) }

    LaunchedEffect(activeSleep) {
        if (activeSleep != null) {
            while (true) {
                elapsedMs = (System.currentTimeMillis() - activeSleep.timestamp).coerceAtLeast(0L)
                kotlinx.coroutines.delay(1000L)
            }
        }
    }

    val startTimeStr = remember(lastSleep) {
        lastSleep?.timestamp?.let { formatter.format(Date(it)) } ?: "13:15"
    }

    if (activeSleep != null) {
        val h = elapsedMs / 3600000
        val m = (elapsedMs % 3600000) / 60000
        val s = (elapsedMs % 60000) / 1000

        val timeText = String.format("%02d:%02d", h, m)
        val secText = String.format("%02d", s)

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("active_tracker_card"),
            shape = RoundedCornerShape(24.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0xFF1A1A2E),
                                Color(0xFF16213E),
                                Color(0xFF0F3460)
                            )
                        )
                    )
                    .padding(22.dp)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .background(Color(0xFFE2B96F).copy(alpha = 0.2f), shape = RoundedCornerShape(8.dp))
                                .border(1.dp, Color(0xFFE2B96F).copy(alpha = 0.4f), shape = RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color(0xFFE2B96F),
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "CONSIGLIATO",
                                    color = Color(0xFFE2B96F),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                )
                            }
                        }

                        Text(
                            text = "Iniziato alle $startTimeStr",
                            color = Color(0xFF8A93B0),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("😴", fontSize = 28.sp)
                        Text(
                            text = "Nanna in corso",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = timeText,
                                fontSize = 56.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                style = MaterialTheme.typography.displayLarge.copy(
                                    lineHeight = 56.sp,
                                    letterSpacing = 2.sp
                                )
                            )
                            Text(
                                text = "h",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF8A93B0),
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .border(2.dp, Color(0xFF8A93B0).copy(alpha = 0.3f), shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = secText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF8A93B0)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = onNavigateToCopilot,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE2B96F)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF1A1A2E),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Ottimizza routine con AI",
                            color = Color(0xFF1A1A2E),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        onClick = { onWakeUp(activeSleep.id) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF8A93B0)),
                        border = BorderStroke(1.dp, Color(0xFF3A4060)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = "🌅 Sveglia!",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    } else {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("active_tracker_card"),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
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
                        Box(
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), shape = RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "CONSIGLIATO",
                                color = MaterialTheme.colorScheme.primary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }
                        Text(
                            text = "Previsto: 13:15",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "PROSSIMO SONNO CONSIGLIATO",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "01:42:00",
                            fontSize = 36.sp,
                            fontWeight = FontWeight.Light,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Button(
                        onClick = onNavigateToCopilot,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Ottimizza routine con AI",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardGrid(logs: List<LogEntry>, onAddLogClick: (String) -> Unit) {
    val lastFeed = logs.firstOrNull { it.type == "FEED" }
    val lastDiaper = logs.firstOrNull { it.type == "DIAPER" }

    val nextFeedStr = remember(lastFeed) {
        lastFeed?.timestamp?.let {
            val cal = Calendar.getInstance().apply { timeInMillis = it }
            cal.add(Calendar.HOUR, 3) // next feeding usually in 3 hours
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(cal.time)
        } ?: "15:30"
    }

    val lastDiaperStr = remember(lastDiaper) {
        lastDiaper?.timestamp?.let {
            val diffMs = System.currentTimeMillis() - it
            val hours = diffMs / 3600000
            if (hours <= 0) "Meno di 1h fa" else "${hours}h fa"
        } ?: "2h fa"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Left Card - Feed
        Card(
            modifier = Modifier
                .weight(1f)
                .clickable { onAddLogClick("FEED") }
                .testTag("dashboard_grid_feed"),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(2.8.dp, AccentPappa),
            colors = CardDefaults.cardColors(containerColor = AccentPappa.copy(alpha = 0.32f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(5.dp)
                    .background(Color.White, shape = RoundedCornerShape(20.dp))
                    .border(1.dp, AccentPappa.copy(alpha = 0.15f), shape = RoundedCornerShape(20.dp))
                    .padding(14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🍼", fontSize = 24.sp)
                    Text("Pappa", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text("Prevista: $nextFeedStr", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    
                    // Beautiful thin M3 progress bar
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(100))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(100))
                        )
                    }
                }
            }
        }

        // Right Card - Diaper
        Card(
            modifier = Modifier
                .weight(1f)
                .clickable { onAddLogClick("DIAPER") }
                .testTag("dashboard_grid_diaper"),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(2.8.dp, AccentPannolino),
            colors = CardDefaults.cardColors(containerColor = AccentPannolino.copy(alpha = 0.32f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(5.dp)
                    .background(Color.White, shape = RoundedCornerShape(20.dp))
                    .border(1.dp, AccentPannolino.copy(alpha = 0.15f), shape = RoundedCornerShape(20.dp))
                    .padding(14.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("✨", fontSize = 24.sp)
                    Text("Pannolino", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    Text("Ultimo: $lastDiaperStr", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Analisi visiva OK", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun GenitoriAiInsightCard(profile: BabyProfile?, insight: String, onNavigateToCopilot: () -> Unit) {
    val babyName = profile?.name ?: "Il tuo bambino"
    val primaryColor = MaterialTheme.colorScheme.primary
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("insight_card")
            .clickable { onNavigateToCopilot() },
        shape = RoundedCornerShape(28.dp),
        border = BorderStroke(3.5.dp, MaterialTheme.colorScheme.primary),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp)
                .background(Color.White, shape = RoundedCornerShape(22.dp))
                .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), shape = RoundedCornerShape(22.dp))
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🤖", fontSize = 18.sp)
                    Text(
                        text = "GENITORIAI INSIGHT",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        letterSpacing = 1.sp
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .padding(top = 4.dp)
                            .background(MaterialTheme.colorScheme.primary, shape = CircleShape)
                    )
                    Text(
                        text = insight,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Normal
                    )
                }

                // Dashed border style box
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .drawBehind {
                            // Let's draw a nice dashed border around it
                            val strokeWidth = 1.dp.toPx()
                            val dashPathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                            val stroke = Stroke(
                                width = strokeWidth,
                                pathEffect = dashPathEffect
                            )
                            drawRoundRect(
                                color = primaryColor.copy(alpha = 0.4f),
                                style = stroke,
                                cornerRadius = CornerRadius(16.dp.toPx(), 16.dp.toPx())
                            )
                        }
                        .padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("🔍", fontSize = 11.sp)
                            Text(
                                text = "Analisi del Pianto attiva",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "Pronto ad analizzare se dovesse svegliarsi agitato o emettere suoni insoliti.",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineTappa(time: String, label: String, color: Color) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = time,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Box(
            modifier = Modifier
                .size(24.dp)
                .background(Color.White, shape = CircleShape)
                .border(2.dp, color, shape = CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .background(color, shape = CircleShape)
            )
        }

        Text(
            text = label.split(" ").lastOrNull() ?: label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun RoutineTimeline(
    routineItems: List<RoutineItem>,
    onOptimizeClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("routine_timeline_card"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
                            )
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Oggi consigliamo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Ottimizza",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { onOptimizeClick() }
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            routineItems.forEach { item ->
                val emoji = when {
                    item.type == "FEED" || item.label.contains("poppata", ignoreCase = true) || item.label.contains("biberon", ignoreCase = true) || item.label.contains("allattamento", ignoreCase = true) -> "🤱"
                    item.type == "SLEEP" || item.label.contains("sonno", ignoreCase = true) || item.label.contains("nanna", ignoreCase = true) -> "😴"
                    item.type == "DIAPER" || item.label.contains("pannolino", ignoreCase = true) -> "🧷"
                    item.type == "SOLID" || item.label.contains("pappa", ignoreCase = true) -> "🥄"
                    item.label.contains("gioco", ignoreCase = true) || item.label.contains("play", ignoreCase = true) -> "🧸"
                    item.label.contains("bagnetto", ignoreCase = true) -> "🛁"
                    item.label.contains("merenda", ignoreCase = true) -> "🍪"
                    else -> "✨"
                }

                Card(
                    modifier = Modifier
                        .width(105.dp)
                        .padding(vertical = 4.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(text = emoji, fontSize = 22.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = item.time,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = item.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveActionCard(
    title: String,
    subtitle: String,
    icon: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "CardScale"
    )

    Card(
        modifier = modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            ),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(2.dp, color.copy(alpha = 0.3f)),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(color.copy(alpha = 0.12f), shape = RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(text = icon, fontSize = 22.sp)
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(color.copy(alpha = 0.18f), shape = RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Aggiungi",
                    tint = color,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun QuickActionsGrid2x2(
    onFeedClick: () -> Unit,
    onSleepClick: () -> Unit,
    onDiaperClick: () -> Unit,
    onSolidClick: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InteractiveActionCard(
                title = "Allattamento",
                subtitle = "Registra Pappa",
                icon = "🍼",
                color = AccentPappa,
                onClick = onFeedClick,
                modifier = Modifier.weight(1f).testTag("quick_feed")
            )
            InteractiveActionCard(
                title = "Nanna",
                subtitle = "Registra Sonno",
                icon = "😴",
                color = AccentNanna,
                onClick = onSleepClick,
                modifier = Modifier.weight(1f).testTag("quick_sleep")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            InteractiveActionCard(
                title = "Pannolino",
                subtitle = "Igiene & Cambio",
                icon = "🧷",
                color = AccentPannolino,
                onClick = onDiaperClick,
                modifier = Modifier.weight(1f).testTag("quick_diaper")
            )
            InteractiveActionCard(
                title = "Pappa Solida",
                subtitle = "Cibi & Merende",
                icon = "🥣",
                color = Color(0xFFFFB74D),
                onClick = onSolidClick,
                modifier = Modifier.weight(1f).testTag("quick_solid")
            )
        }
    }
}

@Composable
fun ProgressSummaryCard(profile: BabyProfile?, logs: List<LogEntry>) {
    val todayCal = Calendar.getInstance()
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayDayOfYear = todayCal.get(Calendar.DAY_OF_YEAR)

    val logsToday = logs.filter { log ->
        val logCal = Calendar.getInstance().apply { timeInMillis = log.timestamp }
        logCal.get(Calendar.YEAR) == todayYear && logCal.get(Calendar.DAY_OF_YEAR) == todayDayOfYear
    }

    val ageInMonths = profile?.let { com.example.data.completedAgeMonths(it.birthDateTimestamp) } ?: 0

    val targetFeeds = if (ageInMonths < 6) 6 else if (ageInMonths < 12) 5 else 4
    val targetSleepHours = if (ageInMonths < 6) 16f else if (ageInMonths < 12) 14f else 12f
    val targetSleepMins = (targetSleepHours * 60).toInt()
    val targetDiapers = 6

    val todayFeeds = logsToday.filter { it.type == "FEED" }.size
    val todaySleepMins = logsToday.filter { it.type == "SLEEP" }.sumOf { it.durationMins }
    val todaySleepHours = String.format(Locale.US, "%.1f", todaySleepMins / 60.0)
    val todayDiapers = logsToday.filter { it.type == "DIAPER" }.size
    val todaySolids = logsToday.filter { it.type == "SOLID" }.size

    val feedProgress = (todayFeeds.toFloat() / targetFeeds).coerceAtMost(1.0f)
    val sleepProgress = (todaySleepMins.toFloat() / targetSleepMins).coerceAtMost(1.0f)
    val diaperProgress = (todayDiapers.toFloat() / targetDiapers).coerceAtMost(1.0f)

    val solidProgress = if (ageInMonths >= 6) {
        val targetSolids = if (ageInMonths >= 12) 3 else 2
        (todaySolids.toFloat() / targetSolids).coerceAtMost(1.0f)
    } else {
        0.0f
    }

    val totalProgress = if (ageInMonths >= 6) {
        ((feedProgress + sleepProgress + diaperProgress + solidProgress) / 4f * 100).toInt()
    } else {
        ((feedProgress + sleepProgress + diaperProgress) / 3f * 100).toInt()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("progress_summary_card"),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(3.5.dp, MaterialTheme.colorScheme.primary),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(6.dp)
                .background(Color.White, shape = RoundedCornerShape(18.dp))
                .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), shape = RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1.3f)
                ) {
                    Text(
                        text = "Il tuo riepilogo di oggi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(AccentPappa.copy(alpha = 0.2f), shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🍼", fontSize = 12.sp)
                            }
                            Text(
                                text = "$todayFeeds / $targetFeeds Poppate",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(AccentNanna.copy(alpha = 0.2f), shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("😴", fontSize = 12.sp)
                            }
                            Text(
                                text = "${todaySleepHours}h / ${targetSleepHours.toInt()}h Sonno",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .background(AccentPannolino.copy(alpha = 0.2f), shape = CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🧷", fontSize = 12.sp)
                            }
                            Text(
                                text = "$todayDiapers / $targetDiapers Cambi",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        if (todaySolids > 0 || ageInMonths >= 6) {
                            val targetSolids = if (ageInMonths >= 12) 3 else 2
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f), shape = CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("🥣", fontSize = 12.sp)
                              …15398 tokens truncated…axWidth()
                .padding(top = 8.dp)
                .testTag("analyze_diaper_button"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Default.Opacity, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Analizza Pannolino con l'AI")
        }
    }
}

@Composable
fun RoutineAnalysisInputView(
    onAnalyze: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Analizza pattern sonno/alimentazione", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "L'AI incrocerà le registrazioni degli ultimi 7 giorni salvate nel database locale per generare una routine circadianica ottimale, calcolando finestre di sonno e pappa.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp
        )

        Button(
            onClick = onAnalyze,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("optimize_routine_button"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Genera Routine Circadiana Ottimale")
        }
    }
}

@Composable
fun DevelopAnalysisInputView(
    onAnalyze: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedImageBase64 by remember { mutableStateOf<String?>(null) }
    var selectedPhotoName by remember { mutableStateOf("Nessuna foto selezionata") }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            try {
                val inputStream: InputStream? = context.contentResolver.openInputStream(it)
                val bitmap = BitmapFactory.decodeStream(inputStream)
                val baos = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, baos)
                val bytes = baos.toByteArray()
                selectedImageBase64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                selectedPhotoName = "Galleria: ${it.lastPathSegment ?: "immagine"}"
            } catch (e: Exception) {
                selectedPhotoName = "Errore caricamento"
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Verifica Postura e cute con benchmark OMS", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "Fai una foto al tuo bambino in un momento di gioco o sdraiato sulla pancia (Tummy Time). L'AI analizzerà la postura, simmetria del collo, cute e turgore muscolare per rilevare ritardi.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { galleryLauncher.launch("image/*") },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Galleria", fontSize = 12.sp)
            }

            Button(
                onClick = {
                    selectedImageBase64 = "MOCK_BASE64_DEVELOP_OK"
                    selectedPhotoName = "Preset: Foto Neonato Tummy Time"
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant, contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Usa Preset", fontSize = 12.sp)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), shape = RoundedCornerShape(12.dp))
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (selectedImageBase64 != null) Icons.Default.CheckCircle else Icons.Default.Info,
                    contentDescription = null,
                    tint = if (selectedImageBase64 != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(selectedPhotoName, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }

        Button(
            onClick = {
                val b64 = selectedImageBase64 ?: "MOCK_BASE64_DEVELOP_OK"
                onAnalyze(b64)
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("analyze_develop_button"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Default.CheckCircleOutline, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Analizza Sviluppo con l'AI")
        }
    }
}

@Composable
fun AskAiInputView(
    onAnalyze: (String) -> Unit
) {
    var question by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Fai una domanda all'Assistente", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "Chiedi consiglio su svezzamento, sonno, pianto o qualsiasi dubbio di accudimento. L'AI risponderà in modo personalizzato ed empatico.",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 18.sp
        )

        OutlinedTextField(
            value = question,
            onValueChange = { question = it },
            label = { Text("La tua domanda") },
            placeholder = { Text("es. Come gestire i risvegli notturni a 4 mesi?") },
            modifier = Modifier.fillMaxWidth().testTag("ask_ai_input_field"),
            maxLines = 4
        )

        Button(
            onClick = {
                if (question.isNotBlank()) {
                    onAnalyze(question)
                }
            },
            enabled = question.isNotBlank(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("ask_ai_submit_button"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Chiedi all'AI")
        }
    }
}

// ------------------- RESULT VIEW -------------------
@Composable
fun AiResultView(
    result: GenitoriAiResult,
    onBack: () -> Unit
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        // Result summary card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_result_card"),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Risponso dell'AI", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Box(
                        modifier = Modifier
                            .background(
                                when (result.confidenza.lowercase()) {
                                    "alta" -> Color(0xFF4CAF50).copy(alpha = 0.15f)
                                    "media" -> Color(0xFFFF9800).copy(alpha = 0.15f)
                                    else -> Color(0xFFF44336).copy(alpha = 0.15f)
                                },
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Confidenza ${result.confidenza.uppercase()}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = when (result.confidenza.lowercase()) {
                                "alta" -> Color(0xFF388E3C)
                                "media" -> Color(0xFFF57C00)
                                else -> Color(0xFFD32F2F)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = result.analisi,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Warnings / alerts if present
        if (result.alert != null) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f))
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Allerta Pediatrica",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text("Segnalazione Attenzione", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error, fontSize = 14.sp)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(result.alert, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        // Recommendations List
        Text("Raccomandazioni Immediate", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))

        result.raccomandazioni.forEach { rec ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(18.dp)
                        .padding(top = 2.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = rec,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Share preview
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.2f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Asset Condivisibile Social", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.secondary)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "\"${result.condivisibile}\"",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = { /* Copy / Mock Share */ },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Condividi", fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Chiudi Risultati")
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

// ==========================================
// 4. ABBONAMENTO & CONDIVISIONE TAB
// ==========================================
@Composable
fun PremiumTab(
    logs: List<LogEntry>,
    profile: BabyProfile?
) {
    var hasSimulatedUpgrade by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Upper card: Premium status
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("premium_status_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (hasSimulatedUpgrade) Color(0xFFE8F5E9) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
            )
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Profilo Utente",
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Box(
                        modifier = Modifier
                            .background(
                                if (hasSimulatedUpgrade) Color(0xFF4CAF50) else MaterialTheme.colorScheme.primary,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "PROTOTIPO",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Black,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = profile?.name ?: "Profilo da configurare",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
                Text(
                    text = "Le funzioni Premium e AI non sono attive in questa build.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Share Routine Social Card Generator (Vedi PM & Growth Marketer)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("social_share_card"),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Generatore Card Social 👥",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    "Crea una magnifica card riassuntiva dei successi quotidiani di nanna e pappa da mostrare nei gruppi WhatsApp di neo-mamme o su TikTok!",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp,
                    modifier = Modifier.padding(vertical = 6.dp)
                )

                // The actual "wow" asset preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF8E8CD8),
                                    Color(0xFF1E88E5)
                                )
                            )
                        )
                        .padding(16.dp)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "Anteprima grafica della routine",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            "Esempio grafico: i dati della routine verranno ricavati solo dalle registrazioni reali.",
                            color = Color.White,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            "Anteprima non basata su dati del bambino.",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { /* Simulated copy/social share */ },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Condividi Routine")
                    }
                }
            }
        }

        // Pricing Models (Freemium Paywall - PM Francesco T. Guideline)
        if (!hasSimulatedUpgrade) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pricing_card"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Sblocca il Copilota Premium 👑",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Funzionalità opzionali future, non ancora acquistabili.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 12.dp)
                    )

                    // Benefits checklist
                    val benefits = listOf(
                        "Analisi pianti illimitata (Fame, Sonno, Coliche)",
                        "Analisi feci e cute illimitata tramite Vision",
                        "Prediction engine predittivo circadiano ad hoc",
                        "Salvataggio storico infinito dei parametri"
                    )

                    benefits.forEach { b ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 3.dp)
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(b, fontSize = 12.sp)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Purchase Options
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1.0f)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                                
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("Abbonamento", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Prezzo da definire", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                            Text("Cancella quando vuoi", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        Column(
                            modifier = Modifier
                                .weight(1.0f)
                                .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp))
                                
                                .padding(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .background(MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(4.dp))
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Text("VANTAGGIOSO", fontSize = 8.sp, color = Color.White, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text("Lifetime", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text("Prezzo da definire", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                            Text("Pagamento Unico", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

// ==========================================
// 5. HELPER DIALOGS (QUICK ADDS & PROFILE)
// ==========================================
@Composable
fun QuickFeedDialog(
    onDismiss: () -> Unit,
    onSave: (feedType: String, ml: Int, mins: Int, notes: String) -> Unit
) {
    var feedType by remember { mutableStateOf("BOTTLE") } // "BREAST" or "BOTTLE"
    var mlAmount by remember { mutableStateOf(120f) }
    var durationMins by remember { mutableStateOf(15f) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Registra Poppata 🍼",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                // Selector for feedType
                Text("Tipo di Allattamento", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("BREAST" to "🤱 Al Seno", "BOTTLE" to "🍼 Biberon").forEach { pair ->
                        val selected = feedType == pair.first
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { feedType = pair.first }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                pair.second,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (feedType == "BREAST") {
                    // Breast feed: show duration
                    Text("Durata poppata: ${durationMins.toInt()} minuti", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Slider(
                        value = durationMins,
                        onValueChange = { durationMins = it },
                        valueRange = 1f..60f,
                        steps = 58
                    )
                } else {
                    // Bottle feed: show ml
                    Text("Quantità di latte: ${mlAmount.toInt()} ml", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Slider(
                        value = mlAmount,
                        onValueChange = { mlAmount = it },
                        valueRange = 20f..300f,
                        steps = 28
                    )
                    
                    // Quick selection chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(60, 90, 120, 150, 180, 210, 240).forEach { amount ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(
                                        if (mlAmount.toInt() == amount) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .clickable { mlAmount = amount.toFloat() }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${amount}ml",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (mlAmount.toInt() == amount) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note o reazione") },
                    placeholder = { Text("es. bevuto molto volentieri") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        feedType,
                        if (feedType == "BOTTLE") mlAmount.toInt() else 0,
                        if (feedType == "BREAST") durationMins.toInt() else 0,
                        notes
                    )
                },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Salva")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}

@Composable
fun QuickSleepDialog(
    activeSleep: LogEntry?,
    onDismiss: () -> Unit,
    onStartSleep: (String) -> Unit,
    onStopSleep: () -> Unit,
    onSavePastSleep: (Int, String) -> Unit
) {
    var isRetroactiveMode by remember { mutableStateOf(false) }
    var durationMins by remember { mutableStateOf(60f) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (activeSleep != null) "Nanna in Corso 😴" else "Registra Sonno 💤",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (activeSleep != null) {
                    // Sleep is currently active!
                    val elapsedMs = System.currentTimeMillis() - activeSleep.timestamp
                    val elapsedHours = elapsedMs / 3600000L
                    val elapsedMins = (elapsedMs % 3600000L) / 60000L
                    
                    val calendar = Calendar.getInstance().apply { timeInMillis = activeSleep.timestamp }
                    val hour = String.format("%02d", calendar.get(Calendar.HOUR_OF_DAY))
                    val minute = String.format("%02d", calendar.get(Calendar.MINUTE))

                    Card(
                        colors = CardDefaults.cardColors(containerColor = AccentNanna.copy(alpha = 0.15f)),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "😴 Il tuo bimbo sta dormendo",
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            )
                            Text(
                                "Nanna iniziata alle $hour:$minute",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Tempo trascorso:",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${elapsedHours}h ${elapsedMins}m",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black,
                                color = AccentNanna
                            )
                        }
                    }
                    Text(
                        "Premi 'Sveglia' al risveglio per salvare automaticamente la durata della nanna.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                } else {
                    // No active sleep. Allow starting a dynamic session OR logging a past one.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (!isRetroactiveMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { isRetroactiveMode = false }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "⏱️ Avvia Ora",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (!isRetroactiveMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (isRetroactiveMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { isRetroactiveMode = true }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "📝 Sonno Passato",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isRetroactiveMode) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (isRetroactiveMode) {
                        Text("Durata nanna: ${durationMins.toInt()} minuti", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Slider(
                            value = durationMins,
                            onValueChange = { durationMins = it },
                            valueRange = 10f..480f,
                            steps = 46
                        )
                        
                        // Quick selection chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(30, 45, 60, 90, 120, 180).forEach { amount ->
                                val h = amount / 60
                                val m = amount % 60
                                val label = if (h > 0) "${h}h${if (m>0) "${m}m" else ""}" else "${m}m"
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .background(
                                            if (durationMins.toInt() == amount) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable { durationMins = amount.toFloat() }
                                        .padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        label,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (durationMins.toInt() == amount) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "Avvia un timer in tempo reale quando il bambino si addormenta. Potrai registrarne la sveglia successivamente dalla Home.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Note o Qualità sonno") },
                        placeholder = { Text("es. addormentato facilmente") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            if (activeSleep != null) {
                Button(
                    onClick = onStopSleep,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentNannaDark),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Sveglia! 🌅", color = Color.White)
                }
            } else {
                Button(
                    onClick = {
                        if (isRetroactiveMode) {
                            onSavePastSleep(durationMins.toInt(), notes)
                        } else {
                            onStartSleep(notes)
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (isRetroactiveMode) "Salva" else "Avvia Nanna ⏱️")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}

@Composable
fun QuickDiaperDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var status by remember { mutableStateOf("BOTH") }
    var color by remember { mutableStateOf("Giallo senape") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registra Pannolino 👶") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Stato del Pannolino", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("DRY" to "Asciutto", "WET" to "Pipì", "DIRTY" to "Cacca", "BOTH" to "Entrambi").forEach { pair ->
                        val selected = status == pair.first
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { status = pair.first }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                pair.second,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text("Colore Feci", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                val colorsList = listOf("Giallo senape", "Verde scuro", "Marrone", "Biancastro/Grigio", "Con tracce rosse")
                var expandedColorDropdown by remember { mutableStateOf(false) }

                Box {
                    OutlinedButton(
                        onClick = { expandedColorDropdown = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(color)
                    }
                    DropdownMenu(
                        expanded = expandedColorDropdown,
                        onDismissRequest = { expandedColorDropdown = false }
                    ) {
                        colorsList.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c) },
                                onClick = {
                                    color = c
                                    expandedColorDropdown = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note o Consistenza") },
                    placeholder = { Text("es. liquida, compatta, irritazioni culetto") }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(status, color, notes) }) {
                Text("Salva")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}

@Composable
fun QuickSolidDialog(
    onDismiss: () -> Unit,
    onSave: (pappaType: String, ml: Int, notes: String) -> Unit
) {
    var pappaType by remember { mutableStateOf("PUREE") } // "PUREE", "PIECES", "MERENDA", "OTHER"
    var quantityMl by remember { mutableStateOf(100f) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                "Registra Pappa Solida 🥣",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Tipo di Pasto", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("PUREE" to "🥄 Purea", "PIECES" to "🍎 Pezzi", "MERENDA" to "🍪 Merenda", "OTHER" to "📝 Altro").forEach { pair ->
                        val selected = pappaType == pair.first
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { pappaType = pair.first }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                pair.second,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text("Quantità stimata: ${quantityMl.toInt()} ml / g", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Slider(
                    value = quantityMl,
                    onValueChange = { quantityMl = it },
                    valueRange = 20f..400f,
                    steps = 19
                )

                // Quick selection chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(50, 100, 150, 200, 250, 300).forEach { amount ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (quantityMl.toInt() == amount) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { quantityMl = amount.toFloat() }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${amount}g",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (quantityMl.toInt() == amount) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note o ingredienti") },
                    placeholder = { Text("es. pappa con zucca e parmigiano") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(pappaType, quantityMl.toInt(), notes) },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Salva")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}

@Composable
fun EditProfileDialog(
    profile: BabyProfile?,
    onDismiss: () -> Unit,
    onSave: (String, Long, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(profile?.name ?: "Noah") }
    var feedingType by remember { mutableStateOf(profile?.feedingType ?: "MIXED") }
    var isMale by remember { mutableStateOf(profile?.isMale ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profilo Bambino 🍼") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nome Bambino") }
                )

                Text("Tipo Alimentazione", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("BREAST" to "Seno", "FORMULA" to "Formula", "SOLIDS" to "Solidi", "MIXED" to "Misto").forEach { pair ->
                        val selected = feedingType == pair.first
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { feedingType = pair.first }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                pair.second,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Text("Sesso", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Maschietto
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (isMale) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { isMale = true }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Maschietto 👦",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isMale) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Femminuccia
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (!isMale) Color(0xFFFF4081) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { isMale = false }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Femminuccia 👧",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isMale) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val currentMs = profile?.birthDateTimestamp ?: (System.currentTimeMillis() - 120L * 24 * 3600 * 1000)
                onSave(name, currentMs, feedingType, isMale)
            }) {
                Text("Salva")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}

@Composable
fun LogDetailsDialog(
    log: LogEntry,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = when (log.type) {
                    "FEED" -> "Dettaglio Pappa 🍼"
                    "SLEEP" -> "Dettaglio Nanna 💤"
                    else -> "Dettaglio Pannolino 👶"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val dateStr = remember(log.timestamp) {
                    SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(log.timestamp))
                }
                Text("Registrato: $dateStr", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                when (log.type) {
                    "FEED" -> {
                        Text("Quantità: ${log.quantityMl} ml", fontWeight = FontWeight.Bold)
                    }
                    "SLEEP" -> {
                        Text("Durata: ${log.durationMins} minuti", fontWeight = FontWeight.Bold)
                    }
                    "DIAPER" -> {
                        Text("Stato: ${formatDiaperStatus(log.diaperStatus)}", fontWeight = FontWeight.Bold)
                        if (log.diaperColor.isNotEmpty()) {
                            Text("Colore feci: ${log.diaperColor}")
                        }
                    }
                }

                if (log.diaperNotes.isNotEmpty()) {
                    Text("Note inserite:", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    Text(log.diaperNotes, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (log.isAiAnalyzed) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text("Analisi Medica AI:", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(log.aiAnalysisText, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Confidenza dell'analisi: ${log.aiConfidence.uppercase()}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Chiudi")
            }
        }
    )
}

// ------------------- FORMATTERS -------------------
private fun calculateAgeString(birthTimestamp: Long): String {
    val months = com.example.data.completedAgeMonths(birthTimestamp)
    return when {
        months <= 0 -> "Neonato (0 mesi)"
        months == 1 -> "1 mese"
        else -> "$months mesi"
    }
}

private fun getZodiacSign(birthTimestamp: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = birthTimestamp }
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val month = cal.get(Calendar.MONTH) // 0-indexed (Jan is 0)
    
    return when (month) {
        0 -> if (day < 20) "♑ Capricorno" else "♒ Acquario"
        1 -> if (day < 19) "♒ Acquario" else "♓ Pesci"
        2 -> if (day < 21) "♓ Pesci" else "♈ Ariete"
        3 -> if (day < 20) "♈ Ariete" else "♉ Toro"
        4 -> if (day < 21) "♉ Toro" else "♊ Gemelli"
        5 -> if (day < 21) "♊ Gemelli" else "♋ Cancro"
        6 -> if (day < 23) "♋ Cancro" else "♌ Leone"
        7 -> if (day < 23) "♌ Leone" else "♍ Vergine"
        8 -> if (day < 23) "♍ Vergine" else "♎ Bilancia"
        9 -> if (day < 23) "♎ Bilancia" else "♏ Scorpione"
        10 -> if (day < 22) "♏ Scorpione" else "♐ Sagittario"
        11 -> if (day < 22) "♐ Sagittario" else "♑ Capricorno"
        else -> "✨ Bimbo"
    }
}

private fun formatFeedingType(type: String): String {
    return when (type) {
        "BREAST" -> "Seno esclusivo"
        "FORMULA" -> "Formula artificiale"
        "SOLIDS" -> "Solidi avviati"
        "MIXED" -> "Misto (Seno+Formula)"
        else -> "Misto"
    }
}

private fun formatDiaperStatus(status: String): String {
    return when (status) {
        "DRY" -> "Solo cambio asciutto"
        "WET" -> "Pipì"
        "DIRTY" -> "Feci"
        "BOTH" -> "Pipì + Feci"
        else -> "Cambio"
    }
}
