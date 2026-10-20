package com.shortshunter.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.shortshunter.app.R

/**
 * Top app bar for secondary screens (Settings, Stats). Shows a back arrow with a localized content description
 * when [onBack] is non-null; no navigation icon otherwise.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("ModifierParameter") // 04 §5 contract order: listed params first, modifier last
@Composable
fun AppTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        title = { Text(title) },
        modifier = modifier,
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.components_back),
                    )
                }
            }
        },
    )
}

@ThemePreviews
@Composable
private fun AppTopBarPreview() {
    PreviewFrame { AppTopBar(title = stringResource(R.string.components_preview_title), onBack = {}) }
}
