package io.github.toyota32k.media.editor

import io.github.toyota32k.lib.media.editor.model.IMultiSplitResult

/**
 * 分割の結果を表示するメッセージ
 */
data class SplitResultMessage(val title: String, val message: String) {
    companion object {
        /** @return 何も保存せずにキャンセルしたときは null（表示しない） */
        fun of(result: IMultiSplitResult): SplitResultMessage? {
            return of(
                saved = result.results.count { it.succeeded },
                total = result.results.size,
                cancelled = result.cancelled,
                error = result.errorMessage ?: result.exception?.message,
            )
        }

        internal fun of(saved: Int, total: Int, cancelled: Boolean, error: String?): SplitResultMessage? {
            val savedText = "$saved of $total files saved."
            return when {
                total > 0 && saved == total -> SplitResultMessage("Completed", if (saved == 1) "1 file saved." else "$saved files saved.")
                cancelled -> if (saved > 0) SplitResultMessage("Cancelled", savedText) else null
                else -> SplitResultMessage("Split Error", listOfNotNull(error ?: "Unknown Error", savedText.takeIf { saved > 0 }).joinToString("\n"))
            }
        }
    }
}
