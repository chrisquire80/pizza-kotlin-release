package app.pizza.coach

data class ChangelogRelease(val version: String, val date: String, val items: List<String>)

val PIZZA_CHANGELOG = listOf(
    ChangelogRelease("v1.7.22", "30/12/2026", listOf(
        "Nuova finestra Aggiornamento app con versione attuale e nuova, note reali del rilascio, avanzamento del download e opzioni Più tardi / Salta questa versione.",
        "Dopo il download verificato, tocca Installa aggiornamento per chiedere conferma ad Android. I controlli di integrità, firma, versione e salvataggio dei dati restano attivi."
    )),
    ChangelogRelease("v1.7.21", "30/12/2026", listOf(
        "Aggiornamenti Android: controllo automatico all’avvio e ogni 6 ore, avviso di nuova versione e ultimo controllo visibile in Altro.",
        "Download con avanzamento e verifica di checksum, pacchetto, versione e firma; l’installazione richiede la conferma Android. Ricette e impostazioni restano intatte."
    )),
    ChangelogRelease("v1.7.20", "29/12/2026", listOf(
        "Diario: conferma definitiva solo dopo il salvataggio, con bozza e foto conservate se non riesce. Anche eliminazione e ripetizione della ricetta non si applicano in caso di errore.",
        "Backup JSON: controlli prima del ripristino e transazione unica; i dati precedenti rimangono disponibili se il ripristino fallisce."
    )),
    ChangelogRelease("v1.7.19", "24/12/2026", listOf(
        "Le mie farine: se il salvataggio non riesce, il catalogo e la ricetta precedente restano intatti.",
        "Link Pala e miscele: dimensioni, densità, nomi e W conservati tra Android e Web. I link estesi richiedono Android 1.7.19 o Web 1.7.8."
    )),
    ChangelogRelease("v1.7.18", "23/12/2026", listOf(
        "Pizza Focus: pesatura guidata con grandi dosi, conferme salvate e ingredienti successivi.",
        "Teglie multiple: forme tonde o rettangolari, grammature distinte e totale esatto. Le composizioni miste si conservano nei preset e nel diario; il link non è ancora disponibile.",
        "Ricette: galleria di foto del diario e preset con immagini illustrative originali.",
        "Le mie farine: catalogo personale, W dichiarato, selezione per il blend senza modificare lo storico."
    )),
    ChangelogRelease("v1.7.17", "22/12/2026", listOf(
        "La Timeline mostra subito la prossima fase e permette di confermarla senza scorrere fino alla tabella di marcia.",
        "Il passaggio alla fase successiva ha un breve riscontro visivo solo dopo il salvataggio riuscito; dosi, orari e timer restano invariati."
    )),
    ChangelogRelease("v1.7.16", "20/12/2026", listOf(
        "La Timeline indica la prossima fase da completare, anche con le animazioni disattivate. Orari e timer non cambiano."
    )),
    ChangelogRelease("v1.7.15", "19/12/2026", listOf(
        "Contrasto più leggibile e comandi di impasto, timeline e diario dotati di etichette accessibili e superfici touch più grandi.",
        "Il riscontro al salvataggio del diario distingue la conferma dalle modifiche ancora in attesa."
    )),
    ChangelogRelease("v1.7.14", "18/12/2026", listOf(
        "Conferme delle fasi e fine dei timer paralleli con un breve riscontro visivo, senza ripetizioni alla riapertura.",
        "Indicatore del timer più fluido; le animazioni rispettano le preferenze di accessibilità Android."
    )),
    ChangelogRelease("v1.7.13", "18/12/2026", listOf(
        "Timeline intelligente: sposta la prima infornata e verifica le fasi ricalcolate.",
        "Diario evoluto: confronti e suggerimenti basati sugli impasti che hai registrato.",
        "Meteo più affidabile e salvataggio automatico con recupero dei dati."
    )),
    ChangelogRelease("v1.7.12", "18/12/2026", listOf(
        "Schermata aggiornamenti e Novità coordinate con Palestra e Milan Partite.",
        "Stato della verifica e messaggi di errore più chiari; widget e notifiche con l’identità arancione di Pizza."
    )),
    ChangelogRelease("v1.7.11", "18/12/2026", listOf(
        "Nuova icona Pulcinella arancione su fondo nero, coordinata con le altre app: launcher, icona adattiva e monocromatica, intestazione e widget."
    )),
    ChangelogRelease("v1.7.10", "17/12/2026", listOf(
        "Meteo lievitazione: selettore «In casa» (predefinito) vs «Esterno / Veranda» in Altro. In casa evita correzioni da esterno in inverno/estate mantenendo la T° della cucina con umidità e deriva stagionale (±1,5 °C).",
        "Orario dell'ultimo aggiornamento meteo visibile nella card (e indicazione «cache offline» senza rete).",
        "APK ottimizzato con R8 e rimozione risorse inutilizzate."
    )),
    ChangelogRelease("v1.7.9", "17/12/2026", listOf(
        "Meteo Open-Meteo sulle ore fuori dal frigo: temperatura e umidità previste, con correzione di lievito o tempi sulla stessa curva già usata dal calcolo. Città in Altro oppure posizione approssimativa; senza rete o senza luogo non cambia nulla.",
        "Notifica locale «Togli l'impasto dal frigo» quando il piano passa dal frigo alla temperatura ambiente, con anticipo impostabile. Resta attiva a app chiusa, dopo il riavvio, e si aggiorna o si annulla se il piano cambia."
    )),
    ChangelogRelease("v1.7.8", "16/12/2026", listOf(
        "Interfaccia ridisegnata sullo stesso linguaggio della versione precedente: sfondo caldo, card con bordo, dosi in evidenza, stepper, tab e timer.",
        "Aggiornamento app resta la prima scheda di Altro, sotto il titolo App."
    )),
    ChangelogRelease("v1.7.7", "Data non disponibile", listOf(
        "App nativa Kotlin al posto del wrapper WebView: stesse sezioni (Impasto, Timeline, Spesa, Diario, Altro), stesso motore di calcolo e stessi allarmi.",
        "All'aggiornamento vengono letti diario, preset, lista spesa e impostazioni salvati dalla versione precedente. Backup JSON della PWA importabile da Altro.",
        "All'apertura si torna su Impasto. Il link di una ricetta condivisa continua ad aprire quell'impasto."
    )),
    ChangelogRelease("v1.7.6", "Data non disponibile", listOf(
        "Altro: Aggiornamento App è la prima sezione, sotto il titolo App."
    )),
    ChangelogRelease("v1.7.5", "Data non disponibile", listOf(
        "Altro: il risultato del controllo aggiornamenti compare solo nella scheda Aggiornamento App. Salvataggio e rilevamento Chat ID restano nella scheda Telegram."
    )),
    ChangelogRelease("v1.7.4", "Data non disponibile", listOf(
        "Il widget in home non resta più su un passo già passato: allo scadere dell'orario passa al passo successivo e, a piano finito, mostra «Nessun piano attivo»."
    )),
    ChangelogRelease("v1.7.3", "Data non disponibile", listOf(
        "Timeline adattata alla farina scelta: con farine senza glutine niente pieghe né incordatura, riposo di idratazione, panetti con mani unte e stesura su carta forno."
    )),
    ChangelogRelease("v1.7.2", "Data non disponibile", listOf(
        "Timeline: se la data della prima infornata salvata è passata, viene spostata automaticamente in avanti mantenendo l'ora, con azzeramento delle spunte."
    )),
    ChangelogRelease("v1.7.1", "Data non disponibile", listOf(
        "Confronto impasti A vs B: il preset viene riscalato allo stesso peso totale dell'impasto attuale."
    )),
    ChangelogRelease("v1.7.0", "Data non disponibile", listOf(
        "Archivio impasti riusciti (Salva preset).",
        "Timer multipli in parallelo nella Timeline.",
        "Ricerca nel Diario e accessibilità (testo Grande/XL e alto contrasto)."
    )),
    ChangelogRelease("v1.6.0", "Data non disponibile", listOf(
        "Modalità Pala Romana con peso calcolato su dimensioni e spessore.",
        "Valori nutrizionali per pizza e copia dei macro.",
        "Confronto impasti e registro temperature."
    )),
    ChangelogRelease("v1.5.0", "Data non disponibile", listOf(
        "Schede farine senza glutine: Caputo Fioreglut e Royalfibra.",
        "Condivisione ricetta via link.",
        "Schermata Novità in app."
    ))
)

const val APP_VER = "v1.7.22"
