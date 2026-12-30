package app.pizza.coach

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Shapes
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {
    private var startupUpdateWindow = false
    private var startupUpdateAt = 0L
    override fun onUserInteraction() {
        // Any actual tap/key ends the unsolicited startup window. Never interrupt a form or preparation.
        startupUpdateWindow = false
        super.onUserInteraction()
    }
    fun canPromptAtStartup(): Boolean = startupUpdateWindow &&
        SystemClock.elapsedRealtime() - startupUpdateAt in 0L..5000L &&
        hasWindowFocus() && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialQuery = intent?.data?.query
        val initialUpdates = intent?.getBooleanExtra(UpdateMonitor.EXTRA_OPEN_UPDATES, false) == true
        startupUpdateWindow = savedInstanceState == null && initialQuery.isNullOrBlank() && !initialUpdates
        startupUpdateAt = SystemClock.elapsedRealtime()
        intent?.removeExtra(UpdateMonitor.EXTRA_OPEN_UPDATES)
        runCatching { UpdateWorker.schedule(this) }
        setContent { Root(initialQuery, initialUpdates) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        startupUpdateWindow = false
        setIntent(intent)
        pendingQuery = intent.data?.query
        if (intent.getBooleanExtra(UpdateMonitor.EXTRA_OPEN_UPDATES, false)) {
            pendingUpdates = true
            intent.removeExtra(UpdateMonitor.EXTRA_OPEN_UPDATES)
        }
    }

    companion object {
        @Volatile var pendingQuery: String? = null
        @Volatile var pendingUpdates = false
    }
}

@Composable
private fun Root(initialQuery: String?, initialUpdates: Boolean) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var ready by remember { mutableStateOf(PizzaStore.exists(ctx)) }
    if (!ready) {
        MigrationScreen { ready = true }
    } else {
        PizzaRoot(initialQuery, initialUpdates)
    }
}

@Composable
private fun MigrationScreen(onDone: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val finished = remember { AtomicBoolean(false) }
    fun finish(raw: String?) {
        if (!finished.compareAndSet(false, true)) return
        if (raw != null) PizzaStore.importWebViewDump(ctx, raw)
        if (!PizzaStore.exists(ctx)) PizzaStore.writeDefaults(ctx)
        onDone()
    }
    val colors = pizzaColors(dark = true, highContrast = false)
    ProvidePizzaColors(colors) {
        PizzaBackdrop {
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                Text("Recupero diario e impasti…", color = colors.fg, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.headlineSmall)
                Text("Se sul telefono c’era già Pizza, vengono letti i dati della versione precedente.", color = colors.muted, modifier = Modifier.padding(top = 8.dp))
            }
            AndroidView(factory = { c ->
                WebView(c).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            view.evaluateJavascript(
                                "(function(){try{return JSON.stringify({state:localStorage.getItem('pizza-state-v1'),diary:localStorage.getItem('pizza-diary-v1')});}catch(e){return 'null';}})()"
                            ) { raw -> finish(raw) }
                        }
                    }
                    loadDataWithBaseURL(
                        "https://chrisquire80.github.io/pizza/",
                        "<html><body></body></html>",
                        "text/html",
                        "utf-8",
                        null
                    )
                }
            }, modifier = Modifier.size(0.dp))
        }
    }
    LaunchedEffect(Unit) {
        delay(4000)
        finish(null)
    }
}

