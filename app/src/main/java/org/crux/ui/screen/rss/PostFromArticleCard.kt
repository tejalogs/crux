package org.crux.ui.screen.rss

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.PenToSquare
import org.crux.R
import org.crux.ui.component.FAIcon

private const val EDGE_STRENGTH = 0.25f
private const val HELP_STRENGTH = 0.8f

/**
 * Below the last line of an article: the way to a post about it. It takes the colours of the page, since
 * the reader has papers of its own, and keeps quiet, since most people have only come to read.
 */
@Composable
internal fun PostFromArticleCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = LocalContentColor.current
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().semantics { role = Role.Button },
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        contentColor = ink,
        border = BorderStroke(1.dp, ink.copy(alpha = EDGE_STRENGTH)),
    ) {
        Row(
            modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FAIcon(FontAwesomeIcons.Solid.PenToSquare, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.rss_create_post_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    text = stringResource(R.string.rss_create_post_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = ink.copy(alpha = HELP_STRENGTH),
                )
            }
        }
    }
}
