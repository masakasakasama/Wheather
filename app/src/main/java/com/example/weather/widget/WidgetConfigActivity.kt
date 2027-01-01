package com.example.weather.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.lifecycleScope
import com.example.weather.AppServices
import com.example.weather.data.cache.WidgetMode
import com.example.weather.data.cache.WidgetSettings
import com.example.weather.data.model.identityKey
import com.example.weather.ui.WeatherTheme
import com.example.weather.ui.place.displayWithRegion
import com.example.weather.worker.WeatherRefreshWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Host configuration edits one widget. The in-app fallback lists every provider's installed IDs. */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = readRequest() ?: run {
            finish()
            return
        }
        lifecycleScope.launch {
            val settings = AppServices.cache.widgets.settings()
            setContent {
                var saving by remember { mutableStateOf(false) }
                var error by remember { mutableStateOf<String?>(null) }
                WeatherTheme {
                    WidgetEditor(settings, request.targets, saving, error, ::finish) { changes, baseKey ->
                        saving = true
                        lifecycleScope.launch {
                            try {
                                save(request, changes, baseKey)?.let { error = it }
                            } finally {
                                saving = false
                            }
                        }
                    }
                }
            }
        }
    }

    /** Null when the host asks to configure a widget that is not installed. Cancelling is the default result. */
    private fun readRequest(): ConfigRequest? {
        val fromHost = intent.action == AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val installed = installedWeatherWidgets(this)
        if (fromHost && id !in installed) return null
        return ConfigRequest(fromHost, id, result, installed.filterKeys { !fromHost || it == id })
    }

    /** Stores the choice, redraws and closes; returns the text to show when that was not possible. */
    private suspend fun save(request: ConfigRequest, changes: Map<Int, WidgetMode>, baseKey: String?): String? = try {
        val active = installedWeatherWidgets(this)
        val stored = !(request.fromHost && request.id !in active) &&
            AppServices.cache.widgets.configure(changes.filterKeys { it in active }, baseKey)
        if (stored) {
            // Host configure may suppress the first onUpdate. Render cache before network.
            WeatherWidget().updateAll(applicationContext)
            WeatherSquareWidget().updateAll(applicationContext)
            redrawLockWidgets(applicationContext)
            SquareWidgetClockWorker.enqueue(applicationContext, redraw = true)
            WeatherRefreshWorker.onWidgetUpdate(applicationContext, configurationChanged = true)
            setResult(RESULT_OK, request.result)
            finish()
            null
        } else {
            "地点かウィジェットが変更されました。設定を開き直してください。"
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        "設定を反映できませんでした。もう一度お試しください。"
    }
}

private class ConfigRequest(
    val fromHost: Boolean,
    val id: Int,
    /** Returned to the host, both when cancelled and when saved. */
    val result: Intent,
    val targets: Map<Int, String>,
)

@Composable
private fun WidgetEditor(
    initial: WidgetSettings,
    targets: Map<Int, String>,
    saving: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onSave: (Map<Int, WidgetMode>, String?) -> Unit,
) {
    val original = initial.base?.identityKey()
    var base by rememberSaveable { mutableStateOf(original) }
    var selected by rememberSaveable { mutableStateOf(initial.baseIds.toList()) }
    val needsBase = targets.keys.any { it in selected } && base == null
    Scaffold { insets ->
        Column(Modifier.fillMaxSize().padding(insets).padding(horizontal = 20.dp)) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCancel, enabled = !saving) { Text("キャンセル") }
                Button(
                    enabled = !needsBase && !saving,
                    onClick = {
                        val changed = targets.keys.associateWith {
                            if (it in selected) WidgetMode.BASE else WidgetMode.CURRENT
                        }.filter { (id, mode) -> initial.mode(id) != mode }
                        onSave(changed, base?.takeIf { it != original })
                    },
                ) { Text(if (saving) "保存中" else "保存") }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("ウィジェット設定", style = MaterialTheme.typography.headlineSmall)
                Text(
                    if (targets.isEmpty()) "ホーム画面に追加すると、最初は現在地を表示します。"
                    else "表示する地点は、ウィジェットごとに選べます。アプリで開いている都市には連動しません。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "ロック画面に置く：ロック画面を長押し → ウィジェット → 天気",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                targets.forEach { (id, type) ->
                    Card(Modifier.fillMaxWidth()) {
                        val title = MaterialTheme.typography.titleMedium
                        Text("$type  ·  #$id", Modifier.padding(16.dp, 12.dp), style = title)
                        Option("現在地", id !in selected) { selected = selected - id }
                        Option("拠点", id in selected) { selected = (selected + id).distinct() }
                    }
                }
                Text("共通の拠点", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (initial.places.isEmpty()) "アプリの＋から都市を追加してください。"
                    else "ここで選んだ保存地点を、すべての「拠点」ウィジェットに表示します。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (needsBase) Text("拠点を選択してください", color = MaterialTheme.colorScheme.primary)
                if (initial.places.isNotEmpty()) Card(Modifier.fillMaxWidth()) {
                    initial.places.forEach { place ->
                        Option(place.displayWithRegion(), place.identityKey() == base) { base = place.identityKey() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Option(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label)
    }
}
