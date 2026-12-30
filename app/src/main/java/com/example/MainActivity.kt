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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.res.stringResource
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
import com.example.data.DiaryLogEdit
import com.example.data.DiaryLogSaveResult
import com.example.data.canEditDiaryLog
import com.example.data.sameDiarySnapshot
import com.example.data.BabyProfile
import com.example.data.GenitoriAiResult
import com.example.data.GeminiClient
import com.example.data.LogEntry
import com.example.data.RoutineItem
import com.example.data.manualRoutineTypes
import com.example.data.validManualRoutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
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
import com.example.ui.AiUnavailableNotice
import com.example.viewmodel.AiUiState
import com.example.viewmodel.BabyViewModel
import com.example.viewmodel.ProfileLoadState
import com.example.viewmodel.DiaryLoadState
import com.example.viewmodel.SleepWriteNotice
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

    val profileLoadState by viewModel.profileLoadState.collectAsStateWithLifecycle()
    val babyProfile = (profileLoadState as? ProfileLoadState.Ready)?.profile
    if (profileLoadState !is ProfileLoadState.Ready) {
        Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                if (profileLoadState == ProfileLoadState.Loading) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.profile_loading), Modifier.padding(top = 12.dp))
                } else {
                    Text(stringResource(R.string.profile_load_failed))
                    Button(
                        onClick = viewModel::retryProfileLoad,
                        modifier = Modifier.testTag("profile_retry_button")
                    ) {
                        Text(stringResource(R.string.profile_retry))
                    }
                }
            }
        }
        return
    }
    val diaryLoadState by viewModel.diaryLoadState.collectAsStateWithLifecycle()
    val diaryReady = diaryLoadState is DiaryLoadState.Ready
    val logEntries = (diaryLoadState as? DiaryLoadState.Ready)?.entries.orEmpty()
    val routineItems by viewModel.routineItems.collectAsStateWithLifecycle()
    val aiState by viewModel.aiState.collectAsStateWithLifecycle()

    val dailyAdvice by viewModel.dailyAdvice.collectAsStateWithLifecycle()
    val patternInsight by viewModel.patternInsight.collectAsStateWithLifecycle()

    val milestones by viewModel.milestones.collectAsStateWithLifecycle()
    val milestoneWriteState by viewModel.milestoneWriteState.collectAsStateWithLifecycle()
    val growthRecords by viewModel.growthRecords.collectAsStateWithLifecycle()
    val photoEntries by viewModel.photoEntries.collectAsStateWithLifecycle()

    // Hoisted state to control selected tool in CopilotaTab
    var selectedToolInCopilota by remember { mutableStateOf<String?>(null) }

    // Dialog flags
    var showAddLogDialog by remember { mutableStateOf<String?>(null) } // "FEED", "SLEEP", "DIAPER", "PROFILE"
    var selectedLogForDetails by remember { mutableStateOf<LogEntry?>(null) }
    var showAiChatSheet by remember { mutableStateOf(false) }
    LaunchedEffect(diaryReady) {
        if (!diaryReady) {
            // Do not reopen an editor against an unconfirmed read after retry.
            if (showAddLogDialog != "PROFILE") showAddLogDialog = null
            selectedLogForDetails = null
        }
    }
    val sleepWriteNotice by viewModel.sleepWriteNotice.collectAsStateWithLifecycle()
    val sleepNoticeContext = LocalContext.current
    LaunchedEffect(sleepWriteNotice) {
        // Announce the notice without clearing it: the Register owns the
        // explicit review acknowledgement, even after rotation.
        sleepWriteNotice?.let { notice ->
            Toast.makeText(sleepNoticeContext, notice.message, Toast.LENGTH_LONG).show()
        }
    }

    if (babyProfile == null) {
        val saving by viewModel.onboardingSaving.collectAsStateWithLifecycle()
        val saveError by viewModel.onboardingError.collectAsStateWithLifecycle()
        com.example.ui.OnboardingScreen(
            saving = saving,
            saveError = saveError,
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
                    if (GeminiClient.enabled) {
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
                    icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null) },
                    label = { Text(if (GeminiClient.enabled) "Copilota AI" else stringResource(R.string.ai_unavailable_tab)) },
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
                                diaryState = diaryLoadState,
                                routineItems = routineItems,
                                dailyAdvice = dailyAdvice,
                                patternInsight = patternInsight,
                                milestones = milestones,
                                growthRecords = growthRecords,
                                photoEntries = photoEntries,
                                onAddLogClick = { showAddLogDialog = it },
                                onNavigateToCopilot = { tool ->
                                    if (GeminiClient.enabled) {
                                        selectedToolInCopilota = tool
                                        currentTab = HomeTab.COPILOTA
                                    }
                                },
                                onNavigateToSubScreen = { currentSubScreen = it },
                                onAskQuestionClick = { if (GeminiClient.enabled) showAiChatSheet = true },
                                viewModel = viewModel
                            )
                            SubScreen.GROWTH -> com.example.ui.GrowthScreen(
                                profile = babyProfile,
                                records = growthRecords,
                                onBackClick = { currentSubScreen = SubScreen.NONE },
                                onAddRecord = { ts, w, h, head, note -> viewModel.addGrowthRecord(ts, w, h, head, note) },
                                onDeleteRecord = viewModel::deleteGrowthRecord
                            )
                            SubScreen.MILESTONES -> com.example.ui.MilestoneTimelineScreen(
                                milestones = milestones,
                                onBackClick = { currentSubScreen = SubScreen.NONE },
                                onAddMilestone = { t, d, c, ts, p, isSugg -> viewModel.addMilestone(t, d, c, ts, p, null, null, isSugg) },
                                onDeleteMilestone = { viewModel.deleteMilestone(it) },
                                onUpdateMilestone = { expected, edited -> viewModel.updateMilestone(expected, edited) },
                                writeState = milestoneWriteState,
                                onAcknowledgeWrite = viewModel::acknowledgeMilestoneWrite
                            )
                            SubScreen.PHOTO_BOOK -> com.example.ui.PhotoBookScreen(
                                photos = photoEntries,
                                onBackClick = { currentSubScreen = SubScreen.NONE },
                                onAddPhoto = { uri, c, t -> viewModel.importPhoto(uri, c, t) },
                                onDeletePhoto = { viewModel.deletePhotoEntry(it) }
                            )
                            SubScreen.SETTINGS -> com.example.ui.SettingsScreen(
                                profile = babyProfile,
                                onBackClick = { currentSubScreen = SubScreen.NONE },
                                onUpdateProfile = viewModel::saveExistingProfile
                            )
                        }
                    }
                    HomeTab.REGISTRO -> if (!diaryReady) {
                        DiaryReadStatus(diaryLoadState, viewModel::retryDiaryLoad)
                    } else RegistroTab(
                        logs = logEntries,
                        onLogClick = { selectedLogForDetails = it },
                        onDeleteLog = viewModel::deleteExistingLog,
                        onClearAll = viewModel::clearExistingLogs,
                        sleepWriteNotice = sleepWriteNotice,
                        onSleepWriteReviewed = viewModel::acknowledgeSleepWriteNotice
                    )
                    HomeTab.COPILOTA -> CopilotaTab(
                        viewModel = viewModel,
                        aiState = aiState,
                        selectedTool = selectedToolInCopilota,
                        onSelectedToolChange = { selectedToolInCopilota = it },
                        onResetState = { viewModel.resetAiState() }
                    )
                    HomeTab.ABBONAMENTO -> PremiumTab(profile = babyProfile)
                }
            }

            // Dialogs
            val activeSleep = logEntries.currentSleepTimer()
            when (if (diaryReady || showAddLogDialog == "PROFILE") showAddLogDialog else null) {
                "FEED" -> QuickFeedDialog(
                    onDismiss = { showAddLogDialog = null },
                    onSave = viewModel::persistQuickFeed,
                    unresolvedNotice = sleepWriteNotice?.message,
                    onReviewHistory = {
                        showAddLogDialog = null
                        currentTab = HomeTab.REGISTRO
                        currentSubScreen = SubScreen.NONE
                    }
                )
                "SLEEP" -> QuickSleepDialog(
                    activeSleep = activeSleep,
                    onDismiss = { showAddLogDialog = null },
                    onStartSleep = viewModel::persistSleepStart,
                    onStopSleep = viewModel::persistSleepStop,
                    onSavePastSleep = viewModel::persistManualSleep,
                    unresolvedNotice = sleepWriteNotice?.message,
                    onReviewHistory = {
                        showAddLogDialog = null
                        currentTab = HomeTab.REGISTRO
                        currentSubScreen = SubScreen.NONE
                    }
                )
                "DIAPER" -> QuickDiaperDialog(
                    onDismiss = { showAddLogDialog = null },
                    onSave = viewModel::persistQuickDiaper,
                    unresolvedNotice = sleepWriteNotice?.message,
                    onReviewHistory = {
                        showAddLogDialog = null
                        currentTab = HomeTab.REGISTRO
                        currentSubScreen = SubScreen.NONE
                    }
                )
                "SOLID" -> QuickSolidDialog(
                    onDismiss = { showAddLogDialog = null },
                    onSave = viewModel::persistQuickSolid,
                    unresolvedNotice = sleepWriteNotice?.message,
                    onReviewHistory = {
                        showAddLogDialog = null
                        currentTab = HomeTab.REGISTRO
                        currentSubScreen = SubScreen.NONE
                    }
                )
                "PROFILE" -> EditProfileDialog(
                    profile = babyProfile,
                    onDismiss = { showAddLogDialog = null },
                    onSave = viewModel::saveExistingProfile
                )
            }

            if (diaryReady && selectedLogForDetails != null) {
                LogDetailsDialog(
                    log = selectedLogForDetails!!,
                    onDismiss = { selectedLogForDetails = null },
                    onSave = viewModel::saveExistingLog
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

@Composable
internal fun DiaryReadStatus(
    state: DiaryLoadState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier.fillMaxSize()
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            if (state == DiaryLoadState.Loading) {
                CircularProgressIndicator()
                Text(stringResource(R.string.diary_loading), Modifier.padding(top = 12.dp))
            } else if (state == DiaryLoadState.Failed) {
                Text(stringResource(R.string.diary_load_failed), modifier = Modifier.testTag("diary_read_failed"))
                Button(onClick = onRetry, modifier = Modifier.testTag("diary_retry_button")) {
                    Text(stringResource(R.string.profile_retry))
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
    onWakeUp: suspend (Long) -> Boolean,
    unresolvedNotice: String? = null
) {
    val activeSleep = logs.currentSleepTimer()
    var wakeBusy by remember(activeSleep?.id) { mutableStateOf(false) }
    var wakeFailure by remember(activeSleep?.id) { mutableStateOf<String?>(null) }
    val wakeScope = rememberCoroutineScope()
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

    val startTimeStr = remember(activeSleep) {
        activeSleep?.timestamp?.let { formatter.format(Date(it)) }.orEmpty()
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
                                    text = stringResource(R.string.sleep_timer_active),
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

                    if (GeminiClient.enabled) {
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

                    }

                    (unresolvedNotice ?: wakeFailure)?.let { Text(it, color = Color.White, fontSize = 12.sp) }
                    OutlinedButton(
                        onClick = {
                            if (!wakeBusy && wakeFailure == null && unresolvedNotice == null) {
                                wakeBusy = true
                                wakeScope.launch {
                                    try {
                                        if (!onWakeUp(activeSleep.id)) {
                                            wakeFailure = "Timer cambiato o salvataggio già in corso. Verifica lo storico prima di riprovare."
                                            wakeBusy = false
                                        }
                                        // A confirmed stop stays disabled until Room publishes the new snapshot.
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        wakeFailure = "Sveglia non confermata. Verifica lo storico prima di riprovare."
                                        wakeBusy = false
                                    }
                                }
                            }
                        },
                        enabled = !wakeBusy && wakeFailure == null && unresolvedNotice == null,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF8A93B0)),
                        border = BorderStroke(1.dp, Color(0xFF3A4060)),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = if (wakeBusy) "Salvataggio…" else "🌅 Sveglia!",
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
                    Text(
                        text = stringResource(R.string.sleep_timer_inactive),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.sleep_timer_manual_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                    Text(stringResource(R.string.manual_record_label), fontSize = 10.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
fun GenitoriAiInsightCard(profile: BabyProfile?, insight: String, onNavigateToCopilot: () -> Unit) {
    if (!GeminiClient.enabled) return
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
                                text = "Osservazioni del diario",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = "Le osservazioni registrate non sono diagnosi o valutazioni pediatriche.",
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
    onOptimizeClick: () -> Unit,
    onSave: suspend (RoutineItem?, String, String, String) -> Boolean,
    onDelete: suspend (RoutineItem) -> Boolean
) {
    var editorOpen by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<RoutineItem?>(null) }
    if (editorOpen) ManualRoutineDialog(selected, onSave, onDelete, { editorOpen = false })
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
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Routine di oggi",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.weight(1f))
            if (GeminiClient.enabled) {
                Text(
                    text = "Ottimizza",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable { onOptimizeClick() }
                )
            }
        }

        Text("Orari indicativi, da adattare alla giornata. Non sono prescrizioni.",
            style = MaterialTheme.typography.bodySmall)
        TextButton(onClick = { selected = null; editorOpen = true },
            modifier = Modifier.testTag("routine_add")) { Text("Aggiungi orario") }
        if (routineItems.isEmpty()) Text("Nessun orario registrato.")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            routineItems.forEach { item ->
                val emoji = when {
                    item.type == "FEED" -> "🤱"
                    item.type == "SLEEP" -> "😴"
                    item.type == "DIAPER" -> "🧷"
                    item.type == "SOLID" -> "🥄"
                    item.type == "OTHER" -> "✨"
                    item.label.contains("poppata", ignoreCase = true) || item.label.contains("biberon", ignoreCase = true) || item.label.contains("allattamento", ignoreCase = true) -> "🤱"
                    item.label.contains("sonno", ignoreCase = true) || item.label.contains("nanna", ignoreCase = true) -> "😴"
                    item.label.contains("pannolino", ignoreCase = true) -> "🧷"
                    item.label.contains("pappa", ignoreCase = true) -> "🥄"
                    item.label.contains("gioco", ignoreCase = true) || item.label.contains("play", ignoreCase = true) -> "🧸"
                    item.label.contains("bagnetto", ignoreCase = true) -> "🛁"
                    item.label.contains("merenda", ignoreCase = true) -> "🍪"
                    else -> "✨"
                }

                Card(
                    modifier = Modifier
                        .width(105.dp)
                        .padding(vertical = 4.dp)
                        .clickable { selected = item; editorOpen = true }
                        .testTag("routine_edit_${item.id}"),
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
        RoutineShareAction(routineItems)
    }
}

@Composable
internal fun RoutineShareAction(routineItems: List<RoutineItem>, onShare: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    var preview by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    TextButton(
        enabled = routineItems.isNotEmpty(),
        modifier = Modifier.testTag("routine_share_request"),
        onClick = {
            if (routineItems.isNotEmpty()) {
                failed = false
                preview = buildString {
                    appendLine("Routine di oggi")
                    appendLine("Orari indicativi, da adattare alla giornata. Non sono prescrizioni.")
                    routineItems.forEach { appendLine("${it.time} — ${it.label}") }
                }.trimEnd()
            }
        }
    ) {
        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text("Condividi routine")
    }
    if (failed) Text("Impossibile aprire la condivisione. Riprova.", color = MaterialTheme.colorScheme.error)
    preview?.let { payload ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text("Anteprima condivisione") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Verranno condivisi solo gli orari e le descrizioni qui sotto. Le descrizioni che hai scritto potrebbero contenere dati personali: controllale prima di continuare.")
                    Text(payload, modifier = Modifier.testTag("routine_share_preview"))
                }
            },
            confirmButton = {
                TextButton(modifier = Modifier.testTag("routine_share_confirm"), onClick = {
                    if (preview == payload) {
                        preview = null
                        try {
                            if (onShare != null) onShare(payload) else {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, payload)
                                }
                                context.startActivity(Intent.createChooser(intent, "Condividi routine"))
                            }
                        } catch (_: android.content.ActivityNotFoundException) {
                            failed = true
                        } catch (_: SecurityException) {
                            failed = true
                        }
                    }
                }) { Text("Continua") }
            },
            dismissButton = {
                TextButton(modifier = Modifier.testTag("routine_share_cancel"), onClick = { preview = null }) { Text("Annulla") }
            }
        )
    }
}

@Composable
private fun ManualRoutineDialog(
    initial: RoutineItem?,
    onSave: suspend (RoutineItem?, String, String, String) -> Boolean,
    onDelete: suspend (RoutineItem) -> Boolean,
    onDismiss: () -> Unit
) {
    var time by rememberSaveable { mutableStateOf(initial?.time.orEmpty()) }
    var label by rememberSaveable { mutableStateOf(initial?.label.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(initial?.type.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val names = mapOf("FEED" to "Pappa", "SLEEP" to "Nanna", "DIAPER" to "Pannolino",
        "SOLID" to "Pappe solide", "OTHER" to "Altro")

    fun submit(operation: suspend () -> Boolean) {
        if (busy) return
        busy = true
        error = false
        scope.launch {
            try {
                if (operation()) onDismiss() else error = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = true
            } finally { busy = false }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (confirmingDelete) "Eliminare questo orario?" else
            if (initial == null) "Nuovo orario" else "Modifica orario") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (confirmingDelete) {
                    Text("Viene rimosso solo questo orario dalla routine.")
                } else {
                    OutlinedTextField(time, { time = it.take(5) },
                        label = { Text("Ora (HH:mm)") }, singleLine = true,
                        enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("routine_time"))
                    OutlinedTextField(label, { label = it.take(80) },
                        label = { Text("Descrizione") }, singleLine = true,
                        enabled = !busy, modifier = Modifier.fillMaxWidth().testTag("routine_label"))
                    Text("Tipo di attività")
                    manualRoutineTypes.forEach { option ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = type == option, enabled = !busy,
                                onClick = { type = option }, modifier = Modifier.testTag("routine_type_$option"))
                            Text(names.getValue(option))
                        }
                    }
                    if (initial != null) TextButton(enabled = !busy,
                        onClick = { confirmingDelete = true }) { Text("Elimina orario") }
                }
                if (error) Text("Impossibile salvare la modifica. Chiudi e riapri la routine per riprovare.",
                    color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && (confirmingDelete || validManualRoutine(time, label, type)),
                modifier = Modifier.testTag("routine_commit"),
                onClick = {
                    if (confirmingDelete) initial?.let { item -> submit { onDelete(item) } }
                    else submit { onSave(initial, time, label, type) }
                }
            ) { Text(if (confirmingDelete) "Conferma eliminazione" else "Salva") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = {
                if (confirmingDelete) confirmingDelete = false else onDismiss()
            }) { Text("Annulla") }
        }
    )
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
private fun ProgressSummaryCard(summary: DiaryDaySummary) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("progress_summary_card"),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(3.5.dp, MaterialTheme.colorScheme.primary),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(6.dp)
                .background(MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp))
                .border(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), shape = RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Il tuo riepilogo di oggi", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            if (!summary.hasData) {
                Text("Nessun evento registrato per oggi.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                summary.lines().forEach { line ->
                    Text(line, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                }
            }
            Text("Solo dati del diario. Non indica obiettivi o valutazioni di salute.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ShareSummaryCard(summary: DiaryDaySummary) {
    val context = LocalContext.current
    Card(
        modifier = Modifier.fillMaxWidth().testTag("share_summary_card"),
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(3.5.dp, MaterialTheme.colorScheme.secondary),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(6.dp)
                .background(MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(18.dp))
                .border(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f), shape = RoundedCornerShape(18.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Riepilogo condivisibile", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            if (summary.hasData) {
                Text(summary.shareText(), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
            } else {
                Text("Non ci sono ancora dati da condividere.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("Il testo include soltanto il riepilogo mostrato qui, senza nome, note o foto. Scegli tu il destinatario.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                enabled = summary.hasData,
                onClick = {
                    if (summary.hasData) {
                        val intent = Intent().apply {
                            action = Intent.ACTION_SEND
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, summary.shareText())
                        }
                        context.startActivity(Intent.createChooser(intent, "Condividi il riepilogo del diario"))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                shape = RoundedCornerShape(100),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Condividi riepilogo", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun DashboardTab(
    profile: BabyProfile?,
    diaryState: DiaryLoadState,
    routineItems: List<RoutineItem>,
    dailyAdvice: String,
    patternInsight: String,
    milestones: List<Milestone>,
    growthRecords: List<GrowthRecord>,
    photoEntries: List<PhotoEntry>,
    onAddLogClick: (String) -> Unit,
    onNavigateToCopilot: (String?) -> Unit,
    onNavigateToSubScreen: (SubScreen) -> Unit,
    onAskQuestionClick: () -> Unit,
    viewModel: BabyViewModel
) {
    val context = LocalContext.current
    val sleepWriteNotice by viewModel.sleepWriteNotice.collectAsStateWithLifecycle()
    val diaryReady = diaryState is DiaryLoadState.Ready
    val logs = (diaryState as? DiaryLoadState.Ready)?.entries.orEmpty()
    var summaryTick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(diaryReady) {
        if (!diaryReady) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(30_000L)
            summaryTick++
        }
    }
    val summary = remember(logs, summaryTick, diaryReady) {
        if (diaryReady) diaryDaySummary(logs, System.currentTimeMillis(), TimeZone.getDefault()) else null
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("dashboard_list")
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Spacer(modifier = Modifier.height(4.dp)) }

        // 1. Active Sleep Status Card (only after a confirmed diary read).
        if (!diaryReady) item {
            DiaryReadStatus(diaryState, viewModel::retryDiaryLoad, Modifier.fillMaxWidth())
        } else item {
            ActiveTrackerCard(
                profile = profile,
                logs = logs,
                onNavigateToCopilot = { onNavigateToCopilot("ROUTINE") },
                onWakeUp = viewModel::persistSleepStop,
                unresolvedNotice = sleepWriteNotice?.message
            )
        }

        // 2. Routine Timeline Card (Horizontal routine predicted for today)
        item {
            RoutineTimeline(
                routineItems = routineItems,
                onOptimizeClick = { onNavigateToCopilot("ROUTINE") },
                onSave = viewModel::saveManualRoutine,
                onDelete = viewModel::deleteManualRoutine
            )
        }

        // 3. Quick Actions Grid 2x2
        if (diaryReady) item {
            Text(
                text = "Registrazione Rapida",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        if (diaryReady) item {
            QuickActionsGrid2x2(
                onFeedClick = { onAddLogClick("FEED") },
                onSleepClick = { onAddLogClick("SLEEP") },
                onDiaperClick = { onAddLogClick("DIAPER") },
                onSolidClick = { onAddLogClick("SOLID") }
            )
        }

        // 4–5. Summary and sharing require a confirmed diary read.
        if (summary != null) {
            item { ProgressSummaryCard(summary) }
            item { ShareSummaryCard(summary) }
        }

        // 5b. Daily Advice Card (Consiglio del giorno with Ask a Question)
        if (diaryReady) item {
            DailyAdviceCard(
                advice = dailyAdvice.ifEmpty { "Caricamento consiglio personalizzato..." },
                onAskQuestionClick = onAskQuestionClick
            )
        }

        // 6. Growth Chart Preview Card (Steps / weights & heights)
        item {
            val latestW = growthRecords.lastOrNull()?.weightKg
            val latestH = growthRecords.lastOrNull()?.heightCm
            val latestHead = growthRecords.lastOrNull()?.headCircumferenceCm
            GrowthPreviewCard(
                latestWeight = latestW,
                latestHeight = latestH,
                latestHead = latestHead,
                onTap = { onNavigateToSubScreen(SubScreen.GROWTH) }
            )
        }

        // 7. Last Unlocked Milestone Card
        item {
            val lastMilestone = milestones.lastOrNull()
            LastMilestoneCard(
                milestone = lastMilestone,
                onTap = { onNavigateToSubScreen(SubScreen.MILESTONES) }
            )
        }

        // 8. Photo Album Preview Grid Card
        item {
            PhotoBookPreviewCard(
                photoEntries = photoEntries,
                onTap = { onNavigateToSubScreen(SubScreen.PHOTO_BOOK) }
            )
        }

        // 9. PDF Weekly Report Generation Card
        if (diaryReady) item {
            WeeklyReportCard(
                logs = logs,
                milestones = milestones,
                growthRecords = growthRecords,
                onShareReport = { file ->
                    try {
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Condividi Report Settimanale PDF"))
                    } catch (e: Exception) {
                        
                        Toast.makeText(context, "Impossibile condividere il file PDF", Toast.LENGTH_SHORT).show()
                    }
                }
            )
        }

        // 10. GenitoriAI Insight Card
        if (diaryReady) item {
            if (GeminiClient.enabled) {
                GenitoriAiInsightCard(profile = profile, insight = patternInsight, onNavigateToCopilot = { onNavigateToCopilot("CRY") })
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
fun GrowthPreviewCard(
    latestWeight: Double?,
    latestHeight: Double?,
    latestHead: Double?,
    onTap: () -> Unit
) {
    // Warm editorial palette scoped to this dashboard card only.
    val ink = Color(0xFF542B38)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .testTag("growth_preview_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBF5)),
        border = BorderStroke(1.dp, Color(0xFFE6D8CA))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Misure registrate",
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = ink
                )
                Icon(Icons.Default.ChevronRight, contentDescription = "Dettagli", tint = ink)
            }
            // Use the card's actual available width, not the device's screen width.
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val stacked = maxWidth < 300.dp ||
                    androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
                if (stacked) {
                    Column(
                        modifier = Modifier.fillMaxWidth().testTag("growth_primary_measurements_stacked"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardMeasurementTile(
                            label = "Peso",
                            value = latestWeight?.let { "$it kg" },
                            background = Color(0xFFF9E2D6),
                            modifier = Modifier.fillMaxWidth()
                        )
                        DashboardMeasurementTile(
                            label = "Altezza",
                            value = latestHeight?.let { "$it cm" },
                            background = Color(0xFFE3EBDB),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardMeasurementTile(
                            label = "Peso",
                            value = latestWeight?.let { "$it kg" },
                            background = Color(0xFFF9E2D6),
                            modifier = Modifier.weight(1f)
                        )
                        DashboardMeasurementTile(
                            label = "Altezza",
                            value = latestHeight?.let { "$it cm" },
                            background = Color(0xFFE3EBDB),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            DashboardMeasurementTile(
                label = "Circonferenza cranica",
                value = latestHead?.let { "$it cm" },
                background = Color(0xFFF1E2E6),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DashboardMeasurementTile(
    label: String,
    value: String?,
    background: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(background, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color(0xFF62454A))
        Text(
            text = value ?: "Non registrato",
            fontWeight = if (value == null) FontWeight.Medium else FontWeight.Bold,
            fontSize = if (value == null) 14.sp else 22.sp,
            color = Color(0xFF542B38)
        )
    }
}

@Composable
fun LastMilestoneCard(
    milestone: Milestone?,
    onTap: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .testTag("last_milestone_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🌟", fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Ultimo Traguardo Raggiunto", fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = "Dettagli")
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (milestone != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val context = LocalContext.current
                    if (milestone.photoPaths.isNotBlank()) {
                        Box(modifier = Modifier.size(60.dp).clip(RoundedCornerShape(12.dp))) {
                            com.example.ui.DiaryPhoto(milestone.photoPaths, "Milestone preview", Modifier.fillMaxSize())
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("🌟", fontSize = 24.sp)
                        }
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(milestone.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                        val sdf = SimpleDateFormat("dd MMMM yyyy", Locale.ITALIAN)
                        Text(sdf.format(Date(milestone.timestamp)), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!milestone.description.isNullOrBlank()) {
                            Text(milestone.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                Text(
                    "Nessun traguardo registrato. Tocca per iniziare a salvare i ricordi!",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun PhotoBookPreviewCard(
    photoEntries: List<PhotoEntry>,
    onTap: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onTap)
            .testTag("photo_book_preview_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📸", fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Diario Fotografico", fontWeight = FontWeight.Black, fontSize = 16.sp)
                }
                Icon(Icons.Default.ChevronRight, contentDescription = "Dettagli")
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (photoEntries.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val context = LocalContext.current
                    photoEntries.take(4).forEach { photo ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            com.example.ui.DiaryPhoto(photo.localPath, "Preview photo", Modifier.fillMaxSize())
                        }
                    }
                    // fill empty spaces if less than 4 photos
                    for (i in photoEntries.size until 4) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        )
                    }
                }
            } else {
                Text(
                    "Nessuna foto salvata. Tocca per catturare e salvare le prime immagini del bebè!",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun WeeklyReportCard(
    logs: List<LogEntry>,
    milestones: List<Milestone>,
    growthRecords: List<GrowthRecord>,
    onShareReport: (File) -> Unit
) {
    val context = LocalContext.current

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("weekly_report_card"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("📄", fontSize = 22.sp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Report Settimanale PDF", modifier = Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Ultimi 7 giorni di calendario, incluso oggi. Il PDF contiene conteggi, misure e traguardi registrati, senza nome, note o foto. Dopo la generazione scegli tu il destinatario.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f))
            }
            Button(
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val report = diaryWeekReport(logs, growthRecords, milestones, System.currentTimeMillis())
                    val file = com.example.ui.WeeklyReportService.generatePdfReport(context, report)

                    if (file != null) {
                        onShareReport(file)
                    } else {
                        Toast.makeText(context, "Errore durante la creazione del PDF", Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary)
            ) {
                Text("Genera PDF", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun QuickActionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    bgColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(95.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = color,
                modifier = Modifier.size(26.dp)
            )
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun DailyAdviceCard(
    advice: String,
    onAskQuestionClick: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val startColor = if (isDark) Color(0xFF2E2620) else Color(0xFFFDF6F0)
    val endColor = if (isDark) Color(0xFF241E1A) else Color(0xFFFEF3E8)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_advice_card"),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(startColor, endColor)
                    )
                )
                .padding(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1.0f)) {
                    Text(
                        text = if (GeminiClient.enabled) "Consiglio del giorno" else stringResource(R.string.ai_unavailable_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    
                    Spacer(modifier = Modifier.height(6.dp))
                    
                    Text(
                        text = if (GeminiClient.enabled) advice else stringResource(R.string.ai_unavailable_short),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 20.sp
                    )

                    if (GeminiClient.enabled) {
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .clickable(onClick = onAskQuestionClick)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Fai una domanda",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = "Fai una domanda",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdviceCard(advice: String) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("advice_card"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(3.5.dp, MaterialTheme.colorScheme.secondary),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp)
                .background(Color.White, shape = RoundedCornerShape(12.dp))
                .border(1.2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f), shape = RoundedCornerShape(12.dp))
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(45.dp)
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lightbulb,
                        contentDescription = "Consiglio del giorno",
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        "Consiglio Pediatrico (Linee Guida OMS)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = advice,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// ==========================================
// 2. REGISTRO TAB (HISTORY LOGS)
// ==========================================
@Composable
fun RegistroTab(
    logs: List<LogEntry>,
    onLogClick: (LogEntry) -> Unit,
    onDeleteLog: suspend (LogEntry) -> Boolean,
    onClearAll: suspend (List<LogEntry>) -> Boolean,
    sleepWriteNotice: SleepWriteNotice? = null,
    onSleepWriteReviewed: (SleepWriteNotice) -> Unit = {}
) {
    var deleteTarget by remember { mutableStateOf<LogEntry?>(null) }
    var deleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    val deleteScope = rememberCoroutineScope()
    var clearSnapshot by remember { mutableStateOf<List<LogEntry>?>(null) }
    var clearError by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedType by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedDay by rememberSaveable { mutableStateOf<Int?>(null) }
    val context = LocalContext.current
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val zone = TimeZone.getDefault()
    val hasFilters = selectedType != null || selectedDay != null
    val visibleLogs = filterDiaryEntries(logs, selectedType, selectedDay, zone)
    val selectedDayLabel = selectedDay?.let { day ->
        String.format(locale, "%02d/%02d/%04d", day % 100, day / 100 % 100, day / 10000)
    } ?: "Tutte le date"

    LaunchedEffect(sleepWriteNotice) {
        if (sleepWriteNotice != null) {
            selectedType = null
            selectedDay = null
        }
    }
    LaunchedEffect(hasFilters, deleting) {
        if (hasFilters && !deleting) clearSnapshot = null
    }
    if (showDatePicker) {
        // The native dialog belongs to this composition. Leaving the register or
        // replacing its context dismisses it without applying a pending date.
        DisposableEffect(context, zone.id, locale) {
            var active = true
            val initial = GregorianCalendar(zone, locale)
            selectedDay?.let { day ->
                initial.set(day / 10000, day / 100 % 100 - 1, day % 100)
            }
            val dialog = android.app.DatePickerDialog(
                context,
                { _, year, month, day ->
                    if (active && showDatePicker) {
                        selectedDay = year * 10000 + (month + 1) * 100 + day
                        showDatePicker = false
                    }
                },
                initial.get(Calendar.YEAR),
                initial.get(Calendar.MONTH),
                initial.get(Calendar.DAY_OF_MONTH)
            )
            dialog.setOnDismissListener {
                if (active) showDatePicker = false
            }
            dialog.show()
            onDispose {
                active = false
                dialog.setOnDismissListener(null)
                dialog.dismiss()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Registro Attività",
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                color = MaterialTheme.colorScheme.onBackground
            )

            if (logs.isNotEmpty() && !hasFilters) {
                TextButton(
                    enabled = !deleting && deleteTarget == null && clearSnapshot == null,
                    onClick = {
                        if (!deleting && deleteTarget == null && clearSnapshot == null) {
                            clearSnapshot = logs.toList()
                            clearError = null
                        }
                    },
                    modifier = Modifier.testTag("history_clear_request"),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Svuota")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Svuota tutto")
                }
            }
        }

        sleepWriteNotice?.let { notice ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth().testTag("sleep_review_notice")) {
                Column(Modifier.padding(8.dp)) {
                    Text(notice.message, color = MaterialTheme.colorScheme.onErrorContainer)
                    TextButton(onClick = { onSleepWriteReviewed(notice) }, enabled = !hasFilters,
                        modifier = Modifier.testTag("sleep_review_acknowledge")) {
                        Text("Ho verificato lo storico")
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedType == null,
                onClick = { selectedType = null },
                label = { Text("Tutti") },
                modifier = Modifier.testTag("history_type_ALL")
            )
            listOf("FEED", "SLEEP", "DIAPER", "SOLID").forEach { type ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { selectedType = if (selectedType == type) null else type },
                    label = { Text(diaryEntryLabel(type)) },
                    modifier = Modifier.testTag("history_type_$type")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier.testTag("history_date_picker")
            ) {
                Icon(Icons.Default.DateRange, contentDescription = "Scegli data")
                Spacer(Modifier.width(6.dp))
                Text(selectedDayLabel)
            }
            if (hasFilters) {
                TextButton(
                    onClick = { selectedDay = null; selectedType = null },
                    modifier = Modifier.testTag("history_reset_filters")
                ) { Text("Azzera filtri") }
            }
        }
        Text(
            text = "${visibleLogs.size} di ${logs.size} eventi",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        if (visibleLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ListAlt,
                        contentDescription = "Nessun log",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        if (hasFilters) "Nessun evento per questi filtri" else "Nessun evento registrato",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        if (hasFilters) "Cambia o azzera i filtri per vedere gli altri eventi." else
                            "I log giornalieri di sonno, alimentazione e pannolini compariranno qui in ordine cronologico.",
                        textAlign = TextAlign.Center,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f)
                    .testTag("history_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visibleLogs, key = { it.id }) { log ->
                    LogItemRow(
                        log = log,
                        onClick = { onLogClick(log) },
                        onDelete = { if (!deleting && clearSnapshot == null) { deleteTarget = log; deleteError = null } },
                        zone = zone,
                        locale = locale
                    )
                }
            }
        }
    }

    deleteTarget?.let { expected ->
        val changed = logs.none { it == expected }
        AlertDialog(
            onDismissRequest = { if (!deleting) deleteTarget = null },
            title = { Text("Eliminare questo evento?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(diaryEntryLabel(expected.type) + " · " + diaryEntryDescription(expected))
                    Text(if (expected.isSleepActive) "Il timer in corso verrà interrotto e l'evento eliminato definitivamente." else "L'evento verrà eliminato definitivamente.")
                    if (changed && !deleting && deleteError == null) Text("L'evento è cambiato o non esiste più. Chiudi e controlla il Registro.")
                    deleteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !deleting && !changed && deleteError == null,
                    onClick = {
                        if (!deleting && !changed && deleteError == null) {
                            deleting = true
                            deleteScope.launch {
                                try {
                                    if (onDeleteLog(expected)) deleteTarget = null
                                    else deleteError = "L'evento è cambiato o non esiste più. Chiudi e controlla il Registro."
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    deleteError = "Esito non confermato. Chiudi e controlla il Registro."
                                } finally { deleting = false }
                            }
                        }
                    },
                    modifier = Modifier.testTag("history_delete_confirm"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Elimina") }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { deleteTarget = null },
                    modifier = Modifier.testTag("history_delete_cancel")) { Text("Annulla") }
            }
        )
    }

    clearSnapshot?.takeIf { !hasFilters }?.let { expected ->
        val changed = !sameDiarySnapshot(expected, logs)
        AlertDialog(
            onDismissRequest = { if (!deleting) clearSnapshot = null },
            title = { Text("Svuotare il Registro?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (expected.size == 1) "Verrà eliminato definitivamente 1 evento del Registro."
                        else "Verranno eliminati definitivamente ${expected.size} eventi del Registro.")
                    if (expected.any { it.isSleepActive }) Text("Anche i timer in corso verranno interrotti ed eliminati.")
                    if (changed && !deleting && clearError == null) Text("Il Registro è cambiato. Chiudi e controlla gli eventi prima di confermare di nuovo.")
                    clearError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(
                    enabled = !deleting && !changed && clearError == null && expected.isNotEmpty(),
                    onClick = {
                        if (!deleting && !changed && clearError == null && expected.isNotEmpty() &&
                            selectedDay == null && selectedType == null) {
                            deleting = true
                            deleteScope.launch {
                                try {
                                    if (onClearAll(expected)) clearSnapshot = null
                                    else clearError = "Il Registro è cambiato. Chiudi e controlla gli eventi prima di confermare di nuovo."
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    clearError = "Esito non confermato. Chiudi e controlla il Registro."
                                } finally { deleting = false }
                            }
                        }
                    },
                    modifier = Modifier.testTag("history_clear_confirm"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Elimina") }
            },
            dismissButton = {
                TextButton(enabled = !deleting, onClick = { clearSnapshot = null },
                    modifier = Modifier.testTag("history_clear_cancel")) { Text("Annulla") }
            }
        )
    }
}

@Composable
fun LogItemRow(
    log: LogEntry,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    zone: TimeZone = TimeZone.getDefault(),
    locale: Locale = Locale.getDefault()
) {
    val formatter = remember(zone.id, locale) {
        SimpleDateFormat("HH:mm", locale).apply { calendar = GregorianCalendar(zone, locale) }
    }
    val dateSeparatorFormatter = remember(zone.id, locale) {
        SimpleDateFormat("dd MMM", locale).apply { calendar = GregorianCalendar(zone, locale) }
    }
    val timeStr = formatter.format(Date(log.timestamp))
    val dateStr = dateSeparatorFormatter.format(Date(log.timestamp))

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("log_item_${log.id}"),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Icon according to log type
            val icon = when (log.type) {
                "FEED" -> Icons.Default.LocalHospital
                "SLEEP" -> Icons.Default.Bedtime
                "DIAPER" -> Icons.Default.Opacity
                "SOLID" -> Icons.Default.Restaurant
                else -> Icons.Default.ListAlt
            }
            val tint = when (log.type) {
                "FEED" -> MaterialTheme.colorScheme.primary
                "SLEEP" -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.tertiary
            }
            val label = diaryEntryLabel(log.type)
            val desc = diaryEntryDescription(log)

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(tint.copy(alpha = 0.12f), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = label,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.testTag("history_row_type_${log.type}")
                    )
                    if (log.isAiAnalyzed) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .background(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(4.dp)
                                )
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text("AI", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = desc,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (log.diaperNotes.isNotEmpty()) {
                    Text(
                        text = log.diaperNotes,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(horizontal = 4.dp)
            ) {
                Text(
                    text = timeStr,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = dateStr,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }

            IconButton(onClick = onDelete, modifier = Modifier.testTag("history_delete_${log.id}")) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Elimina log",
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

// ==========================================
// 3. COPILOTA AI TAB (AI ANALYZERS)
// ==========================================
@Composable
fun CopilotaTab(
    viewModel: BabyViewModel,
    aiState: AiUiState,
    selectedTool: String?,
    onSelectedToolChange: (String?) -> Unit,
    onResetState: () -> Unit
) {
    if (!GeminiClient.enabled) {
        AiUnavailableNotice()
        return
    }
    if (selectedTool == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                text = "Copilota AI Neonatale",
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Strumenti informativi sperimentali, non sostituiscono il pediatra.",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 16.dp)
            )

            // Grid cards for AI tools
            Text("Seleziona uno strumento AI", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(bottom = 12.dp))

            AiToolCard(
                title = "Chiedi all'Assistente 💬",
                description = "Domande generali sull'accudimento, senza diagnosi o indicazioni mediche.",
                color = MaterialTheme.colorScheme.primary,
                onClick = { onSelectedToolChange("ASK_AI") }
            )

            Spacer(modifier = Modifier.height(12.dp))

            AiToolCard(
                title = "Analisi del Pianto 🗣️",
                description = "Registra osservazioni sul pianto e i relativi eventi del diario.",
                color = MaterialTheme.colorScheme.secondary,
                onClick = { onSelectedToolChange("CRY") }
            )

            Spacer(modifier = Modifier.height(12.dp))

            AiToolCard(
                title = "Analisi del Pannolino 💩",
                description = "Registra osservazioni; non rileva o esclude anomalie pediatriche.",
                color = MaterialTheme.colorScheme.tertiary,
                onClick = { onSelectedToolChange("DIAPER") }
            )

            Spacer(modifier = Modifier.height(12.dp))

            AiToolCard(
                title = "Ottimizzatore Routine 🕒",
                description = "Riepiloga osservazioni degli ultimi 7 giorni, senza prescrizioni.",
                color = MaterialTheme.colorScheme.secondary,
                onClick = { onSelectedToolChange("ROUTINE") }
            )

            Spacer(modifier = Modifier.height(12.dp))

            AiToolCard(
                title = "Check-up Sviluppo 🌟",
                description = "Osservazioni relative allo sviluppo; nessun confronto diagnostico.",
                color = MaterialTheme.colorScheme.error,
                onClick = { onSelectedToolChange("DEVELOP") }
            )

            Spacer(modifier = Modifier.height(24.dp))
        }
    } else {
        // Active tool view
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = {
                    onSelectedToolChange(null)
                    onResetState()
                }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Indietro")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when (selectedTool) {
                        "ASK_AI" -> "Chiedi all'Assistente"
                        "CRY" -> "Analisi del Pianto"
                        "DIAPER" -> "Analisi del Pannolino"
                        "ROUTINE" -> "Ottimizzatore Routine"
                        else -> "Check-up Sviluppo"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            when (aiState) {
                is AiUiState.Idle -> {
                    // Tool inputs
                    when (selectedTool) {
                        "ASK_AI" -> AskAiInputView(onAnalyze = { query ->
                            viewModel.askFreeQuestion(query)
                        })
                        "CRY" -> CryAnalysisInputView(onAnalyze = { poppataMin, poppataMl, sonnoMin, sonnoDur, cambioMin, piantoMin, intensita, note, tipoPianto ->
                            viewModel.runCryAnalysis(poppataMin, poppataMl, sonnoMin, sonnoDur, cambioMin, piantoMin, intensita, note, tipoPianto)
                        })
                        "DIAPER" -> DiaperAnalysisInputView(onAnalyze = { b64, notes ->
                            viewModel.runDiaperAnalysis(b64, "image/jpeg", notes)
                        })
                        "ROUTINE" -> RoutineAnalysisInputView(onAnalyze = {
                            viewModel.runRoutineOptimization()
                        })
                        "DEVELOP" -> DevelopAnalysisInputView(onAnalyze = { b64 ->
                            viewModel.runDevelopmentCheckup(b64, "image/jpeg")
                        })
                    }
                }
                is AiUiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.height(16.dp))
                            Text("Il Copilota AI sta analizzando i dati...", fontWeight = FontWeight.Medium)
                            Text("Attendere prego...", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                is AiUiState.Success -> {
                    AiResultView(result = aiState.result, onBack = {
                        onResetState()
                    })
                }
                is AiUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp)
                            .background(
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = "Errore", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(12.dp))
                            Text("Errore AI", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(aiState.error, fontSize = 13.sp, textAlign = TextAlign.Center)
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onResetState,
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Text("Riprova")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AiToolCard(
    title: String,
    description: String,
    color: Color,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("ai_tool_${title.take(10)}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = color
                )
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Apri",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = description,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ------------------- INPUT VIEWS -------------------
@Composable
fun CryAnalysisInputView(
    onAnalyze: (Int, Int, Int, Int, Int, Int, String, String, String) -> Unit
) {
    if (!GeminiClient.enabled) {
        AiUnavailableNotice()
        return
    }
    var minUltimaPoppata by remember { mutableStateOf("120") }
    var mlPoppata by remember { mutableStateOf("130") }
    var minUltimoSonno by remember { mutableStateOf("180") }
    var durataSonnoMin by remember { mutableStateOf("60") }
    var minUltimoCambio by remember { mutableStateOf("45") }
    var minInizioPianto by remember { mutableStateOf("10") }
    var intensita by remember { mutableStateOf("MODERATO") }
    var note by remember { mutableStateOf("") }
    var tipoPianto by remember { mutableStateOf("acuto, intermittente con brevi pause") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Dettagli del Pianto e del Contesto", fontWeight = FontWeight.Bold, fontSize = 15.sp)

        OutlinedTextField(
            value = tipoPianto,
            onValueChange = { tipoPianto = it },
            label = { Text("Descrizione acustica pianto") },
            placeholder = { Text("es. acuto, intermittente, monotono, con pause") },
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = minUltimaPoppata,
                onValueChange = { minUltimaPoppata = it },
                label = { Text("Minuti da poppata") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = mlPoppata,
                onValueChange = { mlPoppata = it },
                label = { Text("Quantità (ml)") },
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = minUltimoSonno,
                onValueChange = { minUltimoSonno = it },
                label = { Text("Minuti da nanna") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = durataSonnoMin,
                onValueChange = { durataSonnoMin = it },
                label = { Text("Durata nanna (min)") },
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = minUltimoCambio,
                onValueChange = { minUltimoCambio = it },
                label = { Text("Minuti da cambio") },
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = minInizioPianto,
                onValueChange = { minInizioPianto = it },
                label = { Text("Piange da (minuti)") },
                modifier = Modifier.weight(1f)
            )
        }

        Text("Intensità del pianto", fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("LIEVE", "MODERATO", "INTENSO", "INCONSOLABILE").forEach { level ->
                val selected = intensita == level
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .clickable { intensita = level }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        level,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("Sintomi osservati / Note") },
            placeholder = { Text("es. muove le gambe, pancia dura, salivazione abbondante") },
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                onAnalyze(
                    minUltimaPoppata.toIntOrNull() ?: 120,
                    mlPoppata.toIntOrNull() ?: 120,
                    minUltimoSonno.toIntOrNull() ?: 180,
                    durataSonnoMin.toIntOrNull() ?: 60,
                    minUltimoCambio.toIntOrNull() ?: 60,
                    minInizioPianto.toIntOrNull() ?: 10,
                    intensita,
                    note,
                    tipoPianto
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("analyze_cry_button"),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Default.Mic, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Analizza Pianto con l'AI")
        }
    }
}

@Composable
fun DiaperAnalysisInputView(
    onAnalyze: (String, String) -> Unit
) {
    if (!GeminiClient.enabled) {
        AiUnavailableNotice()
        return
    }
    val context = LocalContext.current
    var notes by remember { mutableStateOf("") }
    var selectedImageBase64 by remember { mutableStateOf<String?>(null) }
    var selectedPhotoName by remember { mutableStateOf("Nessuna foto selezionata") }

    // Preset options for quick trial
    val presets = listOf(
        Pair("Normale (Allattamento Seno)", "img_baby_banner"), // reuses image
        Pair("Sospetto (Scolorito)", "img_baby_icon")
    )

    // Result launcher for device gallery pick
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
                selectedPhotoName = "Errore nel caricamento foto"
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Carica o Seleziona Foto Pannolino", fontWeight = FontWeight.Bold, fontSize = 15.sp)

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

            // Quick Presets
            Button(
                onClick = {
                    // Inject a mock valid base64 image representing baby diaper to simulate the upload
                    selectedImageBase64 = "MOCK_BASE64_DIAPER_OK"
                    selectedPhotoName = "Preset: Normale (Feci Giallo Senape)"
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

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Sintomi correlati o Note") },
            placeholder = { Text("es. rigurgiti frequenti, irritabilità nel sonno") },
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                val b64 = selectedImageBase64 ?: "MOCK_BASE64_DIAPER_OK"
                onAnalyze(b64, notes)
            },
            modifier = Modifier
                .fillMaxWidth()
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
    if (!GeminiClient.enabled) {
        AiUnavailableNotice()
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Analizza pattern sonno/alimentazione", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "Riepilogo informativo delle registrazioni, senza suggerimenti clinici o orari prescrittivi.",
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
    if (!GeminiClient.enabled) {
        AiUnavailableNotice()
        return
    }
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
        Text("Osservazioni su postura e cute", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "Le immagini e le osservazioni non permettono di diagnosticare ritardi nello sviluppo. Per dubbi, chiedi al pediatra.",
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
    if (!GeminiClient.enabled) {
        AiUnavailableNotice()
        return
    }
    var question by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Fai una domanda all'Assistente", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            "Domande generali di accudimento. Per dubbi di salute, chiedi al pediatra.",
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
fun PremiumTab(profile: BabyProfile?) {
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
    onSave: suspend (feedType: String, ml: Int, mins: Int, notes: String) -> Boolean,
    unresolvedNotice: String? = null,
    onReviewHistory: (() -> Unit)? = null
) {
    var feedType by remember { mutableStateOf("BOTTLE") } // "BREAST" or "BOTTLE"
    var mlAmount by remember { mutableStateOf(120f) }
    var durationMins by remember { mutableStateOf(15f) }
    var notes by remember { mutableStateOf("") }

    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val currentFailure = unresolvedNotice ?: failure
    val canSubmit = !busy && currentFailure == null

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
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
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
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
                                .clickable(enabled = canSubmit) { feedType = pair.first }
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
                        enabled = canSubmit,
                        valueRange = 1f..60f,
                        steps = 58
                    )
                } else {
                    // Bottle feed: show ml
                    Text("Quantità di latte: ${mlAmount.toInt()} ml", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Slider(
                        value = mlAmount,
                        onValueChange = { mlAmount = it },
                        enabled = canSubmit,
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
                                    .clickable(enabled = canSubmit) { mlAmount = amount.toFloat() }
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
                    enabled = canSubmit,
                    label = { Text("Note o reazione") },
                    placeholder = { Text("es. bevuto molto volentieri") },
                    modifier = Modifier.fillMaxWidth().testTag("quick_feed_notes"),
                    shape = RoundedCornerShape(12.dp)
                )
                currentFailure?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("quick_feed_failure"))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (busy || failure != null || unresolvedNotice != null) return@Button
                    val submittedType = feedType
                    val submittedMl = if (feedType == "BOTTLE") mlAmount.toInt() else 0
                    val submittedMins = if (feedType == "BREAST") durationMins.toInt() else 0
                    val submittedNotes = notes
                    busy = true
                    scope.launch {
                        try {
                            if (onSave(submittedType, submittedMl, submittedMins, submittedNotes)) {
                                onDismiss()
                                return@launch
                            }
                            failure = "Salvataggio già in corso o da verificare. Chiudi e verifica lo storico."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failure = "Salvataggio non confermato. Chiudi e verifica lo storico prima di riprovare."
                        }
                        busy = false
                    }
                },
                enabled = canSubmit,
                modifier = Modifier.testTag("quick_feed_submit"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (busy) "Salvataggio…" else "Salva")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { if (currentFailure != null && onReviewHistory != null)
                    onReviewHistory() else onDismiss() },
                enabled = !busy,
                modifier = Modifier.testTag("quick_feed_close")
            ) {
                Text(if (currentFailure == null) "Annulla" else if (onReviewHistory != null) "Apri Registro" else "Chiudi")
            }
        }
    )
}

@Composable
fun QuickSleepDialog(
    activeSleep: LogEntry?,
    onDismiss: () -> Unit,
    onStartSleep: suspend (String) -> Boolean,
    onStopSleep: suspend (Long) -> Boolean,
    onSavePastSleep: suspend (Int, String) -> Boolean,
    unresolvedNotice: String? = null,
    onReviewHistory: (() -> Unit)? = null
) {
    // The timer shown on opening is the only timer this dialog may stop.
    val displayedSleep = remember { activeSleep }
    var isRetroactiveMode by remember { mutableStateOf(false) }
    var durationMins by remember { mutableStateOf(60f) }
    var notes by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val currentFailure = unresolvedNotice ?: failure
    val canSubmit = !busy && currentFailure == null
    fun submit(operation: suspend () -> Boolean) {
        if (busy || failure != null || unresolvedNotice != null) return
        busy = true
        scope.launch {
            try {
                if (operation()) {
                    onDismiss()
                    return@launch // Stay busy until the closed dialog leaves composition.
                }
                failure = "Timer cambiato o salvataggio già in corso. Chiudi e verifica lo storico."
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // An exception need not mean the row was not committed. Do not retry blindly.
                failure = "Salvataggio non confermato. Chiudi e verifica lo storico prima di riprovare."
            }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Text(
                if (displayedSleep != null) "Nanna in Corso 😴" else "Registra Sonno 💤",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (displayedSleep != null) {
                    // Sleep is currently active!
                    val elapsedMs = (System.currentTimeMillis() - displayedSleep.timestamp).coerceAtLeast(0L)
                    val elapsedHours = elapsedMs / 3600000L
                    val elapsedMins = (elapsedMs % 3600000L) / 60000L
                    
                    val calendar = Calendar.getInstance().apply { timeInMillis = displayedSleep.timestamp }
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
                                .clickable(enabled = canSubmit) { isRetroactiveMode = false }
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
                                .clickable(enabled = canSubmit) { isRetroactiveMode = true }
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
                            enabled = canSubmit,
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
                                        .clickable(enabled = canSubmit) { durationMins = amount.toFloat() }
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
                        enabled = canSubmit,
                        modifier = Modifier.fillMaxWidth().testTag("quick_sleep_notes"),
                        label = { Text("Note o Qualità sonno") },
                        placeholder = { Text("es. addormentato facilmente") },
                        shape = RoundedCornerShape(12.dp)
                    )
                }
                currentFailure?.let { Text(it, color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("quick_sleep_failure")) }
            }
        },
        confirmButton = {
            if (displayedSleep != null) {
                Button(
                    onClick = { val id = displayedSleep.id; submit { onStopSleep(id) } },
                    enabled = canSubmit,
                    modifier = Modifier.testTag("quick_sleep_submit"),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentNannaDark),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (busy) "Salvataggio…" else "Sveglia! 🌅", color = Color.White)
                }
            } else {
                Button(
                    onClick = {
                        val submittedNotes = notes
                        if (isRetroactiveMode) {
                            val submittedDuration = durationMins.toInt()
                            submit { onSavePastSleep(submittedDuration, submittedNotes) }
                        } else {
                            submit { onStartSleep(submittedNotes) }
                        }
                    },
                    enabled = canSubmit,
                    modifier = Modifier.testTag("quick_sleep_submit"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (busy) "Salvataggio…" else if (isRetroactiveMode) "Salva" else "Avvia Nanna ⏱️")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { if (currentFailure != null && onReviewHistory != null)
                    onReviewHistory() else onDismiss() }, enabled = !busy,
                modifier = Modifier.testTag("quick_sleep_close")) {
                Text(if (currentFailure == null) "Annulla" else if (onReviewHistory != null) "Apri Registro" else "Chiudi")
            }
        }
    )
}

@Composable
fun QuickDiaperDialog(
    onDismiss: () -> Unit,
    onSave: suspend (String, String, String) -> Boolean,
    unresolvedNotice: String? = null,
    onReviewHistory: (() -> Unit)? = null
) {
    var status by remember { mutableStateOf("BOTH") }
    var color by remember { mutableStateOf("") }
    val hasStool = status == "DIRTY" || status == "BOTH"
    var notes by remember { mutableStateOf("") }

    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val currentFailure = unresolvedNotice ?: failure
    val canSubmit = !busy && currentFailure == null

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Registra Pannolino 👶") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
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
                                .clickable(enabled = canSubmit) {
                                    status = pair.first
                                    if (status == "DRY" || status == "WET") color = ""
                                }
                                .testTag("quick_diaper_status_${pair.first}")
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

                if (hasStool) {
                    Text("Colore feci (facoltativo)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    val colorsList = listOf("", "Giallo senape", "Verde scuro", "Marrone", "Biancastro/Grigio", "Con tracce rosse")
                    var expandedColorDropdown by remember { mutableStateOf(false) }

                    Box {
                        OutlinedButton(
                            onClick = { expandedColorDropdown = true },
                            enabled = canSubmit,
                            modifier = Modifier.fillMaxWidth().testTag("quick_diaper_color")
                        ) {
                            Text(color.ifEmpty { "Non indicato" })
                        }
                        DropdownMenu(
                            expanded = expandedColorDropdown && canSubmit,
                            onDismissRequest = { expandedColorDropdown = false }
                        ) {
                            colorsList.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.ifEmpty { "Non indicato" }) },
                                    enabled = canSubmit,
                                    onClick = {
                                        color = c
                                        expandedColorDropdown = false
                                    }
                                )
                            }
                        }
                    }

                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note o Consistenza") },
                    placeholder = { Text("es. liquida, compatta, irritazioni culetto") },
                    enabled = canSubmit,
                    modifier = Modifier.fillMaxWidth().testTag("quick_diaper_notes")
                )
                currentFailure?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("quick_diaper_failure"))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (busy || failure != null || unresolvedNotice != null) return@Button
                    val submittedStatus = status
                    val submittedColor = if (hasStool) color else ""
                    val submittedNotes = notes
                    busy = true
                    scope.launch {
                        try {
                            if (onSave(submittedStatus, submittedColor, submittedNotes)) {
                                onDismiss()
                                return@launch
                            }
                            failure = "Salvataggio già in corso o da verificare. Chiudi e verifica lo storico."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failure = "Salvataggio non confermato. Chiudi e verifica lo storico prima di riprovare."
                        }
                        busy = false
                    }
                },
                enabled = canSubmit,
                modifier = Modifier.testTag("quick_diaper_save")
            ) {
                Text(if (busy) "Salvataggio…" else "Salva")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { if (currentFailure != null && onReviewHistory != null)
                    onReviewHistory() else onDismiss() },
                enabled = !busy,
                modifier = Modifier.testTag("quick_diaper_close")
            ) {
                Text(if (currentFailure == null) "Annulla" else if (onReviewHistory != null) "Apri Registro" else "Chiudi")
            }
        }
    )
}

@Composable
fun QuickSolidDialog(
    onDismiss: () -> Unit,
    onSave: suspend (pappaType: String, ml: Int, notes: String) -> Boolean,
    unresolvedNotice: String? = null,
    onReviewHistory: (() -> Unit)? = null
) {
    var pappaType by remember { mutableStateOf("PUREE") } // "PUREE", "PIECES", "MERENDA", "OTHER"
    var quantityMl by remember { mutableStateOf(100f) }
    var notes by remember { mutableStateOf("") }

    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val currentFailure = unresolvedNotice ?: failure
    val canSubmit = !busy && currentFailure == null

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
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
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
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
                                .clickable(enabled = canSubmit) { pappaType = pair.first }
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
                    enabled = canSubmit,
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
                                .clickable(enabled = canSubmit) { quantityMl = amount.toFloat() }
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
                    modifier = Modifier.fillMaxWidth().testTag("quick_solid_notes"),
                    enabled = canSubmit,
                    shape = RoundedCornerShape(12.dp)
                )
                currentFailure?.let {
                    Text(it, color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("quick_solid_failure"))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (busy || failure != null || unresolvedNotice != null) return@Button
                    val submittedType = pappaType
                    val submittedAmount = quantityMl.toInt()
                    val submittedNotes = notes
                    busy = true
                    scope.launch {
                        try {
                            if (onSave(submittedType, submittedAmount, submittedNotes)) {
                                onDismiss()
                                return@launch
                            }
                            failure = "Salvataggio già in corso o da verificare. Chiudi e verifica lo storico."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failure = "Salvataggio non confermato. Chiudi e verifica lo storico prima di riprovare."
                        }
                        busy = false
                    }
                },
                enabled = canSubmit,
                modifier = Modifier.testTag("quick_solid_save"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(if (busy) "Salvataggio…" else "Salva")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { if (currentFailure != null && onReviewHistory != null)
                    onReviewHistory() else onDismiss() },
                enabled = !busy,
                modifier = Modifier.testTag("quick_solid_close")
            ) {
                Text(if (currentFailure == null) "Annulla" else if (onReviewHistory != null) "Apri Registro" else "Chiudi")
            }
        }
    )
}

@Composable
fun EditProfileDialog(
    profile: BabyProfile,
    onDismiss: () -> Unit,
    onSave: suspend (BabyProfile, String, Long, String, Boolean) -> Boolean
) {
    val displayed = remember { profile }
    var name by remember { mutableStateOf(displayed.name) }
    var feedingType by remember { mutableStateOf(displayed.feedingType) }
    var isMale by remember { mutableStateOf(displayed.isMale) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Profilo Bambino 🍼") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    enabled = !busy,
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
                                .clickable(enabled = !busy) { feedingType = pair.first }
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
                            .clickable(enabled = !busy) { isMale = true }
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
                            .clickable(enabled = !busy) { isMale = false }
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
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = !busy && error == null && name.isNotBlank(), onClick = {
                if (busy || error != null || name.isBlank()) return@Button
                val submittedName = name
                val submittedFeeding = feedingType
                val submittedSex = isMale
                busy = true
                scope.launch {
                    try {
                        if (onSave(displayed, submittedName, displayed.birthDateTimestamp, submittedFeeding, submittedSex)) {
                            onDismiss()
                            return@launch
                        }
                        error = "Il profilo è cambiato o non esiste più. Chiudi e verifica prima di riprovare."
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error = "Salvataggio non confermato. Chiudi e verifica il profilo prima di riprovare."
                    }
                    busy = false
                }
            }) {
                Text(if (busy) "Salvataggio…" else "Salva")
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) {
                Text("Annulla")
            }
        }
    )
}

@Composable
fun LogDetailsDialog(
    log: LogEntry,
    onDismiss: () -> Unit,
    onSave: (suspend (LogEntry, DiaryLogEdit) -> DiaryLogSaveResult)? = null,
) {
    var editing by remember(log.id) { mutableStateOf(false) }
    if (editing && onSave != null && canEditDiaryLog(log)) {
        EditDiaryLogDialog(log, onSave, { editing = false }, onDismiss)
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Dettaglio ${diaryEntryLabel(log.type)}"
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
                val zone = TimeZone.getDefault()
                val dateStr = remember(log.timestamp, zone.id, locale) {
                    SimpleDateFormat("dd MMM yyyy, HH:mm", locale)
                        .apply { calendar = GregorianCalendar(zone, locale) }
                        .format(Date(log.timestamp))
                }
                Text("Registrato: $dateStr", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Text(diaryEntryDescription(log), fontWeight = FontWeight.Bold)
                if (log.type == "DIAPER" && log.diaperColor.isNotEmpty()) {
                    Text("Colore registrato: ${log.diaperColor}", modifier = Modifier.testTag("diary_detail_color"))
                }

                if (log.diaperNotes.isNotEmpty()) {
                    Text("Note inserite:", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    Text(log.diaperNotes, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                if (log.isAiAnalyzed) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    Text("Analisi AI archiviata (non diagnostica):", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(log.aiAnalysisText, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text("Confidenza dichiarata nell'archivio: ${log.aiConfidence.uppercase()}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        },
        dismissButton = {
            if (onSave != null && canEditDiaryLog(log)) {
                TextButton(onClick = { editing = true }, modifier = Modifier.testTag("diary_edit_open")) { Text("Modifica") }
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

