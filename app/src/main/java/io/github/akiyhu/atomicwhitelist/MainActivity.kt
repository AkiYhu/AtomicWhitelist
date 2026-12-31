package io.github.akiyhu.atomicwhitelist

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.akiyhu.atomicwhitelist.data.AppViewModel
import io.github.akiyhu.atomicwhitelist.data.UiStyle
import io.github.akiyhu.atomicwhitelist.ui.AppPickerScreen
import io.github.akiyhu.atomicwhitelist.ui.MaterialHome
import io.github.akiyhu.atomicwhitelist.ui.MiuixHome
import io.github.akiyhu.atomicwhitelist.ui.theme.AppTheme
import io.github.akiyhu.atomicwhitelist.ui.theme.isThemeDark

class MainActivity : ComponentActivity() {
    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val theme = viewModel.theme
            val isDark = isThemeDark(theme)

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            AppTheme(theme) {
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }

                if (viewModel.pickerMode != null) {
                    AppPickerScreen(viewModel)
                } else {
                    Crossfade(targetState = theme.uiStyle, label = "uiStyle") { style ->
                        when (style) {
                            UiStyle.MIUIX -> MiuixHome(viewModel, selectedTab) { selectedTab = it }
                            UiStyle.MD3 -> MaterialHome(viewModel, selectedTab) { selectedTab = it }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshHost()
    }
}
