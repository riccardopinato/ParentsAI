package com.example.data

import kotlinx.coroutines.flow.Flow

class BabyRepository(private val babyDao: BabyDao) {

    val babyProfile: Flow<BabyProfile?> = babyDao.getBabyProfileFlow()
    val logEntries: Flow<List<LogEntry>> = babyDao.getLogsFlow()
    val routineItems: Flow<List<RoutineItem>> = babyDao.getRoutineFlow()
    val milestones: Flow<List<Milestone>> = babyDao.getMilestonesFlow()
    val growthRecords: Flow<List<GrowthRecord>> = babyDao.getGrowthRecordsFlow()
    val photoEntries: Flow<List<PhotoEntry>> = babyDao.getPhotoEntriesFlow()

    suspend fun getBabyProfile(): BabyProfile? {
        return babyDao.getBabyProfile()
    }

    suspend fun insertBabyProfile(profile: BabyProfile) {
        babyDao.insertBabyProfile(profile)
    }

    suspend fun insertInitialProfile(profile: BabyProfile): Boolean =
        babyDao.insertInitialProfile(profile) != -1L

    suspend fun saveExistingBabyProfile(expected: BabyProfile, name: String, birthDateMs: Long, feedingType: String, isMale: Boolean): Boolean =
        babyDao.saveExistingBabyProfile(expected, name, birthDateMs, feedingType, isMale)

    suspend fun insertLog(entry: LogEntry) {
        babyDao.insertLog(entry)
    }

    suspend fun startSleepTimer(timestamp: Long, notes: String): Boolean =
        babyDao.startSleepTimer(timestamp, notes)

    suspend fun stopSleepTimer(timestamp: Long, expectedId: Long?): Boolean =
        babyDao.stopSleepTimer(timestamp, expectedId)

    suspend fun saveExistingLog(expected: LogEntry, edit: DiaryLogEdit): DiaryLogSaveResult =
        babyDao.saveExistingLog(expected, edit)

    suspend fun deleteExistingLog(expected: LogEntry): Boolean =
        babyDao.deleteExistingLog(expected)

    suspend fun clearExistingLogs(expected: List<LogEntry>): Boolean =
        babyDao.clearExistingLogs(expected)

    suspend fun getLogsRecent(limit: Int): List<LogEntry> {
        return babyDao.getLogsRecent(limit)
    }

    suspend fun insertRoutineItem(item: RoutineItem) {
        babyDao.insertRoutineItem(item)
    }

    suspend fun insertRoutineItems(items: List<RoutineItem>) {
        babyDao.insertRoutineItems(items)
    }

    suspend fun saveManualRoutine(expected: RoutineItem?, time: String, label: String, type: String): Boolean =
        babyDao.saveManualRoutine(expected, time, label, type)

    suspend fun deleteManualRoutine(expected: RoutineItem): Boolean =
        babyDao.deleteManualRoutine(expected)

    suspend fun clearRoutine() {
        babyDao.clearRoutine()
    }

    // Milestones
    suspend fun insertMilestone(milestone: Milestone) {
        babyDao.insertMilestone(milestone)
    }

    suspend fun deleteMilestoneById(id: Long) {
        babyDao.deleteMilestoneById(id)
    }

    suspend fun saveExistingMilestone(expected: Milestone, edited: Milestone): Boolean =
        babyDao.saveExistingMilestone(expected, edited)

    suspend fun deleteExistingMilestone(expected: Milestone): Boolean =
        babyDao.deleteExistingMilestone(expected)

    suspend fun clearAllMilestones() {
        babyDao.clearAllMilestones()
    }

    // Growth Records
    suspend fun insertGrowthRecord(record: GrowthRecord) {
        babyDao.insertGrowthRecord(record)
    }

    suspend fun deleteExistingGrowthRecord(expected: GrowthRecord): Boolean =
        babyDao.deleteExistingGrowthRecord(expected)

    suspend fun clearAllGrowthRecords() {
        babyDao.clearAllGrowthRecords()
    }

    // Photo Entries
    suspend fun getAllPhotoEntries(): List<PhotoEntry> = babyDao.getAllPhotoEntries()

    suspend fun getAllMilestones(): List<Milestone> = babyDao.getAllMilestones()

    suspend fun insertPhotoEntry(entry: PhotoEntry) {
        babyDao.insertPhotoEntry(entry)
    }

