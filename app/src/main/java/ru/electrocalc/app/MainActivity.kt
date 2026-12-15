package ru.electrocalc.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import ru.electrocalc.app.ui.navigation.AppNavHost
import ru.electrocalc.app.ui.theme.ElectroCalcTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var intentBridge: IntentBridge

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        intentBridge.onIntent(intent)
        setContent {
            ElectroCalcTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AppNavHost(onRequestImport = { intentBridge.requestImport(this) })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intentBridge.onIntent(intent)
    }
}