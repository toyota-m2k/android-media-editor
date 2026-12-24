package io.github.toyota32k.media.editor

import android.Manifest
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.compose.dialog.UtComposeDialogHost
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskManager
import io.github.toyota32k.compose.dialog.requestPermissions
import io.github.toyota32k.compose.dialog.showConfirmMessageBox
import io.github.toyota32k.compose.dialog.showYesNoMessageBox
import io.github.toyota32k.lib.media.editor.handler.positionTextForFileName
import io.github.toyota32k.lib.media.editor.handler.save.GenericSaveFileHandler
import io.github.toyota32k.lib.media.editor.handler.save.VideoSaveResult
import io.github.toyota32k.lib.media.editor.handler.split.GenericSplitHandler
import io.github.toyota32k.lib.media.editor.model.IMediaSourceWithMutableChapterList
import io.github.toyota32k.lib.media.editor.model.IMultiSplitResult
import io.github.toyota32k.lib.media.editor.model.ISaveResult
import io.github.toyota32k.lib.media.editor.model.MaskCoreParams
import io.github.toyota32k.lib.media.editor.model.MediaEditorModel
import io.github.toyota32k.lib.player.common.formatSize
import io.github.toyota32k.lib.player.model.IMutableChapterList
import io.github.toyota32k.lib.player.model.PhotoSizeOption
import io.github.toyota32k.lib.player.model.Range
import io.github.toyota32k.lib.player.model.chapter.MutableChapterList
import io.github.toyota32k.lib.themes.ThemeDelegate
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.logger.UtLogConfig
import io.github.toyota32k.media.editor.compose.AppTheme
import io.github.toyota32k.media.editor.dialog.ColorVariationDialog
import io.github.toyota32k.media.editor.dialog.DetailMessageDialog
import io.github.toyota32k.media.editor.dialog.SnapshotDialog
import io.github.toyota32k.media.editor.project.AddProjectResult
import io.github.toyota32k.media.editor.project.Project
import io.github.toyota32k.media.editor.project.ProjectDB
import io.github.toyota32k.media.editor.providers.CustomExportToDirectoryFileSelector
import io.github.toyota32k.media.editor.providers.CustomInteractiveOutputFileProvider
import io.github.toyota32k.media.editor.view.MainScreen
import io.github.toyota32k.media.editor.view.ProjectListViewModel
import io.github.toyota32k.media.lib.io.AndroidFile
import io.github.toyota32k.media.lib.io.toAndroidFile
import io.github.toyota32k.utils.UtLib
import io.github.toyota32k.utils.android.PackageUtil
import io.github.toyota32k.utils.android.RefBitmap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private val logger = UtLog("Main")

    class MediaSource private constructor(val file: AndroidFile, override val type:String) : IMediaSourceWithMutableChapterList {
        override val id: String
            get() = file.safeUri.toString()
        override val name: String
            get() = file.getFileName() ?: "unnamed"
        override val uri: String
            get() = file.safeUri.toString()
        override var startPosition = AtomicLong()
        override val trimming: Range = Range.empty

        val chapterList = MutableChapterList(emptyList())
        override suspend fun getChapterList(): IMutableChapterList {
            return chapterList
        }

        companion object {
            fun AndroidFile.getType():String? {
                return when (getContentType()) {
                    "video/mp4"-> "mp4"
                    "image/png"-> "png"
                    "image/jpeg"-> "jpg"
                    else-> null
                }
            }
            fun fromFile(file:AndroidFile, type:String): MediaSource {
//                val type = file.getType() ?: return null
                return MediaSource(file, type)
            }
        }
    }

    class MainViewModel(application: Application, private val savedState: SavedStateHandle): AndroidViewModel(application) {
        companion object {
            private const val KEY_HANDLED_URI = "handledIncomingUri"
        }

        /**
         * 取り込み済みの、「共有」で渡されたUri
         * 画面回転などで Activity が作り直されるたびに、取り込みを繰り返さないように覚えておく。
         */
        var handledIncomingUri: Uri?
            get() = savedState[KEY_HANDLED_URI]
            set(v) { savedState[KEY_HANDLED_URI] = v }

        val logger = UtLog("VM")
        val localData = LocalData(application)
        val projectDb = ProjectDB(application)

        val targetMediaSource = MutableStateFlow<MediaSource?>(null)
        val projectPanelOpened = MutableStateFlow<Boolean>(true)
//        val requestShowPanel = MutableStateFlow(true)

        val projectListViewModel = ProjectListViewModel(projectDb, application, ::saveCurrentProject)
        val projectName: StateFlow<String> get() = projectListViewModel.currentProjectName

//        val projectName = MutableStateFlow<String>("")
        val editorModel = MediaEditorModel.Builder(viewModelScope) {
                supportChapter(false)
                supportSnapshot(::snapshot)
                enableRotateLeft()
                enableRotateRight()
                enableSeekSmall(0, 0)
                enableSeekMedium(1000, 3000)
                enableSeekLarge(5000, 10000)
                enableSliderLock(true)
                enablePhotoViewer(photoSizeOption=PhotoSizeOption.Original)
//                customPhotoLoader(MinGlidePhotoLoader())  C&Cはローカルファイルしか扱わないので、デフォルトのローダーで間に合う
            }
            .supportChapterEditor()
            .supportCrop()
            .setSaveFileHandler( GenericSaveFileHandler(application, true))
            .supportSplit(GenericSplitHandler(application, true))
            .setOutputFileProvider(CustomInteractiveOutputFileProvider(projectName))
            .setOutputFileSelector(CustomExportToDirectoryFileSelector(projectName))
            .enableBuiltInMagnifySlider()
            .build()


        fun snapshot(pos:Long, bitmap: RefBitmap) {
            // bitmap は、このメソッドから戻ると解放される可能性があるので、タスクが終わるまで参照を保持する
            bitmap.addRef()
            UtComposeTask.launch("MainViewModel.snapshot") {
                val time = positionTextForFileName(pos)
                val initialName = projectName.value.takeIf { it.lowercase().startsWith("img-") } ?: "img-${projectName.value}-$time"
                SnapshotDialog.showBitmap(bitmap, initialName = initialName, editorModel.cropHandler.maskViewModel.getParams())
                logger.debug("completed")
            }.invokeOnCompletion {
                bitmap.release()
            }
        }

        override fun onCleared() {
            super.onCleared()
            editorModel.close()
        }

        fun onProjectSelected(project: Project?): MediaSource? {
            if (project == null) {
                localData.currentProjectId = -1
                targetMediaSource.value = null
                editorModel.playerModel.setSource(null)
                editorModel.cropHandler.maskViewModel.setParams(MaskCoreParams.IDENTITY)
                return null
            }
            val fileUri = project.editingUri.toUri()
            val orgSource = targetMediaSource.value
            if (orgSource?.file?.safeUri == fileUri) return orgSource
            val source = MediaSource.fromFile(fileUri.toAndroidFile(getApplication()), project.type).apply {
                if (!isPhoto) {
                    chapterList.deserialize(project.serializedChapters)
                }
            }
            localData.currentProjectId = project.id
            targetMediaSource.value = source
            editorModel.playerModel.setSource(source)
//            requestShowPanel.value = false
            if (!project.serializedCropParams.isNullOrBlank()) {
                editorModel.cropHandler.maskViewModel.setParams(MaskCoreParams.fromJson(project.serializedCropParams))
            } else {
                editorModel.cropHandler.maskViewModel.setParams(MaskCoreParams.IDENTITY)
            }
            // 写真の解像度は、読み込みが終わったら適用される（0 は変更なし）
            editorModel.cropHandler.resolutionInt = project.resolution
            return source
        }

        suspend fun saveCurrentProject():Project? {
            logger.debug("saving")
            return logger.chronos {
                val project = projectListViewModel.currentProject.value ?: return@chronos null
                val source = targetMediaSource.value ?: return@chronos null
                withContext(Dispatchers.IO) {
                    logger.debug("saving")
                    projectDb.updateProjectVariables(
                        project,
                        projectName.value,
                        source.chapterList.serialize(),
                        editorModel.cropHandler.maskViewModel.getParams().serialize(),
                        editorModel.cropHandler.resolutionInt
                    ).also { newProject ->
                        projectListViewModel.replaceProject(newProject)
                    }
                }
            }
        }

        fun storeToLocalData() {
            logger.debug("saving")
            val proj = projectListViewModel.currentProject.value
            if (proj!=null) {
                localData.apply {
                    currentProjectId = proj.id
                    val source = targetMediaSource.value
                    if (source != null && !source.isPhoto) {
                        playPosition = editorModel.playerModel.currentPosition
                        isPlaying = editorModel.playerModel.isPlaying.value
                    } else {
                        playPosition = 0
                        isPlaying = false
                    }
                }
            }
        }

        suspend fun restoreFromLocalData() {
            val id = localData.currentProjectId
            val proj = projectListViewModel.restoreSelection(id)
            val source = onProjectSelected(proj) ?: return
            if (source.isPhoto) return
            editorModel.playerModel.seekTo(localData.playPosition)
            if (localData.isPlaying) {
                editorModel.playerModel.play()
            }
        }

        private var observingProject = false
        /** カレントプロジェクトが切り替わったら、プレーヤーのソースも切り替える */
        fun observeCurrentProject() {
            if (observingProject) return
            observingProject = true
            viewModelScope.launch {
                projectListViewModel.currentProject.collect { onProjectSelected(it) }
            }
        }

        /** ダイアログが閉じた時点の Activity への要求（ダイアログの表示中に、Activity が作り直されることがあるため） */
        val finishRequested = MutableStateFlow(false)
        val themeRevision = MutableStateFlow(0)
    }

    private val viewModel by viewModels<MainViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        UtLogConfig.logLevel = Log.VERBOSE
        UtLib.initialize(application)
        UtComposeTaskManager.application = application
        Settings.applyTheme(this)

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON  // スリープしない
        )
        val version = "${if (BuildConfig.DEBUG) "D." else "v"}${PackageUtil.getVersion(this)}"
        setContent {
            AppTheme {
                UtComposeDialogHost {
                    // ダイアログの表示中は、ダイアログの戻るキー処理が優先される
                    BackHandler { onBackKey() }
                    MainScreen(viewModel, version, onTitleClick = {
                        ColorVariationDialog.show(Settings) { viewModel.themeRevision.value++ }
                    })
                }
            }
        }

        lifecycleScope.launch {
            viewModel.finishRequested.collect { if (it) finish() }
        }
        lifecycleScope.launch {
            // テーマが変更されたら反映する（変更がなければ何も起きない）
            viewModel.themeRevision.collect {
                Settings.themeDelegate.applyTheme(this@MainActivity, Settings.themeData, Settings.contrastLevel, Settings.dayNightMode, ThemeDelegate.ApplyMode.RECREATE)
            }
        }
        viewModel.editorModel.saveFileHandler.listener.addOnSavedListener(this, ::onSaved)
        viewModel.editorModel.splitHandler.listener.addOnSavedListener(this, ::onSplit)

        // Activity が作り直されたときは、前の Activity が始めた処理が終わってから実行する
        UtComposeTask.launch("MainActivity.start", allowSequential = true) {
            requestPermissions {
                addIf(Build.VERSION.SDK_INT < Build.VERSION_CODES.Q, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
            viewModel.restoreFromLocalData()
            viewModel.observeCurrentProject()
            acceptIncomingData()
        }
    }

    private fun onBackKey() {
        val viewModel = this.viewModel
        if (viewModel.editorModel.cropHandler.cancelMode()) return
        UtComposeTask.launch("MainActivity.exit") {
            if (showYesNoMessageBox("Exit", "Are you sure to exit?")) {
                viewModel.saveCurrentProject()
                viewModel.finishRequested.value = true
            }
        }
    }

    private fun onSaved(result: ISaveResult) {
        if (result.succeeded) {
            UtComposeTask.launch("save.succeeded") {
                val target = result.outputFile as? AndroidFile
                val name = target?.getFileName() ?: "unknown"
                var message = "Saved in $name"
                if (result is VideoSaveResult) {
                    val uri = target?.safeUri
                    val outLen = result.convertResult.report?.output?.size ?: 0L
                    val inLen = result.convertResult.report?.input?.size ?: 0L
                    if (outLen > 0L && inLen > 0L) {
                        message += "  (${formatSize(inLen)} -> ${formatSize(outLen)})"
                    }
                    DetailMessageDialog.showMessage("Completed", message, result.convertResult.report?.toString(), uri?.toString(), null)
                } else {
                    showConfirmMessageBox("Completed", message)
                }
            }
        } else if (result.failed) {
            UtComposeTask.launch("save.error") {
                showConfirmMessageBox("Save Error", result.errorMessage ?: result.error?.message ?: "Unknown Error")
            }
        }
    }

    private fun onSplit(result: IMultiSplitResult) {
        val message = SplitResultMessage.of(result) ?: return
        UtComposeTask.launch("split.completed") {
            showConfirmMessageBox(message.title, message.message)
        }
    }

    /** 外部アプリから「共有」で渡された動画・画像を、プロジェクトとして読み込む */
    private suspend fun acceptIncomingData() {
        if (intent?.action != Intent.ACTION_SEND) return
        // 「最近使ったアプリ」から起動し直したときは、前回の Intent がそのまま渡される
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        // intentからUriを取り出す。
        val uri = if (intent.type?.startsWith("image/") == true || intent.type?.startsWith("video/") == true) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(Intent.EXTRA_STREAM)
            }
        } else null
        if (uri == null || uri == viewModel.handledIncomingUri) return

        val result = viewModel.projectListViewModel.addProjectWithMediaUri(uri)
        viewModel.handledIncomingUri = uri
        if (result is AddProjectResult.Failed) {
            UtComposeTask.launch("open-in.error") {
                showConfirmMessageBox("Error", result.message)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        viewModel.storeToLocalData()
        CoroutineScope(Dispatchers.IO).launch {
            viewModel.saveCurrentProject()
        }
    }
}
