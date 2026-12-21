# GenitoriAI — blocchi Android e QA prima di Play

Fonte `036636a30c0873b6ff306fc5ddf6a7f286b6c317`, package storico `com.aistudio.genitoriai.vpxmbq`. Stato `SOURCE_ONLY_RELEASE_GAPS`, nessun AAB certificato.

- [ ] Android Gradle targetSdk=36, compileSdk 36.1, package com.aistudio.genitoriai.vpxmbq e versionCode=1; firma production e stabilità del package non provate.
- [ ] La configurazione di debug richiede debug.keystore locale; il file `.env.example` usa valori dimostrativi: non confondere credenziali demo con segreti di produzione.
- [ ] Riconciliare merged manifest, SDK transitivi e traffico sul candidato AAB firmato con la [matrice dati](DATA_SAFETY_SOURCE_MATRIX.md). Lo smoke offline Debug non trasferisce il PASS al candidato commerciale.
- [ ] Testare cancellazione di dati del bambino, esportazione/backup e ripristino, accesso agli album, permessi media e reset senza residui.
- [ ] Verificare che il copilota resti disattivato nel candidato corrente. Qualsiasi futura integrazione richiede una verifica separata di privacy e sicurezza medica; nessuna valutazione clinica simulata.

- [ ] Documentare AAB firmato da build unica, SHA-256, certificato, versionCode e provenienza CI.
- [ ] Eseguire install/upgrade senza perdita di dati, permission denial, process death e restore su dispositivo reale; registrare artifact esatto.
- [ ] Prima della pubblicazione: policy HTTPS, Data Safety veritiera, classificazione target/età, screenshot veri, supporto e autorizzazione del titolare.
