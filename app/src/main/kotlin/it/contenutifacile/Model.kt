package it.contenutifacile

import org.json.JSONArray
import org.json.JSONObject

/** Da dove arrivano i contenuti. [Source.ref] è, nell'ordine: indirizzo, indirizzo, ricerca, id del canale, ricerca. */
enum class Kind { RSS, SITEMAP, GOOGLE, CHANNEL, YOUTUBE;
    val video get() = this == CHANNEL || this == YOUTUBE
}

/** Quanto pesa una scelta nei turni. */
enum class Weight(val label: String) { LESS("Di meno"), NORMAL("Normale"), MORE("Di più") }

data class Source(val name: String, val kind: Kind, val ref: String, val weight: Weight = Weight.NORMAL)

data class Interest(val word: String, val weight: Weight = Weight.NORMAL)

data class Item(
    val url: String,
    val title: String,
    val source: String,
    val video: Boolean,
    val time: Long = 0,
    val image: String? = null,
    /** Testo in cui cercare gli interessi: titolo, sommario, sezione. Non si salva. */
    val text: String = title,
    /** null = non si può sapere. */
    val paid: Boolean? = null,
    /** La pagina è già stata letta, oppure non serve leggerla. */
    val checked: Boolean = true,
    val why: String = "",
    val different: Boolean = false,
)

data class Settings(
    val interests: List<Interest> = emptyList(),
    val sources: List<Source> = emptyList(),
    /** Le fonti da cui pesca "Qualcosa di diverso". */
    val different: List<Source> = DISCOVERY,
    val total: Int = 20,
    /** Uno ogni quanti è diverso; 0 = mai. */
    val every: Int = 5,
    /** Dopo quanti minuti avvisare; 0 = mai. */
    val minutes: Int = 30,
    /** Cercare gli interessi anche in altri giornali, con Google News: senza copertina e senza sapere se si paga. */
    val elsewhere: Boolean = true,
    /** Mostrare anche gli articoli a pagamento, per chi è abbonato: si aprono sul sito, dove è già entrato col suo account. */
    val paid: Boolean = false,
    val youtubeKey: String = "",
)

data class Edition(
    val day: String = "",
    val items: List<Item> = emptyList(),
    val failed: List<String> = emptyList(),
    val opened: Set<String> = emptySet(),
)

val KNOWN = listOf(
    Source("Il Post", Kind.SITEMAP, "https://www.ilpost.it/sitemaps/sitemap-posts-index.xml"),
    Source("la Repubblica", Kind.RSS, "https://www.repubblica.it/rss/homepage/rss2.0.xml"),
    Source("ANSA", Kind.RSS, "https://www.ansa.it/sito/ansait_rss.xml"),
    Source("Internazionale", Kind.RSS, "https://www.internazionale.it/sitemaps/rss.xml"),
    Source("La Stampa", Kind.RSS, "https://www.lastampa.it/rss/copertina.xml"),
    Source("Il Sole 24 Ore", Kind.RSS, "https://www.ilsole24ore.com/rss/italia.xml"),
    Source("Il Fatto Quotidiano", Kind.RSS, "https://www.ilfattoquotidiano.it/feed/"),
    Source("Domani", Kind.RSS, "https://www.editorialedomani.it/rss"),
    Source("Fanpage", Kind.RSS, "https://www.fanpage.it/feed/"),
    Source("Open", Kind.RSS, "https://www.open.online/feed/"),
    // Corriere e Gazzetta no: i loro elenchi pubblici sono fermi da anni. Per indirizzo passano da Google News.
    Source("Nova Lectio", Kind.CHANNEL, "UCRCWJCFoZUvkkWzIqzfBy6g"),
)

val DISCOVERY = listOf(
    Source("Focus", Kind.RSS, "https://www.focus.it/rss"),
    Source("Internazionale", Kind.RSS, "https://www.internazionale.it/sitemaps/rss.xml"),
    Source("Wired Italia", Kind.RSS, "https://www.wired.it/feed/rss"),
    Source("Geopop", Kind.CHANNEL, "UCx7EWheHmjCW3vX8K2d09vg"),
    Source("Barbascura X", Kind.CHANNEL, "UCH-y44M0pvwaZx2rTq0rJoQ"),
)

private fun <T> JSONArray.all(f: (JSONObject) -> T) = List(length()) { f(getJSONObject(it)) }
private fun JSONArray.strings() = List(length()) { getString(it) }

private fun Source.json() = JSONObject().put("name", name).put("kind", kind.name).put("ref", ref).put("weight", weight.name)
private fun source(o: JSONObject) =
    Source(o.getString("name"), Kind.valueOf(o.getString("kind")), o.getString("ref"), Weight.valueOf(o.getString("weight")))

fun Settings.json(): String = JSONObject()
    .put("interests", JSONArray(interests.map { JSONObject().put("word", it.word).put("weight", it.weight.name) }))
    .put("sources", JSONArray(sources.map { it.json() }))
    .put("different", JSONArray(different.map { it.json() }))
    .put("total", total).put("every", every).put("minutes", minutes).put("elsewhere", elsewhere).put("paid", paid).put("key", youtubeKey)
    .toString()

fun settings(json: String): Settings = JSONObject(json).let { o ->
    Settings(
        o.getJSONArray("interests").all { Interest(it.getString("word"), Weight.valueOf(it.getString("weight"))) },
        o.getJSONArray("sources").all(::source),
        o.getJSONArray("different").all(::source),
        o.getInt("total"), o.getInt("every"), o.getInt("minutes"), o.getBoolean("elsewhere"), o.optBoolean("paid"), o.getString("key"),
    )
}

fun Edition.json(): String = JSONObject().put("day", day).put("failed", JSONArray(failed)).put("opened", JSONArray(opened.toList()))
    .put("items", JSONArray(items.map {
        JSONObject().put("url", it.url).put("title", it.title).put("source", it.source).put("video", it.video).put("time", it.time)
            .putOpt("image", it.image).putOpt("paid", it.paid).put("why", it.why).put("different", it.different)
    })).toString()

fun edition(json: String): Edition = JSONObject(json).let { o ->
    Edition(
        o.getString("day"),
        o.getJSONArray("items").all {
            Item(
                it.getString("url"), it.getString("title"), it.getString("source"), it.getBoolean("video"), it.getLong("time"),
                image = if (it.has("image")) it.getString("image") else null,
                paid = if (it.has("paid")) it.getBoolean("paid") else null,
                why = it.getString("why"), different = it.getBoolean("different"),
            )
        },
        o.getJSONArray("failed").strings(), o.getJSONArray("opened").strings().toSet(),
    )
}
