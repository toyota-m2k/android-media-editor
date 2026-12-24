package io.github.toyota32k.media.editor.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.media.editor.R
import io.github.toyota32k.media.editor.compose.LabeledCheckbox
import io.github.toyota32k.media.editor.compose.LabeledRadioButton
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * スナップショットの使いみち（壁紙に設定、またはファイルに保存）を選ぶダイアログ
 */
class WallpaperDialog(private val viewModel: WallpaperViewModel) : UtComposeDialog() {
    class WallpaperViewModel : ViewModel() {
        enum class Target { WALLPAPER, FILE }
        enum class FileStore { SAVE_FILE, SAVE_IN_ALBUM }

        val target = MutableStateFlow(Target.WALLPAPER)
        val fileStore = MutableStateFlow(FileStore.SAVE_FILE)
        val displayName = MutableStateFlow("")
        val lockScreen = MutableStateFlow(false)
        val homeScreen = MutableStateFlow(false)
        val useCropHint = MutableStateFlow(false)
    }

    init {
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        title = "Wallpaper"
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.COMPACT
        heightOption = HeightOption.COMPACT
    }

    @Composable
    override fun Content() {
        val target by viewModel.target.collectAsState()
        val fileStore by viewModel.fileStore.collectAsState()
        val displayName by viewModel.displayName.collectAsState()
        val lockScreen by viewModel.lockScreen.collectAsState()
        val homeScreen by viewModel.homeScreen.collectAsState()

        val isReady = when (target) {
            WallpaperViewModel.Target.WALLPAPER -> lockScreen || homeScreen
            WallpaperViewModel.Target.FILE -> fileStore == WallpaperViewModel.FileStore.SAVE_FILE || displayName.isNotBlank()
        }
        SideEffect { rightButtonEnabled = isReady }

        Column(Modifier.padding(horizontal = 40.dp, vertical = 20.dp).width(240.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 15.dp)) {
                val items = listOf(
                    WallpaperViewModel.Target.WALLPAPER to R.string.wallpaper,
                    WallpaperViewModel.Target.FILE to R.string.file,
                )
                items.forEachIndexed { index, (value, label) ->
                    SegmentedButton(
                        selected = target == value,
                        onClick = { viewModel.target.value = value },
                        shape = SegmentedButtonDefaults.itemShape(index, items.size),
                        icon = {},
                    ) {
                        Text(stringResource(label), maxLines = 1)
                    }
                }
            }
            when (target) {
                WallpaperViewModel.Target.FILE -> {
                    LabeledRadioButton(
                        stringResource(R.string.save_as_file),
                        fileStore == WallpaperViewModel.FileStore.SAVE_FILE,
                        { viewModel.fileStore.value = WallpaperViewModel.FileStore.SAVE_FILE },
                    )
                    LabeledRadioButton(
                        stringResource(R.string.save_to_album),
                        fileStore == WallpaperViewModel.FileStore.SAVE_IN_ALBUM,
                        { viewModel.fileStore.value = WallpaperViewModel.FileStore.SAVE_IN_ALBUM },
                    )
                    TextField(
                        value = displayName,
                        onValueChange = { viewModel.displayName.value = it },
                        placeholder = { Text(stringResource(R.string.file_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(start = 30.dp),
                    )
                }
                WallpaperViewModel.Target.WALLPAPER -> {
                    val useCropHint by viewModel.useCropHint.collectAsState()
                    LabeledCheckbox(stringResource(R.string.wallpaper_lock_screen), lockScreen, { viewModel.lockScreen.value = it })
                    LabeledCheckbox(stringResource(R.string.wallpaper_home_screen), homeScreen, { viewModel.homeScreen.value = it })
                    Row(
                        Modifier
                            .toggleable(useCropHint, role = Role.Switch) { viewModel.useCropHint.value = it }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.set_clop_hint), Modifier.padding(end = 16.dp))
                        Switch(useCropHint, onCheckedChange = null)
                    }
                }
            }
        }
    }
}
