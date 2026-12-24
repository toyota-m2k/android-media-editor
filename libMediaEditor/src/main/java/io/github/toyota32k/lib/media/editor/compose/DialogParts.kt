package io.github.toyota32k.lib.media.editor.compose

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.lib.media.editor.model.AmeGlobal
import kotlinx.coroutines.CancellationException

/**
 * ラベル付きラジオボタン（ラベルをタップしても選択される）
 */
@Composable
internal fun LabeledRadioButton(label: String, selected: Boolean, modifier: Modifier = Modifier, enabled: Boolean = true, onSelect: () -> Unit) {
    Row(
        modifier
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 48.dp)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.padding(horizontal = 8.dp))
        Text(label, color = LocalContentColor.current.let { if (enabled) it else it.copy(alpha = 0.38f) })
    }
}

/**
 * タスクを実行して結果を返す。例外が発生したら、ログに出して defaultValue を返す。
 * （android-dialog の UtImmortalTask.awaitTaskResultCatching に相当）
 */
internal suspend fun <T> awaitTaskCatching(name: String, defaultValue: T, block: suspend UtComposeTask.() -> T): T {
    return try {
        UtComposeTask.awaitResult(name, block = block)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        AmeGlobal.logger.error(e)
        defaultValue
    }
}
