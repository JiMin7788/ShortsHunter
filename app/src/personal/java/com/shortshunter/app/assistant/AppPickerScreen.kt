package com.shortshunter.app.assistant

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R
import com.shortshunter.app.ui.components.AppTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Installed apps with a search field; checking one forwards its notifications. */
@Composable
internal fun AppPickerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { ForwardedAppsStore.get(context) }
    val added by store.apps.collectAsState()
    val installed by produceState<List<ForwardedApp>?>(null, context) {
        value = withContext(Dispatchers.IO) { installedApps(context) }
    }
    var query by rememberSaveable { mutableStateOf("") }

    Scaffold(topBar = { AppTopBar(title = stringResource(R.string.apps_pick_title), onBack = onBack) }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.apps_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
            val all = installed
            if (all == null) {
                CircularProgressIndicator(Modifier.padding(24.dp))
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(all.filter { query.isBlank() || it.label.contains(query.trim(), true) }, { it.pkg }) { app ->
                        CheckRow(app.label, note = null, checked = added.any { it.pkg == app.pkg }) { on ->
                            if (on) store.add(app) else store.remove(app.pkg)
                        }
                    }
                }
            }
        }
    }
}
