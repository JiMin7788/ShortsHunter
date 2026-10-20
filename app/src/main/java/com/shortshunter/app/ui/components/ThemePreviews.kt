package com.shortshunter.app.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.shortshunter.app.ui.theme.ShortsHunterTheme

/** Multipreview: renders a component preview in the light and the dark brand scheme. */
@Preview(name = "Light")
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL)
internal annotation class ThemePreviews

/** Preview frame: [ShortsHunterTheme] + background surface + 16 dp padding. Previews only. */
@Composable
internal fun PreviewFrame(content: @Composable () -> Unit) {
    ShortsHunterTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Box(Modifier.padding(16.dp)) { content() }
        }
    }
}
