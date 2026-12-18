package app.pizza.coach

data class ChangelogRelease(val version: String, val date: String, val items: List<String>)

val PIZZA_CHANGELOG = listOf(
    ChangelogRelease("v1.7.11", "18/12/2026", listOf(
        "Nuova icona Pulcinella arancione su fondo nero, coordinata con le altre app: launcher, icona adattiva e monocromatica, intestazione e widget."
    )),
    ChangelogRelease("v1.7.10", "Oggi", listOf(
        "Meteo lievitazione: selettore «In casa» (predefinito) vs «Esterno / Veranda» in Altro. In casa evita correzioni da esterno in inverno/estate mantenendo la T° della cucina con umidità e deriva stagionale (±1,5 °C).",
        "Orario dell'ultimo aggiornamento meteo visibile nella card (e indicazione «cache offline» senza rete).",
        "APK ottimizzato con R8 e rimozione risorse inutilizzate."
    )),
    ChangelogRelease("v1.7.9", "Recente", listOf(
        "Meteo Open-Meteo sulle ore fuori dal frigo: temperatura e umidità previste, con correzione di lievito o tempi sulla stessa curva già usata dal calcolo. Città in Altro oppure posizione approssimativa; senza rete o senza luogo non cambia nulla.",
        "Notifica locale «Togli l'impasto dal frigo» quando il piano passa dal frigo alla temperatura ambiente, con anticipo impostabile. Resta attiva a app chiusa, dopo il riavvio, e si aggiorna o si annulla se il piano cambia."
    )),
    ChangelogRelease("v1.7.8", "Oggi", listOf(
        "Interfaccia ridisegnata sullo stesso linguaggio della versione precedente: sfondo caldo, card con bordo, dosi in evidenza, stepper, tab e timer.",
        "Aggiornamento app resta la prima scheda di Altro, sotto il titolo App."
    )),
    ChangelogRelease("v1.7.7", "Oggi", listOf(
        "App nativa Kotlin al posto del wrapper WebView: stesse sezioni (Impasto, Timeline, Spesa, Diario, Altro), stesso motore di calcolo e stessi allarmi.",
        "All'aggiornamento vengono letti diario, preset, lista spesa e impostazioni salvati dalla versione precedente. Backup JSON della PWA importabile da Altro.",
        "All'apertura si torna su Impasto. Il link di una ricetta condivisa continua ad aprire quell'impasto."
    )),
    ChangelogRelease("v1.7.6", "Oggi", listOf(
        "Altro: Aggiornamento App è la prima sezione, sotto il titolo App."
    )),
    ChangelogRelease("v1.7.5", "Oggi", listOf(
        "Altro: il risultato del controllo aggiornamenti compare solo nella scheda Aggiornamento App. Salvataggio e rilevamento Chat ID restano nella scheda Telegram."
    )),
    ChangelogRelease("v1.7.4", "Oggi", listOf(
        "Il widget in home non resta più su un passo già passato: allo scadere dell'orario passa al passo successivo e, a piano finito, mostra «Nessun piano attivo»."
    )),
    ChangelogRelease("v1.7.3", "Oggi", listOf(
        "Timeline adattata alla farina scelta: con farine senza glutine niente pieghe né incordatura, riposo di idratazione, panetti con mani unte e stesura su carta forno."
    )),
    ChangelogRelease("v1.7.2", "Oggi", listOf(
        "Timeline: se la data della prima infornata salvata è passata, viene spostata automaticamente in avanti mantenendo l'ora, con azzeramento delle spunte."
    )),
    ChangelogRelease("v1.7.1", "Oggi", listOf(
        "Confronto impasti A vs B: il preset viene riscalato allo stesso peso totale dell'impasto attuale."
    )),
    ChangelogRelease("v1.7.0", "Oggi", listOf(
        "Archivio impasti riusciti (Salva preset).",
        "Timer multipli in parallelo nella Timeline.",
        "Ricerca nel Diario e accessibilità (testo Grande/XL e alto contrasto)."
    )),
    ChangelogRelease("v1.6.0", "Oggi", listOf(
        "Modalità Pala Romana con peso calcolato su dimensioni e spessore.",
        "Valori nutrizionali per pizza e copia dei macro.",
        "Confronto impasti e registro temperature."
    )),
    ChangelogRelease("v1.5.0", "Oggi", listOf(
        "Schede farine senza glutine: Caputo Fioreglut e Royalfibra.",
        "Condivisione ricetta via link.",
        "Schermata Novità in app."
    ))
)

const val APP_VER = "v1.7.11"
