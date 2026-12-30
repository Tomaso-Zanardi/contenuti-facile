package it.contenutifacile

import android.text.Html
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** Si presenta per quello che è. Chi non vuole essere letto così, non viene letto. */
const val AGENT = "ContenutiApp/1.0 (personal feed reader; Android)"
private const val PER_SOURCE = 30

class HttpError(val code: Int) : IOException("risposta $code")

/** Quattro richieste alla volta, in tutto. */
private val gate = Semaphore(4)

/** Legge al massimo [max] byte; [enough] permette di smettere prima. */
suspend fun download(url: String, max: Int = 4_000_000, header: Pair<String, String>? = null, enough: (ByteArrayOutputStream) -> Boolean = { false }): ByteArray =
    withContext(Dispatchers.IO) {
        gate.withPermit {
            if (!url.startsWith("https://")) throw IOException("indirizzo non sicuro")
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15_000
                c.readTimeout = 15_000
                c.setRequestProperty("User-Agent", AGENT)
                c.setRequestProperty("Accept-Language", "it")
                header?.let { c.setRequestProperty(it.first, it.second) }
                if (c.responseCode != 200) throw HttpError(c.responseCode)
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(32_768)
                c.inputStream.use { while (out.size() < max && !enough(out)) { val n = it.read(buffer); if (n < 0) break; out.write(buffer, 0, n) } }
                out.toByteArray()
            } finally {
                c.disconnect()
            }
        }
    }

private fun q(s: String) = URLEncoder.encode(s, "UTF-8")
private fun unescape(s: String) = Html.fromHtml(s, Html.FROM_HTML_MODE_LEGACY).toString().replace('\u00a0', ' ').trim()
private fun https(url: String?) = url?.trim()?.replaceFirst(Regex("^(http:)?//"), "https://")?.takeIf { it.startsWith("https://") }

suspend fun items(s: Source, key: String): List<Item> = when (s.kind) {
    Kind.RSS -> parseFeed(download(s.ref), s)
    Kind.CHANNEL -> parseFeed(download("https://www.youtube.com/feeds/videos.xml?channel_id=${q(s.ref)}"), s)
    Kind.GOOGLE -> parseFeed(download("https://news.google.com/rss/search?q=${q(s.ref)}&hl=it&gl=IT&ceid=IT:it"), s)
    Kind.SITEMAP -> {
        // Due mesi: il primo gennaio, quello nuovo è ancora vuoto.
        parseSitemapIndex(download(s.ref), LocalDate.now().toString().take(7)).flatMap { parseSitemap(download(it), s) }.take(PER_SOURCE)
    }
    Kind.YOUTUBE -> parseSearch(
        String(download(
            "https://www.googleapis.com/youtube/v3/search?part=snippet&type=video&maxResults=50&regionCode=IT&relevanceLanguage=it&q=${q(s.ref)}",
            header = "X-goog-api-key" to key,
        )),
    )
}

