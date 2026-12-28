package org.wayfind.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/** M0 placeholder. Screens arrive from M2 on (03 §9). */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val keyStatus = if (BuildConfig.STADIA_API_KEY.isNotBlank()) "Stadia key configured" else "No Stadia key"
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Wayfind\n$keyStatus", style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
        }
    }
}
