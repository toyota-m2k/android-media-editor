package io.github.toyota32k.media.editor.dialog

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtGuardColor
import io.github.toyota32k.media.editor.compose.awaitTaskCatching
import io.github.toyota32k.media.editor.project.Project
import io.github.toyota32k.media.editor.project.ProjectDB
import io.github.toyota32k.media.editor.view.ProjectList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * プロジェクトの選択・削除を行うダイアログ
 */
class ProjectManagerDialog(private val viewModel: ProjectManagerViewModel) : UtComposeDialog() {
    data class ProjectSelection(val selectedProject: Project?, val removeCurrentProject: Boolean)

    class ProjectManagerViewModel : ViewModel() {
        private lateinit var projectDb: ProjectDB
        private var currentProject: Project? = null
        val projectList = MutableStateFlow<List<Project>>(emptyList())
        val selected = MutableStateFlow<Project?>(null)
        /** 削除されたプロジェクト。実際の削除は、complete() で実行する。 */
        private val toBeDeleted = mutableListOf<Project>()
        /** New ボタンで閉じるときは true */
        var createNew = false
        var result: ProjectSelection? = null
            private set

        fun initWithDB(projectDb: ProjectDB, currentProject: Project?, list: List<Project>) = apply {
            this.projectDb = projectDb
            this.currentProject = currentProject
            this.selected.value = currentProject
            this.projectList.value = list
        }

        fun deleteItem(item: Project) {
            if (item in toBeDeleted) return
            projectList.update { list -> list.filter { it.id != item.id } }
            toBeDeleted.add(item)
            if (item == selected.value) {
                selected.value = null
            }
        }

        suspend fun complete() {
            // カレントプロジェクトは、ここでは削除せず、呼び出し元に通知する
            val deleteCurrent = toBeDeleted.any { it == currentProject }
            withContext(Dispatchers.IO) {
                toBeDeleted.filter { it != currentProject }.forEach { projectDb.unregisterProject(it) }
            }
            toBeDeleted.clear()
            result = ProjectSelection(if (createNew) null else selected.value, deleteCurrent)
        }
    }

    init {
        title = "Projects"
        heightOption = HeightOption.COMPACT
        widthOption = WidthOption.LIMIT(500)
        rightButtonType = ButtonType.CANCEL
        optionButtonType = ButtonType.custom("New", positive = true)
        cancellable = false
    }

    override fun onOptionButtonTapped() {
        viewModel.createNew = true
        onPositive()
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        viewModel.complete()
        return true
    }

    @Composable
    override fun Content() {
        val projects by viewModel.projectList.collectAsState()
        val selected by viewModel.selected.collectAsState()
        ProjectList(
            projects,
            selected,
            onSelect = {
                viewModel.selected.value = it
                onPositive()
            },
            onDelete = {
                viewModel.deleteItem(it)
                if (viewModel.projectList.value.isEmpty()) {
                    // すべて削除された
                    onPositive()
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
            showCopied = false,
        )
    }

    companion object {
        suspend fun show(projectDb: ProjectDB, currentTargetUri: String?, onEditing: Boolean): ProjectSelection? {
            return awaitTaskCatching(ProjectManagerDialog::class.java.name, null) {
                val (currentProject, list) = withContext(Dispatchers.IO) {
                    Pair(currentTargetUri?.let { projectDb.getProject(it.toUri()) }, projectDb.getProjectList())
                }
                if (list.isEmpty()) {
                    ProjectSelection(null, false)
                } else {
                    val vm = createViewModel<ProjectManagerViewModel>().initWithDB(projectDb, currentProject, list)
                    val dialog = ProjectManagerDialog(vm).apply {
                        if (!onEditing) guardColor = UtGuardColor.TRANSPARENT
                    }
                    if (showDialog(dialog).status.ok) vm.result else null
                }
            }
        }
    }
}
