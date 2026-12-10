# GenitoriAI — dati e SDK, matrice preliminare

**SOURCE_ONLY_DATA_FLOW_INVENTORY / NOT APPROVED.** `riccardopinato/ParentsAI@ac01f55ceee050481abcd8d9db740157814e081d`. NON è una dichiarazione Data Safety inviata in Play Console né una privacy policy pubblica.

| Campo | Rischio da verificare su artifact e runtime |
|---|---|
| 1 | Dati di minori: nomi, date, crescita, routine, tappe e foto nel diario/Room. Minimizzazione, accesso, retention, cancellazione e categorie di dati sensibili. |
| 2 | Firebase AI e App Check inclusi nelle dipendenze, con GeminiService nel codice: ispezionare i prompt e i possibili invii di dati di minori; nessun consenso o flusso remoto attestato. |
| 3 | Allegati/foto e backup manuali: verificare SAF/Photo Picker, permessi, destinazioni condivise, dati nei backup e ripristino. |
| 4 | Destinatari genitori/caregiver, ma dati su minori trattati: dichiarazione Target Audience, DPA/subprocessor, eventuale DPIA e policy specifica. |

Fonti lette: `README.md`, `PRODUCT_BIBLE.md`, `app/build.gradle.kts`, `app/src/main/java/com/example/data/BabyDatabase.kt`, `app/src/main/java/com/example/data/GeminiService.kt`.

- [ ] Merged manifest, SDK transitivi, dati su dispositivo e remoti, retention/cancellazione, traffico endpoint e backup con AAB esatto.
- [ ] Informativa specifica HTTPS e in-app, eventuale account deletion web/in-app, valutazione giuridica sui dati personali e i dati dei minori dove presenti.
- [ ] Nessuna affermazione di zero raccolta, cloud attivo o cifratura end-to-end senza verifiche del candidato.
- [ ] Tutti i gate del Release Kit conservano lo stato NOT_VERIFIED o N/A solo dichiarato.
