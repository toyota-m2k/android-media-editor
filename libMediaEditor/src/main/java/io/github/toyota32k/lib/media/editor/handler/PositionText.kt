package io.github.toyota32k.lib.media.editor.handler

import io.github.toyota32k.utils.TimeSpan

/**
 * 動画内の位置を、ファイル名に使える文字列（時.分.秒、または 分.秒）にする。先頭（0以下）なら空文字列。
 */
fun positionTextForFileName(positionMs: Long): String {
    if (positionMs <= 0) return ""
    return TimeSpan(positionMs).run { if (hours > 0) "$hours.$minutes.$seconds" else "$minutes.$seconds" }
}