fun time(s: String): Long = runCatching { ZonedDateTime.parse(s.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }
    .recoverCatching { OffsetDateTime.parse(s.trim()).toInstant() }
    .recoverCatching { LocalDate.parse(s.trim()).atStartOfDay(ZoneOffset.UTC).toInstant() }
    .getOrDefault(Instant.EPOCH).toEpochMilli()

/** RSS e Atom. Tiene conto di quel che i siti fanno davvero: copertine in media:thumbnail, media:content o enclosure. */
fun parseFeed(bytes: ByteArray, s: Source): List<Item> {
    val x = Xml.newPullParser()
    x.setInput(bytes.inputStream(), null)
    val out = ArrayList<Item>()
    var inside = false
    var f = HashMap<String, String>()
    while (x.next() != XmlPullParser.END_DOCUMENT && out.size < PER_SOURCE) {
        if (x.eventType == XmlPullParser.START_TAG) {
            val name = x.name
            when {
                name == "item" || name == "entry" -> { inside = true; f = HashMap() }
                !inside -> {}
                name == "thumbnail" || name.endsWith(":thumbnail") -> f.putIfAbsent("image", x.getAttributeValue(null, "url").orEmpty())
                (name == "content" || name == "media:content" || name == "enclosure") && x.getAttributeValue(null, "url") != null ->
                    if (x.getAttributeValue(null, "type").orEmpty().startsWith("image") || x.getAttributeValue(null, "medium") == "image")
                        f.putIfAbsent("image", x.getAttributeValue(null, "url"))
                name == "link" -> {
                    val href = x.getAttributeValue(null, "href")
                    if (href == null) f.putIfAbsent("link", x.words()) else if (x.getAttributeValue(null, "rel").let { it == null || it == "alternate" }) f.putIfAbsent("link", href)
                }
                name in setOf("title", "description", "summary", "category", "pubDate", "published", "source") -> f.merge(name, x.words()) { a, b -> if (name == "category") "$a $b" else a }
            }
        } else if (x.eventType == XmlPullParser.END_TAG && (x.name == "item" || x.name == "entry")) {
            inside = false
            val url = https(f["link"])
            var title = unescape(f["title"].orEmpty())
            val google = s.kind == Kind.GOOGLE
            val paper = f["source"]?.let(::unescape)
            if (google && paper != null) title = title.removeSuffix(" - $paper")
            if (url != null && title.isNotBlank()) out += Item(
                url, title, if (google) paper ?: s.name else s.name, s.kind.video, time(f["pubDate"] ?: f["published"] ?: ""),
                https(f["image"]),
                // L'indirizzo dice spesso la sezione: /cronaca/2026/...
                text = listOf(title, if (s.kind.video) "" else unescape(f["description"] ?: f["summary"] ?: ""), f["category"].orEmpty(), if (google) "" else url).joinToString(" "),
                // Google News non porta alla pagina del giornale: niente copertina, e non si sa se si paga.
                checked = google || s.kind.video,
            )
        }
    }
    return out
}

private fun XmlPullParser.words(): String {
    val b = StringBuilder()
    val depth = depth
    while (!(next() == XmlPullParser.END_TAG && this.depth == depth)) {
        if (eventType == XmlPullParser.END_DOCUMENT) break
        if (eventType == XmlPullParser.TEXT) b.append(text)
    }
    return b.toString().trim()
}

/** I due file più recenti dell'indice, che ne ha uno per mese (...-2026-12.xml) e a volte anche quelli dei mesi futuri. */
fun parseSitemapIndex(bytes: ByteArray, month: String): List<String> =
    Regex("<loc>\\s*(https://[^<]*?(\\d{4}-\\d{2})\\.xml)\\s*</loc>").findAll(String(bytes)).filter { it.groupValues[2] <= month }
        .sortedByDescending { it.groupValues[2] }.map { it.groupValues[1] }.take(2).toList().ifEmpty { throw IOException("mappa del sito vuota") }

/** Una mappa del sito dà indirizzo, giorno e immagine. Il titolo arriva dalla pagina: fino ad allora vale l'indirizzo. */
fun parseSitemap(bytes: ByteArray, s: Source): List<Item> = Regex("<url>(.*?)</url>", RegexOption.DOT_MATCHES_ALL).findAll(String(bytes)).take(PER_SOURCE).mapIndexedNotNull { n, m ->
    fun tag(t: String) = Regex("<$t>\\s*([^<]+?)\\s*</$t>").find(m.groupValues[1])?.groupValues?.get(1)?.let(::unescape)
    val url = https(tag("loc")) ?: return@mapIndexedNotNull null
    val slug = url.trimEnd('/').substringAfterLast('/').replace('-', ' ')
    // Il giorno è senza ora: l'ordine del file, dal più recente, resta quello buono.
    Item(url, slug.replaceFirstChar { it.uppercase() }, s.name, false, time(tag("lastmod").orEmpty()) - n, https(tag("image:loc")), checked = false)
}.toList()

fun parseSearch(json: String): List<Item> {
    val a = JSONObject(json).getJSONArray("items")
    return List(a.length()) { a.getJSONObject(it) }.mapNotNull { o ->
        val id = o.getJSONObject("id").optString("videoId").ifBlank { return@mapNotNull null }
        val n = o.getJSONObject("snippet")
        val covers = n.optJSONObject("thumbnails")
        Item(
            "https://www.youtube.com/watch?v=$id", unescape(n.getString("title")), unescape(n.getString("channelTitle")), true, time(n.optString("publishedAt")),
            listOf("high", "medium", "default").firstNotNullOfOrNull { covers?.optJSONObject(it)?.optString("url") }?.let(::https),
        )
    }
}

private val META = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
private fun meta(html: String, name: String) = META.findAll(html).map { it.value }.firstOrNull { Regex("(property|name)\\s*=\\s*[\"']$name[\"']").containsMatchIn(it) }
    ?.let { Regex("content\\s*=\\s*(\"([^\"]*)\"|'([^']*)')").find(it) }?.let { it.groupValues[2] + it.groupValues[3] }?.let(::unescape)?.takeIf { it.isNotBlank() }
private val FREE = Regex("isAccessibleForFree\"?\\s*:\\s*\"?(true|false)", RegexOption.IGNORE_CASE)

/** Quel che la pagina dice di sé: titolo, copertina, e se è a pagamento. */
fun readPage(html: String, i: Item, titleFromPage: Boolean) = i.copy(
    title = (if (titleFromPage) meta(html, "og:title") else null) ?: i.title,
    image = https(meta(html, "og:image")) ?: i.image,
    paid = FREE.find(html)?.let { it.groupValues[1].equals("false", ignoreCase = true) },
    checked = true,
)

suspend fun check(i: Item, sitemap: Boolean): Item = try {
    val page = download(i.url, max = 700_000) { it.size() > 60_000 && it.toString("UTF-8").let { h -> h.contains("og:image") && FREE.containsMatchIn(h) } }
    readPage(String(page), i, sitemap)
} catch (e: IOException) {
    i.copy(checked = true) // resta, senza sapere se si paga
}

/** Tutte le fonti, poi si sceglie; si leggono solo le pagine scelte, e chi è a pagamento lascia il posto a un altro. */
suspend fun build(s: Settings, day: String, seen: Set<String>): Edition = coroutineScope {
    val asked = (s.sources + s.interests.flatMap { searches(s, it) } + if (s.every > 0) s.different.filter { d -> s.sources.none { it.ref == d.ref } } else emptyList()).distinct()
    val failed = LinkedHashSet<String>()
    val found = asked.map { src ->
        async {
            src to try {
                // Una ricerca può non trovare niente; un giornale o un canale vuoto è un guasto da dire.
                items(src, s.youtubeKey).takeIf { it.isNotEmpty() || src.kind == Kind.GOOGLE || src.kind == Kind.YOUTUBE }
            } catch (e: Exception) {
                if (e !is IOException && e !is XmlPullParserException && e !is JSONException) throw e
                null
            }
        }
    }.awaitAll().onEach { (src, got) -> if (got == null) failed += src.name }.associate { it.first to it.second.orEmpty() }.toMutableMap()
    val half = s.total / 2
    val maps = s.sources.filter { it.kind == Kind.SITEMAP }.map { it.name }.toSet()
    fun pick() = listOf(false, true).flatMap { v -> select(rows(s, found, v), differentRow(s, found, v), if (v) half else s.total - half, s.every, seen, s.paid) }
    var chosen = pick()
    repeat(5) {
        val unread = chosen.filter { !it.checked }
        if (unread.isEmpty()) return@repeat
        val read = unread.map { i -> async { check(i, i.source in maps) } }.awaitAll().associateBy { it.url }
        for ((src, list) in found) found[src] = list.map { i -> read[i.url]?.copy(text = i.text) ?: i }
        chosen = pick()
    }
    val shown = chosen.filter { it.checked }.toMutableList()
    // In cima agli articoli, il primo con la copertina.
    val lead = shown.indexOfFirst { !it.video && !it.different && it.image != null }
    if (lead > 0) shown.add(0, shown.removeAt(lead))
    Edition(day, shown, failed.toList())
}

/** Che cosa ha trovato l'app per quello che è stato scritto, o perché non l'ha trovato. */
/** Il nome come lo si dice: "Repubblica" e "la Repubblica" sono lo stesso. */
private fun spoken(name: String) = plain(name).trim().replace(Regex("^(il|la|lo) "), "")

suspend fun findPaper(typed: String): Source {
    KNOWN.firstOrNull { !it.kind.video && spoken(it.name) == spoken(typed) }?.let { return it }
    val address = (if (typed.contains("://")) typed else "https://$typed").replaceFirst("http://", "https://").trim()
    val host = runCatching { URI(address).host }.getOrNull()?.takeIf { it.contains('.') } ?: throw IOException("Non lo conosco per nome. Scrivi l'indirizzo del sito, per esempio ansa.it")
    KNOWN.firstOrNull { !it.kind.video && URI(it.ref).host.removePrefix("www.") == host.removePrefix("www.") }?.let { return it }
    val name = host.removePrefix("www.")
    try {
        val page = download(address, max = 1_000_000)
        val html = String(page)
        fun feed(url: String) = Source(meta(html, "og:site_name") ?: name, Kind.RSS, url)
        if (html.contains("<rss") || html.contains("<feed")) return Source(name, Kind.RSS, address).also { if (parseFeed(page, it).isEmpty()) throw IOException("vuoto") }
        Regex("<link\\b[^>]*application/(rss|atom)\\+xml[^>]*>").findAll(html).mapNotNull { Regex("href\\s*=\\s*[\"']([^\"']+)").find(it.value)?.groupValues?.get(1) }.firstOrNull()?.let {
            val s = feed(URL(URL(address), unescape(it)).toString())
            if (items(s, "").isNotEmpty()) return s
        }
    } catch (_: IOException) {
    } catch (_: XmlPullParserException) {
    }
    // Il sito non offre un elenco da leggere: si passa da Google News, senza copertine.
    val s = Source(name, Kind.GOOGLE, "site:$name when:7d")
    if (items(s, "").isEmpty()) throw IOException("Non ho trovato articoli di $name")
    return s
}

suspend fun findChannel(typed: String): Source {
    KNOWN.firstOrNull { it.kind == Kind.CHANNEL && plain(it.name) == plain(typed) }?.let { return it }
    val id = Regex("UC[A-Za-z0-9_-]{22}").find(typed)?.value ?: run {
        val handle = Regex("@([^/?\\s]+)").find(typed)?.groupValues?.get(1) ?: typed.filterNot { it.isWhitespace() }
        val page = try { String(download("https://www.youtube.com/@${q(handle)}")) } catch (e: HttpError) { throw IOException("Non trovo questo canale. Apri il canale su YouTube, tocca Condividi e incolla qui il link") }
        Regex("(channel_id=|externalId\":\"|/channel/)(UC[A-Za-z0-9_-]{22})").find(page)?.groupValues?.get(2) ?: throw IOException("YouTube non mi ha detto quale canale è. Incolla il link che contiene /channel/")
    }
    val bytes = download("https://www.youtube.com/feeds/videos.xml?channel_id=$id")
    val name = Regex("<title>([^<]+)</title>").find(String(bytes))?.groupValues?.get(1)?.let(::unescape) ?: typed
    return Source(name, Kind.CHANNEL, id).also { if (parseFeed(bytes, it).isEmpty()) throw IOException("Il canale \"$name\" non ha video da mostrare") }
}
