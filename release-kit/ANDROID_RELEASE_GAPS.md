# GenitoriAI — blocchi Android e QA prima di Play

Fonte `ac01f55ceee050481abcd8d9db740157814e081d`, package storico `com.aistudio.genitoriai.vpxmbq`. Stato `SOURCE_ONLY_RELEASE_GAPS`, nessun AAB certificato.

- [ ] Android Gradle targetSdk=36, compileSdk 36.1, package com.aistudio.genitoriai.vpxmbq e versionCode=1; firma production e stabilità del package non provate.
- [ ] La configurazione di debug richiede debug.keystore locale; il file `.env.example` usa valori dimostrativi: non confondere credenziali demo con segreti di produzione.
- [ ] Verificare local-only vs GeminiService reale con cattura del traffico, SDK Firebase AI/AppCheck e dichiarazioni Data Safety dati dei minori.
- [ ] Testare cancellazione di dati del bambino, esportazione/backup e ripristino, accesso agli album, permessi media e reset senza residui.
- [ ] Testare che le risposte dell'assistente non offrano diagnosi, dosaggi, consigli di emergenza o valutazioni cliniche non validate.

- [ ] Documentare AAB firmato da build unica, SHA-256, certificato, versionCode e provenienza CI.
- [ ] Eseguire install/upgrade senza perdita di dati, permission denial, process death e restore su dispositivo reale; registrare artifact esatto.
- [ ] Prima della pubblicazione: policy HTTPS, Data Safety veritiera, classificazione target/età, screenshot veri, supporto e autorizzazione del titolare.
