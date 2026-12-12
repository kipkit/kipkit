package dev.kipkit.launcher

import android.app.Application
import dev.kipkit.launcher.runtime.RuntimeHost
import dev.kipkit.launcher.runtime.RuntimeHostProvider

class KipkitApplication :
    Application(),
    RuntimeHostProvider {
    lateinit var container: AppContainer
        private set

    override val runtimeHost: RuntimeHost get() = container.runtimeHost

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
