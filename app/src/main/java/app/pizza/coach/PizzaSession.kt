package app.pizza.coach

import android.Manifest
import android.app.Application
import android.net.Uri
import android.provider.Settings
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import app.pizza.engine.PizzaMath
import app.pizza.engine.Tray
import app.pizza.engine.validTrays
import app.pizza.engine.ProofWeather
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

class PizzaViewModel(app: Application) : AndroidViewModel(app) {
    private val store = PizzaStore(app)
    private val main = Handler(Looper.getMainLooper())
    var ui by mutableStateOf(AppUi())
        private set
    var tab by mutableStateOf(Tab.IMPASTO)
    var toast by mutableStateOf<String?>(null)
    var showChangelog by mutableStateOf(false)
    var askPreset by mutableStateOf(false)
    var update by mutableStateOf<UpdateUi?>(null)
        private set
    var updateStatus by mutableStateOf(UpdateStatus.IDLE)
        private set
    var updateInstallError by mutableStateOf<String?>(null)
        private set
    var updateNotice by mutableStateOf<String?>(null)
        private set
    var updateProgress by mutableStateOf<Int?>(null)
        private set
    var autoUpdateCheck by mutableStateOf(UpdateMonitor.enabled(app))
        private set
    var updateLastSuccess by mutableStateOf(0L)
        private set
    var updateNotificationsAllowed by mutableStateOf(UpdateMonitor.notificationsAllowed(app))
        private set
    var updateFocus by mutableStateOf(0)
        private set
    var updateDialogOpen by mutableStateOf(false)
        private set
    var updateStage by mutableStateOf(UpdateTransfer.Stage.AVAILABLE)
        private set
    var automaticUpdateVisible by mutableStateOf(false)
        private set
    private val transfer = UpdateTransfer()
    private var downloadCancellation: UpdateChecker.DownloadCancellation? = null
    private var checkingUpdate = false
    private var manualOfferRequested = false
    private var updateForeground = false
    private var installerHandoffPaused = false
    private var startupUpdateShown = false
    private var disposed = false
    val updateBusy get() = updateStatus == UpdateStatus.CHECKING || updateStage in setOf(
        UpdateTransfer.Stage.DOWNLOADING, UpdateTransfer.Stage.CANCELLING,
        UpdateTransfer.Stage.VERIFYING, UpdateTransfer.Stage.HANDOFF)

    var timer by mutableStateOf(TimerUi())
    var weighed by mutableStateOf(setOf<String>())
        private set
    private val weighPrefs = app.getSharedPreferences("pizza_preparation_focus", Context.MODE_PRIVATE)
    private var weighScope: String? = null
    var weighNotice by mutableStateOf<String?>(null)
        private set
    var draft by mutableStateOf(DiaryDraft())
    var notice by mutableStateOf("")
    var noticeScope by mutableStateOf("")
    var diaryActionFailed by mutableStateOf(false)
        private set
    var backupActionFailed by mutableStateOf(false)
        private set
    var weather by mutableStateOf(WeatherUi())
        private set
    private var forecastSamples: List<ProofWeather.Sample> = emptyList()
    private var forecastFetchedAt: Long = 0L
    private var forecastFromCache: Boolean = false
    private var weatherGen = 0
    private var placeGen = 0
    private var weatherRunning = false
    private var weatherAttemptAt = 0L
    private var checkWeatherAt = 0L
    private var draftPending = false
    private val draftSave = Runnable { flushDraft() }
    var persistenceNotice by mutableStateOf("")
        private set
    private var linkToast = false

    init {
        store.load()
        draft = store.readDraft()
        val cached = WeatherCache.loadMeta(app, store.placeLat(), store.placeLon())
        if (cached != null) {
            forecastSamples = cached.samples
            forecastFetchedAt = cached.fetchedAt
            forecastFromCache = !cached.fresh
        }
        TimerNotifier.setWatchOnly(app, store.state.optBoolean("watchOnly", TimerNotifier.isWatchOnly(app)))
        TimerRearm.rearm(app)
        FridayReminderScheduler.rescheduleIfEnabled(app)
        NativeEvents.setListener { fn, json -> main.post { onNative(fn, json) } }
        refreshUpdateState()
        if (autoUpdateCheck) checkUpdate(force = false)
        val meta = app.getSharedPreferences("pizza_kotlin_meta", Context.MODE_PRIVATE)
        if (meta.getString("seen", "") != APP_VER) showChangelog = true
        if (store.state.optString("placeMode", "none") != "none" && forecastSamples.isEmpty()) {
            weather = WeatherUi(status = "loading", place = store.state.optString("placeLabel", ""))
        }
        publish()
        maybeRefreshPhoneFix()
        refreshWeather(false)
    }

    fun consumeToast() { toast = null }

    fun dismissChangelog() {
        getApplication<Application>().getSharedPreferences("pizza_kotlin_meta", Context.MODE_PRIVATE)
            .edit().putString("seen", APP_VER).apply()
        showChangelog = false
    }

    fun openChangelog() { showChangelog = true }

    fun applyIncomingUrl(query: String?) {
        if (query.isNullOrBlank()) return
        val link = PizzaMath.decodeRecipeParams(query)
        if (store.applyLink(link)) {
            tab = Tab.IMPASTO
            linkToast = true
            toast = if (link.legacyDefaults) "Vecchio link: alcuni dati farina non erano inclusi. Verifica nome e forza W." else "Ricetta caricata dal link!"
            publish()
        } else if (query.removePrefix("?").split("&").any { it.startsWith("r=") }) {
            toast = "Ricetta non caricata: link non compatibile, non valido o salvataggio non riuscito."
            publish()
        }
    }

    fun tick() {
        store.retrySave()
        refreshUpdateState()
        val now = System.currentTimeMillis()
        if (now >= checkWeatherAt) {
            checkWeatherAt = now + 60_000L
            refreshWeather(false)
        }
        val changed = store.completeExtraTimers()
        if (changed) toast = store.lastTimerToast
        readNativeTimer()
        publish()
    }

    fun selectTab(t: Tab) {
        if (t != Tab.ALTRO) manualOfferRequested = false
        tab = t
        notice = ""
        noticeScope = ""
        haptic("tick")
        if (t == Tab.IMPASTO || t == Tab.TIMELINE) refreshWeather(false)
    }

    fun setStyle(style: String) {
        store.setStyle(style)
        haptic("click")
        publish()
    }

    fun applyTrays(trays: List<Tray>): Boolean {
        val saved = store.applyTrays(trays)
        if (saved) haptic("click")
        publish()
        return saved
    }

    fun applyPreset(id: String) {
        store.applyPreset(id)
        haptic("click")
        publish()
    }

    fun step(field: String, delta: Double) {
        store.step(field, delta)
        haptic("tick")
        publish()
    }

    fun setYeast(mode: String) { store.state.put("yeastMode", mode); store.save(); haptic("tick"); publish() }
    fun setMixer(on: Boolean) { store.state.put("mixer", on); store.save(); haptic("tick"); publish() }
    fun setRescueType(type: String) {
        store.state.put("rescueType", type)
        store.state.put("rescueG", if (type == "salt") 3 else 30)
        store.save(); haptic("tick"); publish()
    }
    fun setFlour(id: String) { store.setFlour(id); publish() }
    fun savePersonalFlour(flour: PersonalFlour): Boolean = store.savePersonalFlour(flour).also { publish() }
    fun deletePersonalFlour(id: String): Boolean = store.deletePersonalFlour(id).also { publish() }
    fun usePersonalFlour(id: String, slot: Int): Boolean = store.usePersonalFlour(id, slot).also { publish() }

    fun setTopping(id: String) { store.state.put("nutrTopping", id); store.save(); publish() }
    fun setCompare(id: String) { store.state.put("comparePresetId", id); store.save(); publish() }
    fun setBakeAt(value: String) {
        val result = store.replanBake(value)
        notice = result
        noticeScope = ""
        publish()
    }
    fun shiftBake(minutes: Int) {
        val result = store.shiftBake(minutes)
        notice = result
        noticeScope = ""
        publish()
    }
    fun setTemp(key: String, value: String) {
        val log = store.state.optJSONObject("tempLog") ?: JSONObject().also { store.state.put("tempLog", it) }
        log.put(key, value)
        store.save()
    }
    fun toggleWeigh(key: String) {
        if (key !in ui.weighableKeys()) return
        val next = if (key in weighed) weighed - key else weighed + key
        if (saveWeighed(next)) {
            weighed = next
            haptic("click")
        }
    }
    fun confirmWeigh(key: String) {
        if (key !in weighed) toggleWeigh(key)
    }
    fun clearWeighed() {
        if (saveWeighed(emptySet())) {
            weighed = emptySet()
            haptic("click")
        }
    }
    private fun saveWeighed(next: Set<String>): Boolean {
        val saved = weighPrefs.edit().putString("scope", weighScope).putStringSet("weighed", next).commit()
        weighNotice = if (saved) null else "Pesatura non salvata. Riprova."
        return saved
    }
    private fun reconcileWeighed() {
        val scope = ui.preparationScope()
        if (weighScope == scope) return
        val restore = weighScope == null && weighPrefs.getString("scope", null) == scope
        weighed = if (restore) weighPrefs.getStringSet("weighed", emptySet()).orEmpty().toSet()
                .intersect(ui.weighableKeys())
        else emptySet()
        weighScope = scope
        if (!restore) saveWeighed(emptySet())
    }
    fun toggleStep(id: String) {
        val done = store.state.optJSONObject("doneSteps") ?: JSONObject().also { store.state.put("doneSteps", it) }
        val actual = store.state.optJSONObject("doneStepAt") ?: JSONObject().also { store.state.put("doneStepAt", it) }
        val planned = store.state.optJSONObject("doneStepPlannedAt") ?: JSONObject().also { store.state.put("doneStepPlannedAt", it) }
        if (done.optBoolean(id)) { done.remove(id); actual.remove(id); planned.remove(id) }
        else { done.put(id, true); actual.put(id, System.currentTimeMillis()); planned.remove(id) }
        store.save()
        haptic("click"); publish()
    }
    fun resetSteps() {
        store.state.put("doneSteps", JSONObject())
        store.state.remove("doneStepAt"); store.state.remove("doneStepPlannedAt"); store.state.remove("timelineNote")
        store.save()
        publish()
    }
    fun applyGf() {
        val msg = store.applyGf() ?: return
        toast = msg
        haptic("click")
        publish()
    }
    fun savePreset(name: String) {
        val clean = name.trim().take(28)
        if (clean.isEmpty()) return
        store.savePreset(clean)
        toast = "⭐ Preset «$clean» salvato!"
        haptic("click")
        askPreset = false
        publish()
    }
    fun deletePreset(id: String) { store.deletePreset(id); haptic("tick"); publish() }
    fun loadPreset(id: String) {
        val name = store.loadPreset(id) ?: return
        toast = "Caricato preset «$name»"
        haptic("click")
        publish()
    }
    fun shopQty(id: String, delta: Int) { store.shopQty(id, delta); haptic("tick"); publish() }
    fun shopCheck(name: String) { store.shopCheck(name); haptic("tick"); publish() }
    fun shopClear() { store.state.put("shopChecked", JSONObject()); store.save(); publish() }
    fun copyShop() {
        val txt = store.shopText()
        copy(txt)
        toast = "Lista spesa copiata!"
        notice = "Lista copiata negli appunti!"
        noticeScope = ""
    }
    fun shopTelegram() { telegram(store.shopText(), "shop") }
    fun copyMacros() { copy(store.macroText()); toast = "Macro copiati!" }
    fun shareRecipe() {
        if (ui.dough.trays.isNotEmpty()) {
            toast = "Link non disponibile per teglie diverse: puoi salvare un preset o nel Diario."
            return
        }
        store.shareRecipe(getApplication()); haptic("click")
    }
    fun scheduleAlarms() {
        val ready = store.scheduleAlarms()
        toast = if (ready) "Notifiche Timeline attive!" else "Salvataggio notifiche in attesa"
        notice = if (ready) "Notifiche Android programmate per gli step futuri non completati!" else "Gli avvisi saranno aggiornati dopo il salvataggio."
        noticeScope = ""
        haptic("click")
    }

    fun toggleFridgeNotify() {
        store.state.put("fridgeNotify", !store.state.optBoolean("fridgeNotify", true))
        store.save()
        haptic("tick")
        publish()
    }

    fun shiftFridgeLead(delta: Int) {
        val next = (store.state.optInt("fridgeLeadMin", 0) + delta).coerceIn(0, 120)
        store.state.put("fridgeLeadMin", next)
        store.save()
        haptic("tick")
        publish()
    }

