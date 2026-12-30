package it.contenutifacile

import android.graphics.Bitmap
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.roundToInt

private val Ink = Color(0xFF14201C)
private val Muted = Color(0xFF5C6B65)
private val Line = Color(0xFFD6DFDB)
private val Edge = Color(0xFFAFC0B8)
private val Act = Color(0xFF0B6B4F)
private val New = Color(0xFF6A3FB0)

@Composable
fun Look(content: @Composable () -> Unit) = MaterialTheme(
    lightColorScheme(
        primary = Act, onPrimary = Color.White, background = Color.White, surface = Color.White, onBackground = Ink, onSurface = Ink,
        onSurfaceVariant = Muted, outline = Edge, outlineVariant = Line, surfaceContainerHigh = Color.White, surfaceContainer = Color.White,
        surfaceContainerHighest = Line, secondaryContainer = Line,
    ),
) { Surface(Modifier.fillMaxSize(), color = Color.White) { Box(Modifier.safeDrawingPadding()) { content() } } }

private fun headline(size: Int) = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = size.sp, lineHeight = (size * 1.2f).sp, color = Ink)
private val Small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, color = Muted)
private val Strong = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Ink)
private val Big = TextStyle(fontSize = 25.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, color = Ink)

// ---- Oggi

@Composable
fun Today(store: Store, onChoices: () -> Unit, onOpen: (Item) -> Unit) {
    var video by rememberSaveable { mutableStateOf(false) }
    val e = store.edition
    val shown = e.items.filter { it.video == video }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 6.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (e.day == store.today() || e.day.isEmpty()) "Oggi" else "Ultima lista", Modifier.weight(1f), style = Big)
            TextButton(onChoices) { Text("Le tue scelte") }
        }
        Row(Modifier.padding(horizontal = 6.dp)) {
            for (v in listOf(false, true)) {
                val n = e.items.count { it.video == v }
                Column(Modifier.width(IntrinsicSize.Max).clickable(role = Role.Tab) { video = v }.semantics { selected = video == v }.padding(horizontal = 12.dp)) {
                    Text(if (v) "Video $n" else "Articoli $n", Modifier.padding(vertical = 12.dp), color = if (v == video) Ink else Muted, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (v == video) Act else Color.Transparent))
                }
            }
        }
        HorizontalDivider(color = Line)
        if (store.loading) LinearProgressIndicator(Modifier.fillMaxWidth().semantics { contentDescription = "Sto cercando i contenuti" })
        // Una posizione per pagina: passare da Articoli a Video non fa perdere il segno.
        val places = listOf(rememberLazyListState(), rememberLazyListState())
        LazyColumn(Modifier.fillMaxSize(), places[if (video) 1 else 0], contentPadding = PaddingValues(18.dp, 16.dp, 18.dp, 28.dp)) {
            store.problem?.let { item { Note(it, "Riprova", store::refresh) } }
            itemsIndexed(shown, key = { _, i -> i.url }) { n, i ->
                val read = i.url in e.opened
                if (video) Film(store, i, read, onOpen) else if (n == 0 && !i.different && i.image != null) Front(store, i, read, onOpen) else Brief(store, i, read, n > 0, onOpen)
            }
            item { End(store, video, shown.size, onChoices) }
        }
    }
}

@Composable
private fun End(store: Store, video: Boolean, n: Int, onChoices: () -> Unit) = Column(Modifier.padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val s = store.settings
    HorizontalDivider(color = Line)
    if (store.loading) Text("Sto cercando i contenuti di oggi…", style = Small.copy(fontSize = 15.sp))
    else {
        Text(if (n > 0) "Per oggi è tutto" else if (video) "Nessun video per oggi" else "Nessun articolo per oggi", style = headline(21))
        val asked = if (video) s.total / 2 else s.total - s.total / 2
        if (n < asked && store.problem == null) Text(
            if (n == 0 && s.sources.none { it.kind.video == video } && video) "Aggiungi un canale YouTube nelle tue scelte."
            else "Ne avevi chiesti $asked, ma le tue fonti non hanno altro di nuovo.", style = Small.copy(fontSize = 15.sp),
        )
        if (n > 0) Text("Domani ne trovi di nuovi.", style = Small.copy(fontSize = 15.sp))
    }
    if (store.edition.failed.isNotEmpty()) Note("Non sono riuscito a leggere: ${store.edition.failed.joinToString(", ")}.", if (store.loading) null else "Riprova", store::refresh)
    else if (!store.loading) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(store::refresh) { Text("Aggiorna") }
        TextButton(onChoices) { Text("Cambia le scelte") }
    }
}

