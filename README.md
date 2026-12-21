# GenitoriAI · ParentsAI

Prototipo Android per genitori e caregiver. La bozza comprende un diario quotidiano, routine, crescita, tappe, album, ed esportazione di backup. Il Copilota AI è disattivato. La [Product Bible](PRODUCT_BIBLE.md) definisce la prima versione e la [roadmap](ROADMAP.md) registra i criteri di verifica.

## Avvio su Android

Apri questa cartella in Android Studio con Gradle 9.3.1, un JDK 21 e Android SDK 36.1. Inserisci un keystore locale per il debug nella radice del progetto, come richiesto dalla configurazione esistente:

```sh
keytool -genkeypair -keystore debug.keystore -storepass android -keypass android \
  -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 \
  -dname 'CN=Android Debug,O=Android,C=US'
```

Esegui la configurazione `app` su un dispositivo Android o un emulatore con API 24 o successiva. Per compilare e lanciare i test JVM con Gradle disponibile nel PATH:

```sh
gradle :app:assembleDebug :app:testDebugUnitTest
```

Usa un profilo fittizio per provare il diario. La build offline dello Sprint 0 non integra Firebase AI/App Check né configura chiavi Gemini. Lo smoke test esistente verifica sul pacchetto installato l'assenza del permesso INTERNET e del provider di inizializzazione Firebase, prima di registrare e riaprire un diario sintetico in modalità aereo.