    fun saveCity(name: String) {
        if (ProofWeather.geocodeUrl(name) == null) {
            noticeScope = "place"
            notice = "Scrivi il nome di una città."
            return
        }
        noticeScope = "place"
        notice = ""
        val request = ++placeGen
        Thread({
            when (val geo = OpenMeteoClient.geocode(name)) {
                is OpenMeteoClient.Geo.Found -> main.post {
                    if (request != placeGen) return@post
                    resetForecast()
                    store.setPlace("city", geo.place.label, geo.place.lat, geo.place.lon)
                    toast = "Luogo: ${geo.place.label}"
                    forecastSamples = emptyList()
                    weather = WeatherUi(status = "loading", place = geo.place.label)
                    publish()
                    refreshWeather(true)
                }
                OpenMeteoClient.Geo.NotFound -> main.post {
                    if (request != placeGen) return@post
                    noticeScope = "place"
                    notice = "Nessuna città con questo nome. Il calcolo resta quello attuale."
                }
                else -> main.post {
                    if (request != placeGen) return@post
                    noticeScope = "place"
                    notice = "Meteo non raggiungibile. Riprova quando c'è rete: il calcolo non è cambiato."
                }
            }
        }, "pizza-geo").start()
    }

    fun usePhoneLocation() {
        val request = ++placeGen
        PlaceLocator.capture(getApplication()) { fix ->
            main.post {
                if (request != placeGen) return@post
                if (fix == null) {
                    noticeScope = "place"
                    notice = "Posizione non disponibile. Scrivi la città, oppure continua con la temperatura impostata."
                    return@post
                }
                resetForecast()
                store.setPlace("phone", "Posizione del telefono", fix.lat, fix.lon)
                noticeScope = "place"
                notice = ""
                toast = "Posizione approssimativa salvata."
                forecastSamples = emptyList()
                weather = WeatherUi(status = "loading", place = "Posizione del telefono")
                publish()
                refreshWeather(true)
            }
        }
    }

    fun notePlaceDenied() {
        placeGen++
        noticeScope = "place"
        notice = "Permesso posizione negato. Puoi scrivere la città: senza luogo il calcolo non cambia."
    }

    fun setWeatherIndoor(indoor: Boolean) {
        store.setWeatherIndoor(indoor)
        haptic("tick")
        publish()
    }

    private fun resetForecast() {
        weatherGen++
        weatherRunning = false
        weatherAttemptAt = 0L
        forecastSamples = emptyList()
        forecastFetchedAt = 0L
        forecastFromCache = false
    }

    fun clearPlace() {
        placeGen++
        resetForecast()
        store.clearPlace()
        forecastSamples = emptyList()
        forecastFetchedAt = 0L
        forecastFromCache = false
        WeatherCache.clear(getApplication())
        weather = WeatherUi()
        publish()
    }

    fun applyForecastYeast() {
        val s = weather.suggestion ?: return
        store.setRecipeNumber("ambientC", s.equivalentC)
        toast = "Lievito ricalcolato con ${fmt(s.equivalentC)} °C. Le ore del piano restano quelle di prima."
        haptic("click")
        publish()
    }

    fun applyForecastTime() {
        val s = weather.suggestion ?: return
        store.setRecipeNumbers(mapOf("ambientC" to s.equivalentC, "taHours" to s.taHours))
        toast = "Tempi a TA: ${fmt(s.taHours)} h a ${fmt(s.equivalentC)} °C. Il lievito resta lo stesso."
        haptic("click")
        publish()
    }

    fun refreshWeather(force: Boolean) {
        val mode = store.state.optString("placeMode", "none")
        val label = store.state.optString("placeLabel", "")
        if (mode == "none") {
            forecastSamples = emptyList()
            forecastFetchedAt = 0L
            forecastFromCache = false
            weather = WeatherUi()
            return
        }
        val lat = store.placeLat()
        val lon = store.placeLon()
        if (!lat.isFinite() || !lon.isFinite()) {
            weather = WeatherUi(
                status = "unavailable",
                place = label,
                note = "Meteo non disponibile: uso la temperatura impostata."
            )
            return
        }
        val app = getApplication<Application>()
        val now = System.currentTimeMillis()
        if (weatherRunning || (!force && now - weatherAttemptAt in 0L until 120_000L)) return
        if (!force && forecastSamples.isNotEmpty() && WeatherCache.freshAge(forecastFetchedAt, now)) return
        weatherRunning = true
        weatherAttemptAt = now
        val gen = ++weatherGen
        if (forecastSamples.isEmpty()) weather = WeatherUi(status = "loading", place = label)
        Thread({
            val got = OpenMeteoClient.fetchForecast(lat, lon)
            main.post {
                if (gen != weatherGen) return@post
                weatherRunning = false
                if (got == null) {
                    if (forecastSamples.isEmpty()) {
                        weather = WeatherUi(
                            status = "unavailable",
                            place = label,
                            note = "Meteo non disponibile: uso la temperatura impostata."
                        )
                    } else {
                        forecastFromCache = true
                        publish()
                    }
                    return@post
                }
                val fetchedNow = System.currentTimeMillis()
                forecastSamples = got
                forecastFetchedAt = fetchedNow
                forecastFromCache = false
                WeatherCache.save(app, lat, lon, fetchedNow, got)
                publish()
            }
        }, "pizza-meteo").start()
    }
    fun startTimer(sec: Int, label: String) {
        store.startTimer(sec, label)
        haptic("click")
        readNativeTimer()
    }
    fun adjustTimer(delta: Int) { TimerNotifier.adjust(getApplication(), delta); haptic("tick"); readNativeTimer() }
    fun stopTimer() { TimerNotifier.stop(getApplication()); haptic("tick"); readNativeTimer(); publish() }
    fun toggleWatch() {
        val on = !store.state.optBoolean("watchOnly")
        store.state.put("watchOnly", on)
        TimerNotifier.setWatchOnly(getApplication(), on)
        store.save(); haptic("tick"); readNativeTimer(); publish()
    }
    fun toggleKeepScreen() {
        store.state.put("keepScreenOn", !store.state.optBoolean("keepScreenOn"))
        store.save(); haptic("tick"); publish()
    }
    fun setTheme(value: String) { store.state.put("theme", value); store.save(); publish() }
    fun setScale(value: String) { store.state.put("textScale", value); store.save(); publish() }
    fun toggleContrast() {
        store.state.put("highContrast", !store.state.optBoolean("highContrast"))
        store.save(); publish()
    }
    fun toggleIsland() {
        val st = JSONObject(IslandOverlay.statusJson(getApplication()))
        val on = st.optBoolean("enabled") && st.optBoolean("permitted")
        IslandOverlay.setEnabled(getApplication(), !on)
        publish()
    }
    fun fridayStatus(): FridayUi = FridayUi.from(getApplication())
    fun toggleFriday() {
        val cur = fridayStatus()
        FridayReminderScheduler.configure(getApplication(), !cur.enabled, cur.hour, 0)
        toast = if (!cur.enabled) "Promemoria ogni venerdì alle ${"%02d".format(cur.hour)}:00" else "Promemoria venerdì spento"
        haptic("click")
        publish()
    }
    fun shiftFriday(delta: Int) {
        val cur = fridayStatus()
        val hour = (cur.hour + delta).coerceIn(8, 22)
        FridayReminderScheduler.configure(getApplication(), true, hour, 0)
        toast = "Promemoria ogni venerdì alle ${"%02d".format(hour)}:00"
        haptic("click")
        publish()
    }
    fun islandStatus(): IslandUi {
        val o = JSONObject(IslandOverlay.statusJson(getApplication()))
        return IslandUi(o.optBoolean("enabled"), o.optBoolean("permitted"))
    }
    fun telegramStatus(): TelegramUi {
        val o = JSONObject(TelegramDirect.statusJson(getApplication()))
        return TelegramUi(o.optBoolean("configured"), o.optBoolean("hasToken"), o.optString("chatId"))
    }
    fun saveTelegram(token: String, chat: String) {
        val raw = TelegramDirect.saveConfig(getApplication(), token, chat, true)
        val o = JSONObject(raw)
        notice = if (o.optBoolean("ok")) "Credenziali salvate sul telefono." else o.optString("error", "Errore")
        noticeScope = "telegram"
        publish()
    }
    fun detectTelegram(token: String) { TelegramDirect.detectChatIdAsync(getApplication(), token) }
    fun testTelegram() { TelegramDirect.sendAsync(getApplication(), "🍕 <b>Pizza</b> · Invio diretto attivo!", "test") }
    fun clearTelegram() {
        TelegramDirect.clearConfig(getApplication())
        notice = "Credenziali rimosse."
        noticeScope = "telegram"
        publish()
    }
    fun exportBackup() { store.exportBackup(getApplication()) }
    fun importBackup(text: String) {
        val ok = store.importBackup(text)
        backupActionFailed = !ok
        notice = if (ok) "Backup ripristinato con successo!" else store.backupImportError
        noticeScope = "backup"
        if (ok) {
            main.removeCallbacks(draftSave)
            draftPending = false
            placeGen++
            resetForecast()
            WeatherCache.clear(getApplication())
            draft = store.readDraft()
            TimerNotifier.setWatchOnly(getApplication(), store.state.optBoolean("watchOnly"))
            refreshWeather(true)
        }
        publish()
    }
    fun openUpdates() {
        selectTab(Tab.ALTRO)
        updateFocus++
        openUpdateDialog()
    }

    fun setUpdateForeground(foreground: Boolean) {
        updateForeground = foreground
        // A completed manual check must not surprise the user on a later return.
        if (!foreground) {
            manualOfferRequested = false
            if (transfer.stage() == UpdateTransfer.Stage.HANDOFF) {
                installerHandoffPaused = true
            } else if (transfer.invalidateInstall()) {
                updateNotice = "Installazione sospesa. Torna in Pizza e tocca Installa aggiornamento."
                publishTransfer()
            }
        } else if (installerHandoffPaused) {
            installerHandoffPaused = false
            if (transfer.completeHandoffReturn()) {
                updateNotice = "Se l’installazione è stata annullata, puoi riprovare."
                publishTransfer()
            }
        }
    }

    fun updateWorkflowBusy(): Boolean =
        timer.running || ui.extra.any { !it.done && it.remainSec > 0 } ||
            weighed.isNotEmpty() || (ui.done.isNotEmpty() && ui.timeline.any { it.id !in ui.done }) ||
            ui.keepScreenOn || draftPending || store.pendingSave || showChangelog || askPreset

    /** Only the short, untouched initial foreground window may prompt automatically.
     * Periodic/background checks update cache and notifications, not the current screen. */
    fun maybeOpenStartupUpdate(safeForeground: Boolean) {
        if (UpdatePolicy.startupPrompt(safeForeground && updateForeground && tab == Tab.IMPASTO,
                automaticUpdateVisible && updateStatus == UpdateStatus.AVAILABLE && !updateBusy,
                updateWorkflowBusy() || updateDialogOpen, startupUpdateShown)) {
            startupUpdateShown = true
            updateDialogOpen = true
        }
    }

    fun openUpdateDialog() {
        refreshUpdateState()
        if (updateStatus == UpdateStatus.AVAILABLE && update != null) {
            startupUpdateShown = true
            updateDialogOpen = true
        } else if (checkingUpdate) manualOfferRequested = true
        else checkUpdate(force = true)
    }

    fun dismissUpdateDialog(skip: Boolean = false) {
        if (updateStage == UpdateTransfer.Stage.VERIFYING || updateStage == UpdateTransfer.Stage.HANDOFF) return
        if (skip && (updateStage == UpdateTransfer.Stage.DOWNLOADING || updateStage == UpdateTransfer.Stage.CANCELLING)) return
        val version = update?.latest
        if (updateStage == UpdateTransfer.Stage.DOWNLOADING) cancelUpdateDownload()
        if (version != null) {
            val app = getApplication<Application>()
            if (skip) UpdateMonitor.skip(app, version) else UpdateMonitor.later(app, version)
        }
        startupUpdateShown = true
        updateDialogOpen = false
        refreshUpdateState()
    }

    private fun publishTransfer() {
        updateStage = transfer.stage()
        updateProgress = if (updateStage == UpdateTransfer.Stage.DOWNLOADING || updateStage == UpdateTransfer.Stage.CANCELLING)
            transfer.percent() else null
    }

