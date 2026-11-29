# ParentsAI

## Prodotto

ParentsAI aiuta genitori e caregiver di bambini piccoli a ricordare cosa è successo oggi e a orientarsi nella giornata. La prima versione Android è pensata per l'uso da parte di un adulto, anche con una mano e senza connessione. Il nome mostrato nella bozza resta GenitoriAI.

Il valore emerge quando, dopo aver registrato il primo evento, l'adulto può rispondere a colpo d'occhio a domande come «Quando ha dormito l'ultima volta?». Il percorso ricorrente è aprire il diario, registrare un evento in pochi tocchi e ritrovarlo nella cronologia. Le routine danno un motivo per tornare durante la giornata.

## MVP

- Creazione del profilo del bambino con i soli dati utili.
- Registrazione e consultazione di sonno, alimentazione, pannolini e note.
- Routine giornaliere con stato di completamento.
- Dati disponibili offline e conservati dopo il riavvio.
- Esportazione e ripristino del diario dopo verifica su dati fittizi.

Crescita, tappe e album sono già presenti nella bozza. Restano percorsi secondari finché il diario non supera le verifiche. Account, sincronizzazione tra caregiver, modalità autonoma per bambini e chat AI sono fuori dal primo rilascio proposto. L'eventuale chat deve avere uno scopo esplicito, evitare diagnosi e richiedere un consenso prima di trasmettere dati.

## Esperienza e dati

Manteniamo Kotlin, Jetpack Compose e Room. La cronologia è la schermata principale. Le azioni frequenti devono essere raggiungibili con una mano, leggibili con font ingranditi e distinguibili anche senza colore. Gli stati vuoti offrono un'azione diretta per creare il primo evento.

I profili, gli eventi e le foto sono dati sensibili. Prima del rilascio vanno verificate migrazioni senza perdita di dati, eliminazione dei profili, comportamento dei backup di sistema e condivisione dei file esportati. La bozza usa una migrazione Room distruttiva e abilita il backup di sistema. Questi punti entrano nel gate di rilascio. Il fallback dell’assistente genera alcune risposte cliniche predefinite, incluse valutazioni su sviluppo e idratazione. Prima di coinvolgere famiglie reali va rimosso l’accesso a quelle valutazioni e verificato che la funzione non invii dati del bambino senza consenso.

## Sostenibilità

Il diario offline resta gratuito. Un eventuale abbonamento per la condivisione familiare ha senso solo dopo aver verificato la domanda e la capacità di gestire accessi, revoche e cancellazione. Nessuna pubblicità prevista. Per la validazione iniziale misuriamo il completamento del primo evento e il ritorno al diario in sessioni di prova. Una futura telemetria richiede una decisione esplicita e non deve includere nomi, foto, note o contenuti del diario.
