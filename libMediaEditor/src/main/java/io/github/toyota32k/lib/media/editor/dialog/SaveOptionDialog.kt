package io.github.toyota32k.lib.media.editor.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.showYesNoMessageBox
import io.github.toyota32k.lib.media.editor.R
import io.github.toyota32k.lib.media.editor.compose.LabeledRadioButton
import io.github.toyota32k.lib.media.editor.compose.awaitTaskCatching
import io.github.toyota32k.lib.media.editor.dialog.SaveOptionDialog.SaveOptionViewModel.TargetType
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 保存方法（エクスポート / 上書き / メディアストアに保存）を選ぶダイアログ
 */
class SaveOptionDialog(private val viewModel: SaveOptionViewModel) : UtComposeDialog() {
    class SaveOptionViewModel : ViewModel() {
        enum class TargetType {
            OVERWRITE,
            SAVE_MEDIA_FILE_AS,
            EXPORT_FILE,
        }

        val targetType = MutableStateFlow(TargetType.EXPORT_FILE)
        val targetName = MutableStateFlow("")
        var showConfirmMessageOnOverwrite: Boolean = true
    }

    init {
        title = "Save File"
        widthOption = WidthOption.LIMIT(300)
        heightOption = HeightOption.AUTO_SCROLL
        rightButtonType = ButtonType.OK
        leftButtonType = ButtonType.CANCEL
    }

    @Composable
    override fun Content() {
        val type by viewModel.targetType.collectAsState()
        val name by viewModel.targetName.collectAsState()
        val okEnabled = type != TargetType.SAVE_MEDIA_FILE_AS || name.isNotBlank()
        SideEffect { rightButtonEnabled = okEnabled }

        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.selectableGroup()) {
                listOf(
                    TargetType.EXPORT_FILE to R.string.radio_export,
                    TargetType.OVERWRITE to R.string.radio_overwrite,
                    TargetType.SAVE_MEDIA_FILE_AS to R.string.radio_save_as,
                ).forEach { (target, label) ->
                    LabeledRadioButton(stringResource(label), type == target) { viewModel.targetType.value = target }
                }
            }
            OutlinedTextField(
                value = name,
                onValueChange = { viewModel.targetName.value = it },
                enabled = type == TargetType.SAVE_MEDIA_FILE_AS,
                placeholder = { Text(stringResource(R.string.name_hint)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            )
        }
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        if (viewModel.targetType.value != TargetType.OVERWRITE || !viewModel.showConfirmMessageOnOverwrite) return true
        return owner.awaitSubTask { showYesNoMessageBox("Overwrite", "Are you sure to overwrite the file?") }
    }

    companion object {
        data class SaveOption(val targetType: TargetType, val targetName: String)

        suspend fun show(initialName: String): SaveOption? {
            return awaitTaskCatching(SaveOptionDialog::class.java.name, null) {
                val vm = createViewModel<SaveOptionViewModel>().apply {
                    targetName.value = initialName
                }
                if (showDialog(SaveOptionDialog(vm)).status.ok) {
                    SaveOption(vm.targetType.value, vm.targetName.value)
                } else null
            }
        }
    }
}
