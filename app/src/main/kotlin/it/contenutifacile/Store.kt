package it.contenutifacile

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate

class App : Application() {
    val store by lazy { Store(this) }
}

/** Tutto lo stato dell'app. Sta nelle preferenze e nella cache del telefono, e da nessun'altra parte. */
class Store(app: Application) {
    private val prefs = app.getSharedPreferences("contenuti", 0)
    private val covers = File(app.cacheDir, "copertine").apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    var settings by mutableStateOf(prefs.getString("settings", null)?.let { runCatching { settings(it) }.getOrNull() } ?: Settings()); private set
    var edition by mutableStateOf(prefs.getString("edition", null)?.let { runCatching { edition(it) }.getOrNull() } ?: Edition()); private set
    var usage by mutableStateOf(Usage(prefs.getString("day", "")!!, prefs.getLong("used", 0), prefs.getLong("extra", 0))); private set
    var loading by mutableStateOf(false); private set
    /** Perché l'ultimo aggiornamento non è riuscito. */
    var problem by mutableStateOf<String?>(null); private set

    val ready get() = settings.interests.isNotEmpty() || settings.sources.isNotEmpty()
    val due get() = usage.due(settings.minutes)

    fun today(): String = LocalDate.now().toString()

    /** Una volta al giorno da sola; prima, solo se viene chiesto. */
    fun open() {
        if (ready && edition.day != today() && job?.isActive != true) refresh()
    }

    fun save(s: Settings) {
        settings = s
        prefs.edit().putString("settings", s.json()).apply()
        if (ready) refresh() else { job?.cancel(); loading = false; put(Edition()) }
    }

    fun refresh() {
        job?.cancel()
        loading = true
        problem = null
        job = scope.launch {
            val day = today()
            val old = edition
            // Quel che è uscito nei giorni scorsi non torna. I video sì, finché non vengono aperti.
            // Nello stesso giorno non cambia: aggiornare non deve diventare un modo per averne all'infinito.
            var seen = prefs.getString("seen", "")!!.lines().filter { it.isNotBlank() }
            if (old.day != day) seen = (seen + old.items.filter { !it.video || it.url in old.opened }.map { it.url }).distinct().takeLast(1000)
            val got = withContext(Dispatchers.Default) { build(settings, day, seen.toSet()) }
            if (got.items.isEmpty() && got.failed.isNotEmpty()) {
                problem = "Non sono riuscito a leggere nessuna fonte. Controlla la connessione e riprova."
            } else {
                prefs.edit().putString("seen", seen.joinToString("\n")).apply()
                put(got.copy(opened = if (old.day == day) old.opened else emptySet()))
                withContext(Dispatchers.IO) { covers.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 3 * 86_400_000L }?.forEach { it.delete() } }
            }
            loading = false
        }
    }

    private fun put(e: Edition) {
        edition = e
        prefs.edit().putString("edition", e.json()).apply()
    }

    fun opened(i: Item) = put(edition.copy(opened = edition.opened + i.url))

    fun spend(ms: Long) = put(usage.plus(ms, today()))
    fun tenMore() = put(usage.extend(settings.minutes, 10))
    private fun put(u: Usage) {
        usage = u
        prefs.edit().putString("day", u.day).putLong("used", u.used).putLong("extra", u.extra).apply()
    }

    /** La copertina originale, grande quanto serve. Resta tre giorni nella cache. */
    var cover: suspend (String) -> Bitmap? = { url ->
        withContext(Dispatchers.IO) {
            val file = File(covers, java.security.MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString("") { "%02x".format(it) })
            try {
                val bytes = if (file.exists()) file.readBytes() else download(url, max = 8_000_000).also { file.writeBytes(it) }
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
                var sample = 1
                while (size.outWidth / (sample * 2) >= 900) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            } catch (_: IOException) {
                null
            }
        }
    }

    /** Solo per le prove. */
    internal fun show(s: Settings, e: Edition, u: Usage = Usage()) { settings = s; edition = e; usage = u }
}
