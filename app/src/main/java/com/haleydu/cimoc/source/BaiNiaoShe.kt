package com.haleydu.cimoc.source

import android.util.Pair
import com.haleydu.cimoc.core.Manga
import com.haleydu.cimoc.data.PreferenceManager
import com.haleydu.cimoc.model.Chapter
import com.haleydu.cimoc.model.Comic
import com.haleydu.cimoc.model.ImageUrl
import com.haleydu.cimoc.model.Source
import com.haleydu.cimoc.parser.JsonIterator
import com.haleydu.cimoc.parser.MangaCategory
import com.haleydu.cimoc.parser.MangaParser
import com.haleydu.cimoc.parser.SearchIterator
import com.haleydu.cimoc.parser.UrlFilter
import okhttp3.Headers
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.LinkedList

class BaiNiaoShe(
    source: Source?,
    private val preferences: PreferenceManager? = null
) : MangaParser() {

    init {
        init(source ?: getDefaultSource(), Category())
    }

    override fun initUrlFilterList() {
        filter.add(UrlFilter("bainiaoshe.com"))
    }

    override fun getSearchRequest(keyword: String, page: Int): Request {
        val offset = (page.coerceAtLeast(1) - 1) * SEARCH_PAGE
        val url = ORIGIN + "/api/media-catalog?action=search&channel=manga&limit=$SEARCH_PAGE&offset=$offset&q=" +
            enc(keyword)
        return apiGet(url)
    }

    override fun getSearchIterator(html: String, page: Int): SearchIterator {
        return object : JsonIterator(catalogList(html)) {
            override fun parse(`object`: JSONObject): Comic? = comicOf(`object`)
        }
    }

    override fun getUrl(cid: String): String {
        if (cid.isEmpty()) return ORIGIN + "/"
        return ORIGIN + "/#/manga/" + cid
    }

    override fun getInfoRequest(cid: String): Request {
        return apiGet(ORIGIN + "/api/media-catalog?action=detail&id=" + enc(cid))
    }

    override fun parseInfo(html: String, comic: Comic): Comic {
        val data = detail(html)
        val title = data.optString("title")
        val cover = data.optString("cover")
        val update = data.optString("latestChapter")
        val intro = data.optString("description")
        val author = authors(data)
        comic.setInfo(title, cover, update, intro, author, finished(data.optString("status")))
        comic.genres = texts(data.optJSONArray("categories"))
        return comic
    }

    override fun parseChapter(html: String, comic: Comic, sourceComic: Long): List<Chapter> {
        val chapters = detail(html).optJSONArray("chapters") ?: JSONArray()
        val list = LinkedList<Chapter>()
        for (i in 0 until chapters.length()) {
            val item = chapters.optJSONObject(i) ?: continue
            val path = item.optString("id")
            if (path.isEmpty()) continue
            val title = item.optString("title").ifEmpty { path }
            list.add(Chapter((sourceComic.toString() + "000" + i).toLong(), sourceComic, title, path))
        }
        return list
    }

    override fun getCheckRequest(cid: String): Request = getInfoRequest(cid)

    override fun parseCheck(html: String): String {
        return detail(html).optString("latestChapter")
    }

    override fun getCategoryRequest(format: String, page: Int): Request {
        val kind = query(format, "kind").ifEmpty { "popular" }
        val offset = (page.coerceAtLeast(1) - 1) * FEED_PAGE
        return apiGet(feedUrl(kind, offset))
    }

    override fun parseCategory(html: String, page: Int): List<Comic> {
        val array = catalogList(html)
        val list = ArrayList<Comic>()
        for (i in 0 until array.length()) {
            comicOf(array.optJSONObject(i))?.let { list.add(it) }
        }
        return list
    }

    override fun getImagesRequest(cid: String, path: String): Request {
        val url = ORIGIN + "/api/media-source?kind=manga&mangaId=" + enc(cid) + "&chapterId=" + enc(path)
        return apiGet(url)
    }

    override fun parseImages(html: String, chapter: Chapter): List<ImageUrl> {
        val root = JSONObject(html)
        if (root.optString("code") == "LOGIN_REQUIRED") {
            throw Manga.NetworkErrorException("请先登录")
        }
        val images = root.optJSONArray("images") ?: root.optJSONArray("pages") ?: JSONArray()
        val list = LinkedList<ImageUrl>()
        var index = 0
        for (i in 0 until images.length()) {
            val url = imageUrl(images, i) ?: continue
            val id = ((chapter.id ?: chapter.sourceComic).toString() + "000" + index).toLong()
            list.add(ImageUrl(id, chapter.sourceComic, ++index, url, false))
        }
        return list
    }

    override fun getHeader(): Headers {
        return Headers.Builder()
            .add("User-Agent", USER_AGENT)
            .add("Referer", ORIGIN + "/")
            .build()
    }

    override fun getHeader(url: String): Headers = getHeader()

    private fun apiGet(url: String): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", ORIGIN + "/")
            .header("Accept", "application/json")
        val token = preferences?.getString(PreferenceManager.PREF_BAINIAOSHE_TOKEN).orEmpty()
        if (token.isNotEmpty()) {
            builder.header("Authorization", "Bearer $token")
        }
        return builder.build()
    }

    private fun detail(html: String): JSONObject {
        val root = JSONObject(html)
        if (root.optString("code") == "LOGIN_REQUIRED") {
            throw Manga.NetworkErrorException("请先登录")
        }
        return root.optJSONObject("data") ?: root
    }

    private fun catalogList(html: String): JSONArray {
        val root = JSONObject(html)
        if (root.optString("code") == "LOGIN_REQUIRED") {
            throw Manga.NetworkErrorException("请先登录")
        }
        val code = root.opt("code")
        if (code is Number && code.toInt() != 0) return JSONArray()
        return root.optJSONArray("list") ?: JSONArray()
    }

    private fun comicOf(obj: JSONObject?): Comic? {
        if (obj == null) return null
        val cid = obj.optString("id")
        val title = obj.optString("title")
        if (cid.isEmpty() || title.isEmpty()) return null
        if (obj.optString("mediaType").isNotEmpty() && obj.optString("mediaType") != "manga") return null
        return Comic(TYPE, cid, title, obj.optString("cover"), obj.optString("latestChapter"), authors(obj))
    }

    private class Category : MangaCategory() {
        override fun getFormat(vararg args: String): String {
            val kind = args.firstOrNull().orEmpty().ifEmpty { "popular" }
            return ORIGIN + "/api/media-catalog?action=feed&channel=manga&kind=" + kind + "&offset=%d&limit=" + FEED_PAGE
        }

        override fun getSubject(): List<Pair<String, String>> {
            val list = ArrayList<Pair<String, String>>()
            list.add(Pair.create("人气", "popular"))
            list.add(Pair.create("最近更新", "recent"))
            list.add(Pair.create("热门", "hot"))
            list.add(Pair.create("完结", "completed"))
            for (name in GENRES) {
                list.add(Pair.create(name, name))
            }
            return list
        }
    }

    companion object {
        const val TYPE = 234
        const val DEFAULT_TITLE = "白鸟社"
        const val ORIGIN = "https://bainiaoshe.com"
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
        private const val SEARCH_PAGE = 100
        private const val FEED_PAGE = 36
        private val GENRES = arrayOf(
            "热血", "冒险", "奇幻", "爱情", "校园", "搞笑", "悬疑", "生活",
            "百合", "耽美", "科幻", "格斗", "异世界", "神鬼", "治愈", "职场",
            "萌系", "竞技", "惊悚", "美食", "后宫", "短篇"
        )

        @JvmStatic
        fun getDefaultSource(): Source = Source(null, DEFAULT_TITLE, TYPE, true)

        private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

        private fun feedUrl(kind: String, offset: Int): String {
            val category: String
            val status: String
            val sort: String
            val section: String
            when (kind) {
                "recent" -> {
                    category = "all"
                    status = "all"
                    sort = "recent"
                    section = ""
                }
                "hot" -> {
                    category = "all"
                    status = "all"
                    sort = "popular"
                    section = "hot"
                }
                "completed" -> {
                    category = "all"
                    status = "completed"
                    sort = "popular"
                    section = ""
                }
                "popular" -> {
                    category = "all"
                    status = "all"
                    sort = "popular"
                    section = ""
                }
                else -> {
                    category = kind
                    status = "all"
                    sort = "popular"
                    section = ""
                }
            }
            return ORIGIN + "/api/media-catalog?action=feed&channel=manga&category=" + enc(category) +
                "&status=" + enc(status) + "&sort=" + enc(sort) + "&section=" + enc(section) +
                "&offset=" + offset + "&limit=" + FEED_PAGE
        }

        private fun query(url: String, name: String): String {
            val key = "$name="
            val start = url.indexOf(key)
            if (start < 0) return ""
            val from = start + key.length
            val end = url.indexOf('&', from).let { if (it < 0) url.length else it }
            return url.substring(from, end)
        }

        private fun authors(obj: JSONObject): String = texts(obj.optJSONArray("authors")).joinToString(" ")

        private fun texts(array: JSONArray?): List<String> {
            if (array == null) return emptyList()
            val list = ArrayList<String>()
            for (i in 0 until array.length()) {
                val value = array.optString(i)
                if (value.isNotEmpty()) list.add(value)
            }
            return list
        }

        private fun finished(status: String): Boolean = status.contains("完结")

        private fun imageUrl(array: JSONArray, index: Int): String? {
            val obj = array.optJSONObject(index)
            if (obj != null) {
                val url = obj.optString("url").ifEmpty { obj.optString("src") }
                if (url.isEmpty()) return null
                return absolute(url)
            }
            val text = array.optString(index, "")
            if (text.isEmpty() || text == "null") return null
            return absolute(text)
        }

        private fun absolute(url: String): String {
            if (url.startsWith("//")) return "https:$url"
            return url
        }
    }
}
