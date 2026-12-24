package io.github.toyota32k.media.editor.view

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.createDocument
import io.github.toyota32k.compose.dialog.openDocument
import io.github.toyota32k.compose.dialog.showConfirmMessageBox
import io.github.toyota32k.compose.dialog.showYesNoMessageBox
import io.github.toyota32k.lib.media.editor.dialog.NameDialog
import io.github.toyota32k.lib.media.editor.handler.FileUtil
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.media.editor.MainActivity.MediaSource.Companion.getType
import io.github.toyota32k.media.editor.R
import io.github.toyota32k.media.editor.compose.awaitTaskCatching
import io.github.toyota32k.media.editor.dialog.DetailMessageDialog
import io.github.toyota32k.media.editor.project.AddProjectResult
import io.github.toyota32k.media.editor.project.Project
import io.github.toyota32k.media.editor.project.ProjectDB
import io.github.toyota32k.media.lib.io.toAndroidFile
import io.github.toyota32k.media.lib.processor.Analyzer
import io.github.toyota32k.utils.android.toUtFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import io.github.toyota32k.lib.media.editor.R as EditorR

class ProjectListViewModel(val projectDb: ProjectDB, val application: Application, val saveCurrentProject: suspend () -> Project?) {
    companion object {
        val logger = UtLog("ProjView")
    }

    private val mCurrentProject = MutableStateFlow<Project?>(null)
    val currentProject: StateFlow<Project?> = mCurrentProject.asStateFlow()
    private val mProjectList = MutableStateFlow<List<Project>>(emptyList())
    val projectList: StateFlow<List<Project>> = mProjectList.asStateFlow()
    val currentProjectName = MutableStateFlow("")

    suspend fun restoreSelection(projectId: Int): Project? {
        mProjectList.value = withContext(Dispatchers.IO) { projectDb.getProjectList() }
        val proj = withContext(Dispatchers.IO) { projectDb.getProject(projectId) }
        // 切り替わる前の（未選択の）状態が、currentProject の監視側に見えないよう、切り替えが終わるまで待つ
        setCurrentProject(proj)?.join()
        return proj
    }

    /** 更新されたプロジェクトを、一覧とカレントプロジェクトに反映する */
    fun replaceProject(project: Project) {
        mProjectList.update { list -> list.map { if (it.id == project.id) project else it } }
        mCurrentProject.update { if (it?.id == project.id) project else it }
    }

    /** プロジェクト追加 */
    fun addProject() {
        UtComposeTask.launch("addProject") {
            val uri = openDocument("video/*", "image/*") ?: return@launch
            val result = addProjectWithMediaUri(uri)
            if (result is AddProjectResult.Failed) {
                showConfirmMessageBox("Error", result.message)
            }
        }
    }

    suspend fun addProjectWithMediaUri(uri: Uri): AddProjectResult {
        return try {
            addProjectCore(uri)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            logger.error(e)
            AddProjectResult.Failed(e)
        }
    }

    private suspend fun addProjectCore(uri: Uri): AddProjectResult {
        saveCurrentProject()
        val project = withContext(Dispatchers.IO) {
            projectDb.getProject(uri)
        }
        if (project != null) {
            // 既存プロジェクト
            setCurrentProject(project)
        } else {
            val file = uri.toAndroidFile(application)
            val name = FileUtil.getBaseName(file).takeIf { !it.isNullOrBlank() } ?: "noname"
            val projectName = NameDialog.show(name, "New Project", "Project Name") ?: return AddProjectResult.Cancelled
            val newProject = withContext(Dispatchers.IO) {
                projectDb.registerProject(
                    projectName,
                    uri,
                    file.getType() ?: "mp4",
                    null, null, 0
                )
            } ?: return AddProjectResult.Failed()
            mProjectList.update { it + newProject }
            setCurrentProject(newProject)
        }
        return AddProjectResult.Succeeded
    }

    /** プロジェクトのプロパティ表示 */
    fun showProjectInfo() {
        val project = currentProject.value ?: return
        val name = project.name
        val message = if (project.copied) {
            "${project.sourceUri}\n${project.copiedUri}"
        } else {
            project.sourceUri
        }
        val file = project.editingUri.toUri().toAndroidFile(application)
        UtComposeTask.launch("commandShowProjectInfo") {
            if (project.type == "mp4") {
                DetailMessageDialog.showMessage(name, message, null, null) {
                    withContext(Dispatchers.IO) { Analyzer.analyze(file).toString() }
                }
            } else {
                DetailMessageDialog.showNoDetailMessage(name, message, null, null)
            }
        }
    }

