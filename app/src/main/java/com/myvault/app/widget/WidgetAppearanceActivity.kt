package com.myvault.app.widget

import android.appwidget.AppWidgetManager
import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.myvault.app.ui.theme.VaultTheme
import com.myvault.app.ui.theme.VaultThemeMode
import com.myvault.app.widget.note.QuickNoteSizeBucket
import com.myvault.app.widget.note.QuickNoteWidgetProvider
import com.myvault.app.widget.note.quickNoteWidgetSize
import kotlinx.coroutines.launch

@Composable
internal fun rememberWidgetDark(id: Int, defaultDark: Boolean = false): Boolean {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("widget_appearance", 0) }
    var dark by remember(id, defaultDark) { mutableStateOf(WidgetAppearanceStore(context).isDark(id, defaultDark)) }
    DisposableEffect(preferences, id, defaultDark) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            dark = WidgetAppearanceStore(context).isDark(id, defaultDark)
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return dark
}

@Composable
internal fun WidgetAppearanceControl(id: Int, defaultDark: Boolean = false) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dark = rememberWidgetDark(id, defaultDark)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text("Appearance", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(false to "Light", true to "Dark").forEach { (value, label) ->
                Row(
                    modifier = Modifier.selectable(selected = dark == value, role = Role.RadioButton) {
                        WidgetAppearanceStore(context).setDark(id, value)
                        scope.launch { refreshWidgetAppearance(context, id) }
                    },
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    RadioButton(selected = dark == value, onClick = null, modifier = Modifier.size(48.dp))
                    Text(label)
                }
            }
        }
    }
}

class WidgetAppearanceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val manager = AppWidgetManager.getInstance(this)
        val provider = manager.getAppWidgetInfo(id)?.provider
        if (provider != ComponentName(this, QuickNoteWidgetProvider::class.java)) { finish(); return }
        val defaultDark = quickNoteWidgetSize(manager, id) == QuickNoteSizeBucket.Compact
        setResult(Activity.RESULT_CANCELED)
        setContent {
            val dark = rememberWidgetDark(id, defaultDark)
            VaultTheme(mode = if (dark) VaultThemeMode.Dark else VaultThemeMode.Light, materialYouEnabled = false) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().padding(24.dp)) {
                        Text("Quick Note settings", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(16.dp))
                        WidgetAppearanceControl(id, defaultDark)
                        TextButton(onClick = {
                            setResult(
                                Activity.RESULT_OK,
                                Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
                            )
                            finish()
                        }) { Text("Done") }
                    }
                }
            }
        }
    }
}
