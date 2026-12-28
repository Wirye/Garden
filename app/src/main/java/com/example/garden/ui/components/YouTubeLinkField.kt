package com.example.garden.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.example.garden.R
import com.example.garden.database.entities.LinkData
import com.example.garden.ui.components.icons.LinkIco
import com.example.garden.ui.theme.dimens
import com.example.garden.ui.theme.spacing
import com.example.garden.utils.youTubeVideoId
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Поле для ссылки на YouTube. Ссылка и файл лежат в одном поле карточки, поэтому ссылка заменяет файл, а выбранный
 * файл очищает ссылку. Неподходящий текст в карточку не попадает.
 */
@Composable
fun YouTubeLinkField(
    label: String,
    link: LinkData?,
    modifier: Modifier = Modifier,
    onLinkChange: (LinkData?) -> Unit
) {
    val textState = rememberTextFieldState(initialText = (link as? LinkData.Url)?.url.orEmpty())
    val currentLink by rememberUpdatedState(link)
    val currentOnLinkChange by rememberUpdatedState(onLinkChange)

    LaunchedEffect(textState) {
        snapshotFlow { textState.text.toString().trim() }
            .distinctUntilChanged()
            .collect { text ->
                val newLink = if (text.youTubeVideoId() != null) LinkData.Url(text) else null
                when {
                    newLink != null -> if (newLink != currentLink) currentOnLinkChange(newLink)
                    currentLink is LinkData.Url -> currentOnLinkChange(null)
                }
            }
    }

    LaunchedEffect(link) {
        val url = (link as? LinkData.Url)?.url
        val text = textState.text.toString().trim()
        when {
            link is LinkData.Device && text.youTubeVideoId() != null -> textState.clearText()
            url != null && url != text -> textState.edit { replace(0, length, url) }
        }
    }

    val text = textState.text
    val isError = text.isNotBlank() && text.toString().youTubeVideoId() == null

    OutlinedTextField(
        modifier = modifier,
        state = textState,
        shape = MaterialTheme.shapes.medium,
        isError = isError,
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        textStyle = MaterialTheme.typography.bodyLarge.copy(
            color = MaterialTheme.colorScheme.onSurface
        ),
        placeholder = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        leadingIcon = {
            Icon(
                imageVector = LinkIco,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(MaterialTheme.dimens.iconMedium)
            )
        },
        supportingText = {
            when {
                isError -> Text(text = stringResource(R.string.youTubeLinkInvalid))
                link is LinkData.Device && link.path.isNotBlank() -> Text(text = stringResource(R.string.youTubeLinkReplacesFile))
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
        contentPadding = PaddingValues(MaterialTheme.spacing.small),
        lineLimits = TextFieldLineLimits.SingleLine
    )
}
