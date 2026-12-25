package org.crux.ui.screen.crux

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.crux.R

/**
 * Side panel header: the Crux name and the platforms in use, each marked signed in or not.
 * Replaces the old "N accounts" button that opened a sheet listing every account twice.
 */
@Composable
internal fun CruxDrawerHeader(
    connections: CruxConnectionsState,
    onManage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val socialPlatforms = connections.enabled.filter { it.site != null }
    val signedInCount = socialPlatforms.count { connections.isSignedIn(it) }
    Surface(
        onClick = onManage,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
                )
                Text(
                    text =
                        if (socialPlatforms.isEmpty()) {
                            stringResource(R.string.crux_drawer_no_platforms)
                        } else {
                            stringResource(R.string.crux_drawer_signed_in_count, signedInCount, socialPlatforms.size)
                        },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (connections.enabled.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    connections.enabled.forEach { platform ->
                        Box {
                            PlatformBadge(platform = platform, size = 30.dp)
                            if (platform.site != null) {
                                Box(
                                    modifier =
                                        Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    StatusDot(signedIn = connections.isSignedIn(platform))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
