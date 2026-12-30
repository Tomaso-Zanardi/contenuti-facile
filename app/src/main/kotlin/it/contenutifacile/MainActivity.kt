package it.contenutifacile

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val light = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(light, light)
        val store = (application as App).store
        lifecycleScope.launch {
            // Conta solo il tempo con l'app davanti: un video visto su YouTube non è tempo passato qui.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                store.open()
                var last = SystemClock.elapsedRealtime()
                while (true) {
                    delay(5_000)
                    val now = SystemClock.elapsedRealtime()
                    store.spend(now - last)
                    last = now
                }
            }
        }
        setContent {
            Look {
                var choosing by rememberSaveable { mutableStateOf(!store.ready) }
                when {
                    store.due -> { BackHandler { finishAndRemoveTask() }; TimeUp(store, onClose = ::finishAndRemoveTask) }
                    choosing -> { BackHandler(store.ready) { choosing = false }; Choices(store.settings, onSave = { store.save(it); choosing = !store.ready }) }
                    else -> Today(store, onChoices = { choosing = true }, onOpen = { store.opened(it); show(it.url) })
                }
            }
        }
    }

    private fun show(url: String) = try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, "Nessuna app può aprire questo link", Toast.LENGTH_LONG).show()
    }
}
