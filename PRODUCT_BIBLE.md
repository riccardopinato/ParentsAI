# ParentsAI — Product Bible

## Identità e promessa

**GenitoriAI** è un'app Android per genitori e caregiver di neonati e bambini piccoli. Aiuta a registrare gli eventi della giornata, interpretare in modo **non diagnostico** i ritmi osservati, organizzare la routine e conservare traguardi, fotografie e misurazioni.

L'uso quotidiano è **offline-first**: l'adulto deve poter registrare e consultare un evento in pochi tocchi, anche con una mano e senza connessione. La cronologia personale è la fonte dei dati; l'AI è un *copilota opzionale*, non la fonte della verità.

**Specifiche aggiornate il 29 novembre 2026** sulla base della descrizione del prodotto fornita dall'utente. Questa Product Bible sostituisce le precedenti esclusioni permanenti delle funzioni AI/Chat: le mantiene nel prodotto finale, ma con gate di rilascio separati.

## Funzioni dell'app obiettivo

### 1. Onboarding e profilo neonato
- Nome, data di nascita, sesso e tipologia di alimentazione.
- Calcolo dell'età anagrafica accurata a partire dalla data civile, con aggiornamento automatico e senza approssimare tutti i mesi a 30 giorni.
- Segno zodiacale come curiosità facoltativa, distinto da qualsiasi informazione sanitaria.
- Configurazione essenziale, senza account obbligatorio per usare il diario.

### 2. Home e diario quotidiano
- Hero card del sonno in corso, con timer live e accesso all'ottimizzatore routine.
- Timeline **«Oggi consigliamo»** per pappa, nanna e cambi: gli orari suggeriti sono indicativi e modificabili, non prescrizioni né pianificazione medica.
- Griglia **2 × 2** di registrazione rapida: **Pappa** (seno/biberon, quantità o durata), **Nanna**, **Pannolino**, **Svezzamento/pappe solide**.
- Riepilogo giornaliero tratto esclusivamente dai dati registrati.
- Consiglio del giorno e insight sui ritmi *solo se disponibili da una fonte realmente attiva e identificabile*, altrimenti stato vuoto esplicito.
- Anteprime Crescita, Traguardi e Album Foto.

### 3. Registro
- Eventi in ordine cronologico, con filtri per data e tipo.
- Dettaglio, modifica e cancellazione di ogni evento, incluse eventuali analisi AI realmente prodotte e autorizzate.
- Stato offline e persistenza dopo riavvio.

### 4. Copilota AI e chat (fase successiva, non inclusa nello Sprint 0)
- **Analisi del pianto:** usa i dati dichiarati dal caregiver (durata, intensità, tempi da pappa/nanna/cambio) per presentare ipotesi e azioni non diagnostiche. **Non può identificare con certezza la causa del pianto né attribuire affidabili probabilità cliniche.**
- **Analisi del pannolino:** osservazioni guidate con foto e note; nessuna diagnosi o esclusione automatica di patologie dall'immagine.
- **Ottimizzatore routine:** suggerimenti espliciti e correggibili basati sul diario, mai orari prescrittivi o valutazioni di sviluppo clinico.
- **Chat AI:** assistente conversazionale per informazioni generali su sonno, poppate, crescita e organizzazione, accessibile dalla barra superiore.
- Tutte le funzioni AI hanno stato **non disponibile** fino a integrazione reale e collaudo; **niente risposte cliniche precompilate presentate come analisi**.
- Prima di ogni trasmissione remota: informativa chiara su dati, immagini, destinatario, retention, consenso esplicito e possibilità di non usare l'AI. Nessuna chiave server nell'APK.
- Se emergono segnali d'allarme o dubbi di salute, l'app invita a rivolgersi a un professionista o ai servizi d'emergenza appropriati. L'app non sostituisce il pediatra.

### 5. Baby Book
- **Crescita:** grafici e storico di peso, altezza e circonferenza cranica; ogni misurazione deve risultare inserita dall'utente, non campionata o inventata.
- **Pietre miliari:** timeline delle tappe motorie, cognitive, sociali e linguistiche; futuri suggerimenti AI solo come spunti non diagnostici, non come soglie normative.
- **Album Foto:** collezione locale per categorie Milestone, Quotidiano, Medico, Famiglia. Protezione e cancellazione coerente delle immagini.

### 6. Premium, condivisione e impostazioni
- Sezione piani Premium e strumenti di condivisione intenzionale di routine o riepiloghi.
- Possibile condivisione familiare tra caregiver in una release futura: richiede consenso, controllo degli accessi e revoca; **non è presente nel MVP**.
- **Backup ZIP completo o leggero**: dati Room in JSON + fotografie nel completo; ripristino solo dopo verifica, staging e salvaguardia dello stato preesistente.
- Diario offline gratuito, senza pubblicità. Eventuale monetizzazione legata a funzioni aggiuntive, non ai dati essenziali.

## Stack e design

- **Android nativo:** Kotlin, Jetpack Compose, Room.
- **UI attuale:** componenti Material Design 3 esistenti, con futura identità grafica product-owned derivata prioritariamente da Design-App. Material 3 non deve imporre un'estetica generica.
- Un solo archivio canonico Room. Niente migrazioni distruttive o doppi archivi per AI/backup.
- Grande attenzione a 360 dp, testo ingrandito, accessibilità, navigazione con una mano e stati vuoti comprensibili.

## Contratto di rilascio per fasi

**MVP offline:** profilo, Diario/Registro, registrazione rapida, timer nanna, routine manuali e riepiloghi deterministici, crescita/traguardi/foto con controlli di integrità, esportazione/ripristino sicuri.

**Copilota AI:** fase successiva dopo consenso reale, privacy design, collaudo delle limitazioni e blocco di diagnosi e false rassicurazioni.

**Premium/condivisione multi-caregiver:** fase successiva separata, solo dopo test di autenticazione, revoca e cancellazione.

## Requisiti non negoziabili

1. **Nessun dato fittizio inserito nel diario reale.** Fixture e mock appartengono soltanto a test/anteprime etichettate.
2. **Nessuna perdita di dati:** migrazioni Room, backup e ripristino devono avere esiti verificabili; import non distruttivo e ripristino con snapshot.
3. **Privacy di minori:** dati e immagini restano locali senza consenso esplicito; niente upload impliciti, SDK pubblicitari o telemetria di contenuto.
4. **Trasparenza:** risposte AI non disponibili non vengono simulate; suggerimenti devono distinguere fatti registrati, deduzioni e informazioni generali.
5. **No diagnosi:** foto di pannolini, pianto e sviluppo non diventano valutazioni mediche certe, né percentuali di affidabilità clinica inventate.
6. **Test concreti:** compilation/test non equivalgono a collaudo su dispositivo, firma o prontezza Play Store.
