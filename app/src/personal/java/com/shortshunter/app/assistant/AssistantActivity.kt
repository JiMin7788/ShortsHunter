package com.shortshunter.app.assistant

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.shortshunter.app.R
import com.shortshunter.app.ui.Permissions
import com.shortshunter.app.ui.components.AppTopBar
import com.shortshunter.app.ui.components.NavRow
import com.shortshunter.app.ui.components.SectionHeader
import com.shortshunter.app.ui.components.SwitchRow
import com.shortshunter.app.ui.theme.ShortsHunterTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Personal build: checklist and notification forwarding (→ own Gmail). Its own launcher entry; edits save at once. */
class AssistantActivity : ComponentActivity() {

    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ShortsHunterTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
                        var forwarding by rememberSaveable { mutableStateOf(false) }
                        BackHandler(enabled = forwarding) { forwarding = false }
                        if (forwarding) {
                            AssistantScreen(resumeTick = resumeTick, onBack = { forwarding = false })
                        } else {
                            ChecklistScreen(
                                resumeTick = resumeTick,
                                onOpenForwarding = { forwarding = true },
                                onBack = { finish() },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        ListenerStatus.reconnectIfNeeded(this)
        ChecklistAlarms.arm(this, catchUp = true)
        resumeTick++
    }
}

@Composable
private fun AssistantScreen(resumeTick: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember(context) { AssistantStore(context) }
    var config by remember { mutableStateOf(store.load()) }
    // The room fields keep the raw text (blank lines while typing); the stored sets are parsed from it.
    var allowText by remember { mutableStateOf(config.allowedRooms.sorted().joinToString("\n")) }
    var blockText by remember { mutableStateOf(config.blockedRooms.sorted().joinToString("\n")) }
    var lastResult by remember(resumeTick) { mutableStateOf(store.lastResult()) }
    var testing by remember { mutableStateOf(false) }
    val edit: (AssistantConfig) -> Unit = { config = it; store.save(it) }
    val listenerOn = remember(resumeTick) { ListenerStatus.hasAccess(context) }
    val lastReceivedAt = remember(resumeTick) { store.lastReceivedAt() }

    Scaffold(topBar = { AppTopBar(title = stringResource(R.string.checklist_open_forwarding), onBack = onBack) }) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            SectionHeader(stringResource(R.string.assistant_section_forward))
            SwitchRow(
                label = stringResource(R.string.assistant_enabled),
                caption = stringResource(R.string.assistant_enabled_caption),
                checked = config.enabled,
                onCheckedChange = { edit(config.copy(enabled = it)) },
            )
            NavRow(
                label = stringResource(R.string.assistant_listener_access),
                value = stringResource(if (listenerOn) R.string.assistant_access_on else R.string.assistant_access_off),
                onClick = { Permissions.open(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) },
            )
            if (listenerOn) {
                Text(
                    text = stringResource(
                        if (ListenerStatus.connected) R.string.assistant_connected else R.string.assistant_disconnected,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (ListenerStatus.connected) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
            Text(
                text = if (lastReceivedAt == 0L) {
                    stringResource(R.string.assistant_received_never)
                } else {
                    stringResource(R.string.assistant_last_received, formatTime(lastReceivedAt))
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionHeader(stringResource(R.string.assistant_section_webhook))
            OutlinedTextField(
                value = config.webhookUrl,
                onValueChange = { edit(config.copy(webhookUrl = it.trim())) },
                label = { Text(stringResource(R.string.assistant_url)) },
                isError = config.webhookUrl.isNotEmpty() && !isValidWebhookUrl(config.webhookUrl),
                supportingText = { Text(stringResource(R.string.assistant_url_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = config.token,
                onValueChange = { edit(config.copy(token = it.trim())) },
                label = { Text(stringResource(R.string.assistant_token)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = config.canSend && !testing,
                onClick = {
                    testing = true
                    val mail = Mail(
                        context.getString(R.string.assistant_test_subject),
                        context.getString(R.string.assistant_test_body),
                    )
                    WebhookSender.sendTest(context, config, mail) {
                        testing = false
                        lastResult = store.lastResult()
                    }
                },
            ) { Text(stringResource(R.string.assistant_test)) }
            lastResult?.let { (at, result) ->
                Text(
                    text = stringResource(R.string.assistant_last_result, formatTime(at), stringResource(result.label())),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (result == SendResult.OK) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }

            SectionHeader(stringResource(R.string.assistant_section_sources))
            SwitchRow(
                label = stringResource(R.string.assistant_sms),
                checked = config.smsEnabled,
                onCheckedChange = { edit(config.copy(smsEnabled = it)) },
            )
            SwitchRow(
                label = stringResource(R.string.assistant_kakao),
                caption = stringResource(R.string.assistant_kakao_caption),
                checked = config.kakaoEnabled,
                onCheckedChange = { edit(config.copy(kakaoEnabled = it)) },
            )
            SwitchRow(
                label = stringResource(R.string.assistant_allow_list),
                caption = stringResource(
                    if (config.allowListEnabled) R.string.assistant_allow_on else R.string.assistant_allow_off,
                ),
                checked = config.allowListEnabled,
                onCheckedChange = { edit(config.copy(allowListEnabled = it)) },
            )
            if (config.allowListEnabled) {
                RoomsField(stringResource(R.string.assistant_rooms), allowText) {
                    allowText = it
                    edit(config.copy(allowedRooms = parseRooms(it)))
                }
            }
            SwitchRow(
                label = stringResource(R.string.assistant_block_list),
                caption = stringResource(R.string.assistant_block_caption),
                checked = config.blockListEnabled,
                onCheckedChange = { edit(config.copy(blockListEnabled = it)) },
            )
            if (config.blockListEnabled) {
                RoomsField(stringResource(R.string.assistant_blocked_rooms), blockText) {
                    blockText = it
                    edit(config.copy(blockedRooms = parseRooms(it)))
                }
            }
            // Room names seen in KakaoTalk notifications since the app process started, not in a list yet.
            val candidates = RecentRooms.names.filter { it !in config.allowedRooms && it !in config.blockedRooms }
            if (candidates.isNotEmpty()) {
                Note(stringResource(R.string.assistant_recent_rooms))
                candidates.forEach { room ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(room, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        if (config.allowListEnabled) {
                            TextButton(onClick = {
                                allowText = addRoom(allowText, room)
                                edit(config.copy(allowedRooms = parseRooms(allowText)))
                            }) { Text(stringResource(R.string.assistant_room_add)) }
                        }
                        if (config.blockListEnabled) {
                            TextButton(onClick = {
                                blockText = addRoom(blockText, room)
                                edit(config.copy(blockedRooms = parseRooms(blockText)))
                            }) { Text(stringResource(R.string.assistant_room_block)) }
                        }
                    }
                }
            }
            if (RecentRooms.lastFields.isNotEmpty()) {
                Note(stringResource(R.string.assistant_last_fields))
                Note(RecentRooms.lastFields)
            }
            Text(
                text = stringResource(R.string.assistant_secret_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun RoomsField(label: String, text: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = text,
        onValueChange = onChange,
        label = { Text(label) },
        supportingText = { Text(stringResource(R.string.assistant_rooms_hint)) },
        minLines = 3,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp),
    )
}

private fun addRoom(text: String, room: String): String = (text.trimEnd() + "\n" + room).trim()

private fun formatTime(atMillis: Long): String = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT)
    .format(Instant.ofEpochMilli(atMillis).atZone(ZoneId.systemDefault()))

private fun SendResult.label(): Int = when (this) {
    SendResult.OK -> R.string.assistant_result_ok
    SendResult.NOT_CONFIGURED -> R.string.assistant_result_not_configured
    SendResult.NETWORK -> R.string.assistant_result_network
    SendResult.REJECTED -> R.string.assistant_result_rejected
}
