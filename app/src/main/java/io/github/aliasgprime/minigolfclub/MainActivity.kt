package io.github.aliasgprime.minigolfclub

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.aliasgprime.minigolfclub.ui.Application
import io.github.aliasgprime.minigolfclub.ui.ThemeMiniGolf

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val app = application as MiniGolfApp
        setContent { ThemeMiniGolf { Application(app.depot, app.miseAJour) } }
    }
}
