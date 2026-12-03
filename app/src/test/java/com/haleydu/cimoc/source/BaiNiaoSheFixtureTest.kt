package com.haleydu.cimoc.source

import com.haleydu.cimoc.core.Manga
import com.haleydu.cimoc.model.Chapter
import com.haleydu.cimoc.model.Comic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BaiNiaoSheFixtureTest {
    @Test
    fun searchFixtureKeepsTitleAndAuthor() {
        val html = resource("fixtures/bainiaoshe-search.json")
        val parser = BaiNiaoShe(null)
        val iterator = parser.getSearchIterator(html, 1)
        assertTrue(iterator.hasNext())
        val comic = iterator.next()
        assertEquals("JMS_MGA_1018", comic?.cid)
        assertEquals("电锯人", comic?.title)
        assertEquals("藤本树", comic?.author)
        assertEquals("https://img.bainiaoshe.com/covers/JMS_MGA_1018.webp", comic?.cover)
    }

    @Test
    fun detailFixtureKeepsChapters() {
        val html = resource("fixtures/bainiaoshe-detail.json")
        val parser = BaiNiaoShe(null)
        val comic = parser.parseInfo(html, Comic(BaiNiaoShe.TYPE, "JMS_MGA_1018"))
        assertEquals("电锯人", comic.title)
        assertEquals("第232话", comic.update)
        assertEquals("藤本树", comic.author)
        assertEquals(listOf("热血", "奇幻"), comic.genres)
        val chapters = parser.parseChapter(html, comic, 7L)
        assertEquals(2, chapters.size)
        assertEquals("第001话", chapters[0].title)
        assertEquals("JMS_CHP_1018_0001", chapters[0].path)
        assertEquals("剧场版特典", chapters[1].title)
        assertEquals("JMS_SP_1018_0257", chapters[1].path)
    }

    @Test
    fun pageFixtureKeepsImageUrls() {
        val html = resource("fixtures/bainiaoshe-pages.json")
        val parser = BaiNiaoShe(null)
        val chapter = Chapter(11L, 7L, "第001话", "JMS_CHP_1018_0001")
        val images = parser.parseImages(html, chapter)
        assertEquals(2, images.size)
        assertEquals("https://img.example/a.jpg", images[0].urls?.firstOrNull())
        assertEquals("https://img.example/b.jpg", images[1].urls?.firstOrNull())
    }

    @Test
    fun loginRequiredThrows() {
        val parser = BaiNiaoShe(null)
        val chapter = Chapter(11L, 7L, "第001话", "JMS_CHP_1018_0001")
        val error = runCatching {
            parser.parseImages("""{"code":"LOGIN_REQUIRED","message":"请先登录"}""", chapter)
        }.exceptionOrNull()
        assertTrue(error is Manga.NetworkErrorException)
        assertEquals("请先登录", error?.message)
    }

    private fun resource(name: String): String {
        return javaClass.classLoader!!.getResource(name)!!.readText()
    }
}
