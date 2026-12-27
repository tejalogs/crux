package org.crux.ui.screen.status.action

import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Bolt
import compose.icons.fontawesomeicons.solid.Copy
import compose.icons.fontawesomeicons.solid.Lightbulb
import compose.icons.fontawesomeicons.solid.PenToSquare
import compose.icons.fontawesomeicons.solid.Question
import compose.icons.fontawesomeicons.solid.ScaleBalanced
import compose.icons.fontawesomeicons.solid.WandMagicSparkles
import compose.icons.fontawesomeicons.solid.Xmark
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import moe.tlaster.precompose.molecule.producePresenter
import org.crux.R
import org.crux.common.OnDeviceAI
import org.crux.common.LiteRtRuntimeStatus
import org.crux.common.LiteRtLmRuntime
import org.crux.data.ai.scribe.SmartReplyAngle
import org.crux.data.ai.scribe.SmartReplyEngine
import org.crux.data.ai.scribe.SmartReplyOption
import org.crux.data.ai.scribe.SmartReplyPlatform
import org.crux.data.ai.scribe.SmartReplyTone
import org.crux.data.datastore.model.AppSettings
import org.crux.data.network.ai.AiCompletionService
import org.crux.data.repository.SettingsRepository
import org.crux.di.koinInject
import org.crux.model.AccountType
import org.crux.model.MicroBlogKey
import org.crux.ui.component.FAIcon
import org.crux.ui.haptic.CruxHapticEvent
import org.crux.ui.haptic.rememberCruxHapticFeedback
import org.crux.ui.route.Route
import org.crux.ui.screen.crux.xWeightedLength
import org.crux.ui.theme.screenHorizontalPadding