    suspend fun deletePhotoEntryById(id: Long) {
        babyDao.deletePhotoEntryById(id)
    }

    suspend fun deleteExistingPhotoEntry(expected: PhotoEntry): Boolean =
        babyDao.deleteExistingPhotoEntry(expected)

    suspend fun clearAllPhotoEntries() {
        babyDao.clearAllPhotoEntries()
    }

    // AI Functions calling GeminiClient
    suspend fun analyzeDiaper(
        imageBase64: String,
        mimeType: String,
        etaMesi: Int,
        tipoAlimentazione: String,
        altriSintomi: String
    ): GenitoriAiResult {
        val prompt = """
            Analizza questa foto del pannolino del mio bambino.
            Descrivi:
            - Colore e consistenza del contenuto
            - Se rientra nella norma per un bambino di $etaMesi mesi alimentato con $tipoAlimentazione
            - Se ci sono segnali che richiedono attenzione medica (sangue, muco, colore bianco/grigio/nero, consistenza anomala)
            - Confronto con la scala di Bristol per feci infantili (o la sua applicazione generica neonatale)

            Il bambino ha $etaMesi mesi, è alimentato con $tipoAlimentazione, e ha questi altri sintomi osservati: $altriSintomi.

            IMPORTANTE: SEGNALA SEMPRE di consultare il pediatra per qualsiasi dubbio o anomalia. Non dare diagnosi assolute.
            Fornisci l'output rigorosamente in formato JSON con la struttura concordata:
            {
              "analisi": "descrizione dettagliata colore, consistenza, adeguatezza per l'età, scala di Bristol",
              "confidenza": "alta|media|bassa",
              "raccomandazioni": ["consiglio 1", "consiglio 2", "consiglio 3"],
              "alert": "testo dell'allerta medica se rilevante (es. muco, sangue, feci chiare), altrimenti null",
              "condivisibile": "frase breve, rassicurante e divertente da condividere (max 150 caratteri)"
            }
        """.trimIndent()

        val systemInstruction = """
            Sei un assistente AI esperto in pediatria neonatale e supporto ai genitori ("GenitoriAI").
            Il tuo scopo è fornire rassicurazioni empatiche, analisi basate su evidenze scientifiche pediatriche (come OMS, AAP),
            e avvisi preventivi senza mai sostituirti al pediatra. Rispondi in italiano in formato JSON valido.
        """.trimIndent()

        return GeminiClient.generateContent(prompt, systemInstruction, imageBase64, mimeType)
    }

    suspend fun analyzeCry(
        etaMesi: Int,
        minUltimaPoppata: Int,
        mlPoppata: Int,
        minUltimoSonno: Int,
        durataSonnoMin: Int,
        minUltimoCambio: Int,
        minInizioPianto: Int,
        intensita: String,
        altriSintomi: String,
        tipoPianto: String
    ): GenitoriAiResult {
        val prompt = """
            Ho registrato il pianto del mio bambino. Analizzalo e identifica la probabile causa.

            Contesto:
            - Età del bambino: $etaMesi mesi
            - Ultima poppata: $minUltimaPoppata minuti fa (ha mangiato $mlPoppata ml o equivalente)
            - Ultimo sonno: $minUltimoSonno minuti fa (ha dormito $durataSonnoMin minuti)
            - Ultimo cambio pannolino: $minUltimoCambio minuti fa
            - Il pianto è iniziato: $minInizioPianto minuti fa
            - Intensità: $intensita
            - Altri sintomi osservati: $altriSintomi
            - Descrizione acustica del pianto: $tipoPianto

            Classifica le probabili cause in ordine di probabilità (es. Fame, Sonno/Stanchezza, Coliche, Pannolino sporco, Bisogno di contatto) e fornisci suggerimenti immediati per calmare il bambino.

            IMPORTANTE: SEGNALA SEMPRE di consultare il pediatra per pianti inconsolabili o se associati a febbre/altri sintomi.
            Fornisci l'output rigorosamente in formato JSON con la struttura concordata:
            {
              "analisi": "descrizione dettagliata delle cause probabili basata sui tempi e la descrizione acustica",
              "confidenza": "alta|media|bassa",
              "raccomandazioni": ["suggerimento calmante 1", "suggerimento calmante 2", "suggerimento calmante 3"],
              "alert": "testo dell'allerta se l'intensità è inconsolabile o se ci sono altri sintomi, altrimenti null",
              "condivisibile": "frase breve e simpatica da condividere sui social (max 150 caratteri)"
            }
        """.trimIndent()

        val systemInstruction = """
            Sei "GenitoriAI", assistente pediatrico empatico. Analizzi i parametri del pianto e del contesto temporale per identificare i bisogni del neonato.
            Formula raccomandazioni pratiche ed empatiche basate su linee guida internazionali (OMS, AAP). Rispondi in italiano in formato JSON.
        """.trimIndent()

        return GeminiClient.generateContent(prompt, systemInstruction)
    }

