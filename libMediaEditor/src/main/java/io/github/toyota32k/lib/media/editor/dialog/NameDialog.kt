package io.github.toyota32k.lib.media.editor.dialog

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.lib.media.editor.R
import io.github.toyota32k.lib.media.editor.compose.awaitTaskCatching
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 名前を入力するダイアログ
 */
class NameDialog(private val viewModel: NameDialogViewModel) : UtComposeDialog() {
    class NameDialogViewModel : ViewModel() {
        var title: String? = null
        var hint: String? = null
        val name = MutableStateFlow("")
    }

    init {
        widthOption = WidthOption.LIMIT(300)
        heightOption = HeightOption.COMPACT
        title = viewModel.title ?: "Filename"
        rightButtonType = ButtonType.OK
        leftButtonType = ButtonType.CANCEL
    }

    @Composable
    override fun Content() {
        val name by viewModel.name.collectAsState()
        OutlinedTextField(
            value = name,
            onValueChange = { viewModel.name.value = it },
            placeholder = { Text(viewModel.hint ?: stringResource(R.string.name_hint)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }

    companion object {
        suspend fun show(initialName: String, title: String? = null, hint: String? = null): String? {
            return awaitTaskCatching(NameDialog::class.java.name, null) {
                val vm = createViewModel<NameDialogViewModel>().apply {
                    this.name.value = initialName
                    this.hint = hint
                    this.title = title
                }
                if (showDialog(NameDialog(vm)).status.ok) vm.name.value else null
            }
        }
    }
}
