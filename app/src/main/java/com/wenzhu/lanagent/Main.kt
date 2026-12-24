package com.wenzhu.lanagent

import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.wenzhu.lanagent.ui.WenzhuOrb

/** 入口：一个看不见的体积窗口，里面只有一颗 3D 的球（叫文竹）。 */
fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme {
                WenzhuOrb()
            }
        }
    }
