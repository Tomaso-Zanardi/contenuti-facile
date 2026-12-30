package it.contenutifacile

import java.text.Normalizer

/*
 * L'algoritmo, tutto qui.
 *
 * Ogni interesse e ogni fonte ha la sua fila, dal più recente al più vecchio. A turno, ogni fila mette un contenuto:
 * "Di più" ne mette due, "Di meno" uno ogni due giri. Un posto ogni N è riservato a qualcosa di diverso: viene dalle
 * fonti di scoperta che non segui, e non parla dei tuoi interessi. Niente doppioni; i contenuti a pagamento solo se richiesti.
 */

private val accents = Regex("\\p{M}+")
private val notWord = Regex("[^\\p{L}\\p{N}]+")

/** "È già l'Alba!" -> " e gia l alba " */
fun plain(s: String) = " " + Normalizer.normalize(s, Normalizer.Form.NFD).replace(accents, "").lowercase().replace(notWord, " ").trim() + " "

/** A parola intera: "golf" non trova "golfo". */
fun Item.about(word: String) = plain(word).isNotBlank() && plain(text).contains(plain(word))

class Row(val why: String, val weight: Weight, val items: List<Item>)

/** Le file di una delle due pagine. [found] è quello che ha dato ogni fonte, comprese le ricerche degli interessi. */
fun rows(s: Settings, found: Map<Source, List<Item>>, video: Boolean): List<Row> {
    val followed = s.sources.filter { it.kind.video == video }
    val own = followed.flatMap { found[it].orEmpty() }.sortedByDescending { it.time }
    return s.interests.map { i ->
        Row(i.word, i.weight, own.filter { it.about(i.word) } + searches(s, i).filter { it.kind.video == video }.flatMap { found[it].orEmpty() })
    } + followed.map { Row(it.name, it.weight, found[it].orEmpty().sortedByDescending { i -> i.time }) }
}

/** Le ricerche che un interesse fa fuori dalle fonti seguite. */
fun searches(s: Settings, i: Interest) = buildList {
    if (s.elsewhere) add(Source("Google News", Kind.GOOGLE, i.word + " when:7d"))
    if (s.youtubeKey.isNotBlank()) add(Source("YouTube", Kind.YOUTUBE, i.word))
}

/** I candidati a "diverso": una fonte alla volta, solo fonti non seguite, niente che parli degli interessi. */
fun differentRow(s: Settings, found: Map<Source, List<Item>>, video: Boolean): List<Item> {
    val queues = s.different.filter { d -> d.kind.video == video && s.sources.none { it.ref == d.ref } }
        .map { found[it].orEmpty().sortedByDescending { i -> i.time }.filter { i -> s.interests.none { w -> i.about(w.word) } } }
    return (0 until (queues.maxOfOrNull { it.size } ?: 0)).flatMap { n -> queues.mapNotNull { it.getOrNull(n) } }
}

fun select(rows: List<Row>, different: List<Item>, count: Int, every: Int, seen: Set<String> = emptySet(), paid: Boolean = false): List<Item> {
    val urls = seen.toHashSet()
    val titles = HashSet<String>()
    fun fresh(i: Item) = (paid || i.paid != true) && i.url !in urls && plain(i.title) !in titles
    val own = sequence {
        val queues = rows.map { it to ArrayDeque(it.items) }
        var round = 0
        while (queues.any { it.second.isNotEmpty() }) {
            for ((row, queue) in queues) {
                val turns = when (row.weight) { Weight.LESS -> if (round % 2 == 0) 1 else 0; Weight.NORMAL -> 1; Weight.MORE -> 2 }
                repeat(turns) {
                    while (queue.isNotEmpty()) {
                        val i = queue.removeFirst()
                        if (fresh(i)) { yield(i.copy(why = row.why, different = false)); break }
                    }
                }
            }
            round++
        }
    }.iterator()
    val other = different.iterator()
    val out = ArrayList<Item>()
    while (out.size < count) {
        var next: Item? = null
        if (every > 0 && (out.size + 1) % every == 0) {
            while (next == null && other.hasNext()) next = other.next().takeIf(::fresh)?.copy(why = "Qualcosa di diverso", different = true)
        }
        if (next == null) next = if (own.hasNext()) own.next() else break
        urls += next.url
        titles += plain(next.title)
        out += next
    }
    return out
}

/** Il tempo passato oggi con l'app davanti. Riparte da zero ogni giorno. */
data class Usage(val day: String = "", val used: Long = 0, val extra: Long = 0) {
    fun plus(ms: Long, today: String) = if (today == day) copy(used = used + ms) else Usage(today, ms)
    fun due(minutes: Int) = minutes > 0 && used >= minutes * 60_000L + extra
    /** Altri [more] minuti da adesso. */
    fun extend(minutes: Int, more: Int) = copy(extra = used - minutes * 60_000L + more * 60_000L)
}
