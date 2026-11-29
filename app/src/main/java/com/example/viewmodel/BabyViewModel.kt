package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar

sealed interface AiUiState {
    object Idle : AiUiState
    object Loading : AiUiState
    data class Success(val result: GenitoriAiResult) : AiUiState
    data class Error(val error: String) : AiUiState
}

class BabyViewModel(application: Application) : AndroidViewModel(application) {

    private val babyDao = BabyDatabase.getDatabase(application).babyDao()
    private val repository = BabyRepository(babyDao)

    // UI States
    val babyProfile: StateFlow<BabyProfile?> = repository.babyProfile
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val logEntries: StateFlow<List<LogEntry>> = repository.logEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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

    private val _dailyAdvice = MutableStateFlow<String>("Fino ai 6 mesi, l'allattamento esclusivo al seno fornisce tutti i nutrienti e l'idratazione necessaria. Non è necessario offrire acqua aggiuntiva o camomille.")
    val dailyAdvice: StateFlow<String> = _dailyAdvice.asStateFlow()

    private val _patternInsight = MutableStateFlow<String>("Noah sta seguendo perfettamente la routine 'Sogni d'Oro'. Probabile sveglia tranquilla tra poco.")
    val patternInsight: StateFlow<String> = _patternInsight.asStateFlow()

    private val _motivationalQuote = MutableStateFlow<String>("")
    val motivationalQuote: StateFlow<String> = _motivationalQuote.asStateFlow()

    init {
        // Initialize if empty but do NOT auto-insert profile
        viewModelScope.launch {
            // Check if routine is empty, insert default routine
            val currentRoutine = repository.routineItems.first()
            if (currentRoutine.isEmpty()) {
                val defaultRoutine = listOf(
                    RoutineItem(time = "08:30", label = "🍼 Pappa", type = "FEED"),
                    RoutineItem(time = "10:30", label = "😴 Nanna", type = "SLEEP"),
                    RoutineItem(time = "13:15", label = "🍼 Pappa", type = "FEED"),
                    RoutineItem(time = "15:30", label = "😴 Nanna", type = "SLEEP"),
                    RoutineItem(time = "18:30", label = "🍼 Pappa", type = "FEED")
                )
                repository.insertRoutineItems(defaultRoutine)
            }

            // Check if milestones is empty, insert default milestones
            val currentMilestones = repository.milestones.first()
            if (currentMilestones.isEmpty()) {
                val cal = Calendar.getInstance()
                cal.add(Calendar.DAY_OF_YEAR, -45)
                val m1 = Milestone(
                    title = "Primo Sorriso",
                    description = "Ha fatto un sorriso grandissimo stamattina quando ha visto la mamma!",
                    timestamp = cal.timeInMillis,
                    category = "SOCIALE",
                    photoPaths = "baby_smiling",
                    weightKg = 4.2,
                    heightCm = 54.0,
                    isAiSuggested = false
                )
                cal.add(Calendar.DAY_OF_YEAR, 30) // -15 days ago
                val m2 = Milestone(
                    title = "Inizia a girarsi",
                    description = "Si è girato sulla pancia da solo sul tappeto gioco!",
                    timestamp = cal.timeInMillis,
                    category = "MOTORIO",
                    photoPaths = "baby_playing",
                    weightKg = 5.8,
                    heightCm = 60.2,
                    isAiSuggested = false
                )
                cal.add(Calendar.DAY_OF_YEAR, 8) // -7 days ago
                val m3 = Milestone(
                    title = "Lallazione canora",
                    description = "Ripete sillabe come 'ba-ba' e 'ma-ma' ridendo forte.",
                    timestamp = cal.timeInMillis,
                    category = "LINGUAGGIO",
                    photoPaths = "baby_smiling",
                    weightKg = 6.1,
                    heightCm = 61.5,
                    isAiSuggested = false
                )
                
                // An AI suggested future milestone:
                cal.add(Calendar.DAY_OF_YEAR, 12) // soon
                val m4 = Milestone(
                    title = "Afferrare i giochi",
                    description = "Dovrebbe iniziare ad allungare le mani per afferrare i sonagli autonomamente.",
                    timestamp = cal.timeInMillis,
                    category = "COGNITIVO",
                    photoPaths = "",
                    weightKg = null,
                    heightCm = null,
                    isAiSuggested = true
                )

                repository.insertMilestone(m1)
                repository.insertMilestone(m2)
                repository.insertMilestone(m3)
                repository.insertMilestone(m4)
            }

            // Check if growth records is empty, insert default records
            val currentGrowth = repository.growthRecords.first()
            if (currentGrowth.isEmpty()) {
                val cal = Calendar.getInstance()
                
                // Birth: 4 months ago
                cal.add(Calendar.MONTH, -4)
                repository.insertGrowthRecord(GrowthRecord(timestamp = cal.timeInMillis, weightKg = 3.3, heightCm = 50.5, headCircumferenceCm = 34.0, note = "Misure alla nascita"))
                
                // 1 month
                cal.add(Calendar.MONTH, 1)
                repository.insertGrowthRecord(GrowthRecord(timestamp = cal.timeInMillis, weightKg = 4.2, heightCm = 54.0, headCircumferenceCm = 36.5, note = "Controllo primo mese"))
                
                // 2 months
                cal.add(Calendar.MONTH, 1)
                repository.insertGrowthRecord(GrowthRecord(timestamp = cal.timeInMillis, weightKg = 5.1, heightCm = 57.5, headCircumferenceCm = 38.2, note = "Crescita regolare"))
                
                // 3 months
                cal.add(Calendar.MONTH, 1)
                repository.insertGrowthRecord(GrowthRecord(timestamp = cal.timeInMillis, weightKg = 5.8, heightCm = 60.2, headCircumferenceCm = 39.8, note = "Ottima crescita"))
                
                // 4 months (recent)
                cal.add(Calendar.MONTH, 1)
                repository.insertGrowthRecord(GrowthRecord(timestamp = cal.timeInMillis, weightKg = 6.4, heightCm = 62.5, headCircumferenceCm = 41.2, note = "Visita pediatrica dei 4 mesi"))
            }

            // Check if photo entries are empty, insert default entries
            val currentPhotos = repository.photoEntries.first()
            if (currentPhotos.isEmpty()) {
                val cal = Calendar.getInstance()
                
                cal.add(Calendar.DAY_OF_YEAR, -45)
                repository.insertPhotoEntry(PhotoEntry(localPath = "baby_smiling", timestamp = cal.timeInMillis, caption = "Che splendido sorriso mattutino!", tag = "MILESTONE"))
                
                cal.add(Calendar.DAY_OF_YEAR, 15)
                repository.insertPhotoEntry(PhotoEntry(localPath = "baby_sleeping", timestamp = cal.timeInMillis, caption = "Nanna pomeridiana sul lettone", tag = "QUOTIDIANO"))
                
                cal.add(Calendar.DAY_OF_YEAR, 15)
                repository.insertPhotoEntry(PhotoEntry(localPath = "baby_playing", timestamp = cal.timeInMillis, caption = "Esplorando i giochini nuovi", tag = "FAMIGLIA"))
            }
            generateDynamicInsights()
        }
    }

