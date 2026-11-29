# Roadmap

## CURRENT_STEP — Sprint 0 · Fondamenta Android

- Obiettivo: ottenere una build debug riproducibile della bozza importata.
- Moduli: configurazione Gradle, app Android, test esistenti e documentazione di avvio.
- Dipendenze: JDK 21 nell'ambiente cloud, Gradle 9.3.1, Android SDK 36.1 e chiave locale di debug.
- Verifiche: eseguire `:app:assembleDebug` e `:app:testDebugUnitTest`. Su dispositivo o emulatore, creare un profilo fittizio, aggiungere un evento in modalità aereo, riavviare e ritrovarlo nel diario.
- Esclusioni: nuove schermate, servizi cloud, Gemini e credenziali di produzione.
- Definition of Done: build e test ripetibili, esito del test su dispositivo documentato, blocchi aperti registrati prima di passare allo sprint successivo.

## Sprint 1 · Diario quotidiano

Ridurre gli attriti nella registrazione e consultazione degli eventi. Verificare modifica, cancellazione, cronologia, cambio giorno, testo ingrandito e persistenza dopo il riavvio usando profili fittizi.

## Sprint 2 · Routine e protezione dei dati

Verificare routine, aggiornamenti Room, esportazione e ripristino su un database preesistente. Definire cancellazione e comportamento dei backup. Il rilascio richiede assenza di perdita dati nei percorsi provati e una verifica su dispositivo Android.
