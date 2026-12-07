package org.crux.ui.screen.crux

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Link
import org.crux.R
import org.crux.ui.component.FAIcon
import org.crux.ui.component.SheetDismissGuard
import org.crux.ui.route.Route
import org.crux.ui.theme.screenHorizontalPadding

private const val X_CHARACTER_LIMIT = 280

/** X counts every link as this many characters, whatever its real length. */
internal const val X_URL_WEIGHT = 23

/**
 * What X turns into a link: http(s):// or www. links, and bare domains such as example.com/path.
 * Not preceded by a word character or @ so e-mail addresses and mid-word dots are left alone.
 */
private val X_URL_PATTERN =
    Regex(
        """(?i)(?<![@\w])(?:(?:https?://|www\.)\S+|[a-z0-9-]+(?:\.[a-z0-9-]+)*\.[a-z]{2,}(?:/\S*)?)""",
    )

/** X leaves punctuation that trails a link out of the link itself. */
private const val X_URL_TRAILING_PUNCTUATION = ".,:;!?)]'\""

/** Code points X counts as one character; everything else (CJK, emoji, ...) counts as two. */
private fun xCodePointWeight(codePoint: Int): Int =
    when (codePoint) {
        in 0..4351, in 8192..8205, in 8208..8223, in 8242..8247 -> 1
        else -> 2
    }

private const val KEYCAP = 0x20E3

private fun isEmojiGlue(codePoint: Int): Boolean =
    codePoint == 0x200D || codePoint in 0xFE00..0xFE0F || codePoint in 0x1F3FB..0x1F3FF

private fun isRegionalIndicator(codePoint: Int): Boolean = codePoint in 0x1F1E6..0x1F1FF

/**
 * How long X thinks [text] is: each link counts [X_URL_WEIGHT], CJK and emoji count 2, the rest 1.
 * Emoji joined with a zero-width joiner, variation selector or skin tone count once, as does a flag
 * (a pair of regional indicators) and a keycap (digit, optional variation selector, U+20E3).
 */
internal fun xWeightedLength(text: String): Int {
    var total = 0
    var cursor = 0
    for (match in X_URL_PATTERN.findAll(text)) {
        val trimmedEnd = match.range.last + 1 - match.value.takeLastWhile { it in X_URL_TRAILING_PUNCTUATION }.length
        if (trimmedEnd <= match.range.first) continue
        total += weightedWithoutUrls(text.substring(cursor, match.range.first))
        total += X_URL_WEIGHT
        cursor = trimmedEnd
    }
    return total + weightedWithoutUrls(text.substring(cursor))
}

private fun weightedWithoutUrls(text: String): Int {
    var total = 0
    var index = 0
    var afterJoiner = false
    var pendingRegional = false
    while (index < text.length) {
        val codePoint = text.codePointAt(index)
        index += Character.charCount(codePoint)
        when {
            codePoint == 0x200D -> afterJoiner = true
            isEmojiGlue(codePoint) -> Unit
            // Keycap: the digit already counted 1, the combining mark brings the pair to 2.
            codePoint == KEYCAP -> total += 1
            afterJoiner -> afterJoiner = false
            isRegionalIndicator(codePoint) -> {
                if (pendingRegional) {
                    pendingRegional = false
                } else {
                    pendingRegional = true
                    total += xCodePointWeight(codePoint)
                }
            }
            else -> {
                pendingRegional = false
                total += xCodePointWeight(codePoint)
            }
        }
    }
    return total
}

/** Length of the whole X post: the text plus the separate link X appends after a space. */
internal fun xPostLength(
    text: String,
    link: String,
): Int = xWeightedLength(text) + if (link.isBlank()) 0 else 1 + X_URL_WEIGHT

/**
 * Whether closing the compose sheet would throw away something the person wrote: text that is not
 * blank and differs from what the sheet opened with, or any link (the sheet never starts with one).
 */
internal fun composeHasUnsavedChanges(
    text: String,
    initialText: String,
    link: String,
): Boolean = (text.isNotBlank() && text != initialText) || link.isNotBlank()