    private suspend fun addSampleLogs() {
        val now = System.currentTimeMillis()
        val hour = 3600000L
        
        // Day 1 logs (mocked for past 24-48 hours)
        repository.insertLog(LogEntry(
            type = "FEED",
            timestamp = now - 24 * hour,
            quantityMl = 120,
            diaperNotes = "Poppata mattutina tranquilla"
        ))
        repository.insertLog(LogEntry(
            type = "DIAPER",
            timestamp = now - 22 * hour,
            diaperStatus = "WET",
            diaperColor = "Giallo chiaro"
        ))
        repository.insertLog(LogEntry(
            type = "SLEEP",
            timestamp = now - 20 * hour,
            durationMins = 90,
            diaperNotes = "Nanna mattutina regolare"
        ))
        repository.insertLog(LogEntry(
            type = "FEED",
            timestamp = now - 18 * hour,
            quantityMl = 130,
            diaperNotes = "Molto affamato"
        ))
        repository.insertLog(LogEntry(
            type = "DIAPER",
            timestamp = now - 15 * hour,
            diaperStatus = "BOTH",
            diaperColor = "Giallo senape",
            diaperNotes = "Morbida"
        ))
        repository.insertLog(LogEntry(
            type = "SLEEP",
            timestamp = now - 14 * hour,
            durationMins = 120,
            diaperNotes = "Sonno pomeridiano profondo"
        ))
        repository.insertLog(LogEntry(
            type = "FEED",
            timestamp = now - 10 * hour,
            quantityMl = 140
        ))
        repository.insertLog(LogEntry(
            type = "SLEEP",
            timestamp = now - 4 * hour,
            durationMins = 45
        ))
        repository.insertLog(LogEntry(
            type = "FEED",
            timestamp = now - 2 * hour,
            quantityMl = 120
        ))
    }

    // Profile updates
    fun updateProfile(name: String, birthDateMs: Long, feedingType: String, isMale: Boolean = true) {
        viewModelScope.launch {
            val updated = BabyProfile(
                id = 1,
                name = name,
                birthDateTimestamp = birthDateMs,
                feedingType = feedingType,
                isMale = isMale
            )
            repository.insertBabyProfile(updated)
            generateDynamicInsights()
        }
    }

