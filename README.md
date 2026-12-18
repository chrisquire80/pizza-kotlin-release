# Pizza — app nativa Kotlin

Sostituisce il wrapper WebView di Pizza (`app.pizza.coach`, Android 1.0.3) con la stessa app in Kotlin e Jetpack Compose. Il motore di calcolo è il porting di `assets/pizza-math.js` della PWA (web v1.7.7).

## Identità

| | |
|---|---|
| Nome | Pizza |
| applicationId | `app.pizza.coach` |
| versionCode | 12 |
| versionName | 1.7.14 |

È un aggiornamento sul posto: stesso pacchetto della versione già installata, versionCode maggiore di 4. L'APK di rilascio va firmato con la stessa chiave (`PIZZA_KEYSTORE_BASE64`, `PIZZA_STORE_PASSWORD`, `PIZZA_KEY_ALIAS`, `PIZZA_KEY_PASSWORD`). Senza quei secret il workflow di release si ferma e non produce un APK di debug al loro posto.

L'artefatto della CI sulle pull request è un APK **debug**. Non si installa sopra la Pizza già firmata in release: Android rifiuta il cambio di firma. Per aggiornare il telefono serve l'APK del workflow *Android Release*.

## Cosa c'è

Riscontri visivi brevi e nativi per conferme delle fasi e timer paralleli appena terminati; le animazioni non modificano ricetta, salvataggi, timer o notifiche. In alto contrasto e con la scala animazioni Android disattivata il riscontro resta statico.

Cinque sezioni, in italiano, come la PWA: **Impasto**, **Timeline**, **Spesa**, **Diario**, **Altro**.

- Impasto: tonda, teglia e pala, preset (compreso senza glutine), dosi, lievito LBF/LSA/LSI, planetaria o a mano, temperatura acqua e ghiaccio, farine e blend, nutrizione, confronto A vs B, correggi impasto, preset personali, link ricetta.
- Timeline: infornata, spunte, notifiche degli step, registro temperature, timer multipli, timer rapidi di cottura. Se c'è un riposo in frigo seguito da una fase a temperatura ambiente, una notifica locale avvisa quando togliere l'impasto (anticipo in Altro). Si aggiorna col piano, si annulla se il frigo sparisce, e torna dopo il riavvio.
- Meteo Open-Meteo sulle ore fuori dal frigo: temperatura e umidità previste correggono lievito o tempi con la stessa curva già usata dal calcolo. Luogo da città impostata in Altro, oppure dalla posizione approssimativa del telefono. Senza rete o senza luogo il calcolo non cambia. Al servizio partono solo le coordinate arrotondate.
- Spesa: gusti, lista, copia e invio Telegram.
- Diario: voto, cornicione, cottura, digeribilità, note, foto, ricerca, card PNG, ripeti, backup.
- Altro: tema, testo grande e contrasto, schermo acceso, Solo Watch, isola flottante, promemoria del venerdì, Telegram, backup JSON, novità, controllo aggiornamenti.

Timer, widget in home, allarmi, suoni e Telegram riusano le stesse preferenze e gli stessi canali della versione precedente (`pizza_timer`, `pizza_widget`, `pizza_friday`, `pizza_tg_direct`, `pizza_island`).

## Dati già sul telefono

Android non cancella i dati di `app.pizza.coach` quando si aggiorna l'app.

- Telegram, promemoria del venerdì, isola, widget e timer in corso stanno in SharedPreferences con gli stessi nomi: restano e vengono riletti.
- Diario, ricetta, preset personali, lista spesa e impostazioni della PWA stanno nel `localStorage` del WebView (`pizza-state-v1`, `pizza-diary-v1`), legato a `https://chrisquire80.github.io/pizza/`. Al primo avvio l'app apre un WebView su quell'origine e copia quelle chiavi nei file `pizza-state.json` e `pizza-diary.json`. Se la lettura non restituisce nulla, l'app parte dai preset di default.
- Un backup JSON esportato dalla versione precedente (stesso formato `{ version, state, diary }`) si importa da Altro.

## Build

JDK 17, Android SDK 36. In Android Studio apri la cartella e lancia `:app`.

```bash
./gradlew :engine:test :app:testDebugUnitTest :app:assembleDebug
```

La release firmata usa la variabile d'ambiente `PIZZA_SIGNING_PROPS`, un file di proprietà con `storeFile`, `storePassword`, `keyAlias`, `keyPassword`, come nel repo `chrisquire80/pizza`.

## CI

- **Android CI** — su ogni pull request e su `master`: test del motore, test nativi, APK debug come artefatto `pizza-debug-apk`.
- **Android Release** — `workflow_dispatch` oppure tag `android-v*`: APK firmato e GitHub Release con l'APK allegato. Senza i quattro secret di firma il job fallisce.
