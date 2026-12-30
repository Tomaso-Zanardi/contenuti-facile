package it.contenutifacile

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Surface
import android.view.View
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ActivityScenario
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Disegna le schermate vere in app/build/shots, con contenuti inventati, e prova i gesti principali. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w360dp-h780dp-notnight-xhdpi")
class ScreenshotTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun art(i: Int) = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(listOf(0xFFBFE0EE, 0xFFF3C98B, 0xFFC8D3DE, 0xFF2C2350)[i % 4].toInt())
        p.color = listOf(0xFF2F7A48, 0xFF4B4039, 0xFF5D7085, 0xFFE9DFA8)[i % 4].toInt()
        if (i % 4 == 3) c.drawCircle(420f, 150f, 80f, p) else c.drawRect(0f, 230f, 640f, 360f, p)
        p.color = Color.WHITE; c.drawCircle(180f, 200f, 40f, p)
    }

    private val now = System.currentTimeMillis()
    private val choices = Settings(listOf(Interest("Golf", Weight.MORE), Interest("Gattini"), Interest("Cronaca", Weight.LESS)), listOf(Source("Giornale Esempio", Kind.RSS, "a"), Source("Canale di Caio", Kind.CHANNEL, "b"), Source("Canale di Sempronio", Kind.CHANNEL, "c")))
    private fun list(day: String) = Edition(day, listOf(
        Item("https://e/1", "Il piccolo circolo di golf che ha riaperto dopo vent'anni", "Giornale Esempio", false, now - 7_200_000, "0", why = "Golf"),
        Item("https://e/2", "Che cosa è successo ieri in centro città", "Quotidiano di Prova", false, now - 9_000_000, "2", why = "Cronaca"),
        Item("https://e/3", "La gara di domenica, buca per buca", "Rivista Finta", false, now - 90_000_000, null, why = "Golf"),
        Item("https://e/4", "Una biblioteca che resta aperta di notte, e chi ci va davvero quando tutti gli altri dormono", "Giornale Esempio", false, now - 90_000_000, "2", why = "Giornale Esempio"),
        Item("https://e/5", "Come si fotografa la Luna con un telefono", "Rivista della Scienza", false, now - 99_000_000, "3", why = "Qualcosa di diverso", different = true),
        Item("https://v/1", "Tre gattini scoprono le scale per la prima volta", "Canale di Caio", true, now - 90_000_000, "1", why = "Gattini"),
        Item("https://v/2", "Cinque errori da non fare sul green", "Canale di Sempronio", true, now - 260_000_000, "0", why = "Golf"),
        Item("https://v/3", "Perché la Luna sembra più grande all'orizzonte", "Scienza Inventata", true, now - 260_000_000, "3", why = "Qualcosa di diverso", different = true),
    ), listOf("Quotidiano di Prova"), setOf("https://e/2"))

    private fun start(s: Settings?, minutes: Long = 0, body: (ActivityScenario<MainActivity>, Store) -> Unit) {
        val store = (RuntimeEnvironment.getApplication() as App).store
        store.cover = { art(it.toInt()) }
        if (s != null) store.show(s, list(store.today()), Usage(store.today(), minutes * 60_000))
        ActivityScenario.launch(MainActivity::class.java).use { body(it, store) }
    }

    private fun snap(a: ActivityScenario<MainActivity>, name: String, wait: Boolean = true) {
        if (wait) compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        a.onActivity { act ->
            val v = act.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            PixelCopy.request(act.window, b, {}, Handler(Looper.getMainLooper()))
            shadowOf(Looper.getMainLooper()).idle()
            // Una finestra di dialogo o un menù è una finestra a parte: si copia anche quella, al suo posto.
            val global = Class.forName("android.view.WindowManagerGlobal")
            @Suppress("UNCHECKED_CAST")
            val roots = global.getDeclaredField("mViews").apply { isAccessible = true }.get(global.getMethod("getInstance").invoke(null)) as List<View>
            for (w in roots.filter { it !== v && it.isShown && it.width > 0 }) {
                val root = View::class.java.getMethod("getViewRootImpl").invoke(w)!!
                val part = Bitmap.createBitmap(w.width, w.height, Bitmap.Config.ARGB_8888)
                PixelCopy.request(root.javaClass.getDeclaredField("mSurface").apply { isAccessible = true }.get(root) as Surface, part, {}, Handler(Looper.getMainLooper()))
                shadowOf(Looper.getMainLooper()).idle()
                val at = IntArray(2).also(w::getLocationOnScreen)
                Canvas(b).drawBitmap(part, at[0].toFloat(), at[1].toFloat(), null)
            }
            File("build/shots").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun screens(tag: String) = start(choices) { a, store ->
        snap(a, "$tag-1-articoli")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(5); snap(a, "$tag-2-fine")
        compose.onNodeWithText("Video 3").performClick(); snap(a, "$tag-3-video")
        compose.onNodeWithText("Le tue scelte").performClick(); snap(a, "$tag-4-scelte")
        compose.onNodeWithText("Il diverso arriva da").performScrollTo(); snap(a, "$tag-5-regola")
        compose.onNodeWithText("Chiave YouTube, facoltativa").performScrollTo(); snap(a, "$tag-6-youtube")
    }

    @Test fun normal() = screens("a")

    @Test fun bigText() { RuntimeEnvironment.setFontScale(1.5f); screens("b") }

    @Test fun firstTime() = start(null) { a, _ ->
        snap(a, "c-1-prima-volta")
        compose.onNodeWithText("Aggiungi almeno una scelta").assertExists()
    }

    @Test fun timeUp() = start(choices, 30) { a, store ->
        snap(a, "c-2-tempo")
        compose.onNodeWithText("Sei qui da 30 minuti").assertExists()
        compose.onNodeWithText("Ancora 10 minuti").performClick(); compose.waitForIdle()
        assertTrue(!store.due)
        assertEquals(0, compose.onAllNodesWithText("Ancora 10 minuti").fetchSemanticsNodes().size)
        compose.onNodeWithText("Oggi").assertExists()
    }

    /** Toccare un contenuto apre proprio il suo indirizzo, fuori dall'app. */
    @Test fun tapOpensTheRealPage() = start(choices) { a, store ->
        compose.onNodeWithText("Il piccolo circolo di golf che ha riaperto dopo vent'anni").performClick(); compose.waitForIdle()
        a.onActivity { assertEquals("https://e/1", shadowOf(it).nextStartedActivity.dataString) }
        assertTrue("https://e/1" in store.edition.opened)
    }

    @Test fun weightMenu() = start(choices) { a, _ ->
        compose.onNodeWithText("Le tue scelte").performClick()
        compose.onNodeWithText("Gattini").performClick(); snap(a, "c-3-menu")
        compose.onNodeWithText("Di più").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Gattini  +").assertExists()
    }

    /** Solo il disegno: qui un campo con il cursore dentro non lascia mai fermo lo schermo. Il resto è in NetTest. */
    @Test fun addDialog() = start(null) { a, _ ->
        compose.onAllNodesWithText("+ Aggiungi")[1].performClick()
        repeat(40) { shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(16)); compose.mainClock.advanceTimeByFrame() }
        snap(a, "c-4-aggiungi", wait = false)
    }
}
