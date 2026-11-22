package io.github.xkazm04.dp.app

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import io.github.xkazm04.dp.mainApp
import io.github.xkazm04.dp.state.BlueprintStore

class DpApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        BlueprintStore.init(this)
        launch(::mainApp)
    }
}
