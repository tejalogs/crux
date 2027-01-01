package org.crux.ui.screen.home

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import compose.icons.FontAwesomeIcons
import compose.icons.fontawesomeicons.Solid
import compose.icons.fontawesomeicons.solid.Check
import org.crux.R
import org.crux.ui.component.FAIcon

/** Names a folder and picks its colour and picture, for a new one or one that is there. */
@Composable
internal fun CreateBookmarkFolderDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, iconName: String, colorHex: Long) -> Unit,
    initialName: String = "",
    initialIcon: String = "folder",
    initialColor: Long = BOOKMARK_FOLDER_COLORS.first(),
    isEditing: Boolean = false,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var icon by remember(initialIcon) { mutableStateOf(initialIcon) }
    var color by remember(initialColor) { mutableLongStateOf(initialColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isEditing) R.string.bookmarks_folder_edit else R.string.bookmarks_folder_new)) },
        text = {
            BookmarkFolderForm(
                name = name,
                onName = { name = it },
                color = color,
                onColor = { color = it },
                icon = icon,
                onIcon = { icon = it },
            )
        },
        confirmButton = {
            Button(onClick = { onCreate(name.trim(), icon, color) }, enabled = name.isNotBlank()) {
                Text(stringResource(if (isEditing) R.string.bookmarks_folder_save else R.string.bookmarks_folder_create))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } },
    )
}

/** What the dialog asks for. */
@Composable
internal fun BookmarkFolderForm(
    name: String,
    onName: (String) -> Unit,
    color: Long,
    onColor: (Long) -> Unit,
    icon: String,
    onIcon: (String) -> Unit,
) = Column(
    modifier = Modifier.verticalScroll(rememberScrollState()),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    OutlinedTextField(
        value = name,
        onValueChange = onName,
        label = { Text(stringResource(R.string.bookmarks_folder_name)) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    FolderColors(selected = color, onSelect = onColor)
    FolderIcons(selected = icon, accent = Color(color), onSelect = onIcon)
}

@Composable
private fun FolderColors(
    selected: Long,
    onSelect: (Long) -> Unit,
) = Choices(R.string.bookmarks_folder_color) {
    BOOKMARK_FOLDER_COLORS.forEach { hex ->
        Choice(name = colorName(hex), isSelected = hex == selected, onSelect = { onSelect(hex) }) {
            Box(
                modifier = Modifier.size(34.dp).clip(CircleShape).background(Color(hex)),
                contentAlignment = Alignment.Center,
            ) {
                if (hex == selected) {
                    FAIcon(
                        imageVector = FontAwesomeIcons.Solid.Check,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun FolderIcons(
    selected: String,
    accent: Color,
    onSelect: (String) -> Unit,
) = Choices(R.string.bookmarks_folder_icon) {
    BOOKMARK_FOLDER_ICONS.forEach { (key, picture) ->
        Choice(name = iconName(key), isSelected = key == selected, onSelect = { onSelect(key) }) {
            FolderIcon(picture, isSelected = key == selected, accent)
        }
    }
}

@Composable
private fun FolderIcon(
    picture: ImageVector,
    isSelected: Boolean,
    accent: Color,
) {
    val shape = RoundedCornerShape(10.dp)
    val colors = MaterialTheme.colorScheme
    Box(
        modifier =
            Modifier
                .size(40.dp)
                .clip(shape)
                .background(if (isSelected) accent.copy(alpha = 0.2f) else colors.surfaceContainerHighest)
                .then(if (isSelected) Modifier.border(2.dp, accent, shape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        FAIcon(
            imageVector = picture,
            contentDescription = null,
            tint = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(
    @StringRes title: Int,
    choices: @Composable () -> Unit,
) = Column {
    Text(text = stringResource(title), style = MaterialTheme.typography.labelLarge)
    FlowRow(modifier = Modifier.selectableGroup()) { choices() }
}

/** One of several to pick from, with room for a finger and a name that is read out. */
@Composable
private fun Choice(
    name: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    content: @Composable () -> Unit,
) = Box(
    modifier =
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onSelect)
            .semantics { contentDescription = name },
    contentAlignment = Alignment.Center,
) { content() }

@Composable
private fun colorName(hex: Long): String =
    stringResource(
        when (hex) {
            0xFF6366F1L -> R.string.bookmarks_color_indigo
            0xFFEC4899L -> R.string.bookmarks_color_pink
            0xFF10B981L -> R.string.bookmarks_color_green
            0xFFF59E0BL -> R.string.bookmarks_color_amber
            0xFF0A66C2L -> R.string.bookmarks_color_blue
            0xFF8B5CF6L -> R.string.bookmarks_color_violet
            0xFFEF4444L -> R.string.bookmarks_color_red
            0xFF14B8A6L -> R.string.bookmarks_color_teal
            else -> R.string.bookmarks_folder_color
        },
    )

@Composable
private fun iconName(key: String): String =
    stringResource(
        when (key) {
            "bolt" -> R.string.bookmarks_icon_bolt
            "sparkles" -> R.string.bookmarks_icon_sparkles
            "microchip" -> R.string.bookmarks_icon_chip
            "layer_group" -> R.string.bookmarks_icon_layers
            "briefcase" -> R.string.bookmarks_icon_briefcase
            "heart" -> R.string.bookmarks_icon_heart
            "fire" -> R.string.bookmarks_icon_flame
            "star" -> R.string.bookmarks_icon_star
            "folder" -> R.string.bookmarks_folder
            else -> R.string.bookmarks_folder_icon
        },
    )
