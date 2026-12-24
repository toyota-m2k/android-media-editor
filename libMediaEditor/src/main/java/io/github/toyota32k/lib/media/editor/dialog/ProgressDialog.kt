package io.github.toyota32k.lib.media.editor.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.lib.media.editor.handler.save.IProgressSink
import io.github.toyota32k.media.lib.processor.contract.ICancellable
import io.github.toyota32k.media.lib.processor.contract.IMultiPhaseProgress
import io.github.toyota32k.media.lib.processor.contract.IProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.util.Locale
import io.github.toyota32k.compose.dialog.R as DialogR

/**
 * 進捗を表示するダイアログ
 */
class ProgressDialog(private val viewModel: ProgressViewModel) : UtComposeDialog() {
    class ProgressSink(val viewModel: ProgressViewModel, canceller: ICancellable?) : IProgressSink {
        init {
            if (canceller != null) {
                viewModel.onCancel = { canceller.cancel() }
            }
        }

        // 変換処理のスレッドから呼ばれる
        override fun onProgress(progress: IProgress) {
            viewModel.progress.value = progress.percentage
            viewModel.progressText.value = progress.format()
            if (progress is IMultiPhaseProgress) {
                viewModel.message.value = progress.phase.description
            }
        }

        override fun complete() {
            viewModel.close()
        }
    }

    class ProgressViewModel : ViewModel() {
        val progress = MutableStateFlow(0)
        val progressText = MutableStateFlow("")
        val title = MutableStateFlow("")
        val message = MutableStateFlow("")

        /** キャンセルボタンが押されたときの処理 */
        var onCancel: (() -> Unit)? = null

        internal val closed = MutableStateFlow(false)

        /**
         * ダイアログを閉じる。どのスレッドから、いつ（ダイアログが表示される前でも）呼んでもよい。
         */
        fun close() {
            closed.value = true
        }

        fun sizeInKb(size: Long): String {
            return String.format(Locale.US, "%,d KB", size / 1000L)
        }

        fun setProgress(current: Long, total: Long): Int {
            val percent = if (total <= 0L) 0 else (current * 100L / total).toInt().coerceIn(0, 100)
            progress.value = percent
            progressText.value = "${sizeInKb(current)} / ${sizeInKb(total)} (${percent} %)"
            return percent
        }
    }

    init {
        gravityOption = GravityOption.CENTER
        noHeader = true
        noFooter = true
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.COMPACT
        cancellable = false
    }

    @Composable
    override fun Content() {
        val message by viewModel.message.collectAsState()
        val progress by viewModel.progress.collectAsState()
        val progressText by viewModel.progressText.collectAsState()
        val dialogTitle by viewModel.title.collectAsState()
        LaunchedEffect(dialogTitle) { title = dialogTitle }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(message, fontSize = 18.sp)
            LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
            Text(progressText, fontSize = 18.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            Button(onClick = { viewModel.onCancel?.invoke() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(DialogR.string.ucd_cancel))
            }
        }
    }

    companion object {
        /**
         * 進捗ダイアログを表示する。戻り値の ProgressSink に進捗を渡し、終わったら complete() を呼ぶ。
         */
        suspend fun showProgressDialog(title: String, cancel: ICancellable?): ProgressSink {
            val sink = MutableStateFlow<ProgressSink?>(null)
            // 前の進捗ダイアログが閉じきっていない（フェードアウト中など）ときは、終わるのを待って始める
            UtComposeTask.launch("AmeProgressDialog", allowSequential = true) {
                val vm = createViewModel<ProgressViewModel>()
                vm.title.value = title
                sink.value = ProgressSink(vm, cancel)
                val dialog = ProgressDialog(vm)
                val closer = launchSubTask {
                    vm.closed.first { it }
                    dialog.complete(Status.POSITIVE)
                }
                showDialog(dialog)
                closer.cancel()
            }
            return sink.filterNotNull().first()
        }
    }
}
