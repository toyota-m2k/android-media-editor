package io.github.toyota32k.media.editor.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.lib.themes.ContrastLevel
import io.github.toyota32k.lib.themes.IThemeSettings
import io.github.toyota32k.lib.themes.NightMode
import io.github.toyota32k.lib.themes.R as ThemesR
import io.github.toyota32k.media.editor.compose.DropdownField
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * テーマ（配色・コントラスト・Day & Night）を選択するダイアログ
 * （android-themes の ColorVariationDialog の Compose 版）
 */
class ColorVariationDialog(private val viewModel: ColorVariationViewModel) : UtComposeDialog() {
    class ColorVariationViewModel : ViewModel() {
        lateinit var settings: IThemeSettings
            private set
        val dayNightMode = MutableStateFlow(NightMode.System)
        val contrastLevel = MutableStateFlow(ContrastLevel.System)
        val themeData by lazy { MutableStateFlow(settings.themeData) }

        fun initialize(settings: IThemeSettings) = apply {
            this.settings = settings
            dayNightMode.value = settings.dayNightMode
            contrastLevel.value = settings.contrastLevel
        }

        fun save() {
            settings.update(themeData.value, contrastLevel.value, dayNightMode.value)
        }
    }

    init {
        title = "Color Variation"
        heightOption = HeightOption.COMPACT
        widthOption = WidthOption.LIMIT(400)
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.OK
        gravityOption = GravityOption.RIGHT_TOP
        draggable = true
    }

    @Composable
    override fun Content() {
        val dayNightMode by viewModel.dayNightMode.collectAsState()
        val contrastLevel by viewModel.contrastLevel.collectAsState()
        val themeData by viewModel.themeData.collectAsState()
        Column {
            DropdownField(stringResource(ThemesR.string.day_night_hint), NightMode.entries, dayNightMode, { viewModel.dayNightMode.value = it }, Modifier.fillMaxWidth()) { it.name }
            DropdownField(stringResource(ThemesR.string.color_contrast_hint), ContrastLevel.entries, contrastLevel, { viewModel.contrastLevel.value = it }, Modifier.fillMaxWidth()) { it.name }
            DropdownField(stringResource(ThemesR.string.theme_hint), viewModel.settings.colorVariationList.themes, themeData, { viewModel.themeData.value = it }, Modifier.fillMaxWidth()) { it.label }
        }
    }

    companion object {
        /**
         * @param onChanged OK で閉じて、設定を保存した後に呼ばれる。
         */
        fun show(settings: IThemeSettings, onChanged: () -> Unit) {
            UtComposeTask.launch(ColorVariationDialog::class.java.name) {
                val vm = createViewModel<ColorVariationViewModel>().initialize(settings)
                if (showDialog(ColorVariationDialog(vm)).status.ok) {
                    vm.save()
                    onChanged()
                }
            }
        }
    }
}