@Composable
private fun Note(text: String, action: String?, onAction: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xFFFFF1DC)).padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f).padding(vertical = 6.dp), fontSize = 15.sp, lineHeight = 20.sp)
        action?.let { TextButton(onAction) { Text(it) } }
    }

@Composable
private fun Cover(store: Store, i: Item, modifier: Modifier) {
    val url = i.image ?: return
    var failed by remember(url) { mutableStateOf(false) }
    val picture by produceState<Bitmap?>(null, url) { value = store.cover(url); failed = value == null }
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(Color(0xFFEDF2EF)), Alignment.Center) {
        picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        if (failed) Text("Senza immagine", Modifier.padding(4.dp), style = Small, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Credit(i: Item, read: Boolean) = Text(buildAnnotatedString {
    append(i.source)
    if (i.time > 0) append(", " + DateUtils.getRelativeTimeSpanString(i.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString().lowercase())
    if (read) append(", aperto")
    // Se la fonte e il motivo sono lo stesso nome, una volta basta.
    if (i.why != i.source) { append(". "); withStyle(SpanStyle(color = if (i.different) New else Act, fontWeight = FontWeight.SemiBold)) { append(i.why) } }
}, Modifier.padding(top = 5.dp), style = Small)

/** La riga viola di "qualcosa di diverso", o niente. */
@Composable
private fun Framed(i: Item, onOpen: (Item) -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clickable(onClickLabel = "Apri") { onOpen(i) }.padding(vertical = 13.dp)) {
        if (i.different) { Box(Modifier.fillMaxHeight().width(4.dp).background(New)); Spacer(Modifier.width(10.dp)) }
        Column(Modifier.weight(1f), content = content)
    }

@Composable
private fun Front(store: Store, i: Item, read: Boolean, onOpen: (Item) -> Unit) = Framed(i, onOpen) {
    Cover(store, i, Modifier.fillMaxWidth().aspectRatio(1.9f))
    Text(i.title, Modifier.padding(top = 11.dp), style = headline(25), color = if (read) Muted else Ink)
    Credit(i, read)
}

@Composable
private fun Brief(store: Store, i: Item, read: Boolean, line: Boolean, onOpen: (Item) -> Unit) = Column {
    if (line) HorizontalDivider(color = Line)
    Framed(i, onOpen) {
        Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            Column(Modifier.weight(1f)) {
                Text(i.title, style = headline(18), color = if (read) Muted else Ink)
                Credit(i, read)
            }
            Cover(store, i, Modifier.size(96.dp, 76.dp))
        }
    }
}

@Composable
private fun Film(store: Store, i: Item, read: Boolean, onOpen: (Item) -> Unit) = Framed(i, onOpen) {
    Cover(store, i, Modifier.fillMaxWidth().aspectRatio(16 / 9f))
    Text(i.title, Modifier.padding(top = 9.dp), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp, color = if (read) Muted else Ink)
    Credit(i, read)
}

// ---- Il tempo

@Composable
fun TimeUp(store: Store, onClose: () -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 40.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
) {
    val seen = store.edition.opened.size
    Text("Sei qui da ${store.usage.used / 60_000} minuti", style = headline(31), textAlign = TextAlign.Center)
    Text(
        "È il tempo che avevi scelto per oggi." + when (seen) { 0 -> ""; 1 -> " Hai aperto un contenuto."; else -> " Hai aperto $seen contenuti." },
        fontSize = 17.sp, lineHeight = 24.sp, color = Muted, textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(4.dp))
    Button(onClose, Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(9.dp)) { Text("Chiudi l'app", fontSize = 16.sp) }
    OutlinedButton(store::tenMore, Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, Edge)) { Text("Ancora 10 minuti", fontSize = 16.sp, color = Ink) }
}

// ---- Le scelte

private val Draft = Saver<Settings, String>({ it.json() }, { settings(it) })
private val EVERY = listOf(0, 10, 5, 4, 3, 2)

private enum class Adding { INTEREST, PAPER, DIFFERENT }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choices(saved: Settings, onSave: (Settings) -> Unit) {
    var s by rememberSaveable(stateSaver = Draft) { mutableStateOf(saved) }
    var adding by rememberSaveable { mutableStateOf<Adding?>(null) }
    Column(Modifier.fillMaxSize()) {
        Text("Le tue scelte", Modifier.padding(18.dp, 14.dp, 18.dp, 6.dp), style = Big)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp)) {
            Text("Scrivi che cosa ti piace, i giornali che leggi e i canali che segui.", style = Small.copy(fontSize = 15.sp))
            Text("Interessi", style = Strong)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in s.interests) Chip(i.word, i.weight, { w -> s = s.copy(interests = s.interests.map { if (it == i) it.copy(weight = w) else it }) }) { s = s.copy(interests = s.interests - i) }
                Add { adding = Adding.INTEREST }
            }
            Text("Giornali e canali", style = Strong)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in s.sources) Chip(i.name, i.weight, { w -> s = s.copy(sources = s.sources.map { if (it == i) it.copy(weight = w) else it }) }) { s = s.copy(sources = s.sources - i) }
                Add { adding = Adding.PAPER }
            }
            Level("Quanti contenuti", "${s.total} al giorno", s.total / 2f, 2f..20f, 17) { s = s.copy(total = it.roundToInt() * 2) }
            Level("Qualcosa di diverso", if (s.every == 0) "Mai" else "1 su ${s.every}", EVERY.indexOf(s.every).toFloat(), 0f..5f, 4) { s = s.copy(every = EVERY[it.roundToInt()]) }
            Level("Avvisami dopo", if (s.minutes == 0) "Mai" else "${s.minutes} minuti", s.minutes / 5f, 0f..24f, 23) { s = s.copy(minutes = it.roundToInt() * 5) }

            HorizontalDivider(color = Line)
            Text("Come sceglie l'app", style = Strong)
            Text(rule(s), fontSize = 15.sp, lineHeight = 22.sp)
            if (s.every > 0) {
                Text("Il diverso arriva da", style = Strong)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (i in s.different) Chip(i.name, Weight.NORMAL, null, New) { s = s.copy(different = s.different - i) }
                    Add(New) { adding = Adding.DIFFERENT }
                }
            }
            HorizontalDivider(color = Line)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Cerca i tuoi interessi anche in altri giornali", style = Strong)
                    Text("Con Google News. Questi articoli arrivano senza copertina, e l'app non può sapere se sono a pagamento.", Modifier.padding(top = 3.dp), style = Small)
                }
                Switch(s.elsewhere, { s = s.copy(elsewhere = it) }, Modifier.semantics { contentDescription = "Cerca anche in altri giornali" })
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Sono abbonato: mostra anche gli articoli a pagamento", style = Strong)
                    Text("Entra una volta col tuo account nel sito del giornale, nel browser di questo telefono, o nella sua app. Gli articoli si aprono lì. Questa app non chiede e non vede la tua password.", Modifier.padding(top = 3.dp), style = Small)
                }
                Switch(s.paid, { s = s.copy(paid = it) }, Modifier.semantics { contentDescription = "Mostra anche gli articoli a pagamento" })
            }
            Text("Cerca i tuoi interessi in tutto YouTube", style = Strong)
            Text(
                "Per esempio una persona, su qualunque canale. Serve una chiave gratuita di YouTube, che si crea con un account Google su console.cloud.google.com (\"YouTube Data API v3\"). " +
                    "Senza chiave, nei video l'app cerca i tuoi interessi solo nei canali che segui.", style = Small,
            )
            OutlinedTextField(s.youtubeKey, { s = s.copy(youtubeKey = it.trim()) }, Modifier.fillMaxWidth(), label = { Text("Chiave YouTube, facoltativa") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
            Text("Le tue scelte restano su questo telefono. Per cercare, l'app scrive i tuoi interessi a Google News e, se metti la chiave, a YouTube.", Modifier.padding(bottom = 14.dp), style = Small)
        }
        val any = s.interests.isNotEmpty() || s.sources.isNotEmpty()
        Button({ onSave(s) }, Modifier.fillMaxWidth().padding(18.dp, 8.dp).heightIn(min = 50.dp), enabled = any, shape = RoundedCornerShape(9.dp)) { Text(if (any) "Salva" else "Aggiungi almeno una scelta", fontSize = 16.sp) }
    }
    when (adding) {
        Adding.INTEREST -> AddInterest({ adding = null }) { w -> if (s.interests.none { plain(it.word) == plain(w) }) s = s.copy(interests = s.interests + Interest(w)); adding = null }
        Adding.PAPER -> AddSource("Giornale o canale", { adding = null }) { n -> if (s.sources.none { it.ref == n.ref }) s = s.copy(sources = s.sources + n); adding = null }
        Adding.DIFFERENT -> AddSource("Una fonte diversa dalle tue", { adding = null }) { n -> if (s.different.none { it.ref == n.ref }) s = s.copy(different = s.different + n); adding = null }
        null -> {}
    }
}

