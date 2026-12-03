package com.haleydu.cimoc.shared.model

data class ComicItem(
    val id: Long? = null,
    val source: Int,
    val cid: String,
    val title: String,
    val cover: String = "",
    val author: String? = null,
    val intro: String? = null,
    val update: String? = null,
    val last: String? = null,
    val chapter: String? = null,
    val url: String? = null,
    val favorite: Boolean = false,
    val history: Long? = null,
    val highlight: Boolean = false,
    val local: Boolean = false,
    val finish: Boolean = false,
    val page: Int = 1,
    val genres: List<String> = emptyList()
)

data class ChapterItem(
    val id: Long? = null,
    val sourceComic: Long = 0L,
    val title: String,
    val path: String,
    val count: Int = 0,
    val complete: Boolean = false
)

data class PageImage(
    val id: Long? = null,
    val chapterId: Long? = null,
    val index: Int,
    val urls: List<String>,
    val lazy: Boolean = false
) {
    val displayUrl: String get() = urls.firstOrNull().orEmpty()
}

data class SliderSample(val x: Int, val y: Int, val t: Long)

data class SourceLoginPuzzle(
    val captchaId: String,
    val background: String,
    val piece: String
)

sealed class SourceLoginStep {
    data object SignedIn : SourceLoginStep()
    data class Rejected(val message: String, val refreshPuzzle: Boolean) : SourceLoginStep()
}

data class SourceItem(
    val id: Long? = null,
    val type: Int,
    val title: String,
    val enable: Boolean,
    val invalid: Boolean = false,
    val custom: Boolean = false,
    val web: Boolean = false
)

class SearchStats {
    var failed: Int = 0
}

sealed class LoadResult<out T> {
    data class Ok<T>(val value: T) : LoadResult<T>()
    data class Err(val message: String, val network: Boolean = false) : LoadResult<Nothing>()
}

fun sourceComicKey(source: Int, id: Long?): Long {
    val idPart = id ?: 0L
    return "$source${"000"}$idPart".toLongOrNull() ?: 0L
}

object PrefKeys {
    const val NIGHT = "pref_night"
    const val THEME = "pref_theme"
    const val ICON_STYLE = "pref_icon_style"
    const val READER_MODE = "pref_reader_mode"
    const val READER_VOLUME = "pref_reader_volume_key_controls_page_turning"
    const val READER_PRELOAD = "pref_reader_preload"
    const val READER_AUTO = "pref_reader_auto"
    const val READER_AUTO_INTERVAL = "pref_reader_auto_interval"
    const val READER_WHITE_EDGE = "pref_reader_white_edge"
    const val READER_KEEP_BRIGHT = "pref_reader_keep_on"
    const val READER_HIDE_NAV = "pref_reader_hide_nav"
    const val READER_REVERSE = "pref_reader_paging_reverse"
    const val READER_VERTICAL = "pref_reader_vertical"
    const val READER_COLOR_INVERT = "pref_reader_color_invert"
    const val READER_COLOR_GRAY = "pref_reader_color_gray"
    const val CHAPTER_ASCEND = "pref_chapter_ascend_mode"
    const val READER_BRIGHTNESS = "pref_reader_brightness"
    const val SEARCH_STRICT = "pref_search_strict"
    const val SEARCH_HISTORY = "pref_search_history"
    const val RANK_CACHE = "pref_rank_cache"
}

object ReaderMode {
    const val PAGE = 0
    const val STREAM = 1
}

data class ExploreFilter(
    val attr: Int,
    val title: String,
    val options: List<Pair<String, String>>
)

data class TagItem(
    val id: Long,
    val title: String
)

object TagIds {
    const val ALL = 0L
    const val CONTINUE = -101L
    const val FINISH = -100L
}

data class DownloadTaskItem(
    val id: Long,
    val comicId: Long,
    val title: String,
    val progress: Int = 0,
    val max: Int = 0,
    val state: Int = STATE_WAIT
) {
    companion object {
        const val STATE_FINISH = 0
        const val STATE_PAUSE = 1
        const val STATE_PARSE = 2
        const val STATE_DOING = 3
        const val STATE_WAIT = 4
        const val STATE_ERROR = 5
    }
}

fun chapterStoryDelta(chapters: List<ChapterItem>): Int {
    var up = 0
    var down = 0
    var prev: Int? = null
    for (chapter in chapters) {
        val number = chapterNumber(chapter.title) ?: continue
        val earlier = prev
        if (earlier != null && number != earlier) {
            if (number > earlier) up++ else down++
        }
        prev = number
    }
    return if (down > up) -1 else 1
}

fun unreadChapters(chapters: List<ChapterItem>, lastPath: String?): List<ChapterItem> {
    fun eligible(chapter: ChapterItem) = chapter.path.isNotEmpty() && !chapter.complete
    if (lastPath.isNullOrEmpty()) return chapters.filter(::eligible)
    val idx = chapters.indexOfFirst { it.path == lastPath }
    if (idx < 0) return chapters.filter(::eligible)
    val delta = chapterStoryDelta(chapters)
    val result = ArrayList<ChapterItem>()
    var i = idx
    while (i in chapters.indices) {
        val chapter = chapters[i]
        if (eligible(chapter)) result.add(chapter)
        i += delta
    }
    return result
}

private fun chapterNumber(title: String?): Int? {
    if (title.isNullOrEmpty()) return null
    return Regex("\\d+").findAll(title).lastOrNull()?.value?.toIntOrNull()
}
