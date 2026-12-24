package io.github.toyota32k.media.editor.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.lib.media.editor.dialog.VideoPreviewDialog
import io.github.toyota32k.lib.media.editor.model.AmeGlobal
import io.github.toyota32k.lib.player.model.IChapter
import io.github.toyota32k.media.editor.R
import io.github.toyota32k.media.editor.compose.LabeledCheckbox
import io.github.toyota32k.media.editor.compose.awaitTaskCatching
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * メッセージと、必要に応じて詳細を表示するダイアログ
 */
class DetailMessageDialog(private val viewModel: DetailMessageViewModel) : UtComposeDialog() {
    class DetailMessageViewModel : ViewModel() {
        var label: String = ""
            private set
        var message: String = ""
            private set
        var targetUri: String? = null
            private set
        var chapters: List<IChapter>? = null
            private set
        val detailMessage = MutableStateFlow<String?>(null)
        val showDetailMessage = MutableStateFlow(false)

        fun initialize(label: String, message: String, detailMessage: String?, targetUri: String?, chapters: List<IChapter>?) = apply {
            this.label = label
            this.message = message
            this.detailMessage.value = detailMessage
            this.targetUri = targetUri
            this.chapters = chapters
        }

        /** 時間がかかる詳細メッセージを取得する。取得できるまで、「Show Detail」は表示しない。 */
        fun retrieveDetailMessage(retriever: suspend () -> String) = apply {
            viewModelScope.launch {
                try {
                    detailMessage.value = retriever()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    AmeGlobal.logger.error(e)
                }
            }
        }
    }

    init {
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL
        rightButtonType = ButtonType.CLOSE
        if (viewModel.targetUri != null) {
            optionButtonType = ButtonType.custom("Play", positive = true)
        }
        optionButtonWithAccent = true
        cancellable = false
        noHeader = true
    }

    /** Play ボタン：ダイアログは閉じずに、動画をプレビューする */
    override fun onOptionButtonTapped() {
        val targetUri = viewModel.targetUri ?: return
        owner.launchSubTask {
            VideoPreviewDialog.show(targetUri, "preview", viewModel.chapters) { builder ->
                builder.enableSeekSmall(0, 0)    // step by frame
                builder.enableSeekMedium(1000, 1000)
            }
        }
    }

    @Composable
    override fun Content() {
        val detailMessage by viewModel.detailMessage.collectAsState()
        val showDetailMessage by viewModel.showDetailMessage.collectAsState()
        Column(Modifier.fillMaxWidth()) {
            Text(viewModel.label, Modifier.padding(bottom = 5.dp))
            Text(viewModel.message, Modifier.padding(bottom = 5.dp))
            if (!detailMessage.isNullOrBlank()) {
                LabeledCheckbox(stringResource(R.string.show_detail), showDetailMessage, { viewModel.showDetailMessage.value = it })
                if (showDetailMessage) {
                    Text(detailMessage ?: "", Modifier.padding(top = 5.dp))
                }
            }
        }
    }

    companion object {
        private suspend fun show(initialize: DetailMessageViewModel.() -> Unit) {
            awaitTaskCatching(DetailMessageDialog::class.java.name, Unit) {
                val vm = createViewModel<DetailMessageViewModel>().apply(initialize)
                showDialog(DetailMessageDialog(vm))
            }
        }

        suspend fun showMessage(label: String, message: String, detailMessage: String?, targetUri: String?, chapters: List<IChapter>?) {
            show { initialize(label, message, detailMessage, targetUri, chapters) }
        }
        suspend fun showMessage(label: String, message: String, targetUri: String?, chapters: List<IChapter>?, retriever: suspend () -> String) {
            show { initialize(label, message, null, targetUri, chapters).retrieveDetailMessage(retriever) }
        }
        suspend fun showNoDetailMessage(label: String, message: String, targetUri: String?, chapters: List<IChapter>?) {
            show { initialize(label, message, null, targetUri, chapters) }
        }
    }
}