    fun refreshUpdateState() {
        val app = getApplication<Application>()
        autoUpdateCheck = UpdateMonitor.enabled(app)
        val notificationsNow = UpdateMonitor.notificationsAllowed(app)
        if (!updateNotificationsAllowed && notificationsNow) runCatching { UpdateMonitor.notifyCached(app) }
        updateNotificationsAllowed = notificationsNow
        updateLastSuccess = UpdateMonitor.lastSuccess(app)
        automaticUpdateVisible = UpdateMonitor.automaticOffer(app)
        if (checkingUpdate || transfer.busy()) return
        val cached = UpdateMonitor.cached(app)
        val offered = cached?.let {
            UpdateUi(it.optString("latest"), UpdateChecker.identity(it),
                UpdatePolicy.releaseNotes(it.optString("releaseNotes", "")))
        }
        if (offered?.identity != update?.identity) {
            transfer.offer(offered?.identity.orEmpty())
            publishTransfer()
            updateInstallError = null
            updateNotice = null
        }
        update = offered
        updateStatus = when {
            UpdateMonitor.lastError(app) -> UpdateStatus.ERROR
            !UpdatePolicy.fresh(updateLastSuccess, System.currentTimeMillis()) ->
                if (update != null || updateLastSuccess > 0) UpdateStatus.STALE else UpdateStatus.IDLE
            update != null -> UpdateStatus.AVAILABLE
            else -> UpdateStatus.CURRENT
        }
        if (update == null && updateDialogOpen && updateStatus == UpdateStatus.CURRENT) updateDialogOpen = false
    }

    fun setAutomaticUpdates(enabled: Boolean) {
        val app = getApplication<Application>()
        UpdateMonitor.setEnabled(app, enabled)
        autoUpdateCheck = enabled
        refreshUpdateState()
        if (enabled) {
            runCatching { UpdateWorker.schedule(app) }
            checkUpdate(force = false)
        } else runCatching { UpdateWorker.cancel(app) }
    }

    fun checkUpdate(force: Boolean = true) {
        if (transfer.busy()) return
        if (force) manualOfferRequested = true
        if (checkingUpdate) return
        checkingUpdate = true
        updateStatus = UpdateStatus.CHECKING
        updateInstallError = null
        updateNotice = null
        val app = getApplication<Application>()
        Thread({
            val ok = UpdateMonitor.check(app, force)
            main.post {
                if (disposed) return@post
                checkingUpdate = false
                refreshUpdateState()
                val manual = manualOfferRequested
                manualOfferRequested = false
                if (manual && updateForeground && tab == Tab.ALTRO &&
                    updateStatus == UpdateStatus.AVAILABLE && !showChangelog && !askPreset) {
                    startupUpdateShown = true
                    updateDialogOpen = true
                }
                if (force) toast = when {
                    !ok || updateStatus == UpdateStatus.ERROR -> "Controllo non riuscito. Riprova."
                    updateStatus == UpdateStatus.STALE || updateStatus == UpdateStatus.IDLE -> "Disponibilità da verificare. Riprova."
                    update != null -> "Nuova versione ${update?.latest} disponibile"
                    else -> "Sei già all’ultima versione"
                }
            }
        }, "pizza-update-check").start()
    }

    private fun updateMetadata(offered: UpdateUi): JSONObject? {
        val app = getApplication<Application>()
        return UpdateMonitor.freshCached(app)?.takeIf { UpdateChecker.identity(it) == offered.identity }
    }

    fun downloadUpdate() {
        if (!updateDialogOpen || updateBusy || updateStatus != UpdateStatus.AVAILABLE) return
        val app = getApplication<Application>()
        val offered = update ?: return
        val metadata = updateMetadata(offered)
        if (metadata == null) {
            refreshUpdateState()
            updateInstallError = "Disponibilità cambiata. Controlla di nuovo."
            return
        }
        val job = transfer.beginDownload(offered.identity)
        if (job == 0L) return
        val cancellation = UpdateChecker.DownloadCancellation()
        downloadCancellation = cancellation
        updateInstallError = null
        updateNotice = null
        publishTransfer()
        Thread({
            try {
                UpdateChecker.download(app, metadata, cancellation) { progress ->
                    main.post { if (!disposed && transfer.progress(job, progress)) publishTransfer() }
                }
                main.post {
                    if (disposed || downloadCancellation !== cancellation) return@post
                    downloadCancellation = null
                    val ready = transfer.downloaded(job)
                    updateNotice = if (ready) "Download completato. Firma e SHA-256 verificati."
                        else "Download annullato."
                    publishTransfer()
                    refreshUpdateState()
                }
            } catch (e: Exception) {
                main.post {
                    if (disposed || downloadCancellation !== cancellation) return@post
                    downloadCancellation = null
                    val cancelled = transfer.stage() == UpdateTransfer.Stage.CANCELLING
                    if (!transfer.failed(job)) return@post
                    updateNotice = if (cancelled) "Download annullato." else null
                    updateInstallError = if (cancelled) null else updateError(e, "Download non riuscito. Riprova.")
                    publishTransfer()
                    refreshUpdateState()
                }
            }
        }, "pizza-update-download").start()
    }

    fun cancelUpdateDownload() {
        if (!transfer.cancel()) return
        downloadCancellation?.cancel()
        updateNotice = "Annullamento download…"
        publishTransfer()
    }

    private fun updateError(error: Throwable, fallback: String): String =
        if (error is IllegalArgumentException || error is IllegalStateException)
            error.message?.takeIf { it.isNotBlank() } ?: fallback else fallback

    private fun safeToInstall(): Boolean {
        // Never start an upgrade if a pending recipe/diary write cannot be confirmed.
        flushDraft()
        return !store.pendingSave || store.save(syncNative = false)
    }

