package it.contenutifacile

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Le fonti vere, solo su richiesta: LIVE=1 ./gradlew :app:testDebugUnitTest --tests '*LiveTest*' */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class LiveTest {
    @Test fun real() = runBlocking {
        assumeTrue(System.getenv("LIVE") == "1")
        val s = Settings(listOf(Interest("golf"), Interest("Barbero")), listOf(findPaper("il post"), findPaper("repubblica.it"), findPaper("internazionale.it"), findChannel("Nova Lectio"), findChannel("@geopop")))
        println(s.sources)
        val started = System.currentTimeMillis()
        val e = build(s, "oggi", emptySet())
        println("${e.items.size} contenuti in ${System.currentTimeMillis() - started} ms, non letti: ${e.failed}")
        e.items.forEach { println("${if (it.video) "V" else "A"} ${if (it.different) "*" else " "} [${it.why}] ${it.source}: ${it.title.take(60)} | copertina ${it.image != null} | paga ${it.paid}") }
        assertTrue(e.items.isNotEmpty() && e.failed.isEmpty())
        for (x in s.sources) assertTrue(x.name, e.items.any { it.source == x.name })
        val free = build(s.copy(interests = emptyList(), sources = listOf(findPaper("la repubblica")), every = 0, total = 40), "oggi", emptySet())
        println("Repubblica da sola: ${free.items.size} articoli, paga: ${free.items.map { it.paid }}")
        val all = items(findPaper("la repubblica"), "").map { check(it, false) }
        println("Nel suo elenco: ${all.size}, a pagamento ${all.count { it.paid == true }}, liberi ${all.count { it.paid == false }}")
        assertTrue(free.items.none { it.paid == true })
        assertTrue(download(e.items.first { it.image != null }.image!!).size > 1000)
    }
}