    suspend fun generateDailyRoutine(
        etaMesi: Int,
        recentLogsText: String
    ): GenitoriAiResult {
        val prompt = """
            Ecco i dati degli ultimi 7 giorni del mio bambino di $etaMesi mesi:
            
            $recentLogsText

            Analizza questi pattern e:
            1. Identifica la routine prevalente (orari medi di fame e sonno)
            2. Suggerisci la routine ottimale per oggi, con orari precisi
            3. Identifica eventuali anomalie o trend preoccupanti (es. riduzione sonno, aumento fame)
            4. Suggerisci aggiustamenti per migliorare la qualità del sonno notturno

            Fornisci l'output rigorosamente in formato JSON con la struttura concordata:
            {
              "analisi": "descrizione dettagliata della routine prevalente identificata e del piano di routine per oggi con orari precisi di nanna, pappa e attività",
              "confidenza": "alta|media|bassa",
              "raccomandazioni": ["consiglio routine 1", "consiglio routine 2", "consiglio routine 3"],
              "alert": "segnali o anomalie rilevate nei pattern o null se tutto regolare",
              "condivisibile": "frase d'impatto e felice da condividere sulla routine perfetta generata dall'AI (max 150 caratteri)"
            }
        """.trimIndent()

        val systemInstruction = """
            Sei "GenitoriAI". Analizzi storici di sonno e alimentazione di neonati per prevedere ritmi ottimali e finestre di sonno/fame.
            Aiuta i genitori a impostare abitudini sane seguendo i ritmi circadiani e le linee guida pediatriche. Rispondi in italiano in formato JSON.
        """.trimIndent()

        return GeminiClient.generateContent(prompt, systemInstruction)
    }

    suspend fun analyzeDevelopmentCheckup(
        imageBase64: String,
        mimeType: String,
        etaMesi: Int
    ): GenitoriAiResult {
        val prompt = """
            Allego una foto del mio bambino di $etaMesi mesi.

            Confronta il suo aspetto con i benchmark di sviluppo tipici per questa età, verificando:
            - Tono muscolare e postura (adeguati all'età?)
            - Turgore della pelle e idratazione (segni di disidratazione?)
            - Colorito (ittero residuo? pallore? cianosi?)
            - Occhi (allineamento, presenza di secrezioni)
            - Bocca e labbra (segni di mughetto o disidratazione?)
            - Eventuali eruzioni cutanee visibili (descrivi e classifica)

            IMPORTANTE: NON fornire diagnosi. Segnala solo eventuali osservazioni che potrebbero meritare un controllo pediatrico.
            Fornisci l'output rigorosamente in formato JSON con la struttura concordata:
            {
              "analisi": "analisi accurata degli aspetti visivi del neonato relativi ai benchmark di sviluppo per $etaMesi mesi",
              "confidenza": "alta|media|bassa",
              "raccomandazioni": ["consiglio sviluppo 1", "consiglio sviluppo 2", "consiglio sviluppo 3"],
              "alert": "segnala anomalie visibili (es. occhi disallineati, secrezioni sospette, eritemi estesi) o null se tutto ottimale",
              "condivisibile": "frase entusiasta sui progressi del bambino da condividere sui social (max 150 caratteri)"
            }
        """.trimIndent()

        val systemInstruction = """
            Sei "GenitoriAI", un assistente AI specializzato in pediatria neonatale. Aiuti i genitori a verificare i passaggi evolutivi visivi (postura, cute, riflessi visibili) con occhio rassicurante e professionale, citando fonti scientifiche ufficiali. Rispondi in italiano in formato JSON.
        """.trimIndent()

        return GeminiClient.generateContent(prompt, systemInstruction, imageBase64, mimeType)
    }

