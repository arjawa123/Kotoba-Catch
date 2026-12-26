package id.kotobacatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import id.kotobacatch.data.KotobaDatabase
import id.kotobacatch.ui.KotobaApp
import id.kotobacatch.ui.OnboardingPrefs
import id.kotobacatch.ui.OnboardingScreen
import id.kotobacatch.ui.theme.KotobaTheme

class MainActivity : ComponentActivity() {

    private val db by lazy { KotobaDatabase(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val onboarding = OnboardingPrefs(this)
        setContent {
            KotobaTheme {
                var done by remember { mutableStateOf(onboarding.done) }
                if (done) {
                    KotobaApp(db)
                } else {
                    OnboardingScreen(db) {
                        onboarding.done = true
                        done = true
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) db.close()
        super.onDestroy()
    }
}
