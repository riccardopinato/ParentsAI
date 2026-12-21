# GenitoriAI — preparazione Google Play per dati di genitori e minori

Fonte: checklist burocratica App Factory 09/12/2026, sez. 1–12; sorgente `036636a30c0873b6ff306fc5ddf6a7f286b6c317`. **NON STORE READY / NESSUN PASS**, prototipo con dati sensibili. Feature effettive da verificare su candidate AAB prima di ogni dichiarazione.

## Obblighi specifici
- [ ] **ALTA PRIORITÀ PRIVACY**: diario, crescita/tappe, foto, routine e dati relativi ai figli: valutare titolarità, consenso genitoriale, dati minori, minimizzazione, retention e accesso, oltre a DPIA quando pertinente.
- [ ] Distingue utenti destinatari **genitori/caregiver** dai minori raffigurati/trattati; dichiarazione target audience/famiglie fondata su uso reale e policy Google Play.
- [ ] Copilota disattivato; Firebase AI/App Check non dichiarati e `INTERNET` rimosso nel manifest sorgente. [Smoke Android Debug offline](https://github.com/riccardopinato/ParentsAI/actions/runs/50311735724): nessun permesso INTERNET o inizializzazione Firebase nella build testata. Verificare separatamente dipendenze, merged manifest e traffico del candidato AAB firmato. Riesaminare invii, consenso e fornitori solo prima di un’eventuale futura integrazione AI.
- [ ] CAMERA / READ_MEDIA_IMAGES e storage legacy risultano dichiarati; il picker sorgente usa `GetContent`. Verificare necessità effettiva dei permessi, migrazione al Photo Picker se applicabile, opt-in, cancellazione e percorso backup o condivisione esplicita.
- [ ] Package `com.aistudio.genitoriai.vpxmbq` da confermare e proteggere da mutazioni non intenzionali; app demo non prova una reale identità di rilascio.
- [ ] Non promuovere assistente a consulenza medica/pediatrica senza un accurato perimetro di sicurezza e disclaimer; evitare diagnosi e garanzie su salute/sviluppo.

## Percorso burocratico generale
- [ ] Account Play, trader/merchant/fiscalità con titolare e professionista; supporto e indirizzi effettivi.
- [ ] Release Android target API, merged manifest, transitive SDK inventory, signing/sha AAB e qualità su device.
- [ ] Privacy HTTPS specifica per dati minori e link in-app, accordi SDK, Data Safety nel portale, conservazione e cancellazione account quando introdotto.
- [ ] App Content, età/target, rating, ads e acquisti solo se veramente attivi, termini d'uso e diritti immagini.
- [ ] Store icon 512, feature graphic 1024x500 e screenshot reali, listing locale e revisori.
- [ ] App installata da Play Internal Testing, closed testing se richiesto, approvazione pubblicazione esplicita.

Flag dichiarati dal sorgente: {"accounts":false,"ads":false,"in_app_purchases":false,"cloud_sync":false,"foreground_service":false,"sensitive_permissions":true}; da riconciliare su merged AAB. Niente link pubblici o dati di minori archiviati in Git.