/** La regola, detta con i valori scelti. */
fun rule(s: Settings) = buildString {
    append("Ogni interesse, giornale e canale mette un contenuto a turno, dal più recente. Tocca un nome per dargli più o meno spazio. ")
    append("Metà articoli e metà video, senza doppioni. ")
    append(if (s.paid) "Ci sono anche gli articoli a pagamento. " else "Gli articoli che il sito dichiara a pagamento restano fuori. ")
    append(if (s.every == 0) "Niente fuori dalle tue scelte." else "Un posto ogni ${s.every} è per qualcosa di diverso: viene da fonti che non segui e non parla dei tuoi interessi.")
}

@Composable
private fun Chip(name: String, weight: Weight, onWeight: ((Weight) -> Unit)?, color: Color = Act, onRemove: () -> Unit) = Box {
    var open by remember { mutableStateOf(false) }
    Text(
        name + when (weight) { Weight.LESS -> "  −"; Weight.NORMAL -> ""; Weight.MORE -> "  +" },
        Modifier.clip(RoundedCornerShape(20.dp)).border(1.dp, if (weight == Weight.MORE) color else Edge, RoundedCornerShape(20.dp)).clickable(onClickLabel = "Cambia o togli") { open = true }.padding(15.dp, 12.dp),
        fontSize = 15.sp, color = if (weight == Weight.LESS) Muted else Ink, fontWeight = if (weight == Weight.MORE) FontWeight.SemiBold else FontWeight.Normal,
    )
    DropdownMenu(open, { open = false }) {
        if (onWeight != null) for (w in Weight.entries.reversed())
            DropdownMenuItem({ Text(w.label, fontWeight = if (w == weight) FontWeight.SemiBold else FontWeight.Normal, color = if (w == weight) Act else Ink) }, { onWeight(w); open = false })
        DropdownMenuItem({ Text("Togli", color = Color(0xFFA32D1B)) }, { onRemove(); open = false })
    }
}

