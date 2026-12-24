package io.github.toyota32k.lib.media.editor.model

/**
 * 写真の解像度（長辺の長さ）を、写真ごとに覚えておくクラス
 *
 * 写真の読み込みは非同期で、読み込むたびに解像度は元に戻る。
 * そのため、読み込みが終わる前に指定された解像度や、読み直す（画面回転など）前の解像度を保持し、読み込み後に適用する。
 * 解像度 0 は「変更なし」を表す。
 */
internal class ResolutionKeeper {
    private var source: Any? = null
    private var resolution: Int = 0
    private var loaded = false

    /** 写真 [source] の解像度を指定する */
    @Synchronized
    fun request(source: Any?, resolution: Int) {
        if (this.source !== source) loaded = false
        this.source = source
        this.resolution = resolution
    }

    /** 写真 [source] の画像が読み込まれた。適用すべき解像度を返す */
    @Synchronized
    fun onLoaded(source: Any?): Int {
        if (this.source !== source) resolution = 0
        this.source = source
        loaded = true
        return resolution
    }

    /**
     * 画像が差し替えられる、または取り除かれる直前の解像度 [actual] を記録する。
     */
    @Synchronized
    fun onUnloading(actual: Int) {
        if (loaded) resolution = actual
        loaded = false
    }

    /** 写真 [source] の画像が読み込み済みか */
    @Synchronized
    fun isLoaded(source: Any?): Boolean = loaded && this.source === source

    /**
     * 写真 [source] の解像度
     * @param actual 読み込み済みの画像の、いまの解像度
     */
    @Synchronized
    fun get(source: Any?, actual: Int): Int = when {
        this.source !== source -> 0
        loaded -> actual
        else -> resolution
    }
}
