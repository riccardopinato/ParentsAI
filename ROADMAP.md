# ParentsAI — Roadmap operativa

Baseline applicativa: Kotlin + Jetpack Compose + Room. Product Bible aggiornata 2026-11-29. Separare codice presente da funzionalità validate.

## CURRENT_STEP — Sprint 0 · Build riproducibile e primo avvio sicuro

**Obiettivo:** preservare il prototipo e ottenere un primo avvio senza dati fittizi, inferenze cliniche simulate o perdita silenziosa dei dati.

- [ ] Build debug riproducibile: JDK 21, Gradle 9.3.1, Android SDK 36.1; verificare wrapper o runner.
- [ ] Eseguire `:app:assembleDebug` e `:app:testDebugUnitTest` con log tracciabili.
- [ ] Rimuovere la semina automatica di log, traguardi, crescita, foto e orari dal profilo reale; predisporre demo separata solo per test.
- [ ] Disattivare chiamate AI remote e risposte cliniche fittizie fino a consenso/backend dedicati.
- [ ] Eliminare fallback distruttivo delle migrazioni Room: un database preesistente non deve essere cancellato silenziosamente.
- [ ] Bloccare ripristino ZIP legacy non verificato, senza rimuovere esportazione; ripristino sicuro nello Sprint 2.
- [ ] Test su emulatore/dispositivo: creare un profilo, aggiungere pappa/nanna/pannolino in modalità aereo, riavviare e verificarne la persistenza.

**Definition of Done:** build/test tracciati, percorso offline provato, nessun dato simulato nei record di produzione, nessun servizio AI contattato, elenco gap reale. Non dichiarare DONE con sole modifiche sorgente.

## Sprint 1 · Diario, Home e registrazioni rapide

- [ ] Onboarding nome, nascita, sesso, alimentazione; età civile corretta e segno zodiacale opzionale.
- [ ] Hero card sonno live; verificare persistenza timer dopo chiusura/riavvio.
- [ ] Griglia 2×2 Pappa / Nanna / Pannolino / Svezzamento, con inserimento, modifica e cancellazione.
- [ ] Registro cronologico con filtri, dettagli, giorni e tipi.
- [ ] Riepilogo reale dei progressi e cronologia priva di dati inventati.
- [ ] Accessibilità 360dp, font grandi, uso con una mano.

## Sprint 2 · Routine, backup e data safety

- [ ] Routine manuali modificabili e timeline «Oggi consigliamo» non prescrittiva.
- [ ] Migrazioni Room da schemi legacy realmente noti; nessun fallback distruttivo.
- [ ] Backup ZIP light/full con versione, manifest, checksum, limiti dimensioni ed elenco file consentiti.
- [ ] Import inspect-first, staging e snapshot di sicurezza; transazione atomica o percorso rollback-safe.
- [ ] Protezione foto, esportazione intenzionale, cancellazione e test di ripristino da archivio corrotto/sospetto.
- [ ] Audit dei backup di sistema e delle migrazioni su dispositivo.

## Sprint 3 · Baby Book verificato

- [ ] Crescita: grafici, misure reali, correzioni, dati mancanti.
- [ ] Milestones: storico manuale per categoria, timeline, eliminazione/ripristino.
- [ ] Album: import foto, categorie, referenze corrette, media senza orfani.
- [ ] Nessuna misurazione, ricordo o foto placeholder persistita nell'archivio reale.

## Sprint 4 · Copilota AI con consenso

- [ ] Progettare contesto e confini per Chat, Pianto, Pannolino e Ottimizzatore Routine.
- [ ] Informativa e consenso espliciti, disattivati per default; nessuna chiave provider client-side.
- [ ] Backend/proxy dedicato, log minimizzati, policy di conservazione, revoca ed eliminazione.
- [ ] Test di sicurezza medica: incertezza, segnali d'allarme, nessuna diagnosi, nessuna rassicurazione infondata.
- [ ] AI non disponibile = stato dichiarato, non risultato inventato.

## Sprint 5 · Condivisione, Premium e design 2026/27

- [ ] Condivisione manuale di routine e riepiloghi, senza esporre contenuti in automatico.
- [ ] Eventuale account/caregiver condivisi solo con consenso, revoca e test dei permessi.
- [ ] Definizione monetizzazione Premium senza pubblicità nel diario.
- [ ] Redesign delle schermate, partendo dal catalogo Design-App e preservando leggibilità/accessibilità.

## Sprint 6 · QA, APK e distribuzione

- [ ] Unit/instrumented test, percorso in modalità aereo, dataset preesistenti e backup.
- [ ] Screenshot reali e test UI, performance, crash e accessibilità.
- [ ] APK installabile con identità di firma stabile, prova aggiornamento senza perdita dati.
- [ ] Valutazione separata per eventuale pubblicazione Google Play.

## Backlog e limiti

**Non implementare implicitamente:** account cloud, condivisione multi-caregiver, Gemini o altri servizi AI remoti, acquisti e pubblicazione Store. Le funzionalità sono nell'obiettivo finale, non autorizzazione automatica a creare servizi esterni o costi.