    /** カレントプロジェクトの名前（currentProjectName）を保存する */
    fun saveProjectName() {
        CoroutineScope(Dispatchers.IO).launch {
            mutex.withLock {
                val oldProject = currentProject.value ?: return@withLock
                val project = oldProject.modified(name = currentProjectName.value) ?: return@withLock // not modified
                projectDb.updateProject(project)
                replaceProject(project)
            }
        }
    }

    /**
     * リストビューからプロジェクトが選択された時の処理
     * カレントを保存してからプロジェクトを切り替える
     */
    private val mutex = Mutex()
    fun setCurrentProject(project: Project?): Job? {
        if (project?.id == currentProject.value?.id) return null
        return CoroutineScope(Dispatchers.IO).launch {
            mutex.withLock {
                saveCurrentProject()
                mCurrentProject.value = project
                currentProjectName.value = project?.name ?: ""
            }
        }
    }

    /**
     * プロジェクトを削除する。カレントプロジェクトを削除したら、一覧で同じ位置に来たプロジェクトを選択する。
     */
    fun deleteProject(item: Project) {
        val index = projectList.value.indexOfFirst { it.id == item.id }
        if (index < 0) return // 削除済み
        logger.debug("deleting $item")
        mProjectList.update { list -> list.filter { it.id != item.id } }
        val isCurrent = item.id == currentProject.value?.id

        CoroutineScope(Dispatchers.IO).launch {
            mutex.withLock {
                if (isCurrent) {
                    val list = projectList.value
                    // 実際に切り替わるのは、この mutex を抜けた後
                    setCurrentProject(list.getOrNull(index.coerceAtMost(list.size - 1)))
                }
                val copiedUri = item.copiedUri
                if (copiedUri != null && projectDb.isDirty(item)) {
                    // アプリのデータストレージ内で編集されたファイルがあれば、データが失われる前に、保存するチャンスを与える
                    awaitTaskCatching("confirmSave", Unit) {
                        if (showYesNoMessageBox("Deleting Project", "Editing file is unsaved. Do you want to save it before deleting?")) {
                            val mimeType = when (item.type) {
                                "mp4" -> "video/mp4"
                                "png" -> "image/png"
                                "jpeg", "jpg" -> "image/jpeg"
                                "gif" -> "image/gif"
                                else -> "*/*"
                            }
                            val outUri = createDocument(item.name, mimeType)
                            if (outUri != null) {
                                withContext(Dispatchers.IO) {
                                    outUri.toUtFile().copyFrom(copiedUri.toUri().toUtFile())
                                }
                                logger.debug("Saved unsaved edits to $outUri")
                            }
                        }
                    }
                }
                projectDb.unregisterProject(item)
                logger.debug("deleted $item")
            }
        }
    }
}

/**
 * プロジェクトの一覧と、カレントプロジェクトの名前の編集欄
 */
@Composable
fun ProjectListView(viewModel: ProjectListViewModel, modifier: Modifier = Modifier) {
    val projects by viewModel.projectList.collectAsStateWithLifecycle()
    val currentProject by viewModel.currentProject.collectAsStateWithLifecycle()
    val name by viewModel.currentProjectName.collectAsStateWithLifecycle()

    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.project_label), fontSize = 18.sp)
                if (currentProject != null) {
                    IconButton(onClick = viewModel::showProjectInfo, modifier = Modifier.padding(start = 10.dp).size(32.dp)) {
                        Icon(
                            painterResource(EditorR.drawable.ic_information),
                            stringResource(R.string.project_info),
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
            TextField(
                value = name,
                onValueChange = { viewModel.currentProjectName.value = it },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    viewModel.saveProjectName()
                    defaultKeyboardAction(ImeAction.Done)
                }),
                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
            )
            ProjectList(
                projects,
                currentProject,
                onSelect = { viewModel.setCurrentProject(it) },
                onDelete = viewModel::deleteProject,
                modifier = Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surface),
            )
        }
        FilledIconButton(
            onClick = viewModel::addProject,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(MaterialTheme.colorScheme.tertiary, MaterialTheme.colorScheme.onTertiary),
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).size(48.dp),
        ) {
            Icon(painterResource(EditorR.drawable.ic_plus), stringResource(R.string.add_project), Modifier.size(40.dp))
        }
    }
}