/**
 * Write once, tap the platforms, post. Crux opens each site's own composer already filled in and
 * steps through them; the person presses Post on each, because auto-submitting inside a logged-in
 * account is what gets accounts flagged.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CruxComposeSheet(
    onBack: () -> Unit,
    navigate: (Route) -> Unit,
    initialText: String = "",
    dismissGuard: SheetDismissGuard? = null,
) {
    val connections = rememberCruxConnections()
    var text by rememberSaveable { mutableStateOf(initialText) }
    var link by rememberSaveable { mutableStateOf("") }
    var showLink by rememberSaveable { mutableStateOf(false) }
    // Saveable like `initialised`: otherwise a recreation keeps initialised = true but empties the
    // chips, leaving nothing selected and Post disabled.
    val selected = rememberSaveable(saver = platformListSaver) { mutableStateListOf<CruxPlatform>() }
    var initialised by rememberSaveable { mutableStateOf(false) }
    val targets = connections.postTargets
    LaunchedEffect(connections.loaded, connections.signedIn) {
        if (connections.loaded && !initialised) {
            selected.clear()
            selected.addAll(targets.filter { connections.isSignedIn(it) }.ifEmpty { targets })
            initialised = true
        }
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    // Back, swipe-down and scrim taps must not silently throw away a changed post.
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    val hasChanges = composeHasUnsavedChanges(text, initialText, link)
    // Clear the guard before closing ourselves, or the sheet would refuse to hide.
    val leave = {
        dismissGuard?.needsConfirm = false
        onBack()
    }
    BackHandler(enabled = hasChanges) { confirmDiscard = true }
    DisposableEffect(dismissGuard, hasChanges) {
        dismissGuard?.needsConfirm = hasChanges
        dismissGuard?.onDismissBlocked = { confirmDiscard = true }
        onDispose {
            dismissGuard?.needsConfirm = false
            dismissGuard?.onDismissBlocked = {}
        }
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.crux_compose_discard_title)) },
            text = { Text(stringResource(R.string.crux_compose_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDiscard = false
                    leave()
                }) { Text(stringResource(R.string.crux_compose_discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text(stringResource(R.string.crux_compose_discard_keep))
                }
            },
        )
    }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = screenHorizontalPadding)
                .navigationBarsPadding()
                .imePadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.crux_compose_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.crux_compose_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(stringResource(R.string.crux_compose_placeholder)) },
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp)
                    .focusRequester(focusRequester),
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            supportingText = {
                val xSelected = CruxPlatform.X in selected
                val xLength = xPostLength(text, link)
                val overX = xSelected && xLength > X_CHARACTER_LIMIT
                Text(
                    text =
                        when {
                            overX -> stringResource(R.string.crux_compose_x_limit, xLength, X_CHARACTER_LIMIT)
                            xSelected -> "$xLength / $X_CHARACTER_LIMIT"
                            else -> text.length.toString()
                        },
                    color = if (overX) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )

        AnimatedVisibility(visible = showLink) {
            OutlinedTextField(
                value = link,
                onValueChange = { link = it.trim() },
                label = { Text(stringResource(R.string.crux_compose_link_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        }
        if (!showLink) {
            TextButton(onClick = { showLink = true }) {
                FAIcon(FontAwesomeIcons.Solid.Link, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.size(8.dp))
                Text(stringResource(R.string.crux_compose_add_link))
            }
        }

        Text(
            text = stringResource(R.string.crux_compose_post_to),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (targets.isEmpty()) {
            Text(
                text = stringResource(R.string.crux_compose_no_platforms),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = {
                leave()
                navigate(Route.Settings.Accounts)
            }) {
                Text(stringResource(R.string.crux_manage_platforms))
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                targets.forEach { platform ->
                    val isSelected = platform in selected
                    FilterChip(
                        selected = isSelected,
                        onClick = { if (isSelected) selected.remove(platform) else selected.add(platform) },
                        label = {
                            Column {
                                Text(platform.displayName)
                                if (!connections.isSignedIn(platform)) {
                                    Text(
                                        text = stringResource(R.string.crux_status_sign_in_needed),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        },
                        leadingIcon = {
                            PlatformBadge(platform = platform, size = 22.dp)
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(),
                    )
                }
            }
        }

        Text(
            text = stringResource(R.string.crux_compose_footnote),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Spacer(Modifier.weight(1f))
            val ordered = targets.filter { it in selected }
            Button(
                onClick = {
                    val sites = ordered.mapNotNull { it.site?.name }
                    leave()
                    navigate(Route.LiveShare(sites = sites, text = text.trim(), url = link, slidesSaved = false))
                },
                enabled = (text.isNotBlank() || link.isNotBlank()) && ordered.isNotEmpty(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text(
                    text =
                        if (ordered.size <= 1) {
                            stringResource(R.string.crux_compose_post)
                        } else {
                            stringResource(R.string.crux_compose_post_count, ordered.size)
                        },
                )
            }
        }
    }
}
