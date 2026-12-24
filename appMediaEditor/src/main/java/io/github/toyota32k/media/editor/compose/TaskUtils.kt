package io.github.toyota32k.media.editor.compose

import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.lib.media.editor.model.AmeGlobal
import kotlinx.coroutines.CancellationException

/**
 * タスクを実行して結果を返す。例外が発生したら、ログに出して defaultValue を返す。
 * （android-dialog の UtImmortalTask.awaitTaskResultCatching に相当）
 */
suspend fun <T> awaitTaskCatching(name: String, defaultValue: T, block: suspend UtComposeTask.() -> T): T {
    return try {
        UtComposeTask.awaitResult(name, block = block)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        AmeGlobal.logger.error(e)
        defaultValue
    }
}
