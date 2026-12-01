package com.esnaipah.gymapp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.IntentCompat
import androidx.core.os.LocaleListCompat
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.esnaipah.gymapp.data.AppSettings
import com.esnaipah.gymapp.ui.AppRoot
import com.esnaipah.gymapp.ui.theme.GymTheme

class MainActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Català per defecte; l'usuari ho pot canviar a Ajustos
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("ca"))
        }
        enableEdgeToEdge()
        handleIntent(intent)
        val app = application as GymApp
        setContent {
            val settings by app.settings.flow.collectAsStateWithLifecycle(initialValue = AppSettings())
            GymTheme(settings.theme) {
                AppRoot(app)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Rep fitxers .xlsx o .csv compartits o oberts des d'altres apps (Drive, WhatsApp, correu...). */
    private fun handleIntent(intent: Intent?) {
        val uri: Uri? = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
        if (uri != null) (application as GymApp).pendingImport.value = uri
    }
}
