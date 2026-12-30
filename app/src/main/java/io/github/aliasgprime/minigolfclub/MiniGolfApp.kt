package io.github.aliasgprime.minigolfclub

import android.app.Application
import io.github.aliasgprime.minigolfclub.donnees.Depot
import io.github.aliasgprime.minigolfclub.donnees.MiseAJour
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class MiniGolfApp : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val depot by lazy { Depot(filesDir, scope) }
    val miseAJour by lazy { MiseAJour(this, BuildConfig.VERSION_NAME, scope) }
}