@Composable
private fun Add(color: Color = Act, onClick: () -> Unit) = Text(
    "+ Aggiungi", Modifier.clip(RoundedCornerShape(20.dp)).border(1.dp, color, RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick).padding(15.dp, 12.dp),
    fontSize = 15.sp, color = color, fontWeight = FontWeight.SemiBold,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Level(name: String, value: String, at: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Float) -> Unit) = Column {
    HorizontalDivider(Modifier.padding(bottom = 12.dp), color = Line)
    Row { Text(name, Modifier.weight(1f), style = Strong); Text(value, color = Act, fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
    val colors = SliderDefaults.colors(inactiveTrackColor = Line, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent)
    Slider(
        at, onChange, Modifier.semantics { contentDescription = "$name: $value" }, valueRange = range, steps = steps, colors = colors,
        thumb = { Box(Modifier.size(24.dp).background(Act, CircleShape)) },
        track = { SliderDefaults.Track(it, Modifier.height(6.dp), colors = colors, drawStopIndicator = null, thumbTrackGapSize = 0.dp) },
    )
}

@Composable
private fun AddInterest(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var word by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismiss, { TextButton({ onAdd(word.trim()) }, enabled = plain(word).isNotBlank()) { Text("Aggiungi") } }, dismissButton = { TextButton(onDismiss) { Text("Annulla") } },
        title = { Text("Un interesse") },
        text = { OutlinedTextField(word, { word = it }, label = { Text("Per esempio golf, gattini, una persona") }, singleLine = true) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddSource(title: String, onDismiss: () -> Unit, onAdd: (Source) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    var video by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismiss,
        {
            TextButton({
                busy = true; error = null
                scope.launch {
                    try { onAdd(if (video) findChannel(typed.trim()) else findPaper(typed.trim())) }
                    catch (e: IOException) { error = e.message?.takeIf { ' ' in it && !it.startsWith("Unable") && !it.startsWith("risposta") } ?: "Non riesco a leggerlo. Controlla il nome e la connessione." }
                    catch (_: org.xmlpull.v1.XmlPullParserException) { error = "Il sito ha risposto qualcosa che non so leggere." }
                    busy = false
                }
            }, enabled = !busy && typed.isNotBlank()) { Text(if (busy) "Cerco…" else "Aggiungi") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Annulla") } },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (v in listOf(false, true)) Text(
                        if (v) "Canale YouTube" else "Giornale",
                        Modifier.clip(RoundedCornerShape(20.dp)).border(if (v == video) 2.dp else 1.dp, if (v == video) Act else Edge, RoundedCornerShape(20.dp)).clickable(role = Role.RadioButton) { video = v; error = null }.semantics { selected = v == video }.padding(14.dp, 11.dp),
                        fontSize = 15.sp, color = Ink, fontWeight = if (v == video) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
                OutlinedTextField(typed, { typed = it; error = null }, label = { Text(if (video) "Nome del canale o link" else "Nome o indirizzo del sito") }, singleLine = true, isError = error != null)
                Text(error ?: if (video) "Per esempio Nova Lectio" else "Per esempio Il Post, oppure ansa.it", style = Small, color = if (error != null) Color(0xFFA32D1B) else Muted)
            }
        },
    )
}
