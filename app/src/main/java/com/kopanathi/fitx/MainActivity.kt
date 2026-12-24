package com.kopanathi.fitx

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.kopanathi.fitx.ui.App
import com.kopanathi.fitx.ui.FitxTheme
import com.kopanathi.fitx.ui.Model

class MainActivity : ComponentActivity() {
    private val model: Model by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent { FitxTheme { App(model) } }
    }

    override fun onStart() {
        super.onStart()
        model.trainer.resume()
        model.refreshDay()
        model.cloud.wake()
    }

    override fun onStop() {
        model.trainer.pause()
        model.live.background()
        super.onStop()
    }
}
