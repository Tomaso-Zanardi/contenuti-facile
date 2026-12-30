package it.contenutifacile

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class NetTest {
    private fun file(n: String) = javaClass.getResourceAsStream("/$n")!!.readBytes()

    @Test fun rss() {
        val got = parseFeed(file("giornale.xml"), Source("Giornale Esempio", Kind.RSS, ""))
        assertEquals(3, got.size) // senza indirizzo, o con uno strano, non entra
        assertEquals("Il circolo di golf che ha riaperto dopo vent’anni", got[0].title)
        assertEquals("https://giornale.example/sport/golf-riaperto", got[0].url)
        assertEquals("https://img.example/golf.jpg", got[0].image)
        assertEquals("https://img.example/centro.jpg", got[1].image)
        assertNull(got[2].image); assertEquals(0L, got[2].time)
        assertEquals(1798642543000L, got[0].time)
        assertTrue("la sezione sta nell'indirizzo", got[1].about("cronaca")); assertFalse(got[1].about("golf"))
        assertFalse(got[0].checked)
    }

    @Test fun channel() {
        val v = parseFeed(file("canale.xml"), Source("Canale di Caio", Kind.CHANNEL, "")).single()
        assertEquals("https://www.youtube.com/watch?v=aaa", v.url)
        assertEquals("https://i1.ytimg.com/vi/aaa/hqdefault.jpg", v.image)
        assertTrue(v.video && v.checked && v.about("gattini"))
        assertFalse("la pubblicità nella descrizione non conta", v.about("golf"))
    }

    @Test fun googleNews() {
        val i = parseFeed(file("google.xml"), Source("Google News", Kind.GOOGLE, "golf")).single()
        assertEquals("La gara di domenica - buca per buca", i.title); assertEquals("Quotidiano di Prova", i.source)
        assertNull(i.image); assertNull(i.paid); assertTrue(i.checked)
    }

    @Test fun sitemapThenPage() {
        val index = listOf("1970-01", "2026-12", "2027-01", "2026-11").joinToString("") { "<loc>https://a/m-$it.xml</loc>" }.toByteArray()
        assertEquals("i mesi futuri non contano", listOf("https://a/m-2026-12.xml", "https://a/m-2026-11.xml"), parseSitemapIndex(index, "2026-12"))
        val got = parseSitemap(file("mappa.xml"), Source("Giornale", Kind.SITEMAP, ""))
        assertEquals(listOf("La nuova biblioteca", "Un ponte"), got.map { it.title })
        assertTrue(got[0].time > got[1].time)
        val page = """<meta content="La biblioteca &quot;nuova&quot;" property="og:title"/><meta property="og:image" content="https://img.example/b2.jpg"/>"""
        val free = readPage("$page {\"isAccessibleForFree\": true, \"hasPart\":{\"isAccessibleForFree\":false}}", got[0], true)
        assertEquals("La biblioteca \"nuova\"", free.title); assertEquals("https://img.example/b2.jpg", free.image); assertEquals(false, free.paid)
        assertEquals(true, readPage("{\"isAccessibleForFree\":\"False\"}", got[0], true).paid)
        val silent = readPage("<html>", got[0], true)
        assertNull(silent.paid); assertEquals("https://img.example/biblioteca.jpg", silent.image); assertEquals("La nuova biblioteca", silent.title)
    }

    @Test fun youtubeSearch() {
        val v = parseSearch("""{"items":[{"id":{"kind":"youtube#channel"},"snippet":{}},{"id":{"videoId":"bbb"},"snippet":{"publishedAt":"2026-12-01T10:00:00Z","title":"L&#39;assedio","channelTitle":"Festival Inventato","thumbnails":{"high":{"url":"https://i.ytimg.com/vi/bbb/hqdefault.jpg"}}}}]}""").single()
        assertEquals("L'assedio", v.title); assertEquals("Festival Inventato", v.source); assertTrue(v.video && v.time > 0 && v.image != null)
    }

    @Test fun savedAndReadBack() {
        val s = Settings(listOf(Interest("golf", Weight.MORE)), KNOWN, DISCOVERY.take(1), 12, 3, 45, false, true, "k")
        assertEquals(s, settings(s.json()))
        val e = Edition("2026-12-30", listOf(Item("https://a", "t", "s", true, 5, "https://i", "t", false, true, "golf", true), Item("https://b", "u", "s", false)), listOf("x"), setOf("https://a"))
        assertEquals(e, edition(e.json()))
    }

    /** Nessuna di queste richieste arriva alla rete. */
    @Test fun findingByName() = runBlocking {
        for (n in listOf("il post", "Il Post ", "ilpost.it", "https://www.ilpost.it/")) assertEquals("Il Post", findPaper(n).name)
        for (n in listOf("Repubblica", "la repubblica", "repubblica.it")) assertEquals("la Repubblica", findPaper(n).name)
        for ((n, name) in mapOf("Internazionale" to "Internazionale", "stampa" to "La Stampa", "il sole 24 ore" to "Il Sole 24 Ore", "ilfattoquotidiano.it" to "Il Fatto Quotidiano", "open" to "Open")) assertEquals(name, findPaper(n).name)
        assertEquals(Kind.CHANNEL, findChannel("nova lectio").kind)
        assertTrue(runCatching { findPaper("giornale sconosciuto") }.exceptionOrNull()!!.message!!.startsWith("Non lo conosco per nome"))
    }
}
