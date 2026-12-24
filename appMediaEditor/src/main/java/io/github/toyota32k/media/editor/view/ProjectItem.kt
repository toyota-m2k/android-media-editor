package io.github.toyota32k.media.editor.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.toyota32k.lib.player.common.formatSize
import io.github.toyota32k.media.editor.R
import io.github.toyota32k.media.editor.project.Project
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * プロジェクトの一覧
 *
 * @param showCopied アプリ内にコピーして編集しているプロジェクトに、印をつける
 * @param onDelete 右へスワイプして削除された。呼ばれた側で projects から取り除くこと。
 */
@Composable
fun ProjectList(
    projects: List<Project>,
    selected: Project?,
    onSelect: (Project) -> Unit,
    onDelete: (Project) -> Unit,
    modifier: Modifier = Modifier,
    showCopied: Boolean = true,
) {
    LazyColumn(modifier) {
        items(projects, key = { it.id }) { project ->
            Column(Modifier.animateItem()) {
                SwipeToDismissBox(
                    state = rememberSwipeToDismissBoxState(),
                    backgroundContent = {},
                    enableDismissFromEndToStart = false,
                    onDismiss = { onDelete(project) },
                ) {
                    ProjectItem(project, project.id == selected?.id, showCopied) { onSelect(project) }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun ProjectItem(project: Project, selected: Boolean, showCopied: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val textColor = if (selected) colors.onSecondary else colors.onSurface
    val subTextColor = if (selected) colors.onSecondary else colors.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) colors.secondary else colors.surface)
            .selectable(selected, onClick = onClick)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painterResource(if (project.isVideo) R.drawable.ic_type_video else R.drawable.ic_type_photo),
            contentDescription = null,
            tint = if (selected) colors.onTertiary else colors.tertiary,
            modifier = Modifier.size(48.dp).padding(10.dp),
        )
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(project.name, color = textColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(remember(project.fileTimestamp) { formatTimestamp(project.fileTimestamp) }, color = subTextColor, fontSize = 14.sp)
                if (showCopied && project.copied) {
                    Icon(
                        painterResource(R.drawable.ic_menu_right),
                        contentDescription = null,
                        tint = if (selected) colors.onTertiary else colors.primary,
                        modifier = Modifier.padding(start = 8.dp).size(12.dp),
                    )
                }
                Text(formatSize(project.fileSize), Modifier.weight(1f), color = subTextColor, fontSize = 14.sp, textAlign = TextAlign.End)
            }
        }
    }
}

private fun formatTimestamp(time: Long): String =
    SimpleDateFormat("yyyy.MM.dd-HH:mm:ss", Locale.US).format(Date(time))
