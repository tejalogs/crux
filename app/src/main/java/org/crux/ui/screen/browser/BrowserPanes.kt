package org.crux.ui.screen.browser

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.LockOpen
import compose.icons.fontawesomeicons.solid.PlugCircleXmark
import compose.icons.fontawesomeicons.solid.RotateRight
import compose.icons.fontawesomeicons.solid.TriangleExclamation
import compose.icons.fontawesomeicons.solid.Xmark
import org.crux.R
import org.crux.ui.component.FAIcon

/** Lines longer than this are hard to read; on a tablet the pane stays in the middle. */
private val WIDEST_TEXT = 440.dp

/**
 * The browser opened without a link: a field for an address and what this place is for. There is
 * no search and no history, so it says when what was typed is no address.
 */
@Composable
internal fun BrowserStart(
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    var refused by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    fun open() {
        val address = typedAddress(typed)
        if (address == null) refused = typed.isNotBlank() else onOpen(address)
    }
    PaneColumn(modifier, Arrangement.spacedBy(16.dp, Alignment.Top), Alignment.Start) {
        Text(
            text = stringResource(R.string.ux_browser_start_title),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(R.string.ux_browser_start_text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = typed,
            onValueChange = {
                typed = it
                refused = false
            },
            label = { Text(stringResource(R.string.ux_browser_start_field)) },
            placeholder = { Text(stringResource(R.string.ux_browser_start_example)) },
            isError = refused,
            supportingText = if (refused) ({ Text(stringResource(R.string.ux_browser_start_invalid)) }) else null,
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions(onGo = { open() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        Button(
            onClick = ::open,
            enabled = typed.isNotBlank(),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        ) {
            Text(stringResource(R.string.ux_browser_start_open))
        }
    }
}

/** What a pane says when there is no page, and what helps most then. */
private enum class Trouble(
    val icon: ImageVector,
    @param:StringRes val title: Int,
    @param:StringRes val text: Int,
    @param:StringRes val again: Int?,
    /** Trying again would end the same way, so the person's own browser comes first. */
    val outsideFirst: Boolean = false,
) {
    NoAnswer(FontAwesomeIcons.Solid.PlugCircleXmark, R.string.ux_browser_no_answer_title, R.string.ux_browser_no_answer_text, R.string.ux_browser_try_again),
    NotEncrypted(
        FontAwesomeIcons.Solid.LockOpen,
        R.string.ux_browser_not_encrypted_title,
        R.string.ux_browser_not_encrypted_text,
        R.string.ux_browser_try_again,
        outsideFirst = true,
    ),
    BadCertificate(
        FontAwesomeIcons.Solid.TriangleExclamation,
        R.string.ux_browser_certificate_title,
        R.string.ux_browser_certificate_text,
        R.string.ux_browser_try_again,
        outsideFirst = true,
    ),
    Ended(FontAwesomeIcons.Solid.RotateRight, R.string.ux_browser_ended_title, R.string.ux_browser_ended_text, R.string.browser_reload),
    Unavailable(
        FontAwesomeIcons.Solid.TriangleExclamation,
        R.string.ux_browser_unavailable_title,
        R.string.ux_browser_unavailable_text,
        again = null,
        outsideFirst = true,
    ),
}

private fun troubleOf(pane: BrowserPane): Trouble? =
    when (pane) {
        BrowserPane.Start, BrowserPane.Page -> null
        BrowserPane.NoAnswer -> Trouble.NoAnswer
        BrowserPane.NotEncrypted -> Trouble.NotEncrypted
        BrowserPane.BadCertificate -> Trouble.BadCertificate
        BrowserPane.Ended -> Trouble.Ended
        BrowserPane.Unavailable -> Trouble.Unavailable
    }

/** Why there is no page, and two equally big ways on. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BrowserTrouble(
    state: BrowserState,
    onAgain: () -> Unit,
    onOpenOutside: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trouble = troubleOf(state.pane) ?: return
    PaneColumn(modifier, Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
                FAIcon(
                    imageVector = trouble.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Text(
            text = stringResource(trouble.title, state.site),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier =
                Modifier.padding(top = 4.dp).semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                },
        )
        Text(
            text = stringResource(trouble.text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(top = 8.dp),
        ) {
            val outside = onOpenOutside.takeIf { state.outsideAddress != null }
            val outsideLabel = stringResource(R.string.ux_browser_open_outside)
            val againLabel = trouble.again?.let { stringResource(it) }
            if (trouble.outsideFirst) {
                if (outside != null) FilledTonalButton(onClick = outside) { Text(outsideLabel) }
                if (againLabel != null) OutlinedButton(onClick = onAgain) { Text(againLabel) }
            } else {
                if (againLabel != null) FilledTonalButton(onClick = onAgain) { Text(againLabel) }
                if (outside != null) OutlinedButton(onClick = outside) { Text(outsideLabel) }
            }
        }
    }
}

@Composable
private fun PaneColumn(
    modifier: Modifier,
    vertical: Arrangement.Vertical,
    horizontal: Alignment.Horizontal,
    content: @Composable () -> Unit,
) {
    Box(contentAlignment = Alignment.TopCenter, modifier = modifier.fillMaxSize()) {
        Column(
            verticalArrangement = vertical,
            horizontalAlignment = horizontal,
            modifier = Modifier.widthIn(max = WIDEST_TEXT).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        ) { content() }
    }
}

/** Over the bottom of a page that asks people to sign in: what is entered here is not kept. */
@Composable
internal fun SignInNote(
    onOpenOutside: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 3.dp,
        modifier = modifier.widthIn(max = 600.dp).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 4.dp, bottom = 4.dp)) {
            Column(modifier = Modifier.weight(1f).padding(top = 10.dp)) {
                Text(text = stringResource(R.string.ux_browser_sign_in_note), style = MaterialTheme.typography.bodyMedium)
                TextButton(
                    onClick = onOpenOutside,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                ) { Text(stringResource(R.string.ux_browser_open_outside)) }
            }
            IconButton(onClick = onDismiss) {
                FAIcon(
                    imageVector = FontAwesomeIcons.Solid.Xmark,
                    contentDescription = stringResource(R.string.ux_browser_sign_in_dismiss),
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}
