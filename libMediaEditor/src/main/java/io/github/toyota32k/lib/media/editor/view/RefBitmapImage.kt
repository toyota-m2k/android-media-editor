package io.github.toyota32k.lib.media.editor.view

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import io.github.toyota32k.utils.android.RefBitmap
import io.github.toyota32k.utils.android.RefBitmapHolder

/**
 * RefBitmap を表示する。
 * 表示している間は参照を保持するので、提供元（RefBitmapFlow など）が別の画像に切り替えて参照を手放しても、
 * 表示中の画像が recycle されることはない。
 */
@Composable
fun RefBitmapImage(
    refBitmap: RefBitmap?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Fit,
) {
    val bitmap = refBitmap?.bitmapOrNull ?: return
    // DisposableEffect は描画より前に実行される
    DisposableEffect(refBitmap) {
        val holder = RefBitmapHolder(refBitmap)
        onDispose { holder.dispose() }
    }
    Image(
        bitmap = remember(bitmap) { bitmap.asImageBitmap() },
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier,
    )
}
