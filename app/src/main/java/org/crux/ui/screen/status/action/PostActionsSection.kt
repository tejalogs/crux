package org.crux.ui.screen.status.action

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.AlignLeft
import compose.icons.fontawesomeicons.solid.Download
import compose.icons.fontawesomeicons.solid.FilePdf
import compose.icons.fontawesomeicons.solid.PenToSquare
import compose.icons.fontawesomeicons.solid.ShareNodes
import org.crux.R
import org.crux.data.ai.scribe.SlideDeck
import org.crux.data.ai.scribe.imageDescriptions
import org.crux.ui.component.FAIcon
import org.crux.ui.route.Route
import org.crux.ui.screen.crux.CruxPlatform
import org.crux.ui.screen.home.LiveWebSite
import org.crux.ui.theme.screenHorizontalPadding

/** Everything a button that sends the post needs, as it stands at the tap. */
internal class PostOutlet(
    val state: PostSheetState,
    val text: String,
    /** Null when the source gave too little for slides. */
    val deck: SlideDeck?,
    val sender: PostSender,
    val tasks: PostTasks,
) {
    val picturesToSend: SlideDeck? get() = deck?.takeIf { state.draft.withPictures }
    val isReady: Boolean get() = tasks.running == null

    fun copy(
        text: String,
        confirmation: Int?,
    ) {
        if (sender.copy(text, confirmation)) state.copied(text)
    }
}

@Composable
internal fun rememberPostOutlet(
    state: PostSheetState,
    post: PostInProgress,
): PostOutlet {
    val context = LocalContext.current
    val mayUseGallery = rememberGalleryPermission()
    val sender = remember(context, mayUseGallery) { PostSender(context, mayUseGallery) }
    val scope = rememberCoroutineScope()
    val tasks = remember(scope, sender) { PostTasks(scope, onFailure = { sender.say(R.string.post_task_failed) }) }
    val deck = state.deck?.takeIf { state.freshDeck?.saysSomething(state.isArticle) == true }
    return PostOutlet(state, post.text, deck, sender, tasks)
}