/**
 * Contextual Smart Reply bottom sheet powered by on-device Gemma AI.
 * Writes one reply at a time, for the angle and tone the user picks, so a small model answers
 * in seconds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SmartReplyBottomSheet(
    statusKey: MicroBlogKey,
    accountType: AccountType,
    initialText: String,
    authorName: String,
    authorHandle: String,
    navigate: (Route) -> Unit,
    onBack: () -> Unit,
    mediaDescription: String = "",
    parentContext: String = "",
) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val haptic = rememberCruxHapticFeedback(true)
    val scope = rememberCoroutineScope()

    var selectedAngle by remember { mutableStateOf(SmartReplyAngle.Insight) }
    var selectedTone by remember { mutableStateOf(SmartReplyTone.Practitioner) }

    // Only what the on-device model wrote, by tone and then angle: empty until it answers. Each tone
    // keeps its own maps for the life of the sheet, so switching back to a tone shows its finished
    // replies at once, and a result is always stored under the tone it was written for. The outer
    // maps are plain (only ever filled); the inner ones are snapshot state.
    val repliesByTone =
        remember(initialText, authorName, authorHandle, mediaDescription, parentContext) {
            HashMap<SmartReplyTone, SnapshotStateMap<SmartReplyAngle, SmartReplyOption>>()
        }
    // What happened on each angle's last attempt, so one angle's failure never shows on another.
    val sourcesByTone =
        remember(initialText, authorName, authorHandle, mediaDescription, parentContext) {
            HashMap<SmartReplyTone, SnapshotStateMap<SmartReplyAngle, SmartReplySource>>()
        }
    val replies = repliesByTone.getOrPut(selectedTone) { mutableStateMapOf() }
    val sources = sourcesByTone.getOrPut(selectedTone) { mutableStateMapOf() }
    val replySource = sources[selectedAngle] ?: SmartReplySource.Waiting

    // The angle being written right now (the engine runs one at a time), and its job.
    var generatingAngle by remember { mutableStateOf<SmartReplyAngle?>(null) }
    var refineJob by remember { mutableStateOf<Job?>(null) }
    val isRefining = generatingAngle == selectedAngle
    val platform = remember(statusKey) { SmartReplyPlatform.fromHost(statusKey.host) }
    // The on-device engine only ships 64-bit native code.
    val is64BitDevice = remember { android.os.Process.is64Bit() }
    val onDeviceAI by koinInject<OnDeviceAI>()
    val liteRtRuntime by koinInject<LiteRtLmRuntime>()
    val runtimeStatus by liteRtRuntime.status.collectAsState()
    val isLoadingModel = runtimeStatus is LiteRtRuntimeStatus.Loading
    val settingsRepository by koinInject<SettingsRepository>()
    val aiCompletionService by koinInject<AiCompletionService>()
    val aiConfigState by produceState<AppSettings.AiConfig?>(initialValue = null) {
        value =
            runCatching {
                settingsRepository.appSettings.first().aiConfig
            }.getOrNull() ?: AppSettings.AiConfig.default
    }
    // Null while settings load or for on-device AI; otherwise the server the post text goes to.
    val cloudHost =
        aiConfigState
            ?.let { smartReplyCloudHost(it.type) }
            ?.ifBlank { stringResource(id = R.string.smart_reply_cloud_unknown_host) }
    // AI replies work here unless the on-device engine is chosen on a 32-bit phone; a cloud provider
    // has no such limit.
    val supportsOnDeviceAI = is64BitDevice || cloudHost != null

    // Only what the user typed, by angle: an angle is "edited" exactly while it has an entry here, so
    // no result (late or regenerated) ever overwrites it, and editing one angle never touches another.
    val editedDrafts = remember { mutableStateMapOf<SmartReplyAngle, String>() }
    val draftReply = editedDrafts[selectedAngle] ?: replies[selectedAngle]?.replyText.orEmpty()
    val isUserEdited = selectedAngle in editedDrafts
    // Waiting its turn behind another angle's generation (the queue effect below starts it next).
    val queuedBehind = generatingAngle
    val isQueued =
        supportsOnDeviceAI &&
            queuedBehind != null &&
            queuedBehind != selectedAngle &&
            replies[selectedAngle] == null &&
            sources[selectedAngle] == null &&
            aiConfigState?.let { smartReplyAutoRefineAllowed(it.type) } == true

    suspend fun refineOnce(
        angle: SmartReplyAngle,
        tone: SmartReplyTone,
        store: MutableMap<SmartReplyAngle, SmartReplyOption>,
        sourceStore: MutableMap<SmartReplyAngle, SmartReplySource>,
        isManual: Boolean,
    ) {
        val aiConfig =
            runCatchingKeepCancel {
                settingsRepository.appSettings.first().aiConfig
            } ?: AppSettings.AiConfig.default

        // One reply per request: a small model answers that in seconds.
        val prompt =
            SmartReplyEngine.buildReplyPrompt(
                postText = initialText,
                angle = angle,
                authorName = authorName,
                authorHandle = authorHandle,
                mediaDescription = mediaDescription,
                parentDiscussionContext = parentContext,
                tone = tone,
                platform = platform,
            )

        val rawAiOutput: String? =
            runCatchingKeepCancel {
                aiCompletionService.completeStructured(
                    config = aiConfig,
                    prompt = prompt,
                    format = SmartReplyEngine.replyFormat(angle),
                    maxOutputTokens = SmartReplyEngine.maxOutputTokens(angle),
                )
            }
        val parsed = SmartReplyEngine.parseReply(rawAiOutput, angle, platform)

        val hasModel = runCatchingKeepCancel { onDeviceAI.hasDownloadedModel() } ?: false
        // The stores belong to this tone; a cancelled run throws before it gets here.
        sourceStore[angle] = smartReplySourceAfterAttempt(modelAnswered = parsed != null, hasDownloadedModel = hasModel)
        if (parsed != null) {
            // Never touches editedDrafts: what the user typed for this angle stays.
            store[angle] = parsed
            if (isManual) {
                Toast
                    .makeText(
                        context,
                        context.applicationContext.getString(R.string.smart_reply_refined_tone_toast, tone.displayName),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
        }
    }

    fun cancelRefinement() {
        refineJob?.cancel()
        refineJob = null
        generatingAngle = null
    }

    // One generation at a time (the engine has a mutex). Switching angle does not cancel it; only a
    // tone change, Regenerate or leaving the sheet does (see cancelRefinement).
    fun startRefinement(
        angle: SmartReplyAngle,
        isManual: Boolean,
        typed: String? = null,
    ) {
        refineJob?.cancel()
        val store = replies
        val replyBefore = store[angle]
        val sourceStore = sources
        val tone = selectedTone
        generatingAngle = angle
        val newJob =
            scope.launch {
                val self = coroutineContext.job
                try {
                    refineOnce(angle, tone, store, sourceStore, isManual)
                } finally {
                    // A refinement that wrote nothing new must not cost the user their own text
                    // (drafts belong to no tone, so a tone change must not drop it either).
                    if (typed != null &&
                        store[angle] === replyBefore &&
                        angle !in editedDrafts
                    ) {
                        editedDrafts[angle] = typed
                    }
                    // Only the newest job clears the flag; a cancelled one must not hide its successor.
                    if (refineJob === self) {
                        refineJob = null
                        generatingAngle = null
                    }
                }
            }
        refineJob = newJob
    }

    DisposableEffect(Unit) {
        onDispose { refineJob?.cancel() }
    }

    LaunchedEffect(
        initialText,
        authorName,
        authorHandle,
        mediaDescription,
        parentContext,
        selectedTone,
        selectedAngle,
        aiConfigState,
        generatingAngle,
    ) {
        // Page text (which can be the user's selection) only goes to a cloud provider on an
        // explicit Regenerate tap, never automatically when the sheet opens. An angle that already
        // has a reply, or was already tried for this tone, is not asked again; and the selected
        // angle waits while another one is being written, then starts when that one finishes.
        val config = aiConfigState ?: return@LaunchedEffect
        if (supportsOnDeviceAI &&
            generatingAngle == null &&
            smartReplyAutoRefineAllowed(config.type) &&
            replies[selectedAngle] == null &&
            sources[selectedAngle] == null
        ) {
            startRefinement(selectedAngle, isManual = false)
        }
    }

    val coreTones =
        remember {
            listOf(
                SmartReplyTone.Casual to R.string.smart_reply_tone_casual,
                SmartReplyTone.Practitioner to R.string.smart_reply_tone_professional,
                SmartReplyTone.Executive to R.string.smart_reply_tone_direct,
                SmartReplyTone.Socratic to R.string.smart_reply_tone_skeptical,
                SmartReplyTone.HumbleLearner to R.string.smart_reply_tone_learner,
            )
        }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = screenHorizontalPadding)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState()),
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Studio Header
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isRefining || isQueued) {
                        val generatingLabel = stringResource(R.string.smart_reply_neural_synthesis)
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp).semantics { contentDescription = generatingLabel },
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        FAIcon(
                            imageVector = FontAwesomeIcons.Solid.WandMagicSparkles,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(id = R.string.smart_reply_studio_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(id = R.string.smart_reply_studio_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                ) {
                    Text(
                        text = stringResource(id = if (supportsOnDeviceAI) smartReplyBadgeRes(isRefining, isLoadingModel, replySource) else R.string.smart_reply_badge_unsupported),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontSize = 10.sp,
                        maxLines = 1,
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp),
                ) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.Xmark,
                        contentDescription = stringResource(id = R.string.navigate_back),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Source Post Context Card
        Surface(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                    ),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                if (authorName.isNotBlank() || authorHandle.isNotBlank()) {
                    val cleanHandle = authorHandle.removePrefix("@")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = authorName.ifBlank { "@$cleanHandle" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (cleanHandle.isNotBlank() && authorName.isNotBlank()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "@$cleanHandle",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = initialText.trim(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Persona & Tone Selector Section (Pills)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(id = R.string.smart_reply_persona_and_tone),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            coreTones.forEach { (tone, labelRes) ->
                val isToneSelected = tone == selectedTone
                FilterChip(
                    selected = isToneSelected,
                    onClick = {
                        if (!isToneSelected) {
                            haptic.perform(CruxHapticEvent.SelectionChange)
                            cancelRefinement()
                            // What the user typed is tone-independent: it stays (Revert is per angle).
                            selectedTone = tone
                        }
                    },
                    label = {
                        Text(
                            text = "${tone.iconEmoji} " + stringResource(id = labelRes),
                            fontWeight = if (isToneSelected) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors =
                        FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Angle Selector Section
        Text(
            text = stringResource(id = R.string.smart_reply_select_angle),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SmartReplyAngle.entries.forEach { angle ->
                val isSelected = angle == selectedAngle
                val icon =
                    when (angle) {
                        SmartReplyAngle.Insight -> FontAwesomeIcons.Solid.Lightbulb
                        SmartReplyAngle.Question -> FontAwesomeIcons.Solid.Question
                        SmartReplyAngle.Counterpoint -> FontAwesomeIcons.Solid.ScaleBalanced
                        SmartReplyAngle.Punchy -> FontAwesomeIcons.Solid.Bolt
                    }

                FilterChip(
                    selected = isSelected,
                    onClick = {
                        if (!isSelected) {
                            haptic.perform(CruxHapticEvent.SelectionChange)
                            selectedAngle = angle
                        }
                    },
                    label = {
                        Text(
                            text = angle.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    },
                    leadingIcon = {
                        FAIcon(
                            imageVector = icon,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint =
                                if (isSelected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                        )
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors =
                        FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Reply Preview Card (titleSmall, bodyLarge, copy button, insert-into-compose button)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selectedAngle.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (isUserEdited) {
                        Text(
                            text = stringResource(id = R.string.smart_reply_edited_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = draftReply,
                    onValueChange = {
                        editedDrafts[selectedAngle] = it
                    },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            // Read a new model reply aloud, but not the person's own typing: an edited angle is never overwritten.
                            .semantics { if (!isUserEdited) liveRegion = LiveRegionMode.Polite },
                    shape = RoundedCornerShape(12.dp),
                    textStyle = MaterialTheme.typography.bodyLarge,
                    minLines = 4,
                    maxLines = 8,
                    colors =
                        OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                )

                // Only the status lines are live regions, so the static hint and button are not re-read on every run.
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (isRefining) {
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.5.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text =
                                    if (cloudHost != null) {
                                        stringResource(id = R.string.smart_reply_synthesizing_status_cloud, cloudHost)
                                    } else if (isLoadingModel) {
                                        stringResource(id = R.string.smart_reply_loading_model_status)
                                    } else {
                                        stringResource(id = R.string.smart_reply_synthesizing_status)
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    val otherAngleBusy = generatingAngle != null && generatingAngle != selectedAngle && !isQueued
                    if (isQueued || otherAngleBusy) {
                        val busyAngle = generatingAngle
                        Row(
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp)
                                    .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.5.dp,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text =
                                    if (isQueued) {
                                        stringResource(id = R.string.smart_reply_queued_status, queuedBehind.displayName)
                                    } else {
                                        stringResource(id = R.string.smart_reply_other_angle_status, busyAngle?.displayName.orEmpty())
                                    },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    if (!supportsOnDeviceAI) {
                        Text(
                            text = stringResource(id = R.string.on_device_ai_needs_64bit),
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val fallbackNote = if (isRefining || !supportsOnDeviceAI) null else smartReplyFallbackNoteRes(replySource, hasKeptReply = replies[selectedAngle] != null)
                    if (fallbackNote != null) {
                        Text(
                            text = stringResource(id = fallbackNote),
                            modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (fallbackNote == R.string.smart_reply_note_no_model) {
                            FilledTonalButton(
                                onClick = {
                                    haptic.perform(CruxHapticEvent.Confirm)
                                    scope.launch {
                                        // Leaving closes the sheet, so keep anything the user wrote.
                                        if (draftReply.isNotBlank()) {
                                            clipboard.setClipEntry(
                                                ClipEntry(clipData = ClipData.newPlainText("Smart Reply", draftReply)),
                                            )
                                            Toast
                                                .makeText(
                                                    context,
                                                    context.applicationContext.getString(R.string.smart_reply_copied_toast),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                        }
                                        onBack()
                                        navigate(Route.Settings.AiConfig)
                                    }
                                },
                                modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp),
                            ) {
                                Text(text = stringResource(id = R.string.smart_reply_get_model_button))
                            }
                        }
                    }

                    if (cloudHost != null && !isRefining) {
                        Text(
                            text = stringResource(id = R.string.smart_reply_cloud_tap_hint, cloudHost),
                            modifier = Modifier.padding(top = 8.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val charCount = smartReplyCharCount(platform, draftReply)
                    val isLong = platform.charLimit?.let { charCount > it } ?: false
                    Text(
                        text = stringResource(id = R.string.smart_reply_chars_count, charCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isLong) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isLong) FontWeight.Bold else FontWeight.Normal,
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isUserEdited && replies[selectedAngle] != null) {
                            TextButton(
                                onClick = {
                                    haptic.perform(CruxHapticEvent.SelectionChange)
                                    editedDrafts.remove(selectedAngle)
                                },
                            ) {
                                Text(stringResource(id = R.string.smart_reply_reset), fontSize = 11.sp)
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                        }

                        TextButton(
                            onClick = {
                                if (generatingAngle == null && !isQueued && supportsOnDeviceAI) {
                                    haptic.perform(CruxHapticEvent.SelectionChange)
                                    val typed = editedDrafts.remove(selectedAngle)
                                    sources.remove(selectedAngle)
                                    startRefinement(selectedAngle, isManual = true, typed = typed)
                                }
                            },
                            enabled = generatingAngle == null && !isQueued && supportsOnDeviceAI,
                        ) {
                            FAIcon(
                                imageVector = FontAwesomeIcons.Solid.WandMagicSparkles,
                                contentDescription = null,
                                modifier = Modifier.size(11.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(id = R.string.smart_reply_refine_with_ai), fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        val isReadOnlyFeed =
            remember(statusKey, accountType) {
                isCopyOnlySmartReplyTarget(statusKey, accountType)
            }

        // Action Buttons: Copy and Reply in thread (min 48dp)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isReadOnlyFeed) {
                Button(
                    onClick = {
                        haptic.perform(CruxHapticEvent.Confirm)
                        scope.launch {
                            clipboard.setClipEntry(
                                ClipEntry(
                                    clipData =
                                        ClipData.newPlainText(
                                            "Smart Reply",
                                            draftReply,
                                        ),
                                ),
                            )
                            Toast
                                .makeText(
                                    context,
                                    context.applicationContext.getString(R.string.smart_reply_copied_toast),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            onBack()
                        }
                    },
                    // Nothing to copy until the model answers or the person writes.
                    enabled = draftReply.isNotBlank(),
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                ) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.Copy,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(id = R.string.smart_reply_copy),
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                OutlinedButton(
                    onClick = {
                        haptic.perform(CruxHapticEvent.Confirm)
                        scope.launch {
                            clipboard.setClipEntry(
                                ClipEntry(
                                    clipData =
                                        ClipData.newPlainText(
                                            "Smart Reply",
                                            draftReply,
                                        ),
                                ),
                            )
                            Toast
                                .makeText(
                                    context,
                                    context.applicationContext.getString(R.string.smart_reply_copied_toast),
                                    Toast.LENGTH_SHORT,
                                ).show()
                        }
                    },
                    // Nothing to copy until the model answers or the person writes.
                    enabled = draftReply.isNotBlank(),
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.Copy,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(id = R.string.smart_reply_copy))
                }

                Button(
                    onClick = {
                        haptic.perform(CruxHapticEvent.Confirm)
                        onBack()
                        // No API account can post a real reply; hand the draft to the compose sheet.
                        navigate(Route.CruxCompose(initialText = draftReply))
                    },
                    modifier =
                        Modifier
                            .weight(1.8f)
                            .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                        ),
                ) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.PenToSquare,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        // Opens the composer with the draft as a new post; it is not threaded as a reply.
                        text = stringResource(id = R.string.smart_reply_write_as_new_post),
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

private val COPY_ONLY_SMART_REPLY_HOSTS =
    setOf(
        "instagram",
        "linkedin",
        "x",
        "reddit",
        "rss",
    )

internal fun isCopyOnlySmartReplyTarget(
    statusKey: MicroBlogKey,
    accountType: AccountType,
): Boolean {
    if (accountType == AccountType.Guest) return true
    val host = statusKey.host.lowercase()
    return host in COPY_ONLY_SMART_REPLY_HOSTS ||
        host.contains("instagram.com") ||
        host.contains("linkedin.com") ||
        host.contains("x.com") ||
        host.contains("twitter.com") ||
        host.contains("reddit.com")
}

/**
 * Generation may start when the sheet opens, because it always runs on the device: a legacy cloud
 * type is run as the on-device engine (AiCompletionService and the settings store) and never sent anywhere.
 */
internal fun smartReplyAutoRefineAllowed(type: AppSettings.AiConfig.Type): Boolean = smartReplyCloudHost(type) == null

/**
 * The server Smart Reply sends text to, or null when generation stays on the device. Cloud AI is
 * not offered, so this is null for every type: a legacy OpenAI-compatible config is run as the
 * on-device engine and its server address is never contacted.
 */
internal fun smartReplyCloudHost(
    @Suppress("UNUSED_PARAMETER") type: AppSettings.AiConfig.Type,
): String? = null

/** Like runCatching, but a cancellation still cancels: it is never turned into a failed result. */
private inline fun <T> runCatchingKeepCancel(block: () -> T): T? =
    try {
        block()
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Throwable) {
        null
    }

/** The length the sheet's counter shows: X counts links, CJK and emoji its own way. */
internal fun smartReplyCharCount(
    platform: SmartReplyPlatform,
    text: String,
): Int = if (platform == SmartReplyPlatform.X) xWeightedLength(text) else text.length
