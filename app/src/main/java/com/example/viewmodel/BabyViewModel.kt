package com.example.viewmodel

import android.app.Application
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import com.example.service.PhotoAlbumStorage
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import java.util.Calendar

sealed interface AiUiState {
    object Idle : AiUiState
    object Loading : AiUiState
    data class Success(val result: GenitoriAiResult) : AiUiState
    data class Error(val error: String) : AiUiState
}

sealed interface ProfileLoadState {
    data object Loading : ProfileLoadState
    data class Ready(val profile: BabyProfile?) : ProfileLoadState
    data object Failed : ProfileLoadState
}

sealed interface DiaryLoadState {
    data object Loading : DiaryLoadState
    data class Ready(val entries: List<LogEntry>) : DiaryLoadState
    data object Failed : DiaryLoadState
}

data class SleepWriteNotice(val sequence: Long, val message: String)

// A separate receipt for a user-created memory. Identity prevents an old
// screen's acknowledgement from clearing a later equal-looking result.
sealed interface MilestoneWriteState {
    data object Idle : MilestoneWriteState
    class Saving : MilestoneWriteState
    data class Saved(val attempt: Saving) : MilestoneWriteState
    data class Unconfirmed(val attempt: Saving) : MilestoneWriteState
}

private val photoWriteLock = Mutex()