/** The one large way out. It stays in sight, so that nobody has to pass the rest of the sheet to reach it. */
@Composable
internal fun PostShareBar(outlet: PostOutlet) {
    val overfull = outlet.state.overfull
    Column {
        HorizontalDivider()
        Column(
            modifier = Modifier.padding(horizontal = screenHorizontalPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (outlet.picturesToSend != null && overfull.isNotEmpty()) OverfullReminder(overfull.keys.min() + 1)
            ShareButton(outlet)
        }
    }
}

/**
 * The other ways out for the post, folded away below it.
 *
 * @param navigate opens a screen over this one. The sheet stays below it, with everything in it.
 */
@Composable
internal fun PostMoreWays(
    outlet: PostOutlet,
    post: PostInProgress,
    navigate: (Route) -> Unit,
) = PostFold(R.string.post_more_ways, if (outlet.deck != null) R.string.post_more_ways_help_slides else R.string.post_more_ways_help) {
    SitesPart(outlet, post, navigate)
    QuietActions(outlet) {
        outlet.tasks.start(PostTask.OpenComposer) {
            outlet.state.recordUse()
            navigate(Route.CruxCompose(initialText = outlet.text))
            false
        }
    }
}

@Composable
internal fun PicturesSwitch(
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
) = Row(
    modifier = Modifier.fillMaxWidth().toggleable(value = isOn, role = Role.Switch, onValueChange = onChange).heightIn(min = 48.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(stringResource(R.string.post_with_pictures), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    // The row takes the tap and says the state, so the switch itself is only a picture of it.
    Switch(checked = isOn, onCheckedChange = null)
}

/** The slide may be out of sight by now, and it would be sent as it is. */
@Composable
private fun OverfullReminder(slide: Int) =
    Text(
        text = stringResource(R.string.post_slide_too_long_reminder, slide),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )

@Composable
private fun ShareButton(outlet: PostOutlet) =
    Button(
        enabled = outlet.isReady && outlet.text.isNotBlank(),
        onClick = {
            outlet.tasks.start(PostTask.Share) {
                if (outlet.sender.share(outlet.text, outlet.picturesToSend)) outlet.state.recordUse()
                false
            }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
    ) {
        IconOrProgress(FontAwesomeIcons.Solid.ShareNodes, isWorking = outlet.tasks.running == PostTask.Share)
        Spacer(Modifier.width(10.dp))
        Text(stringResource(if (outlet.picturesToSend != null) R.string.post_share_with_pictures else R.string.post_share))
    }

@Composable
private fun QuietActions(
    outlet: PostOutlet,
    openComposer: () -> Unit,
) = Column {
    val deck = outlet.deck
    if (deck != null) {
        QuietAction(outlet, R.string.post_save_pictures, FontAwesomeIcons.Solid.Download, PostTask.SavePictures) {
            outlet.tasks.start(PostTask.SavePictures) {
                outlet.sender.savePictures(deck)
                false
            }
        }
        QuietAction(outlet, R.string.post_pdf, FontAwesomeIcons.Solid.FilePdf, PostTask.Pdf) {
            outlet.tasks.start(PostTask.Pdf) {
                if (outlet.sender.sharePdf(outlet.text, deck)) outlet.state.recordUse()
                false
            }
        }
        QuietAction(outlet, R.string.post_copy_descriptions, FontAwesomeIcons.Solid.AlignLeft) {
            outlet.copy(imageDescriptions(deck), R.string.post_descriptions_copied)
        }
    }
    if (outlet.text.isNotBlank()) {
        // Write once takes no pictures, and that is said before the tap.
        val label = if (outlet.picturesToSend != null) R.string.post_open_composer_text_only else R.string.post_open_composer
        QuietAction(outlet, label, FontAwesomeIcons.Solid.PenToSquare, PostTask.OpenComposer, openComposer)
    }
}

@Composable
private fun QuietAction(
    outlet: PostOutlet,
    label: Int,
    icon: ImageVector,
    task: PostTask? = null,
    onClick: () -> Unit,
) = TextButton(onClick = onClick, enabled = outlet.isReady, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
    IconOrProgress(icon, isWorking = task != null && outlet.tasks.running == task)
    Spacer(Modifier.width(12.dp))
    Text(text = stringResource(label), modifier = Modifier.weight(1f))
}

@Composable
private fun IconOrProgress(
    icon: ImageVector,
    isWorking: Boolean,
) {
    if (isWorking) {
        CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
    } else {
        FAIcon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
    }
}

/** Taking the text to sites the person is signed in to. Nothing is chosen for them. */
@Composable
private fun SitesPart(
    outlet: PostOutlet,
    post: PostInProgress,
    navigate: (Route) -> Unit,
) {
    val chosen = outlet.state.draft.sites
    SheetHeading(R.string.post_sites_title)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CruxPlatform.shareTargets.forEach { platform ->
            val site = platform.site ?: return@forEach
            FilterChip(
                selected = site in chosen,
                onClick = { outlet.state.change(outlet.state.draft.copy(sites = if (site in chosen) chosen - site else chosen + site)) },
                label = { Text(platform.displayName) },
            )
        }
    }
    Text(
        text = stringResource(if (outlet.picturesToSend != null) R.string.post_sites_help_pictures else R.string.post_sites_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (chosen.isNotEmpty()) {
        sitesTooShortFor(outlet.text, chosen).forEach { TooLongNote(it) }
        OutlinedButton(
            enabled = outlet.isReady && outlet.text.isNotBlank(),
            onClick = { outlet.tasks.start(PostTask.OpenSites) { openSites(outlet, post, chosen, navigate) } },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            if (outlet.tasks.running == PostTask.OpenSites) {
                CircularProgressIndicator(Modifier.size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
            }
            Text(openSitesLabel(chosen), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun TooLongNote(tooShort: SiteTooShort) =
    Text(
        text =
            stringResource(
                R.string.post_too_long_for_site,
                CruxPlatform.forSite(tooShort.site).displayName,
                tooShort.limit,
                tooShort.used,
            ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
    )

@Composable
private fun openSitesLabel(chosen: Set<LiveWebSite>): String {
    val only = chosen.singleOrNull()
    return if (only != null) {
        stringResource(R.string.post_sites_open_one, CruxPlatform.forSite(only).displayName)
    } else {
        pluralStringResource(R.plurals.post_sites_open, chosen.size, chosen.size)
    }
}

/**
 * The next screen says what was copied and saved, so this one only speaks when something went wrong.
 *
 * @return false when the slides could not be saved: the sheet then stays, to try again or go without them.
 */
private suspend fun openSites(
    outlet: PostOutlet,
    post: PostInProgress,
    chosen: Set<LiveWebSite>,
    navigate: (Route) -> Unit,
): Boolean {
    val pictures = outlet.picturesToSend
    if (pictures != null && !outlet.sender.savePictures(pictures, saysSuccess = false)) return false
    outlet.copy(outlet.text, confirmation = null)
    outlet.state.recordUse()
    val plan = CrossPostPlan.of(chosen, outlet.text, outlet.state.source.url, title = post.headline)
    navigate(Route.LiveShare(sites = plan.sites.map { it.name }, text = plan.text, url = plan.link, slidesSaved = pictures != null))
    return true
}
