package io.github.toyota32k.media.editor.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.toyota32k.lib.media.editor.view.EditorPlayerView
import io.github.toyota32k.lib.media.editor.view.rememberEditorZoomState
import io.github.toyota32k.lib.player.compose.PlayerSliderDefaults
import io.github.toyota32k.media.editor.MainActivity
import io.github.toyota32k.media.editor.R
import io.github.toyota32k.utils.gesture.Direction

private val PROJECT_PANEL_WIDTH = 300.dp
private const val ANIMATION_DURATION = 200

/**
 * メイン画面
 *
 * 動画・画像の編集画面の上に、プロジェクトのパネルを左から出し入れする。
 *
 * @param version 表示するバージョン
 * @param onTitleClick パネルのタイトルをタップした
 */
@Composable
fun MainScreen(viewModel: MainActivity.MainViewModel, version: String, onTitleClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val panelOpened by viewModel.projectPanelOpened.collectAsStateWithLifecycle()
    val cropping by viewModel.editorModel.cropHandler.isCroppingNow.collectAsStateWithLifecycle(false)
    val isPlaying by viewModel.editorModel.playerModel.isPlaying.collectAsStateWithLifecycle()
    var showPlayerPanels by rememberSaveable { mutableStateOf(true) }
    val zoomState = rememberEditorZoomState()

    // 再生が始まったら、プロジェクトパネルを閉じる
    LaunchedEffect(isPlaying) {
        if (isPlaying) viewModel.projectPanelOpened.value = false
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))
            .clipToBounds()
    ) {
        // メニューボタンと重ならないようにする
        val editorPanelWidth = (maxWidth - 40.dp - 10.dp).coerceAtLeast(50.dp)
        EditorPlayerView(
            viewModel.editorModel,
            Modifier.fillMaxSize(),
            zoomState = zoomState,
            showPanels = showPlayerPanels,
            playerBackground = colors.surfaceBright,
            editorPanelModifier = Modifier.width(editorPanelWidth),
            controlPanelPadding = PaddingValues(start = 15.dp, end = 15.dp, bottom = 10.dp),
            sliderColors = PlayerSliderDefaults.colors(railLeft = colors.tertiary, railRight = colors.secondary),
            onTap = {
                if (viewModel.targetMediaSource.value?.isPhoto == true) {
                    // 静止画のときは、プロジェクトパネルを閉じる
                    viewModel.projectPanelOpened.value = false
                } else {
                    // 動画の時は、再生をトグルする。再生が始まれば、自動的にプロジェクトパネルは閉じる
                    viewModel.editorModel.playerModel.togglePlay()
                }
            },
            onDoubleTap = { zoomState.reset() },
            onFlickHorizontal = { viewModel.projectPanelOpened.value = it == Direction.End },
            onFlickVertical = { showPlayerPanels = !showPlayerPanels },
        )
        if (!cropping) {
            AnimatedVisibility(
                panelOpened,
                enter = slideInHorizontally(tween(ANIMATION_DURATION)) { -it },
                exit = slideOutHorizontally(tween(ANIMATION_DURATION)) { -it },
            ) {
                ProjectPanel(viewModel.projectListViewModel, version, onTitleClick)
            }
        }
        MenuButton { viewModel.projectPanelOpened.value = !viewModel.projectPanelOpened.value }
    }
}

@Composable
private fun MenuButton(onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        shape = RoundedCornerShape(3.dp),
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).size(40.dp),
    ) {
        Icon(painterResource(R.drawable.ic_menu), "Open Button Pane")
    }
}

@Composable
private fun ProjectPanel(viewModel: ProjectListViewModel, version: String, onTitleClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.width(PROJECT_PANEL_WIDTH).fillMaxHeight(),
        color = colors.secondaryContainer,
        contentColor = colors.onSurface,
    ) {
        Column {
            Box(Modifier.fillMaxWidth().height(44.dp).background(colors.primary).clickable(onClick = onTitleClick).padding(horizontal = 10.dp)) {
                Text(
                    stringResource(R.string.app_name),
                    Modifier.align(Alignment.Center),
                    color = colors.onPrimary,
                    // タイトルバーの高さに収まるよう、文字サイズの設定によらず一定の大きさにする
                    fontSize = with(LocalDensity.current) { 20.dp.toSp() },
                    fontWeight = FontWeight.Bold,
                )
                Text(version, Modifier.align(Alignment.CenterEnd), color = colors.onPrimaryFixedVariant, fontSize = 12.sp)
            }
            ProjectListView(viewModel, Modifier.fillMaxWidth().weight(1f))
        }
    }
}
