package com.shortshunter.app.assistant

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R
import com.shortshunter.app.ui.components.AppTopBar
import com.shortshunter.app.ui.theme.ShortsHunterTheme
import java.time.LocalDate
import java.util.UUID

/**
 * Listens at once (the phone's own speech recognizer, so no microphone permission), shows the result as lines to
 * check, then adds them or hands the spoken words to the Claude app. Opened by the Quick Settings tile, the launcher
 * icon's shortcut, the mic button on the Today tab, or as the phone's digital assistant (hold the side key).
 */
class VoiceAddActivity : ComponentActivity() {

    /** Raised for every request to listen; a new intent while open listens again. */
    private var request by mutableIntStateOf(1)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ShortsHunterTheme { VoiceAddScreen(request, onListenAgain = { request++ }, onDone = ::finish) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request++
    }

    companion object {
        fun intent(context: Context): Intent =
            Intent(context, VoiceAddActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@Composable
private fun VoiceAddScreen(request: Int, onListenAgain: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    var handled by rememberSaveable { mutableIntStateOf(0) }
    var spoken by rememberSaveable { mutableStateOf("") }
    var lines by rememberSaveable { mutableStateOf("") }
    var noRecognizer by rememberSaveable { mutableStateOf(false) }
    val prompt = stringResource(R.string.voice_prompt)
    val recognizer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!heard.isNullOrBlank()) {
            spoken = heard
            lines = spokenLines(heard, LocalDate.now())
        }
    }
    LaunchedEffect(request) {
        if (handled == request) return@LaunchedEffect // recreated (rotation), not a new request
        handled = request
        try {
            recognizer.launch(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR") // the line format is Korean
                    .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt),
            )
        } catch (e: ActivityNotFoundException) {
            noRecognizer = true
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            AppTopBar(title = stringResource(R.string.voice_title), onBack = onDone)
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (noRecognizer) Text(stringResource(R.string.voice_none), color = MaterialTheme.colorScheme.error)
                if (spoken.isNotEmpty()) {
                    Text(stringResource(R.string.voice_heard, spoken), style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = lines,
                    onValueChange = { lines = it },
                    label = { Text(stringResource(R.string.voice_check)) },
                    supportingText = { Text(stringResource(R.string.checklist_add_hint)) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = lines.isNotBlank(),
                    onClick = {
                        ChecklistStore.get(context).update { list ->
                            addLines(list, lines, keywordsOnly = false) { UUID.randomUUID().toString() }.list
                        }
                        onDone()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.voice_add)) }
                OutlinedButton(
                    enabled = lines.isNotBlank(),
                    onClick = {
                        val words = context.getString(R.string.voice_to_claude, spoken.ifBlank { lines })
                        shareToClaude(context, words)
                        onDone()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.voice_claude)) }
                TextButton(onClick = onListenAgain) { Text(stringResource(R.string.voice_again)) }
            }
        }
    }
}

/** Opens the Claude app with [text] ready to send; without it, the share sheet. */
private fun shareToClaude(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    try {
        context.startActivity(Intent(send).setPackage("com.anthropic.claude"))
    } catch (e: ActivityNotFoundException) {
        context.startActivity(Intent.createChooser(send, null))
    }
}

/** Quick Settings tile that starts listening. */
class VoiceAddTile : TileService() {
    override fun onClick() {
        if (isLocked) unlockAndRun(::open) else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated") // the PendingIntent version exists from API 34
    private fun open() {
        val intent = VoiceAddActivity.intent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 4, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
