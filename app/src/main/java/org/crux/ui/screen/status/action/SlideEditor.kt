package org.crux.ui.screen.status.action

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Check
import org.crux.R
import org.crux.data.ai.scribe.Slide
import org.crux.data.ai.scribe.SlideLayout
import org.crux.data.ai.scribe.SlideTemplate
import org.crux.ui.component.FAIcon

/** The words of the slide in front. The picture above follows while they are typed. */
@Composable
internal fun SlideEditor(
    slide: Slide,
    onText: (String) -> Unit,
    onDetail: (String) -> Unit,
) {
    val isSomebodysWords = slide.layout == SlideLayout.Quote || slide.text.any { it in "“”「」" }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = slide.text,
            onValueChange = onText,
            label = { Text(stringResource(R.string.post_slide_text)) },
            supportingText = if (isSomebodysWords) ({ Text(stringResource(R.string.post_slide_exact_words)) }) else null,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
        )
        slide.layout.detailLabel()?.let { label ->
            OutlinedTextField(
                value = slide.detail,
                onValueChange = onDetail,
                label = { Text(stringResource(label)) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** What the small text of a slide is for. Null when the slide has none. */
private fun SlideLayout.detailLabel(): Int? =
    when (this) {
        SlideLayout.Cover -> R.string.post_slide_detail_site
        SlideLayout.Quote -> R.string.post_slide_detail_speaker
        SlideLayout.Source -> R.string.post_slide_detail_source
        SlideLayout.Statement, SlideLayout.BigNumber -> null
    }

/** Says that the words run off the slide, and what can be done about it. */
@Composable
internal fun OverfullSlideNote(
    parts: Int,
    onShareOut: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = stringResource(if (parts > 1) R.string.post_slide_too_long_shareable else R.string.post_slide_too_long),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (parts > 1) TextButton(onClick = onShareOut) { Text(stringResource(R.string.post_slide_share_out, parts)) }
        }
    }
}

/** Four looks, each shown in its own colours and named. */
@Composable
internal fun SlideTemplates(
    chosen: SlideTemplate,
    onChoose: (SlideTemplate) -> Unit,
) = Row(modifier = Modifier.fillMaxWidth().selectableGroup()) {
    SlideTemplate.entries.forEach { template ->
        TemplateChoice(template, isChosen = template == chosen, modifier = Modifier.weight(1f)) { onChoose(template) }
    }
}

@Composable
private fun TemplateChoice(
    template: SlideTemplate,
    isChosen: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = slideColors(template)
    val edge = if (isChosen) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .selectable(selected = isChosen, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(colors.background)).border(edge, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isChosen) {
                FAIcon(FontAwesomeIcons.Solid.Check, contentDescription = null, tint = Color(colors.accent), modifier = Modifier.size(14.dp))
            } else {
                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(colors.accent)))
            }
        }
        Text(stringResource(template.label()), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

private fun SlideTemplate.label(): Int =
    when (this) {
        SlideTemplate.Paper -> R.string.post_look_paper
        SlideTemplate.Fog -> R.string.post_look_fog
        SlideTemplate.Clay -> R.string.post_look_clay
        SlideTemplate.Night -> R.string.post_look_night
    }
