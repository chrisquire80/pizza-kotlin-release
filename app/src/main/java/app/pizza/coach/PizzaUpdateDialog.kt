package app.pizza.coach

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** One native dialog for startup, notification, banner and Altro manual entry points. */
@Composable
fun PizzaUpdateDialog(vm: PizzaViewModel, offered: UpdateUi, activity: MainActivity) {
    val c = LocalPizzaColors.current
    val stage = vm.updateStage
    val available = vm.updateStatus == UpdateStatus.AVAILABLE
    val verifying = stage == UpdateTransfer.Stage.VERIFYING || stage == UpdateTransfer.Stage.HANDOFF
    val downloading = stage == UpdateTransfer.Stage.DOWNLOADING
    val cancelling = stage == UpdateTransfer.Stage.CANCELLING
    Dialog(onDismissRequest = { vm.dismissUpdateDialog() },
        properties = DialogProperties(dismissOnBackPress = !verifying, dismissOnClickOutside = false,
            usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(.92f).heightIn(max = 780.dp),
            color = c.card,
            shape = RoundedCornerShape(28.dp),
            border = BorderStroke(1.dp, c.line)
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Image(painterResource(R.drawable.ic_pizza_brand), contentDescription = null,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)))
                    Column {
                        Text("AGGIORNAMENTO APP", color = c.accent2, style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold)
                        Text("Pizza Coach", color = c.fg, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                }
                Text(if (available) "Una nuova versione è disponibile." else "Disponibilità da verificare",
                    color = c.fg, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.semantics { heading() })
                Surface(shape = RoundedCornerShape(16.dp), color = c.inset, modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, c.line)) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("INSTALLATA", style = MaterialTheme.typography.labelSmall, color = c.muted, fontWeight = FontWeight.Bold)
                            Text(BuildConfig.VERSION_NAME, style = MaterialTheme.typography.titleLarge, color = c.fg, fontWeight = FontWeight.ExtraBold)
                        }
                        Text("→", color = c.muted)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(if (available) "NUOVA" else "ULTIMA RILEVATA", style = MaterialTheme.typography.labelSmall,
                                color = c.accent2, fontWeight = FontWeight.Bold)
                            Text(offered.latest, style = MaterialTheme.typography.titleLarge, color = c.accent2, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
                Text("Cosa c’è di nuovo", color = c.fg, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
                // Trusted stable release body only, bounded by UpdatePolicy; even Markdown/HTML is inert text.
                Column(Modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState())) {
                    Text(offered.releaseNotes.ifBlank { "Note di rilascio non disponibili." },
                        color = if (offered.releaseNotes.isBlank()) c.muted else c.fg,
                        style = MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider(color = c.line)
                vm.updateInstallError?.let {
                    Text(it, color = c.warn, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                vm.updateNotice?.let {
                    Text(it, color = c.muted, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                when {
                    downloading || cancelling -> {
                        val progress = vm.updateProgress ?: 0
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(if (cancelling) "Annullamento…" else "Scaricamento in corso",
                                color = c.fg, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Text("$progress%", color = c.accent2, fontWeight = FontWeight.Bold)
                        }
                        LinearProgressIndicator(progress = { progress.coerceIn(0, 100) / 100f },
                            modifier = Modifier.fillMaxWidth(), color = c.accent2, trackColor = c.inset)
                        Text(if (progress == 100) "Verifica integrità e firma in corso."
                            else "Verifica di sicurezza dopo il download.", color = c.muted, style = MaterialTheme.typography.bodySmall)
                        PizzaButton("Installa aggiornamento", {}, Btn.Secondary, fill = true,
                            modifier = Modifier.fillMaxWidth(), enabled = false)
                        PizzaButton("Annulla download", { vm.cancelUpdateDownload() }, Btn.Ghost, fill = true,
                            modifier = Modifier.fillMaxWidth(), enabled = downloading)
                    }
                    verifying -> {
                        Text(if (stage == UpdateTransfer.Stage.HANDOFF) "Conferma l’installazione in Android."
                            else "Verifica del rilascio ufficiale e dell’APK in corso…", color = c.fg,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        if (stage == UpdateTransfer.Stage.VERIFYING)
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent2, trackColor = c.inset)
                        PizzaButton("Installa aggiornamento", {}, Btn.Secondary, fill = true,
                            modifier = Modifier.fillMaxWidth(), enabled = false)
                    }
                    !available -> {
                        Text(if (vm.updateStatus == UpdateStatus.CHECKING) "Controllo aggiornamenti…"
                            else "Verifica di nuovo la disponibilità prima di procedere.",
                            color = c.muted, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        PizzaButton("Controlla aggiornamenti", { vm.checkUpdate() }, Btn.Primary,
                            fill = true, modifier = Modifier.fillMaxWidth(), brandPrimary = true, enabled = !vm.updateBusy)
                    }
                    stage == UpdateTransfer.Stage.READY -> {
                        Text("Download completato", color = c.fg, fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Text("Firma e SHA-256 verificati in locale. Rilascio ufficiale e APK saranno ricontrollati prima dell’installazione.",
                            color = c.muted, style = MaterialTheme.typography.bodySmall)
                        PizzaButton("Installa aggiornamento", { vm.installUpdate(activity) }, Btn.Primary,
                            fill = true, modifier = Modifier.fillMaxWidth(), brandPrimary = true)
                        if (vm.updateInstallError != null)
                            PizzaButton("Controlla aggiornamenti", { vm.checkUpdate() }, Btn.Secondary,
                                fill = true, modifier = Modifier.fillMaxWidth())
                        Text("I tuoi dati restano nell’app. Android chiederà conferma.",
                            color = c.muted, style = MaterialTheme.typography.bodySmall)
                    }
                    else -> {
                        Text(if (stage == UpdateTransfer.Stage.FAILED) "Download o verifica non riusciti."
                            else "Pronto per il download", color = c.fg, fontWeight = FontWeight.Bold,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Text("Firma, checksum, pacchetto e versione verificati prima di installare.",
                            color = c.muted, style = MaterialTheme.typography.bodySmall)
                        PizzaButton(if (stage == UpdateTransfer.Stage.FAILED) "Riprova download" else "Scarica aggiornamento",
                            { vm.downloadUpdate() }, Btn.Primary, fill = true,
                            modifier = Modifier.fillMaxWidth(), brandPrimary = true)
                    }
                }
                HorizontalDivider(color = c.line)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PizzaButton("Salta questa versione", { vm.dismissUpdateDialog(skip = true) }, Btn.Ghost,
                        fill = true, modifier = Modifier.weight(1f), enabled = !downloading && !cancelling && !verifying)
                    PizzaButton("Più tardi", { vm.dismissUpdateDialog() }, Btn.Secondary,
                        fill = true, modifier = Modifier.weight(1f), enabled = !verifying)
                }
            }
        }
    }
}
