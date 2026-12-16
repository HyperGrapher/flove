package com.hypergrapher.flove.feature.devtools

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/** Debug-only entry point that shows every design-system component. */
class GalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            com.hypergrapher.flove.core.designsystem
                .FloveTheme { ComponentGalleryScreen() }
        }
    }
}
