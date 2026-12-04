package io.github.xkazm04.dp.app

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import io.github.xkazm04.dp.mainApp
import io.github.xkazm04.dp.state.BlueprintStore
import io.github.xkazm04.dp.ui.common.Palette

class DpApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Palette.restore(this)
        BlueprintStore.init(this)
        launch(::mainApp)
    }
}