class BabyViewModel internal constructor(
    application: Application,
    private val repository: BabyRepository,
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application,
        BabyRepository(BabyDatabase.getDatabase(application).babyDao()),
    )

    // UI States
    private val profileRetries = MutableStateFlow(0)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val profileLoadState: StateFlow<ProfileLoadState> = profileRetries.flatMapLatest {
        repository.babyProfile
            .map<BabyProfile?, ProfileLoadState> { ProfileLoadState.Ready(it) }
            .onStart { emit(ProfileLoadState.Loading) }
            .catch {
                if (it is CancellationException) throw it
                emit(ProfileLoadState.Failed)
            }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProfileLoadState.Loading)

    fun retryProfileLoad() {
        if (profileLoadState.value == ProfileLoadState.Failed) {
            profileRetries.update { it + 1 }
        }
    }

    private val _onboardingSaving = MutableStateFlow(false)
    val onboardingSaving = _onboardingSaving.asStateFlow()
    private val _onboardingError = MutableStateFlow(false)
    val onboardingError = _onboardingError.asStateFlow()

    private val diaryRetries = MutableStateFlow(0)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val diaryLoadState: StateFlow<DiaryLoadState> = diaryRetries.flatMapLatest {
        repository.logEntries
            .map<List<LogEntry>, DiaryLoadState> { DiaryLoadState.Ready(it) }
            .onStart { emit(DiaryLoadState.Loading) }
            .onCompletion { cause ->
                if (cause == null) emit(DiaryLoadState.Failed)
            }
            .catch {
                if (it is CancellationException) throw it
                emit(DiaryLoadState.Failed)
            }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000, replayExpirationMillis = 0),
        DiaryLoadState.Loading
    )

    fun retryDiaryLoad() {
        if (diaryLoadState.value == DiaryLoadState.Failed) {
            diaryRetries.update { it + 1 }
        }
    }

    val routineItems: StateFlow<List<RoutineItem>> = repository.routineItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val milestones: StateFlow<List<Milestone>> = repository.milestones
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val growthRecords: StateFlow<List<GrowthRecord>> = repository.growthRecords
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val photoEntries: StateFlow<List<PhotoEntry>> = repository.photoEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiState: StateFlow<AiUiState> = _aiState.asStateFlow()

    // Temporary Selected Photo Base64 and Type for Diaper/Checkup
    var selectedPhotoBase64 = MutableStateFlow<String?>(null)
    var selectedPhotoType = MutableStateFlow<String?>(null) // "image/jpeg"

    private val _dailyAdvice = MutableStateFlow("I consigli personalizzati non sono ancora attivi. Continua a registrare gli eventi nel diario.")
    val dailyAdvice: StateFlow<String> = _dailyAdvice.asStateFlow()

    private val _patternInsight = MutableStateFlow("Gli insight sui ritmi saranno disponibili dopo l'attivazione esplicita del Copilota AI.")
    val patternInsight: StateFlow<String> = _patternInsight.asStateFlow()

    private val _motivationalQuote = MutableStateFlow<String>("")
    val motivationalQuote: StateFlow<String> = _motivationalQuote.asStateFlow()

    // No sample entries are inserted in a real family's database.
    // Demo fixtures must live only in test/preview-specific code.

    // Profile updates
    suspend fun saveExistingProfile(expected: BabyProfile, name: String, birthDateMs: Long, feedingType: String, isMale: Boolean): Boolean {
        // A profile edit is idempotent and cannot overwrite a newer row.
        // Complete the exact transaction in ViewModel scope if the editor rotates.
        val write = viewModelScope.async {
            repository.saveExistingBabyProfile(expected, name, birthDateMs, feedingType, isMale)
                .also { if (it) generateDynamicInsights() }
        }
        return write.await()
    }

    fun completeOnboarding(name: String, birthDateMs: Long, isMale: Boolean, feedingType: String): Job? {
        val loaded = profileLoadState.value as? ProfileLoadState.Ready ?: return null
        if (_onboardingSaving.value || loaded.profile != null) return null
        _onboardingSaving.value = true
        _onboardingError.value = false
        return viewModelScope.launch {
            try {
                val profile = BabyProfile(
                    id = 1,
                    name = name,
                    birthDateTimestamp = birthDateMs,
                    feedingType = feedingType,
                    isMale = isMale
                )
                if (repository.insertInitialProfile(profile)) {
                    generateDynamicInsights()
                } else {
                    _onboardingError.value = true
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _onboardingError.value = true
            } finally {
                _onboardingSaving.value = false
            }
        }
    }

    // Logs management
    fun addFeed(quantityMl: Int, timestamp: Long = System.currentTimeMillis(), notes: String = "", feedType: String = "BOTTLE", durationMins: Int = 0) {
        viewModelScope.launch {
            repository.insertLog(LogEntry(
                type = "FEED",
                timestamp = timestamp,
                quantityMl = quantityMl,
                durationMins = durationMins,
                feedType = feedType,
                diaperNotes = notes
            ))
            generateDynamicInsights()
        }
    }

    fun addSleep(durationMins: Int, timestamp: Long = System.currentTimeMillis(), notes: String = "") {
        viewModelScope.launch {
            repository.insertLog(LogEntry(
                type = "SLEEP",
                timestamp = timestamp,
                durationMins = durationMins,
                diaperNotes = notes,
                isSleepActive = false
            ))
            generateDynamicInsights()
        }
    }

    fun startSleep(timestamp: Long = System.currentTimeMillis(), notes: String = "") =
        viewModelScope.launch {
            if (repository.startSleepTimer(timestamp, notes)) generateDynamicInsights()
        }

    fun stopSleep(timestamp: Long = System.currentTimeMillis(), expectedId: Long? = null) =
        viewModelScope.launch {
            if (repository.stopSleepTimer(timestamp, expectedId)) generateDynamicInsights()
        }

    fun addDiaper(status: String, color: String, notes: String, timestamp: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            repository.insertLog(LogEntry(
                type = "DIAPER",
                timestamp = timestamp,
                diaperStatus = status,
                diaperColor = color,
                diaperNotes = notes
            ))
            generateDynamicInsights()
        }
    }

    fun addSolid(pappaType: String, quantityMl: Int = 0, timestamp: Long = System.currentTimeMillis(), notes: String = "") {
        viewModelScope.launch {
            repository.insertLog(LogEntry(
                type = "SOLID",
                timestamp = timestamp,
                pappaType = pappaType,
                quantityMl = quantityMl,
                diaperNotes = notes
            ))
            generateDynamicInsights()
        }
    }

    // The operation belongs to the ViewModel rather than the transient UI
    // coroutine. Rotation cancels only the awaiter, never an accepted write.
    private val sleepWriteGate = Mutex()
    private val _sleepWriteNotice = MutableStateFlow<SleepWriteNotice?>(null)
    val sleepWriteNotice = _sleepWriteNotice.asStateFlow()
    private var sleepNoticeSequence = 0L

    // Only the explicit review action in the Register may release this notice.
    // Identity prevents a delayed acknowledgement clearing a later equal message.
    fun acknowledgeSleepWriteNotice(notice: SleepWriteNotice) {
        _sleepWriteNotice.compareAndSet(notice, null)
    }

    private fun reportUnresolvedSleepWrite(message: String) {
        _sleepWriteNotice.value = SleepWriteNotice(++sleepNoticeSequence, message)
    }

    private suspend fun persistSleepWrite(operation: suspend () -> Boolean): Boolean {
        val caller = currentCoroutineContext()[Job]
        val owner = Any()
        val deliveryLock = Any()
        var detached = false
        var committedAwaitingDelivery = false
        val write = viewModelScope.async {
            // A replacement dialog after rotation must not queue a duplicate write.
            if (!sleepWriteGate.tryLock(owner)) return@async false
            var deliveryOwnsGate = false
            try {
                // A cancelled caller whose operation has not started cannot create a row.
                if (synchronized(deliveryLock) { detached || caller?.isActive == false }) {
                    return@async false
                }
                // No further guarded diary writes after an uncertain result until the owner
                // has explicitly reviewed the Register. Checking inside the mutex
                // closes the gap between a prior failure and a replacement dialog.
                if (_sleepWriteNotice.value != null) return@async false
                val confirmed = operation()
                if (confirmed) {
                    generateDynamicInsights()
                    synchronized(deliveryLock) {
                        if (detached || caller?.isActive == false) {
                            reportUnresolvedSleepWrite("Salvataggio completato mentre la schermata era chiusa. Verifica lo storico prima di un nuovo inserimento.")
                        } else {
                            // Keep the gate until the caller consumes the successful receipt
                            // or cancels. Otherwise cancellation between commit and await
                            // resumption could admit an unreviewed duplicate.
                            committedAwaitingDelivery = true
                            deliveryOwnsGate = true
                        }
                    }
                } else {
                    reportUnresolvedSleepWrite("Timer cambiato. Verifica lo storico prima di riprovare.")
                }
                confirmed
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Keep the failure visible even if the initiating UI disappeared.
                reportUnresolvedSleepWrite("Salvataggio non confermato. Verifica lo storico prima di riprovare.")
                throw e
            } finally {
                if (!deliveryOwnsGate) sleepWriteGate.unlock(owner)
            }
        }
        var delivered = false
        try {
            val result = write.await()
            currentCoroutineContext().ensureActive()
            delivered = true
            return result
        } finally {
            synchronized(deliveryLock) {
                detached = !delivered
                if (committedAwaitingDelivery) {
                    if (detached) {
                        reportUnresolvedSleepWrite("Salvataggio completato mentre la schermata era chiusa. Verifica lo storico prima di un nuovo inserimento.")
                    }
                    committedAwaitingDelivery = false
                    sleepWriteGate.unlock(owner)
                }
            }
        }
    }

    // Quick diary entries share the existing sleep confirmation/uncertainty fence.
    suspend fun persistQuickFeed(feedType: String, ml: Int, mins: Int, notes: String): Boolean {
        val timestamp = System.currentTimeMillis()
        return persistSleepWrite {
            repository.insertLog(LogEntry(
                type = "FEED", timestamp = timestamp, quantityMl = ml,
                durationMins = mins, feedType = feedType, diaperNotes = notes,
            ))
            true
        }
    }

    suspend fun persistQuickDiaper(status: String, color: String, notes: String): Boolean {
        val timestamp = System.currentTimeMillis()
        return persistSleepWrite {
            repository.insertLog(LogEntry(
                type = "DIAPER", timestamp = timestamp, diaperStatus = status,
                diaperColor = color, diaperNotes = notes,
            ))
            true
        }
    }

    suspend fun persistQuickSolid(pappaType: String, ml: Int, notes: String): Boolean {
        val timestamp = System.currentTimeMillis()
        return persistSleepWrite {
            repository.insertLog(LogEntry(
                type = "SOLID", timestamp = timestamp, pappaType = pappaType,
                quantityMl = ml, diaperNotes = notes,
            ))
            true
        }
    }

    suspend fun persistSleepStart(notes: String): Boolean {
        val timestamp = System.currentTimeMillis()
        return persistSleepWrite { repository.startSleepTimer(timestamp, notes) }
    }

    suspend fun persistSleepStop(expectedId: Long): Boolean {
        val timestamp = System.currentTimeMillis()
        return persistSleepWrite { repository.stopSleepTimer(timestamp, expectedId) }
    }

    suspend fun persistManualSleep(durationMins: Int, notes: String): Boolean {
        val timestamp = System.currentTimeMillis()
        return persistSleepWrite {
            repository.insertLog(LogEntry(
                type = "SLEEP", timestamp = timestamp, durationMins = durationMins,
                diaperNotes = notes, isSleepActive = false,
            ))
            true
        }
    }

    suspend fun saveExistingLog(expected: LogEntry, edit: DiaryLogEdit): DiaryLogSaveResult =
        repository.saveExistingLog(expected, edit)

    suspend fun deleteExistingLog(expected: LogEntry): Boolean {
        val deleted = repository.deleteExistingLog(expected)
        if (deleted) generateDynamicInsights()
        return deleted
    }

    suspend fun clearExistingLogs(expected: List<LogEntry>): Boolean {
        val deleted = repository.clearExistingLogs(expected)
        if (deleted) generateDynamicInsights()
        return deleted
    }

    suspend fun saveManualRoutine(expected: RoutineItem?, time: String, label: String, type: String): Boolean =
        repository.saveManualRoutine(expected, time, label, type)

    suspend fun deleteManualRoutine(expected: RoutineItem): Boolean =
        repository.deleteManualRoutine(expected)

    fun resetAiState() {
        _aiState.value = AiUiState.Idle
    }

    // AI Executions
    private fun rejectUnavailableAi(): Boolean {
        if (GeminiClient.enabled) return false
        _aiState.value = AiUiState.Error(
            "Il Copilota AI non è ancora attivo. Nessuna analisi è stata eseguita " +
            "e nessun dato è stato inviato a servizi esterni."
        )
        return true
    }

    fun runDiaperAnalysis(imageBase64: String, mimeType: String, notes: String) {
        if (rejectUnavailableAi()) return
        _aiState.value = AiUiState.Loading
        viewModelScope.launch {
            try {
                val profile = repository.getBabyProfile()
                val ageMesi = profile?.let { calculateAgeInMonths(it.birthDateTimestamp) } ?: 4
                val diet = profile?.feedingType ?: "MIXED"

                val result = repository.analyzeDiaper(
                    imageBase64 = imageBase64,
                    mimeType = mimeType,
                    etaMesi = ageMesi,
                    tipoAlimentazione = diet,
                    altriSintomi = notes
                )

                _aiState.value = AiUiState.Success(result)

                // Add to database logs for historic record
                repository.insertLog(LogEntry(
                    type = "DIAPER",
                    timestamp = System.currentTimeMillis(),
                    diaperStatus = "BOTH",
                    diaperNotes = "Analisi AI: ${result.analisi.take(100)}...",
                    aiAnalysisText = result.analisi,
                    aiConfidence = result.confidenza,
                    isAiAnalyzed = true
                ))
            } catch (e: Exception) {
                _aiState.value = AiUiState.Error(e.message ?: "Errore imprevisto durante l'analisi del pannolino.")
            }
        }
    }

    fun runCryAnalysis(
        minUltimaPoppata: Int,
        mlPoppata: Int,
        minUltimoSonno: Int,
        durataSonnoMin: Int,
        minUltimoCambio: Int,
        minInizioPianto: Int,
        intensita: String,
        altriSintomi: String,
        tipoPianto: String
    ) {
        if (rejectUnavailableAi()) return
        _aiState.value = AiUiState.Loading
        viewModelScope.launch {
            try {
                val profile = repository.getBabyProfile()
                val ageMesi = profile?.let { calculateAgeInMonths(it.birthDateTimestamp) } ?: 4

                val result = repository.analyzeCry(
                    etaMesi = ageMesi,
                    minUltimaPoppata = minUltimaPoppata,
                    mlPoppata = mlPoppata,
                    minUltimoSonno = minUltimoSonno,
                    durataSonnoMin = durataSonnoMin,
                    minUltimoCambio = minUltimoCambio,
                    minInizioPianto = minInizioPianto,
                    intensita = intensita,
                    altriSintomi = altriSintomi,
                    tipoPianto = tipoPianto
                )

                _aiState.value = AiUiState.Success(result)

                // Insert into logs
                repository.insertLog(LogEntry(
                    type = "SLEEP", // categorized under sleep/wellbeing
                    timestamp = System.currentTimeMillis(),
                    diaperNotes = "Analisi Pianto AI: ${result.analisi.take(100)}...",
                    aiAnalysisText = result.analisi,
                    aiConfidence = result.confidenza,
                    isAiAnalyzed = true
                ))
            } catch (e: Exception) {
                _aiState.value = AiUiState.Error(e.message ?: "Errore imprevisto durante l'analisi del pianto.")
            }
        }
    }

    fun runDevelopmentCheckup(imageBase64: String, mimeType: String) {
        if (rejectUnavailableAi()) return
        _aiState.value = AiUiState.Loading
        viewModelScope.launch {
            try {
                val profile = repository.getBabyProfile()
                val ageMesi = profile?.let { calculateAgeInMonths(it.birthDateTimestamp) } ?: 4

                val result = repository.analyzeDevelopmentCheckup(
                    imageBase64 = imageBase64,
                    mimeType = mimeType,
                    etaMesi = ageMesi
                )

                _aiState.value = AiUiState.Success(result)
            } catch (e: Exception) {
                _aiState.value = AiUiState.Error(e.message ?: "Errore imprevisto durante il check-up dello sviluppo.")
            }
        }
    }

    fun runRoutineOptimization() {
        if (rejectUnavailableAi()) return
        _aiState.value = AiUiState.Loading
        viewModelScope.launch {
            try {
                val profile = repository.getBabyProfile()
                val ageMesi = profile?.let { calculateAgeInMonths(it.birthDateTimestamp) } ?: 4
                
                // Get logs for the past 7 days
                val logs = repository.getLogsRecent(50)
                val logsText = formatLogsForPrompt(logs)

                val result = repository.generateDailyRoutine(
                    etaMesi = ageMesi,
                    recentLogsText = logsText
                )

                // Save new routine to local database
                val parsedRoutine = parseRoutineFromRecommendations(result.raccomandazioni)
                if (parsedRoutine.isNotEmpty()) {
                    repository.clearRoutine()
                    repository.insertRoutineItems(parsedRoutine)
                }

                _aiState.value = AiUiState.Success(result)
            } catch (e: Exception) {
                _aiState.value = AiUiState.Error(e.message ?: "Errore imprevisto nella pianificazione della routine.")
            }
        }
    }

    private fun parseRoutineFromRecommendations(recs: List<String>): List<RoutineItem> {
        val regex = """(\d{1,2}[:.]\d{2})""".toRegex()
        return recs.mapIndexed { idx, rec ->
            val match = regex.find(rec)
            val time = match?.value?.replace(".", ":") ?: when(idx) {
                0 -> "08:30"
                1 -> "10:30"
                2 -> "13:15"
                3 -> "15:30"
                4 -> "18:30"
                else -> "20:00"
            }
            var label = rec
            if (match != null) {
                label = rec.replace(match.value, "").replace("-", "").replace(":", "").replace("[", "").replace("]", "").trim()
            }
            if (label.length > 30) {
                label = label.take(27) + "..."
            }
            val lowerLabel = label.lowercase()
            val formattedLabel = when {
                lowerLabel.contains("nanna") || lowerLabel.contains("sonno") || lowerLabel.contains("dormi") -> {
                    if (!label.contains("😴")) "😴 $label" else label
                }
                lowerLabel.contains("pappa") || lowerLabel.contains("mangia") || lowerLabel.contains("latte") || lowerLabel.contains("allatta") -> {
                    if (!label.contains("🍼")) "🍼 $label" else label
                }
                lowerLabel.contains("gioco") || lowerLabel.contains("tummy") || lowerLabel.contains("attività") || lowerLabel.contains("attiva") -> {
                    if (!label.contains("🧸")) "🧸 $label" else label
                }
                lowerLabel.contains("bagnetto") || lowerLabel.contains("bagno") -> {
                    if (!label.contains("🛁")) "🛁 $label" else label
                }
                lowerLabel.contains("cambio") || lowerLabel.contains("pannolino") -> {
                    if (!label.contains("💩")) "💩 $label" else label
                }
                else -> label
            }

            RoutineItem(
                time = time,
                label = formattedLabel,
                type = if (lowerLabel.contains("nanna") || lowerLabel.contains("sonno") || lowerLabel.contains("dormi")) "SLEEP" else "FEED"
            )
        }.sortedBy { it.time }
    }

    // Helper utilities
    fun calculateAgeInMonths(birthTimestamp: Long): Int = completedAgeMonths(birthTimestamp)

    private fun formatLogsForPrompt(logs: List<LogEntry>): String {
        if (logs.isEmpty()) return "Nessun dato registrato negli ultimi 7 giorni."
        val sb = StringBuilder()
        val cal = Calendar.getInstance()
        logs.forEachIndexed { index, log ->
            cal.timeInMillis = log.timestamp
            val timeStr = String.format("%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
            val dateStr = String.format("%02d/%02d", cal.get(Calendar.DAY_OF_MONTH), cal.get(Calendar.MONTH) + 1)
            
            when (log.type) {
                "FEED" -> {
                    val feedTypeStr = if (log.feedType == "BREAST") "al seno per ${log.durationMins} min" else "biberon (${log.quantityMl}ml)"
                    sb.append("Giorno $dateStr: Poppata alle $timeStr ($feedTypeStr). Note: ${log.diaperNotes}\n")
                }
                "SLEEP" -> {
                    val durationStr = if (log.isSleepActive) "in corso" else "${log.durationMins} min"
                    sb.append("Giorno $dateStr: Sonno alle $timeStr (Durata: $durationStr). Note: ${log.diaperNotes}\n")
                }
                "DIAPER" -> {
                    sb.append("Giorno $dateStr: Pannolino alle $timeStr [Stato: ${log.diaperStatus}, Colore: ${log.diaperColor}]. Note: ${log.diaperNotes}\n")
                }
                "SOLID" -> {
                    val pappaTypeStr = when (log.pappaType) {
                        "PUREE" -> "Purea"
                        "PIECES" -> "Pezzi"
                        "MERENDA" -> "Merenda"
                        else -> "Altro"
                    }
                    sb.append("Giorno $dateStr: Pappa Solida ($pappaTypeStr) alle $timeStr (${log.quantityMl}ml/g). Note: ${log.diaperNotes}\n")
                }
            }
        }
        return sb.toString()
    }

    fun askFreeQuestion(question: String) {
        if (rejectUnavailableAi()) return
        _aiState.value = AiUiState.Loading
        viewModelScope.launch {
            try {
                val profile = repository.getBabyProfile()
                val ageMesi = profile?.let { calculateAgeInMonths(it.birthDateTimestamp) } ?: 4
                val result = repository.askFreeQuestion(ageMesi, question)
                _aiState.value = AiUiState.Success(result)
            } catch (e: Exception) {
                _aiState.value = AiUiState.Error(e.message ?: "Errore imprevisto durante l'interrogazione dell'assistente.")
            }
        }
    }

    suspend fun askFreeQuestionDirect(question: String): GenitoriAiResult {
        val profile = repository.getBabyProfile()
        val ageMesi = profile?.let { calculateAgeInMonths(it.birthDateTimestamp) } ?: 4
        return repository.askFreeQuestion(ageMesi, question)
    }

    fun generateDynamicInsights() {
        // Intentional no-op until an opt-in AI provider and disclosure are implemented.
        // Never contact a remote service or invent clinical insights after writing a log.
    }

    // Milestones CRUD
    private val _milestoneWriteState = MutableStateFlow<MilestoneWriteState>(MilestoneWriteState.Idle)
    val milestoneWriteState = _milestoneWriteState.asStateFlow()

    fun acknowledgeMilestoneWrite(receipt: MilestoneWriteState) {
        if (receipt is MilestoneWriteState.Saved || receipt is MilestoneWriteState.Unconfirmed) {
            _milestoneWriteState.compareAndSet(receipt, MilestoneWriteState.Idle)
        }
    }

    fun addMilestone(
        title: String,
        description: String?,
        category: String,
        timestamp: Long,
        photoPaths: String = "",
        weightKg: Double? = null,
        heightCm: Double? = null,
        isAiSuggested: Boolean = false
    ): Job? {
        if (title.isBlank()) return null
        val attempt = MilestoneWriteState.Saving()
        if (!_milestoneWriteState.compareAndSet(MilestoneWriteState.Idle, attempt)) return null
        // The accepted write belongs to the ViewModel, not the dialog. A
        // replacement screen cannot submit again while saving or unreviewed.
        return viewModelScope.launch {
            try {
                repository.insertMilestone(
                    Milestone(
                        title = title,
                        description = description,
                        category = category,
                        timestamp = timestamp,
                        photoPaths = photoPaths,
                        weightKg = weightKg,
                        heightCm = heightCm,
                        isAiSuggested = isAiSuggested
                    )
                )
                _milestoneWriteState.compareAndSet(attempt, MilestoneWriteState.Saved(attempt))
            } catch (e: CancellationException) {
                _milestoneWriteState.compareAndSet(attempt, MilestoneWriteState.Unconfirmed(attempt))
                throw e
            } catch (_: Exception) {
                // Commit outcome may be ambiguous. Do not retry an insert
                // until the user has reviewed the local timeline.
                _milestoneWriteState.compareAndSet(attempt, MilestoneWriteState.Unconfirmed(attempt))
            }
        }
    }

    suspend fun deleteMilestone(expected: Milestone): Boolean =
        repository.deleteExistingMilestone(expected)

    fun updateMilestone(expected: Milestone, edited: Milestone) = viewModelScope.launch {
        mutateExistingMilestone { repository.saveExistingMilestone(expected, edited) }
    }

    private suspend fun mutateExistingMilestone(operation: suspend () -> Boolean) {
        val message = try {
            if (operation()) null else "Il ricordo è cambiato o non esiste più. Riapri il dettaglio."
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            "Modifica non confermata. Riapri il dettaglio e verifica il ricordo."
        }
        if (message != null) Toast.makeText(getApplication<Application>(), message, Toast.LENGTH_LONG).show()
    }

    // Growth Record CRUD
    fun addGrowthRecord(
        timestamp: Long,
        weightKg: Double,
        heightCm: Double,
        headCircumferenceCm: Double,
        note: String? = null
    ) {
        viewModelScope.launch {
            repository.insertGrowthRecord(
                GrowthRecord(
                    timestamp = timestamp,
                    weightKg = weightKg,
                    heightCm = heightCm,
                    headCircumferenceCm = headCircumferenceCm,
                    note = note
                )
            )
        }
    }

    suspend fun deleteGrowthRecord(expected: GrowthRecord): Boolean =
        repository.deleteExistingGrowthRecord(expected)

    // Photo Entry CRUD
    suspend fun importPhoto(uri: Uri, caption: String?, tag: String): Boolean {
        if (uri.scheme != "content" || tag !in setOf("MILESTONE", "QUOTIDIANO", "MEDICO", "FAMIGLIA")) return false
        val caller = currentCoroutineContext()
        val application = getApplication<Application>()
        val directory = File(application.filesDir, "photos")
        return photoWriteLock.withLock {
            // Complete bounded staging and index publication together even if the screen goes away.
            // Cancellation is still checked during the input copy, before the index is committed.
            withContext(Dispatchers.IO + NonCancellable) {
                var key: String? = null
                try {
                    caller.ensureActive()
                    val imported = application.contentResolver.openInputStream(uri)?.use { stream ->
                        PhotoAlbumStorage.importJpeg(directory, stream, { caller.ensureActive() }) { file ->
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(file.path, bounds)
                            if (bounds.outMimeType != "image/jpeg" || bounds.outWidth <= 0 ||
                                bounds.outHeight <= 0 || bounds.outWidth.toLong() * bounds.outHeight > 40_000_000L
                            ) {
                                false
                            } else {
                                val sample = BitmapFactory.Options().apply { inSampleSize = 8 }
                                BitmapFactory.decodeFile(file.path, sample)?.let { bitmap ->
                                    bitmap.recycle()
                                    true
                                } ?: false
                            }
                        }.also { key = it }
                    } ?: throw IOException("Foto non leggibile.")
                    caller.ensureActive()
                    repository.insertPhotoEntry(PhotoEntry(localPath = imported,
                        timestamp = System.currentTimeMillis(), caption = caption, tag = tag))
                    true
                } catch (e: Exception) {
                    // A database exception can be ambiguous: do not delete bytes referenced by a committed row.
                    key?.let { imported ->
                        if (runCatching { repository.getAllPhotoEntries().none { it.localPath == imported } }
                                .getOrDefault(false)) {
                            PhotoAlbumStorage.existingPhoto(directory, imported)?.delete()
                        }
                    }
                    if (e is CancellationException) throw e
                    false
                }
            }
        }
    }

    fun deletePhotoEntry(expected: PhotoEntry) {
        viewModelScope.launch {
            val result = try {
                photoWriteLock.withLock {
                    withContext(Dispatchers.IO + NonCancellable) {
                        val entry = expected
                        PhotoAlbumStorage.removeIndexedPhoto(
                            key = entry.localPath,
                            deleteIndexConfirmed = {
                                repository.deleteExistingPhotoEntry(expected)
                            },
                            stillReferenced = {
                                repository.getAllPhotoEntries().any { it.localPath == entry.localPath } ||
                                    repository.getAllMilestones().any {
                                        entry.localPath in it.photoPaths.split(',').map(String::trim)
                                    }
                            },
                            unlink = {
                                PhotoAlbumStorage.unlinkImported(
                                    File(getApplication<Application>().filesDir, "photos"), entry.localPath
                                )
                            },
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                PhotoAlbumStorage.DeleteResult.INDEX_UNCONFIRMED
            }
            val message = when (result) {
                PhotoAlbumStorage.DeleteResult.DELETED -> null
                PhotoAlbumStorage.DeleteResult.INDEX_UNCONFIRMED ->
                    "Eliminazione non confermata. Il file non è stato rimosso."
                PhotoAlbumStorage.DeleteResult.INDEX_REMOVED_FILE_RETAINED ->
                    "Voce rimossa, ma la cancellazione del file locale non è confermata."
                PhotoAlbumStorage.DeleteResult.INDEX_REMOVED_SHARED ->
                    "Voce rimossa; foto conservata perché collegata ad altri ricordi."
                PhotoAlbumStorage.DeleteResult.INDEX_REMOVED_LEGACY ->
                    "Voce rimossa. Eventuali file storici non sono stati modificati."
            }
            if (message != null) Toast.makeText(getApplication<Application>(), message, Toast.LENGTH_LONG).show()
        }
    }
}
