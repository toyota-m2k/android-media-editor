package io.github.toyota32k.media.editor.providers

import io.github.toyota32k.lib.media.editor.handler.split.ExportToDirectoryFileSelector
import io.github.toyota32k.lib.media.editor.handler.split.OneByOneExportFileSelector
import io.github.toyota32k.media.lib.types.RangeMs
import kotlinx.coroutines.flow.StateFlow
import java.text.DateFormat

open class CustomOneByOneExportFileSelector(val projectName: StateFlow<String>, prefix:String="mov-", dateFormat: DateFormat?=null): OneByOneExportFileSelector(prefix, dateFormat) {
    override suspend fun initialize(trimmedRangeMsList: List<RangeMs>): Boolean {
        // 前回の分割で入力された名前を引き継がない
        presetBaseName = null
        return super.initialize(trimmedRangeMsList)
    }
    /** 入力された名前。なければプロジェクト名 */
    override fun getBaseName(): String {
        return presetBaseName?.takeIf { it.isNotBlank() } ?: projectName.value.takeIf { it.isNotBlank() } ?: super.getBaseName()
    }
}
class CustomExportToDirectoryFileSelector(val projectName: StateFlow<String>, prefix: String="mov-", dateFormat: DateFormat?=null) : ExportToDirectoryFileSelector(prefix, dateFormat) {
    override suspend fun initialize(trimmedRangeMsList: List<RangeMs>): Boolean {
        // 前回の分割で入力された名前を引き継がない
        presetBaseName = null
        return super.initialize(trimmedRangeMsList)
    }
    /** 入力された名前。なければプロジェクト名 */
    override fun getBaseName(): String {
        return presetBaseName?.takeIf { it.isNotBlank() } ?: projectName.value.takeIf { it.isNotBlank() } ?: super.getBaseName()
    }
}
