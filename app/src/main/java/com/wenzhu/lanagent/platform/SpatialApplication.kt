package com.wenzhu.lanagent.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.wenzhu.lanagent.core.Session
import com.wenzhu.lanagent.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // 耳朵和线先活起来，跟窗口在不在没关系
        Session.start(this)
        launch(::mainApp)
    }
}
