package it.contenutifacile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlgoTest {
    private fun items(name: String, n: Int, video: Boolean = false) = List(n) { Item("https://$name.example/$it", "$name numero $it", name, video, time = 1000L - it) }
    private fun row(name: String, n: Int, w: Weight = Weight.NORMAL) = Row(name, w, items(name, n))

    @Test fun countAndShare() {
        for (every in listOf(0, 2, 3, 4, 5, 10)) for (count in 2..20) {
            val got = select(listOf(row("a", 30), row("b", 30)), items("altro", 30), count, every)
            assertEquals(count, got.size)
            assertEquals("uno ogni $every su $count", if (every == 0) 0 else count / every, got.count { it.different })
        }
    }

    @Test fun differentIsEveryFifthPlace() =
        assertEquals(listOf(4, 9), select(listOf(row("a", 30)), items("altro", 30), 10, 5).withIndex().filter { it.value.different }.map { it.index })

    /** Finite le tue scelte, la lista finisce: non si riempie di altro. */
    @Test fun differentNeverFillsForMissingChoices() =
        assertEquals(listOf(false, true, false, true, false, true), select(listOf(row("a", 3)), items("altro", 30), 10, 2).map { it.different })

    @Test fun noDuplicates() {
        val same = items("a", 5)
        val got = select(listOf(Row("golf", Weight.NORMAL, same), Row("Giornale", Weight.NORMAL, same + Item("https://b.example", "A NUMERO 1!", "b", false))), same, 20, 5)
        assertEquals(5, got.size)
        assertEquals(5, got.map { it.url }.toSet().size)
    }

    @Test fun paidAndSeenStayOut() {
        val a = items("a", 6).mapIndexed { n, i -> i.copy(paid = when (n) { 0 -> true; 1 -> false; else -> null }) }
        val got = select(listOf(Row("a", Weight.NORMAL, a)), listOf(a[0].copy(url = "https://x.example", title = "x")), 20, 2, seen = setOf(a[5].url))
        assertEquals(listOf(a[1], a[2], a[3], a[4]).map { it.url }, got.map { it.url })
    }

    @Test fun paidShownOnlyToSubscribers() {
        val a = items("a", 3).map { it.copy(paid = true) }
        assertEquals(0, select(listOf(Row("a", Weight.NORMAL, a)), emptyList(), 20, 0).size)
        assertEquals(3, select(listOf(Row("a", Weight.NORMAL, a)), emptyList(), 20, 0, paid = true).size)
    }

    @Test fun weights() {
        val got = select(listOf(row("poco", 30, Weight.LESS), row("normale", 30), row("molto", 30, Weight.MORE)), emptyList(), 14, 0).groupingBy { it.why }.eachCount()
        assertEquals(mapOf("poco" to 2, "normale" to 4, "molto" to 8), got)
    }

    @Test fun interestsAreWholeWords() {
        val i = Item("https://a.example", "Il circolo di Golf, già aperto", "a", false)
        assertTrue(i.about("golf")); assertTrue(i.about("GIA")); assertTrue(i.about("circolo di golf"))
        assertFalse(i.about("gol")); assertFalse(i.about(" ! "))
    }

    @Test fun differentIsNeitherFollowedNorAboutInterests() {
        val x = Source("x", Kind.RSS, "x"); val y = Source("y", Kind.RSS, "y"); val v = Source("v", Kind.CHANNEL, "v")
        val s = Settings(listOf(Interest("golf")), listOf(x), listOf(x, y, v))
        val found = mapOf(x to items("x", 2), y to listOf(Item("https://y/1", "Tutto sul golf", "y", false), Item("https://y/2", "La Luna", "y", false)), v to items("v", 2, true))
        assertEquals(listOf("https://y/2"), differentRow(s, found, false).map { it.url })
        assertEquals(2, differentRow(s, found, true).size)
    }

    @Test fun timeLimit() {
        var u = Usage().plus(29 * 60_000L, "lun")
        assertFalse(u.due(30)); assertFalse(u.due(0))
        u = u.plus(70_000, "lun")
        assertTrue(u.due(30)); assertFalse("0 vuol dire mai", u.due(0))
        u = u.extend(30, 10)
        assertFalse(u.due(30))
        assertFalse(u.plus(9 * 60_000L, "lun").due(30))
        assertTrue(u.plus(10 * 60_000L, "lun").due(30))
        assertEquals(Usage("mar", 5000, 0), u.plus(5000, "mar"))
    }
}
