package io.github.toyota32k.lib.media.editor.dialog

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.lib.player.compose.VideoPlayer
import io.github.toyota32k.lib.player.compose.rememberPlayerZoomState
import io.github.toyota32k.lib.player.model.IChapter
import io.github.toyota32k.lib.player.model.IChapterList
import io.github.toyota32k.lib.player.model.IMediaSource
import io.github.toyota32k.lib.player.model.IMediaSourceWithChapter
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import io.github.toyota32k.lib.player.model.Range
import io.github.toyota32k.lib.player.model.chapter.ChapterList
import java.util.concurrent.atomic.AtomicLong

/**
 * 動画をプレビューするダイアログ
 */
class VideoPreviewDialog(private val viewModel: VideoPreviewViewModel) : UtComposeDialog() {
    open class VideoSource(override val uri: String, override val name: String) : IMediaSource {
        override val id: String
            get() = uri
        override val trimming: Range = Range.empty
        override val type: String = "mp4"
        override val startPosition: AtomicLong = AtomicLong(0)
    }
    class ChapterVideoSource(uri: String, name: String, val chapterList: IChapterList) : VideoSource(uri, name), IMediaSourceWithChapter {
        override suspend fun getChapterList(): IChapterList {
            return chapterList
        }
    }

    class VideoPreviewViewModel(application: Application) : AndroidViewModel(application) {
        lateinit var playerControllerModel: PlayerControllerModel
            private set

        fun initialize(uri: String, name: String, chapters: List<IChapter>?, setupPlayer: ((PlayerControllerModel.Builder) -> Unit)?) = apply {
            val chapterList = if (chapters?.isNotEmpty() == true) ChapterList(chapters) else null
            val videoSource = if (chapterList != null) ChapterVideoSource(uri, name, chapterList) else VideoSource(uri, name)
            val builder = PlayerControllerModel.Builder(getApplication(), viewModelScope)
                .autoPlay(true)
            if (chapterList != null) {
                builder.supportChapter(true)
            }
            setupPlayer?.invoke(builder)
            playerControllerModel = builder.build()
            playerControllerModel.playerModel.setSource(videoSource)
        }

        override fun onCleared() {
            super.onCleared()
            if (::playerControllerModel.isInitialized) {
                playerControllerModel.close()
            }
        }
    }

    init {
        widthOption = WidthOption.FULL
        heightOption = HeightOption.FULL
        noHeader = true
        rightButtonType = ButtonType.CLOSE
    }

    @Composable
    override fun Content() {
        val zoomState = rememberPlayerZoomState()
        VideoPlayer(
            viewModel.playerControllerModel,
            Modifier.fillMaxSize(),
            zoomState = zoomState,
            onTap = { viewModel.playerControllerModel.playerModel.togglePlay() },
            onDoubleTap = { zoomState.reset() },
        )
    }

    companion object {
        suspend fun show(uri: String, name: String, chapters: List<IChapter>? = null, setupPlayer: ((PlayerControllerModel.Builder) -> Unit)? = null) {
            UtComposeTask.awaitResult(VideoPreviewDialog::class.java.name) {
                val vm = createViewModel<VideoPreviewViewModel>().initialize(uri, name, chapters, setupPlayer)
                showDialog(VideoPreviewDialog(vm))
            }
        }
    }
}