@Composable
private fun PizzaRoot(initialQuery: String?, initialUpdates: Boolean) {
    val vm: PizzaViewModel = viewModel()
    val ui = vm.ui
    val life = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(life, vm) {
        vm.setUpdateForeground(life.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) vm.flushDraft()
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                vm.setUpdateForeground(true)
                vm.refreshUpdateState()
            }
            if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) vm.setUpdateForeground(false)
        }
        life.addObserver(observer)
        onDispose { life.removeObserver(observer); vm.setUpdateForeground(false); vm.flushDraft() }
    }
    val snack = remember { SnackbarHostState() }
    val context = androidx.compose.ui.platform.LocalContext.current
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.refreshUpdateState()
        if (granted) runCatching { UpdateMonitor.notifyCached(context) }
    }
    LaunchedEffect(Unit) {
        // Keep the existing initial timer permission request, but never repeatedly ask after denial.
        val prefs = context.getSharedPreferences("pizza_update_monitor", android.content.Context.MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("notification_permission_asked", false)) {
            prefs.edit().putBoolean("notification_permission_asked", true).apply()
            if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
                perm.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        vm.applyIncomingUrl(initialQuery)
        vm.refreshUpdateState()
        if (initialUpdates) vm.openUpdates()
    }
    LaunchedEffect(Unit) {
        while (true) {
            val q = MainActivity.pendingQuery
            if (q != null) {
                MainActivity.pendingQuery = null
                vm.applyIncomingUrl(q)
            }
            if (MainActivity.pendingUpdates) {
                MainActivity.pendingUpdates = false
                vm.openUpdates()
            }
            vm.tick()
            vm.maybeOpenStartupUpdate((context as MainActivity).canPromptAtStartup())
            delay(1000)
        }
    }
    LaunchedEffect(vm.toast) {
        val t = vm.toast ?: return@LaunchedEffect
        snack.showSnackbar(t)
        vm.consumeToast()
    }
    val view = LocalView.current
    DisposableEffect(ui.keepScreenOn) {
        val window = (view.context as MainActivity).window
        if (ui.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    val systemDark = isSystemInDarkTheme()
    val dark = when (ui.theme) { "dark" -> true; "light" -> false; else -> systemDark }
    val colors = pizzaColors(dark, ui.highContrast)
    val scheme = if (ui.highContrast) {
        if (dark) darkColorScheme(
            primary = Color.White, background = Color.Black, surface = Color.Black,
            onBackground = Color.White, onSurface = Color.White, onPrimary = Color.Black
        )
        else lightColorScheme(primary = Color.Black, background = Color.White, surface = Color.White, onPrimary = Color.White)
    } else if (dark) {
        darkColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent, secondary = colors.accent2,
            background = colors.bg, surface = colors.card, onBackground = colors.fg, onSurface = colors.fg,
            onSurfaceVariant = colors.muted, outline = colors.line, error = colors.warn,
            surfaceContainer = colors.card, surfaceContainerHigh = colors.card, surfaceContainerHighest = colors.inset
        )
    } else {
        lightColorScheme(
            primary = colors.accent, onPrimary = colors.onAccent, secondary = colors.accent2,
            background = colors.bg, surface = colors.card, onBackground = colors.fg, onSurface = colors.fg,
            onSurfaceVariant = colors.muted, outline = colors.line, error = colors.warn,
            surfaceContainer = colors.card, surfaceContainerHigh = colors.card, surfaceContainerHighest = colors.inset
        )
    }
    val scale = when (ui.textScale) { "lg" -> 1.15f; "xl" -> 1.32f; else -> 1f }
    val density = LocalDensity.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as MainActivity).window
            window.statusBarColor = colors.bg.toArgb()
            window.navigationBarColor = colors.bar.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale * scale)) {
        ProvidePizzaColors(colors) {
            MaterialTheme(
                colorScheme = scheme,
                shapes = Shapes(
                    extraSmall = RoundedCornerShape(10.dp),
                    small = RoundedCornerShape(12.dp),
                    medium = RoundedCornerShape(14.dp),
                    large = RoundedCornerShape(20.dp),
                    extraLarge = RoundedCornerShape(26.dp)
                )
            ) {
                if (vm.updateDialogOpen) vm.update?.let {
                    PizzaUpdateDialog(vm, it, context as MainActivity)
                }
                if (vm.showChangelog && !vm.updateDialogOpen) ChangelogDialog { vm.dismissChangelog() }
                if (vm.askPreset && !vm.updateDialogOpen) PresetDialog(
                    suggested = (if (ui.style == "teglia") "Teglia " else if (ui.style == "pala") "Pala " else "Impasto ") + fmt(ui.dough.hydration) + "%",
                    onDismiss = { vm.askPreset = false },
                    onSave = { vm.savePreset(it) }
                )
                PizzaBackdrop {
                    Scaffold(
                        containerColor = Color.Transparent,
                        contentColor = colors.fg,
                        snackbarHost = {
                            SnackbarHost(snack) { data ->
                                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                    Text(
                                        data.visuals.message,
                                        color = colors.fg,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color(0xF2140F0D))
                                            .border(1.dp, colors.accent2.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
                                            .padding(horizontal = 16.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        },
                        topBar = { PizzaHeader { vm.startTimer(80, "Cottura 450°C") } },
                        bottomBar = {
                            Column {
                                if (vm.timer.running) TimerDock(vm)
                                PizzaTabBar(vm.tab) { vm.selectTab(it) }
                            }
                        }
                    ) { pad ->
                        Column(Modifier.padding(pad).fillMaxSize()) {
                            if (vm.persistenceNotice.isNotBlank()) {
                                PizzaCard(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                                    Text(vm.persistenceNotice, color = colors.warn, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                            if (vm.tab != Tab.ALTRO && vm.automaticUpdateVisible &&
                                vm.updateStatus == UpdateStatus.AVAILABLE && !vm.updateWorkflowBusy()) vm.update?.let { upd ->
                                PizzaCard(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text("Nuova versione ${upd.latest} disponibile", color = colors.accent2, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelMedium)
                                            vm.updateInstallError?.let { Text(it, color = colors.warn, style = MaterialTheme.typography.labelSmall) }
                                            vm.updateProgress?.let { Text("Download… $it%", color = colors.muted, style = MaterialTheme.typography.labelSmall) }
                                        }
                                        PizzaButton("Apri aggiornamenti", { vm.openUpdates() }, Btn.Primary, compact = true, brandPrimary = true, enabled = !vm.updateBusy)
                                    }
                                }
                            }
                            when (vm.tab) {
                                Tab.IMPASTO -> ImpastoScreen(vm)
                                Tab.TIMELINE -> TimelineScreen(vm)
                                Tab.SPESA -> SpesaScreen(vm)
                                Tab.DIARIO -> DiarioScreen(vm)
                                Tab.ALTRO -> androidx.compose.runtime.key(vm.updateFocus) { AltroScreen(vm) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChangelogDialog(onClose: () -> Unit) {
    val colors = LocalPizzaColors.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Novità", color = colors.fg, fontWeight = FontWeight.ExtraBold) },
        containerColor = colors.card,
        shape = RoundedCornerShape(20.dp),
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                PIZZA_CHANGELOG.forEach { rel ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(rel.version, color = colors.accent2, fontWeight = FontWeight.ExtraBold)
                        Text(rel.date, color = colors.muted, style = MaterialTheme.typography.labelMedium)
                        rel.items.forEach { Text("• $it", color = colors.fg) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Chiudi", color = colors.accent2) } }
    )
}

@Composable
private fun PresetDialog(suggested: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(suggested) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nome del preset personale") },
        text = { OutlinedTextField(name, { name = it }, singleLine = true) },
        confirmButton = { TextButton({ onSave(name) }) { Text("Salva") } },
        dismissButton = { TextButton(onDismiss) { Text("Annulla") } }
    )
}
