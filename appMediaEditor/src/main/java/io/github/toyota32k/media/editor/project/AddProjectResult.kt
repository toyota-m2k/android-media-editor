package io.github.toyota32k.media.editor.project

/**
 * プロジェクトの追加の結果
 */
sealed interface AddProjectResult {
    /** 追加した、または登録済みのプロジェクトを選択した */
    data object Succeeded : AddProjectResult
    /** 名前の入力をキャンセルした */
    data object Cancelled : AddProjectResult
    /** 追加できなかった */
    data class Failed(val error: Throwable? = null) : AddProjectResult {
        val message: String
            get() = listOfNotNull("Cannot create project.", error?.message?.takeIf { it.isNotBlank() }).joinToString("\n")
    }
}