    private fun resumed(activity: MainActivity): Boolean =
        !activity.isFinishing && !activity.isDestroyed &&
            activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)

    /** Separate, explicit install tap; download completion never opens Android's installer. */
    fun installUpdate(activity: MainActivity) {
        if (!updateDialogOpen || updateBusy || !resumed(activity) ||
            updateStatus != UpdateStatus.AVAILABLE || updateStage != UpdateTransfer.Stage.READY) return
        val app = getApplication<Application>()
        val offered = update ?: return
        val metadata = updateMetadata(offered)
        if (metadata == null) {
            refreshUpdateState()
            updateInstallError = "Disponibilità cambiata. Controlla di nuovo."
            return
        }
        updateInstallError = null
        updateNotice = null
        try {
            if (!app.packageManager.canRequestPackageInstalls()) {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")))
                updateNotice = "Consenti l’installazione da Pizza, poi riprova."
                return
            }
        } catch (_: Exception) {
            updateInstallError = "Impossibile aprire le impostazioni di installazione."
            return
        }
        if (!safeToInstall()) {
            updateInstallError = "Salva le modifiche locali prima di aggiornare. Riprova."
            return
        }
        val job = transfer.beginInstall(offered.identity)
        if (job == 0L) return
        publishTransfer()
        Thread({
            try {
                val verified = UpdateChecker.prepareInstall(app, metadata)
                main.post {
                    if (disposed || !transfer.installPending(job, offered.identity)) return@post
                    if (!updateDialogOpen || !resumed(activity) || updateMetadata(offered) == null) {
                        if (transfer.deferInstall(job)) {
                            updateNotice = "Torna in Pizza e tocca Installa aggiornamento."
                            publishTransfer()
                            refreshUpdateState()
                        }
                        return@post
                    }
                    if (!safeToInstall()) {
                        if (transfer.deferInstall(job)) {
                            updateInstallError = "Modifiche locali non salvate. Aggiornamento sospeso."
                            publishTransfer()
                        }
                        return@post
                    }
                    if (!transfer.verifiedForHandoff(job, offered.identity)) return@post
                    runCatching { UpdateChecker.install(activity, verified) }.onSuccess {
                        // Hold HANDOFF until an actual pause followed by resume; queued taps cannot start again.
                        updateNotice = "Conferma l’installazione richiesta da Android."
                    }.onFailure { err ->
                        transfer.failed(job)
                        updateInstallError = updateError(err, "Impossibile aprire l’installazione Android. Riprova.")
                    }
                    publishTransfer()
                    refreshUpdateState()
                }
            } catch (e: Exception) {
                main.post {
                    if (disposed || !transfer.installPending(job, offered.identity)) return@post
                    // A publication/network preflight failure leaves only the locally verified file ready.
                    // Another Install tap re-fetches official metadata and the sidecar; no stale token survives.
                    if (e is UpdateChecker.InstallPreflightException) transfer.deferInstall(job)
                    else transfer.failed(job)
                    updateInstallError = updateError(e, "Verifica dell’APK non riuscita. Riprova.")
                    publishTransfer()
                    refreshUpdateState()
                }
            }
        }, "pizza-update-install-verify").start()
    }
    fun addMulti(sec: Int, label: String) {
        store.addMulti(sec, label)
        toast = "⏱ Timer «$label» avviato!"
        haptic("click")
        publish()
    }
    fun deleteMulti(id: String) { store.deleteMulti(id); publish() }
    fun setQuery(q: String) { store.state.put("diaryQuery", q); publish() }
    fun setDiaryFilter(f: String) { store.state.put("diaryFilter", f); store.save(); haptic("tick"); publish() }
    fun updateDraft(d: DiaryDraft) {
        draft = d
        store.stageDraft(d)
        draftPending = true
        main.removeCallbacks(draftSave)
        main.postDelayed(draftSave, 700L)
    }
    fun flushDraft() {
        main.removeCallbacks(draftSave)
        if (!draftPending) return
        draftPending = false
        store.save(syncNative = false)
        persistenceNotice = store.persistenceNotice
    }
    override fun onCleared() {
        disposed = true
        downloadCancellation?.cancel()
        flushDraft()
        super.onCleared()
    }
    fun saveDiary() {
        main.removeCallbacks(draftSave)
        draftPending = false
        val confirmed = store.saveDiary(draft)
        diaryActionFailed = !confirmed
        if (confirmed) {
            draft = DiaryDraft()
        } else {
            // Retry saving only the draft; the entry itself requires another explicit tap.
            draftPending = true
            main.postDelayed(draftSave, 700L)
        }
        toast = if (confirmed) "Pizzata salvata nel diario!" else "Pizzata non salvata. Bozza e foto conservate: riprova."
        notice = toast.orEmpty()
        noticeScope = ""
        haptic(if (confirmed) "heavy" else "click")
        publish()
    }
    fun deleteDiary(index: Int) {
        val confirmed = store.deleteDiary(index)
        diaryActionFailed = !confirmed
        toast = if (confirmed) "Pizzata eliminata." else "Pizzata non eliminata: riprova."
        notice = toast.orEmpty()
        noticeScope = ""
        publish()
    }
    fun repeatDiary(index: Int) {
        if (store.repeatDiary(index)) {
            diaryActionFailed = false
            tab = Tab.IMPASTO
            haptic("click")
        } else {
            diaryActionFailed = true
            toast = "Ricetta non ricaricata."
            notice = toast.orEmpty()
            noticeScope = ""
        }
        publish()
    }
    fun shareCard(index: Int) { store.shareCard(getApplication(), index); haptic("click") }
    fun diaryTelegram(index: Int) {
        val msg = store.diaryMessage(index) ?: return
        telegram(msg, "diary")
    }
    fun setPhoto(dataUrl: String) { updateDraft(draft.copy(photo = dataUrl)) }

    private fun telegram(text: String, kind: String) {
        val st = telegramStatus()
        if (!st.configured) {
            notice = "Configura Telegram Diretto in Altro."
            noticeScope = ""
            toast = notice
            publish()
            return
        }
        TelegramDirect.sendAsync(getApplication(), text, kind)
    }

    private fun copy(text: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("pizza", text))
    }

    private fun onNative(fn: String, json: String) {
        val o = try { JSONObject(json) } catch (_: Exception) { return }
        if (fn == "pizzaTelegramResult") {
            val text = when {
                o.optBoolean("ok") && o.optString("action") == "detect" -> "Chat ID rilevato: ${o.optString("chatId")}"
                o.optBoolean("ok") -> "Inviato su Telegram!"
                else -> o.optString("error", "Errore Telegram.")
            }
            notice = text
            noticeScope = "telegram"
            toast = text
            publish()
        }
    }

    private fun readNativeTimer() {
        val o = try { JSONObject(TimerNotifier.stateJson(getApplication())) } catch (_: Exception) { JSONObject() }
        val running = o.optBoolean("running")
        val endAt = o.optLong("endAt")
        val total = o.optInt("totalSec", 80).coerceAtLeast(1)
        val left = if (running) max(0, ceil((endAt - System.currentTimeMillis()) / 1000.0).toInt()) else 0
        timer = TimerUi(running && left > 0, left, total, o.optString("label", "Timer"), store.state.optBoolean("watchOnly"))
    }

    private fun publish() {
        persistenceNotice = store.persistenceNotice
        store.syncDerivedWeights()
        ui = store.snapshot()
        reconcileWeighed()
        readNativeTimer()
        if (linkToast) linkToast = false
        applyForecastToWeather()
    }

    private fun maybeRefreshPhoneFix() {
        if (store.state.optString("placeMode", "none") != "phone") return
        val app = getApplication<Application>()
        val granted = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val age = System.currentTimeMillis() - store.state.optLong("placeFixAt", 0L)
        if (age < 6 * 3_600_000L && store.state.has("placeLat")) return
        val request = placeGen
        PlaceLocator.capture(app) { fix ->
            if (fix == null) return@capture
            main.post {
                if (request != placeGen || store.state.optString("placeMode", "none") != "phone") return@post
                val same = store.placeLat() == fix.lat && store.placeLon() == fix.lon
                if (!same) resetForecast()
                store.setPlace("phone", "Posizione del telefono", fix.lat, fix.lon)
                publish()
                if (!same) refreshWeather(true)
            }
        }
    }

    private fun applyForecastToWeather() {
        val mode = store.state.optString("placeMode", "none")
        val label = store.state.optString("placeLabel", "")
        if (mode == "none") {
            weather = WeatherUi()
            return
        }
        if (forecastSamples.isNotEmpty() && !WeatherCache.usableAge(forecastFetchedAt, System.currentTimeMillis())) {
            weather = WeatherUi(status = "unavailable", place = label, note = "Previsione troppo vecchia: uso la temperatura impostata.")
            return
        }
        if (forecastSamples.isEmpty()) {
            weather = if (weather.status == "loading") weather.copy(place = label)
            else WeatherUi(
                status = "unavailable",
                place = label,
                note = "Meteo non disponibile: uso la temperatura impostata."
            )
            return
        }
        val indoor = store.weatherIndoor()
        val estimate = ProofWeather.suggest(
            store.currentInput(),
            forecastSamples,
            ProofWeather.ambientWindows(ui.timeline),
            indoor = indoor
        )
        val suggestion = estimate?.takeIf { it.coverage >= 0.75 }
        val note = when {
            estimate != null && suggestion == null -> "Previsione parziale: non propongo correzioni; uso la temperatura impostata."
            suggestion == null -> "Previsione insufficiente per le ore a temperatura ambiente: uso la temperatura impostata."
            suggestion.coverage < 0.99 -> "La previsione copre gran parte delle ore fuori dal frigo (non tutte)."
            else -> ""
        }
        weather = WeatherUi(
            status = if (suggestion == null) "unavailable" else "ready",
            place = label,
            suggestion = suggestion,
            indoor = indoor,
            fetchedAtMs = forecastFetchedAt,
            fromCache = forecastFromCache,
            recipeC = ui.dough.ambientC,
            yeastNow = ui.yeastG,
            yeastCode = ui.yeastCode,
            yeastMode = ui.yeastMode,
            taNow = ui.dough.taHours,
            tcNow = ui.dough.tcHours,
            note = note
        )
    }

    private fun haptic(kind: String) {
        try {
            val app = getApplication<Application>()
            val vib = if (android.os.Build.VERSION.SDK_INT >= 31) {
                (app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as android.os.VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
            }
            if (!vib.hasVibrator()) return
            val effect = when (kind) {
                "heavy" -> android.os.VibrationEffect.EFFECT_DOUBLE_CLICK
                "click" -> android.os.VibrationEffect.EFFECT_CLICK
                else -> android.os.VibrationEffect.EFFECT_TICK
            }
            if (android.os.Build.VERSION.SDK_INT >= 29) vib.vibrate(android.os.VibrationEffect.createPredefined(effect))
            else vib.vibrate(android.os.VibrationEffect.createOneShot(if (kind == "heavy") 30 else 14, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {}
    }
}

enum class Tab(val label: String) { IMPASTO("Impasto"), TIMELINE("Timeline"), SPESA("Spesa"), DIARIO("Diario"), ALTRO("Altro") }

data class TimerUi(val running: Boolean = false, val leftSec: Int = 0, val totalSec: Int = 80, val label: String = "Timer", val watchOnly: Boolean = false)
enum class UpdateStatus { IDLE, CHECKING, CURRENT, AVAILABLE, STALE, ERROR }
data class UpdateUi(val latest: String, val identity: String, val releaseNotes: String)
data class IslandUi(val enabled: Boolean, val permitted: Boolean)
data class TelegramUi(val configured: Boolean, val hasToken: Boolean, val chatId: String)
data class FridayUi(val enabled: Boolean, val hour: Int, val minute: Int) {
    companion object {
        fun from(ctx: Context): FridayUi {
            val o = JSONObject(FridayReminderScheduler.statusJson(ctx))
            return FridayUi(o.optBoolean("enabled"), o.optInt("hour", 18), o.optInt("minute", 0))
        }
    }
}
data class DiaryDraft(val title: String = "", val rating: Int = 5, val crust: Int = 5, val bake: Int = 5, val digest: Int = 5, val note: String = "", val photo: String = "")

data class AppUi(
    val style: String = "napoletana",
    val presetId: String = "stg24",
    val flour1Id: String = "caputo_pizzeria",
    val personalFlours: List<PersonalFlour> = emptyList(),
    val yeastMode: String = "lbf",
    val yeastCode: String = "LBF",
    val yeastName: String = "Fresco",
    val yeastG: Double = 0.0,
    val yeastAlt: String = "",
    val mixer: Boolean = true,
    val flourC: Double = 21.0,
    val targetC: Double = 24.0,
    val bakeAt: String = "",
    val done: Set<String> = emptySet(),
    val theme: String = "auto",
    val textScale: String = "normal",
    val highContrast: Boolean = false,
    val keepScreenOn: Boolean = false,
    val watchOnly: Boolean = false,
    val nutrTopping: String = "margherita",
    val compareId: String = "gf24",
    val rescueType: String = "water",
    val rescueG: Double = 30.0,
    val tegliaW: Int = 40,
    val tegliaD: Int = 30,
    val tegliaDensity: Double = 0.65,
    val palaL: Int = 35,
    val palaW: Int = 22,
    val palaDensity: Double = 0.55,
    val temp: Map<String, String> = emptyMap(),
    val presetsCustom: List<Triple<String, String, Boolean>> = emptyList(),
    val customPresetStyles: Map<String, String> = emptyMap(),
    val warnings: List<String> = emptyList(),
    val flourWarn: String? = null,
    val dough: PizzaMath.Dough = PizzaMath.calculateDough(),
    val water: PizzaMath.WaterTemp = PizzaMath.calculateWaterTemp(),
    val mixerSteps: List<PizzaMath.MixerStep> = emptyList(),
    val nutrition: PizzaMath.Nutrition = PizzaMath.calculatePizzaNutrition(PizzaMath.calculateDough(), null, "margherita"),
    val compareName: String = "",
    val compareDough: PizzaMath.Dough = PizzaMath.calculateDough(),
    val compareDiff: PizzaMath.DoughDiff = PizzaMath.compareDoughs(PizzaMath.calculateDough(), PizzaMath.calculateDough()),
    val rescueSummary: String = "",
    val rescueTotal: Int = 0,
    val timeline: List<PizzaMath.TimelineStep> = emptyList(),
    val shop: PizzaMath.ShoppingList = PizzaMath.ShoppingList(0, emptyList()),
    val shopCounts: Map<String, Int> = emptyMap(),
    val shopChecked: Set<String> = emptySet(),
    val diary: List<DiaryRow> = emptyList(),
    val diaryFilter: String = "all",
    val diaryQuery: String = "",
    val diaryVisible: List<Int> = emptyList(),
    val extra: List<ExtraRow> = emptyList(),
    val gfNote: String? = null,
    val gfHydro: Double? = null,
    val gfOil: Double? = null,
    val placeMode: String = "none",
    val placeLabel: String = "",
    val placeReady: Boolean = false,
    val weatherIndoor: Boolean = true,
    val fridgeNotify: Boolean = true,
    val fridgeLeadMin: Int = 0,
    val doneStepAt: Map<String, Long> = emptyMap(),
    val timelineNote: String = "",
    val timelineAlarms: Boolean = false
)

data class WeatherUi(
    val status: String = "off",
    val place: String = "",
    val suggestion: ProofWeather.Suggestion? = null,
    val indoor: Boolean = true,
    val fetchedAtMs: Long = 0L,
    val fromCache: Boolean = false,
    val recipeC: Double = 21.0,
    val yeastNow: Double = 0.0,
    val yeastCode: String = "LBF",
    val yeastMode: String = "lbf",
    val taNow: Double = 0.0,
    val tcNow: Double = 0.0,
    val note: String = ""
)

data class DiaryRow(
    val index: Int, val title: String, val dateLabel: String, val style: String, val rating: Int,
    val crust: Int, val bake: Int, val digest: Int, val note: String, val photo: String,
    val balls: Int, val ballWeight: Int, val hydration: Double, val totalHours: Double,
    val taHours: Double, val tcHours: Double, val flour: Int, val water: Int, val salt: Double,
    val freshYeastG: Double, val flourLabel: String, val bakeTempC: Int,
    val hasRecipeSnapshot: Boolean = false,
    val trays: List<Tray> = emptyList()
)
data class ExtraRow(val id: String, val label: String, val remainSec: Int, val done: Boolean)

class PizzaStore(private val ctx: Context) {
    private val journal = PizzaJournal(ctx.filesDir)
    var persistenceNotice = ""
        private set
    var pendingSave = false
        private set
    private var lastSaveAttempt = 0L
    private var damaged = false
    private var recovered = false
    var backupImportError = "File JSON non valido."
        private set
    lateinit var state: JSONObject
    private lateinit var diary: JSONArray
    var lastTimerToast: String? = null

    fun load() {
        val loaded = journal.load()
        damaged = loaded.damaged
        recovered = loaded.recovered
        state = overlay(defaultState(), loaded.data?.state ?: JSONObject())
        diary = loaded.data?.diary ?: JSONArray()
        if (damaged) {
            persistenceNotice = "Dati locali danneggiati: salvataggi sospesi, ripristina un backup in Altro. Gli originali non vengono sovrascritti."
            return
        }
        if (recovered) persistenceNotice = "Recuperata la copia locale precedente. Verifica gli ultimi cambiamenti."
        rollBake()
        save()
    }

    fun snapshot(): AppUi {
        val recipe = recipe()
        val input = recipe.toInput()
        val d = PizzaMath.calculateDough(input)
        val style = state.optString("style", "napoletana")
        val ym = yeastMode()
        val (code, name, grams) = yeast(d, ym)
        val alt = when (ym) {
            "lsa" -> "LBF ${fmt(d.freshYeastG)}g · LSI ${fmt(d.lsiYeastG)}g"
            "lsi" -> "LBF ${fmt(d.freshYeastG)}g · LSA ${fmt(d.lsaYeastG)}g"
            else -> "LSA ${fmt(d.lsaYeastG)}g · LSI ${fmt(d.lsiYeastG)}g"
        }
        val warns = PizzaMath.getDoughWarnings(recipe.hydration, recipe.saltPct, recipe.ambientC, style).values.toList()
        val flourId = state.optString("flour1Id", "custom")
        val flour = PizzaMath.FLOUR_CATALOG.find { it.id == flourId }
        val wt = PizzaMath.calculateWaterTemp(state.optDouble("targetDoughC", 24.0), recipe.ambientC, state.optDouble("flourC", 21.0), state.optBoolean("mixer", true), waterG = d.water.toDouble())
        val nutrId = state.optString("nutrTopping", "margherita")
        val nutr = PizzaMath.calculatePizzaNutrition(d, flourId, nutrId)
        val cmpId = state.optString("comparePresetId", "gf24")
        val cmpPreset = PizzaMath.PRESETS.find { it.id == cmpId } ?: PizzaMath.PRESETS.first()
        val dB = PizzaMath.scalePresetToDough(cmpPreset, d)
        val rescue = PizzaMath.calculateDoughRescue(d, state.optString("rescueType", "water"), state.optDouble("rescueG", 30.0))
        val bakeMs = parseBake(state.optString("bakeAt")) ?: (System.currentTimeMillis() + 86_400_000L)
        val canonicalSteps = PizzaMath.buildTimeline(d, bakeMs, recipe.preheatMin, flourId, recipe.bakeTempC, recipe.bakeSec)
        val doneObj = state.optJSONObject("doneSteps") ?: JSONObject()
        val done = buildSet { val it = doneObj.keys(); while (it.hasNext()) { val k = it.next(); if (doneObj.optBoolean(k)) add(k) } }
        val completed = completedTimes(canonicalSteps)
        val stages = canonicalSteps.map { st -> completed[st.id]?.let { st.copy(atMs = it) } ?: st }
        val ballingAt = stages.firstOrNull { it.id == "balling" }?.atMs
        val steps = stages.map { st ->
            if (st.id == "fridge" && ballingAt != null && ballingAt > st.atMs && state.optString("timelineNote").isNotBlank())
                st.copy(detail = "Conserva l’impasto coperto a 4 °C fino allo staglio previsto. Intervallo della timeline: ${fmt((ballingAt-st.atMs)/3600_000.0)} h; verifica maturazione e temperatura.")
            else st
        }
        val actual = state.optJSONObject("doneStepAt") ?: JSONObject()
        val actualDone = done.mapNotNull { id -> actual.optLong(id).takeIf { it > 0 }?.let { id to it } }.toMap()
        val counts = readCounts()
        val checkedObj = state.optJSONObject("shopChecked") ?: JSONObject()
        val checked = buildSet { val it = checkedObj.keys(); while (it.hasNext()) { val k = it.next(); if (checkedObj.optBoolean(k)) add(k) } }
        val customs = readCustoms()
        val rows = readDiary()
        val filter = state.optString("diaryFilter", "all")
        val query = state.optString("diaryQuery", "")
        val visible = rows.filter { row ->
            if (filter == "5" && row.rating < 5) return@filter false
            if (filter == "4+" && row.rating < 4) return@filter false
            if (filter == "teglia" && row.style != "teglia") return@filter false
            if (filter == "napoletana" && row.style !in setOf("napoletana", "tonda")) return@filter false
            if (filter == "pala" && row.style != "pala") return@filter false
            if (query.isNotBlank()) {
                val hit = PizzaMath.filterDiaryEntries(listOf(PizzaMath.DiaryHit(row.title, row.flourLabel, row.note, row.dateLabel, row.hydration.takeIf { it.isFinite() }?.let(::plain).orEmpty())), query)
                if (hit.isEmpty()) return@filter false
            }
            true
        }.map { it.index }
        val now = System.currentTimeMillis()
        val extra = readExtra().map {
            ExtraRow(it.id, it.label, max(0, ceil((it.endAt - now) / 1000.0).toInt()), it.done || it.endAt <= now)
        }
        val tempObj = state.optJSONObject("tempLog") ?: JSONObject()
        val temp = mapOf(
            "mixAmb" to tempObj.optString("mixAmb"),
            "mixClose" to tempObj.optString("mixClose"),
            "ballAmb" to tempObj.optString("ballAmb"),
            "ovenC" to tempObj.optString("ovenC")
        )
        return AppUi(
            style = style,
            presetId = state.optString("presetId", "stg24"),
            flour1Id = flourId,
            personalFlours = readPersonalFlours(),
            yeastMode = ym,
            yeastCode = code,
            yeastName = name,
            yeastG = grams,
            yeastAlt = alt,
            mixer = state.optBoolean("mixer", true),
            flourC = state.optDouble("flourC", 21.0),
            targetC = state.optDouble("targetDoughC", 24.0),
            bakeAt = state.optString("bakeAt"),
            done = done,
            theme = state.optString("theme", "auto"),
            textScale = state.optString("textScale", "normal"),
            highContrast = state.optBoolean("highContrast"),
            keepScreenOn = state.optBoolean("keepScreenOn"),
            watchOnly = state.optBoolean("watchOnly"),
            nutrTopping = nutr.toppingId,
            compareId = cmpPreset.id,
            rescueType = state.optString("rescueType", "water"),
            rescueG = state.optDouble("rescueG", 30.0),
            tegliaW = state.optInt("tegliaW", 40),
            tegliaD = state.optInt("tegliaD", 30),
            tegliaDensity = state.optDouble("tegliaDensity", 0.65),
            palaL = state.optInt("palaL", 35),
            palaW = state.optInt("palaW", 22),
            palaDensity = state.optDouble("palaDensity", 0.55),
            temp = temp,
            presetsCustom = customs.map { Triple(it.id, it.name, it.id == state.optString("presetId")) },
            customPresetStyles = customs.associate { it.id to it.style },
            warnings = warns,
            flourWarn = PizzaMath.checkFlourFit(flourId, d),
            dough = d,
            water = wt,
            mixerSteps = PizzaMath.buildMixerSteps(d, wt, state.optBoolean("mixer", true), ym),
            nutrition = nutr,
            compareName = cmpPreset.name,
            compareDough = dB,
            compareDiff = PizzaMath.compareDoughs(d, dB),
            rescueSummary = rescue.summary,
            rescueTotal = rescue.newTotal,
            timeline = steps,
            shop = PizzaMath.calculateShoppingList(counts),
            shopCounts = counts,
            shopChecked = checked,
            diary = rows,
            diaryFilter = filter,
            diaryQuery = query,
            diaryVisible = visible,
            extra = extra,
            gfNote = if (flour?.glutenFree == true) flour.notes else null,
            gfHydro = flour?.recHydro,
            gfOil = flour?.oilRec,
            placeMode = state.optString("placeMode", "none").ifBlank { "none" },
            placeLabel = state.optString("placeLabel", ""),
            placeReady = state.optString("placeMode", "none") != "none" && state.has("placeLat") && state.has("placeLon"),
            weatherIndoor = weatherIndoor(),
            fridgeNotify = state.optBoolean("fridgeNotify", true),
            fridgeLeadMin = state.optInt("fridgeLeadMin", 0),
            doneStepAt = actualDone,
            timelineNote = state.optString("timelineNote"),
            timelineAlarms = state.optBoolean("timelineAlarms", false)
        )
    }

    fun save(replaceDamaged: Boolean = false, syncNative: Boolean = true): Boolean {
        syncDerivedWeights()
        state.remove("tab")
        lastSaveAttempt = System.currentTimeMillis()
        if ((damaged && !replaceDamaged) || !journal.write(PizzaJournal.Data(state, diary), replaceDamaged)) {
            pendingSave = true
            if (!damaged) persistenceNotice = "Salvataggio non riuscito: modifiche ancora in memoria. Riprovo automaticamente."
            return false
        }
        damaged = false
        pendingSave = false
        persistenceNotice = if (recovered) "Recuperata la copia locale precedente. Verifica gli ultimi cambiamenti." else ""
        if (syncNative) {
            runCatching { syncWidget() }
            runCatching { ExtraTimerScheduler.sync(ctx, state.optJSONArray("extraTimers")) }
            runCatching { syncFridgeAlarm() }
            runCatching { refreshTimelineAlarms() }
        }
        return true
    }

    fun retrySave() {
        if (pendingSave && !damaged && System.currentTimeMillis() - lastSaveAttempt >= 5000L) save()
    }
    fun readDraft(): DiaryDraft {
        val d = state.optJSONObject("diaryDraft") ?: return DiaryDraft()
        return DiaryDraft(d.optString("title"),d.optInt("rating",5),d.optInt("crust",5),d.optInt("bake",5),d.optInt("digest",5),d.optString("note"),d.optString("photo"))
    }
    fun stageDraft(d: DiaryDraft) {
        state.put("diaryDraft",JSONObject().put("title",d.title).put("rating",d.rating).put("crust",d.crust).put("bake",d.bake).put("digest",d.digest).put("note",d.note).put("photo",d.photo))
    }

    fun applyTrays(trays: List<Tray>): Boolean {
        if (state.optString("style") != "teglia" || (trays.isNotEmpty() && !trays.validTrays())) return false
        return saveConfirmedChange("Teglie non applicate") {
            if (trays.isEmpty()) recipeObj().remove("mixedTrays")
            else recipeObj().put("mixedTrays", traysJson(trays))
        }
    }

    /** Explicit editor actions must not become pending background mutations on failure. */
    private inline fun saveConfirmedChange(label: String, replaceDamaged: Boolean = false, mutate: () -> Unit): Boolean {
        val previousState = JSONObject(state.toString())
        // Diary mutations below build a replacement array, never edit this snapshot in place.
        val previousDiary = diary
        val wasPending = pendingSave
        val previousNotice = persistenceNotice
        val previousSaveAttempt = lastSaveAttempt
        try {
            mutate()
            if (save(replaceDamaged = replaceDamaged)) return true
        } catch (_: Exception) {
            // Restore the in-memory transaction too, including a failed preparation.
        }
        state = previousState
        diary = previousDiary
        pendingSave = wasPending
        lastSaveAttempt = previousSaveAttempt
        persistenceNotice = "$label: salvataggio non riuscito. I dati precedenti restano attivi." +
            if (previousNotice.isNotBlank()) " $previousNotice" else ""
        return false
    }

    fun syncDerivedWeights() {
        val recipe = recipeObj()
        when (state.optString("style")) {
            "teglia" -> recipe.put("ballWeight", PizzaMath.calculateTegliaWeight(state.optDouble("tegliaW", 40.0), state.optDouble("tegliaD", 30.0), state.optDouble("tegliaDensity", 0.65)))
            "pala" -> recipe.put("ballWeight", PizzaMath.calculatePalaWeight(state.optDouble("palaL", 35.0), state.optDouble("palaW", 22.0), state.optDouble("palaDensity", 0.55)))
        }
    }

    private fun resetTimelineForRecipe() {
        state.put("doneSteps", JSONObject())
        state.remove("doneStepAt"); state.remove("doneStepPlannedAt"); state.remove("timelineNote")
        // A newly selected recipe is a new plan; stale alarms must not follow it.
        state.put("timelineAlarms", false)
    }

    fun setStyle(style: String) {
        if (state.optString("style") != style) { resetTimelineForRecipe(); recipeObj().remove("mixedTrays") }
        state.put("style", style)
        val recipe = recipeObj()
        when (style) {
            "teglia" -> {
                recipe.put("balls", min(recipe.optInt("balls", 1), 2))
                recipe.put("hydration", max(75.0, recipe.optDouble("hydration", 80.0)))
                if (recipe.optDouble("oilPct", 0.0) == 0.0) recipe.put("oilPct", 2.5)
            }
            "pala" -> {
                recipe.put("balls", min(recipe.optInt("balls", 2), 3))
                recipe.put("hydration", max(76.0, recipe.optDouble("hydration", 78.0)))
                if (recipe.optDouble("oilPct", 0.0) == 0.0) recipe.put("oilPct", 2.0)
            }
            else -> {
                val p = PizzaMath.PRESETS.find { it.id == state.optString("presetId") } ?: PizzaMath.PRESETS.first()
                state.put("recipe", presetJson(p))
                p.flour1Id?.let { state.put("flour1Id", it) }
            }
        }
        save()
    }

    fun applyPreset(id: String) {
        val p = PizzaMath.PRESETS.find { it.id == id } ?: return
        resetTimelineForRecipe()
        state.put("style", "napoletana")
        state.put("presetId", id)
        p.flour1Id?.let { state.put("flour1Id", it) }
        state.put("recipe", presetJson(p))
        save()
    }

    fun step(field: String, delta: Double) {
        fun r1(v: Double) = round(v * 10) / 10.0
        fun r2(v: Double) = round(v * 100) / 100.0
        when (field) {
            "_flourC" -> state.put("flourC", r1((state.optDouble("flourC", 21.0) + delta).coerceIn(12.0, 35.0)))
            "_targetC" -> state.put("targetDoughC", r1((state.optDouble("targetDoughC", 24.0) + delta).coerceIn(20.0, 27.0)))
            "_tegliaW" -> state.put("tegliaW", (state.optDouble("tegliaW", 40.0) + delta).toInt().coerceIn(18, 60))
            "_tegliaD" -> state.put("tegliaD", (state.optDouble("tegliaD", 30.0) + delta).toInt().coerceIn(18, 60))
            "_tegliaDens" -> state.put("tegliaDensity", r2((state.optDouble("tegliaDensity", 0.65) + delta).coerceIn(0.45, 0.9)))
            "_palaL" -> state.put("palaL", (state.optDouble("palaL", 35.0) + delta).toInt().coerceIn(22, 60))
            "_palaW" -> state.put("palaW", (state.optDouble("palaW", 22.0) + delta).toInt().coerceIn(15, 38))
            "_palaDens" -> state.put("palaDensity", r2((state.optDouble("palaDensity", 0.55) + delta).coerceIn(0.4, 0.8)))
            "_rescueG" -> state.put("rescueG", r1((state.optDouble("rescueG", 30.0) + delta).coerceIn(0.0, 1000.0)))
            else -> {
                val recipe = recipeObj()
                recipe.put(field, r1(recipe.optDouble(field, 0.0) + delta))
            }
        }
        save()
    }

    fun readPersonalFlours(): List<PersonalFlour> = PersonalFlour.fromJson(state.optJSONArray("personalFlours"))

    fun savePersonalFlour(flour: PersonalFlour): Boolean {
        val valid = PersonalFlour.validated(flour.id, flour.brand, flour.type, flour.name, flour.w.toString())
            ?: return false
        val entries = readPersonalFlours().toMutableList()
        val index = entries.indexOfFirst { it.id == valid.id }
        if (index >= 0) entries[index] = valid
        else {
            if (entries.size >= PersonalFlour.MAX_CATALOG) return false
            entries.add(valid)
        }
        return saveConfirmedChange("Farina non salvata") {
            state.put("personalFlours", PersonalFlour.toJson(entries))
        }
    }

    fun deletePersonalFlour(id: String): Boolean {
        val entries = readPersonalFlours()
        if (entries.none { it.id == id }) return false
        return saveConfirmedChange("Farina non eliminata") {
            state.put("personalFlours", PersonalFlour.toJson(entries.filterNot { it.id == id }))
        }
    }

    fun usePersonalFlour(id: String, slot: Int): Boolean {
        val flour = readPersonalFlours().firstOrNull { it.id == id } ?: return false
        if (slot !in 1..2) return false
        if (slot == 2) {
            val builtIn = PizzaMath.FLOUR_CATALOG.find { it.id == state.optString("flour1Id") }
            if (builtIn?.glutenFree == true || recipeObj().optInt("flour1Pct", 100) >= 100) return false
        }
        return saveConfirmedChange("Farina non applicata") {
            val recipe = recipeObj()
            if (slot == 1) {
                // Personal W is not a gluten-free certification or a built-in nutrition record.
                state.put("flour1Id", "custom")
                recipe.put("flour1Name", flour.label).put("flour1W", flour.w)
            } else {
                recipe.put("flour2Name", flour.label).put("flour2W", flour.w)
            }
        }
    }

    fun setFlour(id: String) {
        state.put("flour1Id", id)
        val fl = PizzaMath.FLOUR_CATALOG.find { it.id == id }
        if (fl != null) {
            val recipe = recipeObj()
            recipe.put("flour1Name", fl.name)
            recipe.put("flour1W", fl.w)
        }
        save()
    }

    fun applyGf(): String? {
        val fl = PizzaMath.FLOUR_CATALOG.find { it.id == state.optString("flour1Id") } ?: return null
        val hydro = fl.recHydro
        val oil = fl.oilRec
        if (!fl.glutenFree || hydro == null || oil == null) return null
        val recipe = recipeObj()
        recipe.put("hydration", hydro)
        recipe.put("oilPct", oil)
        recipe.put("flour1Pct", 100)
        save()
        return "Impostati ${fmt(hydro)}% idro + ${fmt(oil)}% olio per ${fl.name}"
    }

    fun savePreset(name: String) {
        val arr = state.optJSONArray("customPresets") ?: JSONArray().also { state.put("customPresets", it) }
        val id = "cp-${System.currentTimeMillis()}"
        val item = JSONObject()
            .put("id", id).put("name", name).put("style", state.optString("style"))
            .put("flour1Id", state.optString("flour1Id"))
            .put("recipe", JSONObject(recipeObj().toString()))
        val next = JSONArray().put(item)
        for (i in 0 until min(11, arr.length())) next.put(arr.get(i))
        state.put("customPresets", next)
        state.put("presetId", id)
        save()
    }

    fun deletePreset(id: String) {
        val arr = state.optJSONArray("customPresets") ?: return
        val next = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != id) next.put(o)
        }
        state.put("customPresets", next)
        save()
    }

    fun loadPreset(id: String): String? {
        val arr = state.optJSONArray("customPresets") ?: return null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != id) continue
            resetTimelineForRecipe()
            state.put("presetId", id)
            state.put("style", o.optString("style", "napoletana"))
            if (o.optString("flour1Id").isNotBlank()) state.put("flour1Id", o.optString("flour1Id"))
            o.optJSONObject("recipe")?.let { state.put("recipe", JSONObject(it.toString())) }
            save()
            return o.optString("name")
        }
        return null
    }

    fun shopQty(id: String, delta: Int) {
        val counts = state.optJSONObject("shopCounts") ?: JSONObject().also { state.put("shopCounts", it) }
        counts.put(id, max(0, counts.optInt(id) + delta))
        save()
    }

    fun shopCheck(name: String) {
        val o = state.optJSONObject("shopChecked") ?: JSONObject().also { state.put("shopChecked", it) }
        if (o.optBoolean(name)) o.remove(name) else o.put(name, true)
        save()
    }

    fun shopText(): String {
        val res = PizzaMath.calculateShoppingList(readCounts())
        return "🍕 Lista spesa (${res.totalPizzas} pizze):\n" + res.items.joinToString("\n") { "• ${it.name}: ${it.qty} ${it.unit}" }
    }

    fun macroText(): String {
        val ui = snapshot()
        val n = ui.nutrition
        return (if (ui.dough.trays.isNotEmpty()) "Media per teglia · " else "") + "Pizza ${n.toppingLabel}: ${n.perPizza.kcal} kcal (Carbo ${n.perPizza.carbs}g · Prot ${n.perPizza.protein}g · Grassi ${n.perPizza.fat}g)"
    }

    fun shareRecipe(context: Context) {
        val recipe = recipe()
        if (recipe.trays.isNotEmpty()) return
        val q = PizzaMath.encodeRecipeParams(
            state.optString("style"), recipe.toInput(), state.optString("flour1Id", "custom"), yeastMode(),
            state.optDouble("tegliaW", 40.0), state.optDouble("tegliaD", 30.0), state.optDouble("tegliaDensity", 0.65),
            state.optDouble("palaL", 35.0), state.optDouble("palaW", 22.0), state.optDouble("palaDensity", 0.55)
        )
        val url = "https://chrisquire80.github.io/pizza/$q"
        val styleLbl = when (state.optString("style")) { "teglia" -> "Teglia"; "pala" -> "Pala"; else -> "Napoletana" }
        val compatibility = if (q.startsWith("?r=2&")) " (richiede Pizza Android 1.7.19 o Web 1.7.8, senza riduzione della ricetta)" else ""
        val summary = if (compatibility.isNotEmpty()) {
            val d = PizzaMath.calculateDough(recipe.toInput())
            val geometry = when (styleLbl) {
                "Pala" -> " · ${state.optInt("palaL")}×${state.optInt("palaW")} cm · ${fmt(state.optDouble("palaDensity"))} g/cm²"
                "Teglia" -> " · ${state.optInt("tegliaW")}×${state.optInt("tegliaD")} cm · ${fmt(state.optDouble("tegliaDensity"))} g/cm²"
                else -> ""
            }
            val flour = "${d.blend.f1Name} W${d.blend.f1W} ${d.blend.f1Pct}%" +
                if (d.blend.f2Pct > 0) " + ${d.blend.f2Name} W${d.blend.f2W} ${d.blend.f2Pct}%" else ""
            "\nSe non puoi aprire il link, usa questi parametri: ${d.balls}×${d.ballWeight} g$geometry; $flour; " +
                "idratazione ${fmt(d.hydration)}%, sale ${fmt(d.saltPct)}%, olio ${fmt(d.oilPct)}%; " +
                "TA ${fmt(d.taHours)}h, TC ${fmt(d.tcHours)}h, ${fmt(d.ambientC)} °C; " +
                "${recipe.prefType} ${fmt(d.preferment?.pct ?: 0.0)}%, lievito ${yeastMode().uppercase()}."
        } else ""
        val text = "Ricetta Pizza ($styleLbl · ${fmt(PizzaMath.calculateDough(recipe.toInput()).hydration)}% idro)$compatibility: $url$summary"
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, "Ricetta Pizza")
        context.startActivity(Intent.createChooser(send, "Condividi ricetta").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Older checkmarks have no real timestamp. Preserve the old planned time, never label it as actual. */
    private fun completedTimes(steps: List<PizzaMath.TimelineStep>): Map<String, Long> {
        val done = state.optJSONObject("doneSteps") ?: JSONObject()
        val actual = state.optJSONObject("doneStepAt") ?: JSONObject()
        val planned = state.optJSONObject("doneStepPlannedAt") ?: JSONObject()
        return steps.filter { done.optBoolean(it.id) }.associate { st ->
            st.id to actual.optLong(st.id).takeIf { it > 0 }.let { it ?: planned.optLong(st.id).takeIf { t -> t > 0 } ?: st.atMs }
        }
    }

    private fun canonical(at: Long): List<PizzaMath.TimelineStep> {
        val recipe = recipe()
        return PizzaMath.buildTimeline(PizzaMath.calculateDough(recipe.toInput()), at,
            recipe.preheatMin, state.optString("flour1Id", "custom"), recipe.bakeTempC, recipe.bakeSec)
    }

    fun shiftBake(minutes: Int): String {
        val old = parseBake(state.optString("bakeAt")) ?: return "Prima imposta un orario valido."
        return replanBake(bakeFmt().format(Date(old + minutes * 60_000L)))
    }

    fun replanBake(raw: String): String {
        val value = raw.trim()
        val target = parseBake(value) ?: return "Usa il formato AAAA-MM-GGTHH:mm (es. 2026-12-19T20:30)."
        val now = System.currentTimeMillis()
        if (target <= now) return "L’infornata deve essere nel futuro."
        val old = parseBake(state.optString("bakeAt")) ?: target
        if (target == old) return "Orario invariato."
        val previous = canonical(old)
        val done = completedTimes(previous)
        val result = app.pizza.engine.SmartTimeline.recalculate(previous, canonical(target), done, now)
        result.error?.let { return it }
        val actual = state.optJSONObject("doneStepAt") ?: JSONObject()
        val planned = state.optJSONObject("doneStepPlannedAt") ?: JSONObject()
        done.forEach { (id, at) -> if (actual.optLong(id) <= 0) planned.put(id, at) }
        state.put("doneStepPlannedAt", planned)
        state.put("bakeAt", value)
        if (StepReminderScheduler.wasScheduled(ctx)) state.put("timelineAlarms", true)
        val legacy = done.keys.any { actual.optLong(it) <= 0 }
        val note = listOfNotNull(result.warning, if (legacy) "Le spunte precedenti senza orario reale mantengono l’orario pianificato." else null).joinToString(" ")
        state.put("timelineNote", note)
        if (!save()) return "Timeline ricalcolata in memoria. Salvataggio in attesa; gli avvisi verranno aggiornati dopo il salvataggio."
        return "Timeline ricalcolata. Fasi completate e timer in corso invariati. " + note
    }

    fun scheduleAlarms(): Boolean {
        state.put("timelineAlarms", true)
        if (!save()) return false
        return true
    }

    fun refreshTimelineAlarms() {
        val ui = snapshot()
        val enabled = if (state.has("timelineAlarms")) state.optBoolean("timelineAlarms", false) else StepReminderScheduler.wasScheduled(ctx)
        if (!enabled) {
            if (StepReminderScheduler.wasScheduled(ctx)) StepReminderScheduler.scheduleAll(ctx, null)
            return
        }
        val skipBalling = state.optBoolean("fridgeNotify", true) && ui.timeline.any { it.id == "fridge" }
        val arr = JSONArray()
        for (st in ui.timeline) {
            if (st.id in ui.done || (skipBalling && st.id == "balling")) continue
            arr.put(JSONObject().put("atMs", st.atMs).put("title", st.title).put("detail", st.detail).put("id", st.id))
        }
        StepReminderScheduler.scheduleAll(ctx, arr.toString())
    }

    fun currentInput() = recipe().toInput()

    fun placeLat(): Double = if (state.has("placeLat")) state.optDouble("placeLat") else Double.NaN
    fun placeLon(): Double = if (state.has("placeLon")) state.optDouble("placeLon") else Double.NaN
    fun weatherIndoor(): Boolean = state.optBoolean("weatherIndoor", true)
    fun setWeatherIndoor(indoor: Boolean) {
        state.put("weatherIndoor", indoor)
        save()
    }

    fun setPlace(mode: String, label: String, lat: Double, lon: Double) {
        state.put("placeMode", mode)
        state.put("placeLabel", label.take(48))
        state.put("placeLat", ProofWeather.roundCoord(lat))
        state.put("placeLon", ProofWeather.roundCoord(lon))
        state.put("placeFixAt", System.currentTimeMillis())
        save()
    }

    fun clearPlace() {
        state.put("placeMode", "none")
        state.remove("placeLabel")
        state.remove("placeLat")
        state.remove("placeLon")
        state.remove("placeFixAt")
        save()
    }

    fun setRecipeNumber(field: String, value: Double) {
        setRecipeNumbers(mapOf(field to value))
    }

    fun setRecipeNumbers(values: Map<String, Double>) {
        val recipe = recipeObj()
        for ((key, value) in values) recipe.put(key, ProofWeather.round1(value))
        save()
    }

    fun syncFridgeAlarm() {
        try {
            if (!state.optBoolean("fridgeNotify", true)) {
                StepReminderScheduler.cancelFridgeOut(ctx)
                return
            }
            val recipe = recipe()
            val dough = PizzaMath.calculateDough(recipe.toInput())
            val bakeMs = parseBake(state.optString("bakeAt"))
            if (bakeMs == null || bakeMs <= System.currentTimeMillis()) {
                StepReminderScheduler.cancelFridgeOut(ctx)
                return
            }
            val steps = PizzaMath.buildTimeline(
                dough, bakeMs, recipe.preheatMin, state.optString("flour1Id", "custom"),
                recipe.bakeTempC, recipe.bakeSec
            )
            val done = state.optJSONObject("doneSteps")?.optBoolean("balling") == true
            val lead = state.optInt("fridgeLeadMin", 0)
            val at = ProofWeather.fridgeOutAlarmMs(steps, lead, System.currentTimeMillis(), done)
            if (at == null) StepReminderScheduler.cancelFridgeOut(ctx)
            else StepReminderScheduler.scheduleFridgeOut(ctx, at, ProofWeather.fridgeOutDetail(lead))
        } catch (_: Exception) {
            StepReminderScheduler.cancelFridgeOut(ctx)
        }
    }

    fun startTimer(sec: Int, label: String) {
        val s = max(10, sec)
        val end = System.currentTimeMillis() + s * 1000L
        TimerNotifier.start(ctx, end, s, label, state.optString("soundMode", "tapping"), state.optDouble("soundVol", 0.9).toFloat())
        syncWidget()
    }

    fun addMulti(sec: Int, label: String) {
        val arr = state.optJSONArray("extraTimers") ?: JSONArray().also { state.put("extraTimers", it) }
        arr.put(JSONObject()
            .put("id", "mt-${System.currentTimeMillis()}")
            .put("label", label)
            .put("endAt", System.currentTimeMillis() + max(10, sec) * 1000L)
            .put("done", false))
        save()
    }

    fun deleteMulti(id: String) {
        val arr = state.optJSONArray("extraTimers") ?: return
        val next = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") != id) next.put(o)
        }
        state.put("extraTimers", next)
        save()
    }

    fun completeExtraTimers(): Boolean {
        val arr = state.optJSONArray("extraTimers") ?: return false
        var changed = false
        lastTimerToast = null
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val t = arr.optJSONObject(i) ?: continue
            if (!t.optBoolean("done") && t.optLong("endAt") <= now) {
                t.put("done", true)
                changed = true
                lastTimerToast = "⏱ Timer «${t.optString("label")}» completato!"
            }
        }
        if (changed) save()
        return changed
    }

    fun saveDiary(draft: DiaryDraft): Boolean {
        // Keep the draft in the state snapshot even when called outside the ViewModel.
        stageDraft(draft)
        val d = PizzaMath.calculateDough(recipe().toInput())
        val now = Calendar.getInstance()
        val iso = SimpleDateFormat("yyyy-MM-dd", Locale.ITALY).format(now.time)
        val label = SimpleDateFormat("d MMMM yyyy", Locale.ITALY).format(now.time)
        val presetName = PizzaMath.PRESETS.find { it.id == state.optString("presetId") }?.name ?: "Napoletana"
        val title = draft.title.trim().ifBlank { if (state.optString("style") == "teglia") "Teglia Romana" else presetName }
        val row = JSONObject()
            .put("id", "p-${System.currentTimeMillis()}")
            .put("dateIso", iso).put("dateLabel", label).put("title", title)
            .put("style", state.optString("style")).put("rating", draft.rating)
            .put("crust", draft.crust).put("bake", draft.bake).put("digest", draft.digest)
            .put("note", draft.note.trim()).put("photo", draft.photo)
            .put("balls", d.balls).put("ballWeight", d.ballWeight).put("hydration", d.hydration)
            .put("totalHours", d.totalHours).put("taHours", d.taHours).put("tcHours", d.tcHours)
            .put("flour", d.flour).put("water", d.water).put("salt", d.salt).put("freshYeastG", d.freshYeastG)
            .put("bakeTempC", recipe().bakeTempC)
            .put("flourLabel", "${d.blend.f1Name} W${d.blend.avgW}")
            .put("recipeSnapshot", JSONObject(recipeObj().toString()))
            .put("mixedTrays", traysJson(d.trays))
            .put("recipeSizing", JSONObject().apply {
                for (key in diarySizingKeys(state.optString("style"))) {
                    if (state.has(key) && !state.isNull(key)) put(key, state.get(key))
                }
            })
            .put("recipeFlourId", state.optString("flour1Id"))
            .put("recipeYeastMode", state.optString("yeastMode"))
        val next = JSONArray().put(row)
        for (i in 0 until diary.length()) next.put(diary.get(i))
        return saveConfirmedChange("Pizzata non salvata") {
            diary = next
            state.remove("diaryDraft")
        }
    }

    fun deleteDiary(index: Int): Boolean {
        if (index !in 0 until diary.length()) return false
        val next = JSONArray()
        for (i in 0 until diary.length()) if (i != index) next.put(diary.get(i))
        return saveConfirmedChange("Pizzata non eliminata") {
            diary = next
        }
    }

    fun repeatDiary(index: Int): Boolean {
        val row = diary.optJSONObject(index) ?: return false
        val snap = row.optJSONObject("recipeSnapshot") ?: return false
        if (!canRepeatDiaryRecipe(row)) return false
        return saveConfirmedChange("Ricetta non ricaricata") {
            val sizing = row.optJSONObject("recipeSizing")
            for (key in diarySizingKeys(row.optString("style"))) {
                state.put(key, sizing!!.get(key))
            }
            val historicalFlour = row.optString("recipeFlourId").ifBlank {
                PizzaMath.FLOUR_CATALOG.firstOrNull {
                    it.name == snap.optString("flour1Name") && it.w == snap.optInt("flour1W")
                }?.id ?: "custom"
            }
            state.put("flour1Id", historicalFlour)
            row.optString("recipeYeastMode").takeIf { it in setOf("lbf", "lsa", "lsi") }?.let { state.put("yeastMode", it) }
            resetTimelineForRecipe()
            val recipe = recipeObj()
            recipe.remove("mixedTrays")
            val it = snap.keys()
            while (it.hasNext()) {
                val k = it.next()
                recipe.put(k, snap.get(k))
            }
            row.optString("style").takeIf { it.isNotBlank() }?.let { state.put("style", it) }
        }
    }

    fun diaryMessage(index: Int): String? {
        val it = diary.optJSONObject(index) ?: return null
        val note = it.optString("note")
        fun num(key: String) = recordedDiaryValue(it.optDouble(key, Double.NaN))
        fun positive(key: String) = recordedDiaryPositive(it.optInt(key, 0))
        val trays = readTrays(it.optJSONArray("mixedTrays"))
        val portions = if (trays.isEmpty()) "${positive("balls")}×${positive("ballWeight")}g" else traySummary(trays)
        val rating = it.optInt("rating", 0).takeIf { it in 1..5 }?.let { "$it/5" } ?: "—"
        return "🍕 <b>${escape(it.optString("title"))}</b> (${escape(it.optString("dateLabel"))})\n" +
            "💧 ${num("hydration")}% idro · ⏱ ${num("totalHours")}h (${num("taHours")}h TA / ${num("tcHours")}h frigo)\n" +
            "🥣 $portions · Farina ${positive("flour")}g · Acqua ${positive("water")}g · LDB ${num("freshYeastG")}g\n" +
            "⭐ Voto: $rating" + if (note.isNotBlank()) "\n📝 ${escape(note)}" else ""
    }

    fun shareCard(context: Context, index: Int) {
        val row = readDiary().find { it.index == index } ?: return
        val rating = row.rating.takeIf { it in 1..5 } ?: 0
        // Historical data must not acquire the preset defaults used for new share cards.
        val card = PizzaMath.ShareCardData(
            row.title.take(34), row.dateLabel.uppercase(Locale.ITALY), "pizza-diario.png",
            row.balls, row.ballWeight, row.hydration, row.totalHours, row.taHours, row.tcHours,
            row.flour, row.water, row.salt, row.freshYeastG, row.bakeTempC,
            row.flourLabel, rating, "★".repeat(rating) + "☆".repeat(5 - rating), row.note.take(120), APP_VER,
            if (row.trays.isNotEmpty()) "${row.trays.size} teglie / ${row.trays.sumOf { it.grams }} g" else null
        )
        val photo = decodeDataUrl(row.photo)
        val png = ShareCard.render(card, photo)
        shareBytes(context, card.fileName, "image/png", png)
    }

    fun exportBackup(context: Context) {
        val payload = JSONObject()
            .put("version", APP_VER)
            .put("exportedAt", java.time.Instant.now().toString())
            .put("state", JSONObject(state.toString()))
            .put("diary", JSONArray(diary.toString()))
        val name = "pizza-backup-${java.time.LocalDate.now()}.json"
        shareBytes(context, name, "application/json", payload.toString(2).toByteArray(Charsets.UTF_8))
    }

    fun importBackup(text: String): Boolean {
        backupImportError = "File JSON non valido: nessun dato è stato sostituito."
        return try {
            val parsed = JSONObject(text)
            val importedState = parsed.getJSONObject("state")
            val newDiary = parsed.getJSONArray("diary")
            // Legacy diary objects remain readable, including incomplete recipes. Do not silently drop malformed rows.
            if ((0 until newDiary.length()).any { newDiary.optJSONObject(it) == null }) return false
            for (key in listOf("recipe", "diaryDraft", "doneSteps", "doneStepAt", "doneStepPlannedAt", "shopCounts", "shopChecked", "tempLog")) {
                if (importedState.has(key) && importedState.optJSONObject(key) == null) return false
            }
            for (key in listOf("customPresets", "personalFlours", "extraTimers")) {
                if (importedState.has(key) && importedState.optJSONArray(key) == null) return false
            }
            val newState = overlay(defaultState(), importedState)
            // Normalize an expired plan before the single atomic journal write.
            val confirmed = saveConfirmedChange("Ripristino non riuscito", replaceDamaged = true) {
                state = newState
                diary = newDiary
                rollBake()
            }
            backupImportError = if (confirmed) "" else "Ripristino non riuscito: impossibile salvare. I dati precedenti sono rimasti intatti."
            confirmed
        } catch (_: Exception) { false }
    }

    fun applyLink(query: String): Boolean = applyLink(PizzaMath.decodeRecipeParams(query))

    fun applyLink(link: PizzaMath.RecipeLink): Boolean {
        if (!link.found) return false
        return saveConfirmedChange("Ricetta non caricata") {
            resetTimelineForRecipe()
            state.put("style", link.style)
            state.put("flour1Id", link.flour1Id)
            state.put("yeastMode", link.yeastMode)
            val recipe = recipeObj()
            val r = link.recipe
            recipe.remove("mixedTrays")
            recipe.put("balls", r.balls).put("ballWeight", r.ballWeight).put("hydration", r.hydration)
                .put("saltPct", r.saltPct).put("oilPct", r.oilPct).put("taHours", r.taHours)
                .put("tcHours", r.tcHours).put("ambientC", r.ambientC)
                .put("prefType", when (r.prefType) {
                    PizzaMath.PrefType.BIGA -> "biga"
                    PizzaMath.PrefType.POOLISH -> "poolish"
                    else -> "direct"
                })
                .put("prefPct", r.prefPct).put("flour1Name", r.flour1Name).put("flour1W", r.flour1W)
                .put("flour1Pct", r.flour1Pct).put("flour2Name", r.flour2Name).put("flour2W", r.flour2W)
            if (link.style == "teglia") {
                state.put("tegliaW", link.tegliaW).put("tegliaD", link.tegliaD).put("tegliaDensity", link.tegliaDensity)
            }
            if (link.style == "pala") {
                state.put("palaL", link.palaL).put("palaW", link.palaW).put("palaDensity", link.palaDensity)
            }
        }
    }

    private fun syncWidget() {
        val ui = try { snapshot() } catch (_: Exception) { return }
        val d = ui.dough
        val styleLbl = when (ui.style) { "teglia" -> "Teglia"; "pala" -> "Pala"; else -> "Tonda" }
        val title = "$styleLbl · ${plain(d.hydration)}% idro · " + if (d.trays.isNotEmpty()) "${d.trays.size} teglie / ${d.totalWeight} g" else "${d.balls}×${d.ballWeight}g"
        var sub = "${d.flour}g farina · ${d.water}g acqua · ${plain(d.totalHours)}h"
        val pending = JSONArray()
        var next: PizzaMath.TimelineStep? = null
        val now = System.currentTimeMillis()
        for (st in ui.timeline) {
            if (st.id in ui.done) continue
            pending.put(JSONObject().put("atMs", st.atMs).put("title", st.title))
            if (st.atMs > now && (next == null || st.atMs < next!!.atMs)) next = st
        }
        if (next != null) sub = "Prossimo: ${next.title} (${WidgetPlan.formatWhen(next.atMs)})"
        PizzaWidgetProvider.savePlan(ctx, title, sub, pending.toString())
    }

    private fun recipe(): RecipeForm = RecipeForm.from(recipeObj())
    private fun recipeObj(): JSONObject = state.optJSONObject("recipe") ?: JSONObject().also { state.put("recipe", it) }
    private fun yeastMode(): String = when (val m = state.optString("yeastMode", "lbf")) {
        "dry" -> "lsi"; "fresh" -> "lbf"; else -> m
    }

    private fun readCounts(): Map<String, Int> {
        val o = state.optJSONObject("shopCounts") ?: return emptyMap()
        val out = linkedMapOf<String, Int>()
        val it = o.keys()
        while (it.hasNext()) {
            val k = it.next()
            out[k] = o.optInt(k)
        }
        return out
    }

    private data class Custom(val id: String, val name: String, val style: String)
    private fun readCustoms(): List<Custom> {
        val arr = state.optJSONArray("customPresets") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Custom(o.optString("id"), o.optString("name"), o.optString("style"))
        }
    }

    private data class Extra(val id: String, val label: String, val endAt: Long, val done: Boolean)
    private fun readExtra(): List<Extra> {
        val arr = state.optJSONArray("extraTimers") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Extra(o.optString("id"), o.optString("label"), o.optLong("endAt"), o.optBoolean("done"))
        }
    }

    private fun readDiary(): List<DiaryRow> = (0 until diary.length()).mapNotNull { i ->
        val o = diary.optJSONObject(i) ?: return@mapNotNull null
        DiaryRow(
            i, o.optString("title", "Pizza"), o.optString("dateLabel"), o.optString("style"),
            o.optInt("rating"), o.optInt("crust"), o.optInt("bake"), o.optInt("digest"),
            o.optString("note"), o.optString("photo"), o.optInt("balls"), o.optInt("ballWeight"),
            o.optDouble("hydration"), o.optDouble("totalHours"), o.optDouble("taHours"), o.optDouble("tcHours"),
            o.optInt("flour"), o.optInt("water"), o.optDouble("salt", Double.NaN), o.optDouble("freshYeastG", Double.NaN),
            o.optString("flourLabel"), o.optInt("bakeTempC", 0),
            canRepeatDiaryRecipe(o), readTrays(o.optJSONArray("mixedTrays"))
        )
    }

    private fun rollBake(): Boolean {
        val ms = parseBake(state.optString("bakeAt"))
        val now = System.currentTimeMillis()
        if (ms != null && ms > now) return false
        // Do not erase an unfinished real session merely because the planned bake time passed.
        val done = state.optJSONObject("doneSteps")
        if (ms != null && done != null && done.keys().asSequence().any { done.optBoolean(it) } && !done.optBoolean("bake")) return false
        val cal = Calendar.getInstance()
        if (ms != null) cal.timeInMillis = ms else {
            cal.timeInMillis = now + 86_400_000L
            cal.set(Calendar.HOUR_OF_DAY, 20)
            cal.set(Calendar.MINUTE, 30)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
        }
        while (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 1)
        state.put("bakeAt", bakeFmt().format(cal.time))
        resetTimelineForRecipe()
        return true
    }

    companion object {
        fun exists(ctx: Context) = PizzaJournal(ctx.filesDir).exists()

        @JvmStatic
        fun rescheduleFridgeFromDisk(ctx: Context) {
            try {
                val journal = PizzaJournal(ctx.filesDir)
                val loaded = journal.load()
                if (!journal.exists() || loaded.damaged || loaded.data == null) {
                    StepReminderScheduler.cancelFridgeOut(ctx)
                    return
                }
                val store = PizzaStore(ctx)
                store.state = overlay(defaultState(), loaded.data.state)
                store.diary = loaded.data.diary
                store.syncFridgeAlarm()
                if (store.state.optBoolean("timelineAlarms", false)) store.refreshTimelineAlarms()
            } catch (_: Exception) {
                StepReminderScheduler.cancelFridgeOut(ctx)
            }
        }

        fun importWebViewDump(ctx: Context, raw: String?) {
            if (raw.isNullOrBlank() || raw == "null") return
            try {
                val value = JSONTokener(raw).nextValue()
                val obj = when (value) {
                    is String -> if (value.isBlank() || value == "null") return else JSONObject(value)
                    is JSONObject -> value
                    else -> return
                }
                val stateStr = if (obj.isNull("state")) null else obj.optString("state")
                val diaryStr = if (obj.isNull("diary")) null else obj.optString("diary")
                if (stateStr.isNullOrBlank() && diaryStr.isNullOrBlank()) return
                val saved = if (!stateStr.isNullOrBlank()) JSONObject(stateStr) else JSONObject()
                val diary = if (!diaryStr.isNullOrBlank()) JSONArray(diaryStr) else JSONArray()
                val store = PizzaStore(ctx)
                store.state = overlay(defaultState(), saved)
                store.diary = diary
                store.rollBake()
                store.save()
            } catch (_: Exception) {}
        }

        fun writeDefaults(ctx: Context) {
            if (exists(ctx)) return
            val store = PizzaStore(ctx)
            store.state = defaultState()
            store.diary = JSONArray()
            store.rollBake()
            store.save()
        }

        private fun defaultState(): JSONObject {
            val preset = PizzaMath.PRESETS.first { it.id == "stg24" }
            val bake = Calendar.getInstance().apply {
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 20); set(Calendar.MINUTE, 30); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            return JSONObject()
                .put("style", "napoletana")
                .put("tegliaW", 40).put("tegliaD", 30).put("tegliaDensity", 0.65)
                .put("palaL", 35).put("palaW", 22).put("palaDensity", 0.55)
                .put("nutrTopping", "margherita").put("comparePresetId", "gf24")
                .put("tempLog", JSONObject().put("mixAmb", "").put("mixClose", "").put("ballAmb", "").put("ovenC", ""))
                .put("customPresets", JSONArray()).put("personalFlours", JSONArray()).put("extraTimers", JSONArray())
                .put("diaryQuery", "").put("textScale", "normal").put("highContrast", false)
                .put("presetId", "stg24").put("flour1Id", "caputo_pizzeria")
                .put("rescueType", "water").put("rescueG", 30).put("diaryFilter", "all")
                .put("recipe", presetJson(preset))
                .put("yeastMode", "lbf").put("mixer", true).put("flourC", 21).put("targetDoughC", 24)
                .put("bakeAt", bakeFmt().format(bake.time))
                .put("doneSteps", JSONObject())
                .put("shopCounts", JSONObject().put("margherita", 2).put("diavola", 1).put("bufalina", 1))
                .put("shopChecked", JSONObject())
                .put("theme", "auto").put("watchOnly", false).put("soundMode", "tapping")
                .put("soundVol", 0.9).put("keepScreenOn", false)
                .put("fridgeNotify", true).put("fridgeLeadMin", 0).put("placeMode", "none")
        }

        private fun presetJson(p: PizzaMath.Preset): JSONObject {
            val i = p.input
            return JSONObject()
                .put("id", p.id).put("name", p.name).put("sub", p.sub)
                .put("balls", i.balls).put("ballWeight", i.ballWeight).put("hydration", i.hydration)
                .put("saltPct", i.saltPct).put("oilPct", i.oilPct).put("taHours", i.taHours)
                .put("ambientC", i.ambientC).put("tcHours", i.tcHours)
                .put("prefType", when (i.prefType) {
                    PizzaMath.PrefType.BIGA -> "biga"
                    PizzaMath.PrefType.POOLISH -> "poolish"
                    else -> "direct"
                })
                .put("prefPct", if (i.prefType == PizzaMath.PrefType.DIRECT) 0 else i.prefPct)
                .put("flour1Name", i.flour1Name).put("flour1W", i.flour1W).put("flour1Pct", i.flour1Pct)
                .put("flour2Name", i.flour2Name).put("flour2W", i.flour2W)
                .put("preheatMin", p.preheatMin).put("bakeTempC", p.bakeTempC).put("bakeSec", p.bakeSec)
                .apply { if (p.flour1Id != null) put("flour1Id", p.flour1Id) }
        }

        private fun overlay(base: JSONObject, saved: JSONObject): JSONObject {
            val out = JSONObject(base.toString())
            val it = saved.keys()
            while (it.hasNext()) {
                val k = it.next()
                if (k == "tab") continue
                out.put(k, saved.get(k))
            }
            return out
        }

        private fun bakeFmt() = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ITALY).apply { isLenient = false }

        private fun parseBake(raw: String?): Long? {
            if (raw.isNullOrBlank() || !raw.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}"))) return null
            return try { bakeFmt().parse(raw)?.time } catch (_: Exception) { null }
        }

        private fun shareBytes(context: Context, name: String, mime: String, data: ByteArray) {
            val safe = ExportNames.safeName(name)
            val file = ExportFiles.writeCache(context, safe, data)
            val uri = FileProvider.getUriForFile(context, "app.pizza.coach.files", file)
            val send = Intent(Intent.ACTION_SEND)
                .setType(ExportNames.safeMime(mime))
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(send, "Condividi").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

data class RecipeForm(
    val balls: Int, val ballWeight: Int, val hydration: Double, val saltPct: Double, val oilPct: Double,
    val taHours: Double, val tcHours: Double, val ambientC: Double, val prefType: String, val prefPct: Double,
    val flour1Name: String, val flour1W: Int, val flour1Pct: Int, val flour2Name: String, val flour2W: Int,
    val preheatMin: Int, val bakeTempC: Int, val bakeSec: Int, val trays: List<Tray> = emptyList()
) {
    fun toInput() = PizzaMath.DoughInput(
        balls, ballWeight, hydration, saltPct, oilPct, taHours, tcHours, ambientC,
        when (prefType) {
            "biga" -> PizzaMath.PrefType.BIGA
            "poolish" -> PizzaMath.PrefType.POOLISH
            else -> PizzaMath.PrefType.DIRECT
        },
        if (prefType == "direct") 0.0 else prefPct,
        flour1Name, flour1W, flour1Pct, flour2Name, flour2W, trays = trays
    )

    companion object {
        fun from(o: JSONObject) = RecipeForm(
            o.optInt("balls", 4), o.optInt("ballWeight", 260), o.optDouble("hydration", 63.0),
            o.optDouble("saltPct", 2.8), o.optDouble("oilPct", 0.0), o.optDouble("taHours", 6.0),
            o.optDouble("tcHours", 18.0), o.optDouble("ambientC", 21.0), o.optString("prefType", "direct"),
            o.optDouble("prefPct", 0.0), o.optString("flour1Name", "Tipo 00"), o.optInt("flour1W", 280),
            o.optInt("flour1Pct", 100), o.optString("flour2Name", "Tipo 1"), o.optInt("flour2W", 260),
            o.optInt("preheatMin", 45), o.optInt("bakeTempC", 450), o.optInt("bakeSec", 80), readTrays(o.optJSONArray("mixedTrays"))
        )
    }
}

private fun yeast(d: PizzaMath.Dough, mode: String): Triple<String, String, Double> = when (mode) {
    "lsa" -> Triple("LSA", "Secco attivo", d.lsaYeastG)
    "lsi" -> Triple("LSI", "Secco istantaneo", d.lsiYeastG)
    else -> Triple("LBF", "Fresco", d.freshYeastG)
}

fun plain(v: Double): String = java.math.BigDecimal.valueOf(v).stripTrailingZeros().toPlainString()
fun fmt(v: Double): String = plain(v).replace('.', ',')

private fun escape(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
