package org.futo.inputmethod.latin.uix

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.booleanPreferencesKey
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.uix.actions.WordStrokeAction

internal val QuickTypingBarHeight = 60.dp

val QuickTypingBarSetting = SettingsKey(booleanPreferencesKey("quick_typing_bar"), true)

@Composable
internal fun QuickTypingBar(
    voiceAction: Action?,
    onAction: (Action) -> Unit,
) {
    val scheme = LocalKeyboardScheme.current
    Surface(color = actionBarColor()) {
        BoxWithConstraints(Modifier.fillMaxWidth().safeKeyboardPadding()) {
            val labelWidth = maxWidth / LocalDensity.current.fontScale.coerceAtLeast(1f)
            val showIcons = labelWidth >= 240.dp

            Row(
                modifier = Modifier.fillMaxWidth().height(QuickTypingBarHeight)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickTypingButton(
                    label = stringResource(WordStrokeAction.name),
                    icon = WordStrokeAction.icon.takeIf { showIcons },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = scheme.primary,
                        contentColor = scheme.onPrimary,
                    ),
                    modifier = Modifier.weight(1f),
                    onClick = { onAction(WordStrokeAction) },
                )

                if (voiceAction != null) {
                    QuickTypingButton(
                        label = stringResource(R.string.quick_typing_speak),
                        icon = voiceAction.icon.takeIf { showIcons },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = scheme.keyboardContainer,
                            contentColor = scheme.onKeyboardContainer,
                        ),
                        modifier = Modifier.weight(1f),
                        onClick = { onAction(voiceAction) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickTypingButton(
    label: String,
    icon: Int?,
    colors: ButtonColors,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        colors = colors,
        contentPadding = PaddingValues(horizontal = 8.dp),
    ) {
        if (icon != null) {
            Icon(
                painterResource(icon), contentDescription = null,
                modifier = Modifier.padding(end = 4.dp).size(20.dp),
            )
        }
        Text(label, fontSize = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
