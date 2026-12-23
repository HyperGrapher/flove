package com.hypergrapher.flove.feature.devtools

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import com.hypergrapher.flove.core.designsystem.AnimationsSetting
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.core.designsystem.LocalAnimationsEnabled

/** Debug-only entry point that shows every design-system component. */
class GalleryActivity : ComponentActivity() {
    private val animations by lazy { AnimationsSetting(contentResolver) }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalAnimationsEnabled provides animations.enabled) {
                FloveTheme { ComponentGalleryScreen() }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        animations.start()
    }

    override fun onStop() {
        animations.stop()
        super.onStop()
    }
}