    fun completeOnboarding(name: String, birthDateMs: Long, isMale: Boolean) {
        viewModelScope.launch {
            val profile = BabyProfile(
                id = 1,
                name = name,
                birthDateTimestamp = birthDateMs,
                feedingType = "MIXED",
                isMale = isMale
            )
            repository.insertBabyProfile(profile)
            addSampleLogs()
            generateDynamicInsights()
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

    fun startSleep(timestamp: Long = System.currentTimeMillis(), notes: String = "") {
        viewModelScope.launch {
            repository.insertLog(LogEntry(
                type = "SLEEP",
                timestamp = timestamp,
                isSleepActive = true,
                diaperNotes = notes
            ))
            generateDynamicInsights()
        }
    }

    fun stopSleep(timestamp: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            val activeSleep = logEntries.value.firstOrNull { it.type == "SLEEP" && it.isSleepActive }
            if (activeSleep != null) {
                val diffMins = ((timestamp - activeSleep.timestamp) / 60000L).toInt().coerceAtLeast(1)
                repository.insertLog(activeSleep.copy(
                    isSleepActive = false,
                    sleepEndTime = timestamp,
                    durationMins = diffMins
                ))
            }
            generateDynamicInsights()
        }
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

    fun deleteLog(id: Long) {
        viewModelScope.launch {
            repository.deleteLogById(id)
            generateDynamicInsights()
        }
    }

    fun clearAllLogs() {
        viewModelScope.launch {
            repository.clearAllLogs()
            generateDynamicInsights()
        }
    }

    fun resetAiState() {
        _aiState.value = AiUiState.Idle
    }

    // AI Executions
    fun runDiaperAnalysis(imageBase64: String, mimeType: String, notes: String) {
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
    fun calculateAgeInMonths(birthTimestamp: Long): Int {
        val birthCal = Calendar.getInstance().apply { timeInMillis = birthTimestamp }
        val nowCal = Calendar.getInstance()
        var months = (nowCal.get(Calendar.YEAR) - birthCal.get(Calendar.YEAR)) * 12 +
                nowCal.get(Calendar.MONTH) - birthCal.get(Calendar.MONTH)
        if (nowCal.get(Calendar.DAY_OF_MONTH) < birthCal.get(Calendar.DAY_OF_MONTH)) {
            months--
        }
        return if (months < 0) 0 else months
    }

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
        viewModelScope.launch {
            try {
                val profile = repository.getBabyProfile() ?: return@launch
                val ageMesi = calculateAgeInMonths(profile.birthDateTimestamp)
                val logs = repository.getLogsRecent(20)
                val logsText = formatLogsForPrompt(logs)

                launch {
                    try {
                        val advice = repository.generateDailyAdvice(profile.name, ageMesi, logsText)
                        if (advice.isNotBlank()) {
                            _dailyAdvice.value = advice
                        }
                    } catch (e: Exception) {
                        Log.e("BabyViewModel", "Error generating dynamic advice", e)
                    }
                }

                launch {
                    try {
                        val insight = repository.generatePatternInsight(profile.name, ageMesi, logsText)
                        if (insight.isNotBlank()) {
                            _patternInsight.value = insight
                        }
                    } catch (e: Exception) {
                        Log.e("BabyViewModel", "Error generating pattern insight", e)
                    }
                }

                launch {
                    try {
                        val quote = repository.generateMotivationalQuote(profile.name, ageMesi, logsText)
                        if (quote.isNotBlank()) {
                            _motivationalQuote.value = quote
                        }
                    } catch (e: Exception) {
                        Log.e("BabyViewModel", "Error generating motivational quote", e)
                    }
                }
            } catch (e: Exception) {
                Log.e("BabyViewModel", "Failed to generate dynamic insights", e)
            }
        }
    }

    // Milestones CRUD
    fun addMilestone(
        title: String,
        description: String?,
        category: String,
        timestamp: Long,
        photoPaths: String = "",
        weightKg: Double? = null,
        heightCm: Double? = null,
        isAiSuggested: Boolean = false
    ) {
        viewModelScope.launch {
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
        }
    }

    fun deleteMilestone(id: Long) {
        viewModelScope.launch {
            repository.deleteMilestoneById(id)
        }
    }

    fun updateMilestone(milestone: Milestone) {
        viewModelScope.launch {
            repository.insertMilestone(milestone)
        }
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

    fun deleteGrowthRecord(id: Long) {
        viewModelScope.launch {
            repository.deleteGrowthRecordById(id)
        }
    }

    // Photo Entry CRUD
    fun addPhotoEntry(
        localPath: String,
        timestamp: Long,
        caption: String? = null,
        milestoneId: Long? = null,
        tag: String
    ) {
        viewModelScope.launch {
            repository.insertPhotoEntry(
                PhotoEntry(
                    localPath = localPath,
                    timestamp = timestamp,
                    caption = caption,
                    milestoneId = milestoneId,
                    tag = tag
                )
            )
        }
    }

    fun deletePhotoEntry(id: Long) {
        viewModelScope.launch {
            repository.deletePhotoEntryById(id)
        }
    }
}