    suspend fun askFreeQuestion(
        etaMesi: Int,
        question: String
    ): GenitoriAiResult {
        val prompt = """
            Il genitore chiede: "$question"

            Il bambino ha $etaMesi mesi. Rispondi in modo empatico, personalizzato per la sua età ($etaMesi mesi) e scientificamente fondato secondo le linee guida pediatriche (OMS, AAP).
            Fornisci l'output rigorosamente in formato JSON con la struttura concordata:
            {
              "analisi": "la tua risposta dettagliata, calda, empatica e personalizzata",
              "confidenza": "alta",
              "raccomandazioni": ["consiglio pratico 1", "consiglio pratico 2", "consiglio pratico 3"],
              "alert": "avviso medico o precauzione se la domanda riguarda sintomi clinici o argomenti di potenziale pericolo (febbre, soffocamento, letargia ecc.), altrimenti null",
              "condivisibile": "frase breve, rassicurante e carina da condividere (max 150 caratteri)"
            }
        """.trimIndent()

        val systemInstruction = """
            Sei "GenitoriAI", un assistente AI esperto in pediatria neonatale e supporto genitoriale. 
            Il tuo obiettivo è guidare e supportare mamma e papà con risposte pratiche, rassicuranti ed empatiche.
            Non sostituirti mai al pediatra. Rispondi sempre in italiano in formato JSON valido.
        """.trimIndent()

        return GeminiClient.generateContent(prompt, systemInstruction)
    }

    suspend fun generateDailyAdvice(
        babyName: String,
        etaMesi: Int,
        recentLogsText: String
    ): String {
        val prompt = """
            Genera un singolo consiglio pediatrico breve e pratico (massimo 2-3 frasi rassicuranti ed empatiche) per i genitori di $babyName, che ha $etaMesi mesi.
            Il consiglio deve basarsi sulle linee guida pediatriche ufficiali (OMS, AAP).
            Se ci sono dati recenti, tienine conto brevemente, altrimenti fornisci un consiglio generale adatto all'età di $etaMesi mesi.
            Dati recenti di $babyName:
            $recentLogsText
            
            Restituisci SOLO il testo del consiglio, senza prefissi, introduzioni o JSON. Sii conciso e diretto. Rispondi in italiano.
        """.trimIndent()

        val systemInstruction = "Sei un pediatra empatico che dà consigli utili e brevi basati sulle linee guida dell'OMS e dell'AAP."

        return GeminiClient.generateRawContent(prompt, systemInstruction)
    }

    suspend fun generatePatternInsight(
        babyName: String,
        etaMesi: Int,
        recentLogsText: String
    ): String {
        val prompt = """
            Analizza l'attività recente di $babyName ($etaMesi mesi) e genera una singola osservazione di pattern utile e intelligente per il genitore (massimo 2-3 frasi brevi).
            Ad esempio: "Negli ultimi 3 giorni $babyName si addormenta 40 min dopo la poppata delle 20: prova ad anticipare la nanna di 10 min".
            Sii specifico se ci sono dati nello storico recente, altrimenti basati sull'età per fornire un'osservazione sui pattern tipici di sonno/fame.
            Dati recenti:
            $recentLogsText
            
            Restituisci SOLO il testo dell'osservazione di pattern, senza prefissi, introduzioni o JSON. Sii conciso e rispondi in italiano.
        """.trimIndent()

        val systemInstruction = "Sei un assistente AI attento che analizza i pattern di sonno e pappa del neonato per consigliare piccoli aggiustamenti orari ai genitori."

        return GeminiClient.generateRawContent(prompt, systemInstruction)
    }

    suspend fun generateMotivationalQuote(
        babyName: String,
        etaMesi: Int,
        recentLogsText: String
    ): String {
        val prompt = """
            Genera un breve messaggio motivazionale ed empatico personalizzato (1-2 frasi calde ed incoraggianti) per i genitori di $babyName ($etaMesi mesi) da visualizzare nella loro cartolina condivisibile di oggi.
            Se il bambino ha fatto diverse pappe o dormito bene oggi (vedi dati recenti), elogiali per la cura, altrimenti offri parole dolci di supporto per superare la stanchezza genitoriale.
            Dati recenti:
            $recentLogsText
            
            Restituisci SOLO il testo del messaggio (massimo 150 caratteri), senza virgolette esterne, prefissi o JSON. Rispondi in italiano.
        """.trimIndent()

        val systemInstruction = "Sei un assistente genitoriale empatico che infonde fiducia, calore e supporto ai neo-genitori."

        return GeminiClient.generateRawContent(prompt, systemInstruction)
    }
}
