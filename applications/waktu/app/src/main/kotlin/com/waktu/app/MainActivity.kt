package com.waktu.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.waktu.app.data.preferences.AppLanguage

class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // AppCompat applies the stored locale before this point on later launches. A brand
        // new install has no stored locale, so English is chosen explicitly even on a Malay device.
        AppLanguage.ensureDefault()
        enableEdgeToEdge()
        setContent {
            WaktuApp()
        }
    }
}
