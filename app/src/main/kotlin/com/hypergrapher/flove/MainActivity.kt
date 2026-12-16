package com.hypergrapher.flove

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.hypergrapher.flove.core.designsystem.FloveTheme
import com.hypergrapher.flove.start.AppStartState
import com.hypergrapher.flove.start.AppStartViewModel
import dagger.hilt.android.AndroidEntryPoint

// AppCompatActivity (not ComponentActivity) so per-app languages work on API 26-32 (M16 adds the switch).
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val startViewModel: AppStartViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { startViewModel.state.value is AppStartState.Loading }
        super.onCreate(savedInstanceState)
        // Dark app: transparent bars with light icons on every API level.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            FloveTheme {
                FloveApp(startViewModel)
            }
        }
    }
}
