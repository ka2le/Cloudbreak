package dev.kalle.discgolfdrizzle

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.awaitCancellation

class MainActivity: ComponentActivity() {
    override fun onResume() {
        super.onResume()
        ForecastNotifications.sync(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle=SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            val model: DrizzleViewModel = viewModel()
            androidx.compose.runtime.DisposableEffect(model) {
                val job = lifecycleScope.launch {
                    repeatOnLifecycle(Lifecycle.State.STARTED) {
                        model.start()
                        try { awaitCancellation() } finally { model.stop() }
                    }
                }
                onDispose { job.cancel() }
            }
            LocalizedInterface { DrizzleApp(model) }
        }
    }
}
