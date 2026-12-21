# GenitoriAI — dati e SDK, matrice preliminare

**SOURCE_ONLY_DATA_FLOW_INVENTORY / NOT APPROVED.** `riccardopinato/ParentsAI@036636a30c0873b6ff306fc5ddf6a7f286b6c317`. NON è una dichiarazione Data Safety inviata in Play Console né una privacy policy pubblica.

| Campo | Rischio da verificare su artifact e runtime |
|---|---|
| 1 | Dati di minori: nomi, date, crescita, routine, tappe e foto nel diario/Room. Minimizzazione, accesso, retention, cancellazione e categorie di dati sensibili. |
| 2 | Copilota AI disattivato. Firebase AI/App Check non figurano nelle dipendenze dichiarate e il manifest rimuove `INTERNET` anche quando ereditato. Retrofit/OkHttp/Coil restano nelle dipendenze: la loro presenza non prova traffico. Lo smoke offline verifica l’APK Debug installato, non l’AAB firmato. |
| 3 | Foto: selezione `GetContent` / fotocamera e dichiarazioni media/storage ancora presenti; qualificare permessi e possibile Photo Picker. Backup ZIP e condivisione: espliciti, tramite scelta del destinatario; lo ZIP può contenere dati di minori. Non considerare il ripristino legacy disponibile. |
| 4 | Destinatari genitori/caregiver, ma dati su minori trattati: dichiarazione Target Audience, DPA/subprocessor, eventuale DPIA e policy specifica. |

Fonti lette: manifest dell’app, `app/build.gradle.kts`, `MainActivity.kt`, `SettingsScreen.kt`, `BackupService.kt`, Product Bible e [smoke Android Debug offline sul candidato #6](https://github.com/riccardopinato/ParentsAI/actions/runs/50311735724). `allowBackup=false`; le regole XML escludono dati da cloud backup e device transfer. Verificare su dispositivo / produttore: non è una garanzia D2D.

- [ ] Merged manifest, SDK transitivi, dati su dispositivo e remoti, retention/cancellazione, traffico endpoint e backup con AAB esatto.
- [ ] Informativa specifica HTTPS e in-app, eventuale account deletion web/in-app, valutazione giuridica sui dati personali e i dati dei minori dove presenti.
- [ ] Nessuna affermazione di zero raccolta, cloud attivo o cifratura end-to-end senza verifiche del candidato.
- [ ] Tutti i gate del Release Kit conservano lo stato NOT_VERIFIED o N/A solo dichiarato.
