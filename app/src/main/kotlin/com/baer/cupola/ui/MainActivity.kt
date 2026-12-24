package com.baer.cupola.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withResumed
import com.baer.cupola.R
import com.baer.cupola.feature.settings.AppInfo
import com.baer.cupola.feature.settings.CreditsViewModel
import com.baer.cupola.feature.settings.HomeCitySearchViewModel
import com.baer.cupola.feature.settings.InfoViewModel
import com.baer.cupola.feature.settings.PreviewRenderer
import com.baer.cupola.feature.settings.SettingsViewModel
import com.baer.cupola.feature.settings.ui.CupolaNavHost
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var preview: PreviewRenderer
    @Inject lateinit var share: ShareController
    @Inject lateinit var appInfo: AppInfo

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableCupolaEdgeToEdge()
        setContent {
            CupolaNavHost(
                settings = hiltViewModel<SettingsViewModel>(),
                info = hiltViewModel<InfoViewModel>(),
                search = hiltViewModel<HomeCitySearchViewModel>(),
                credits = hiltViewModel<CreditsViewModel>(),
                preview = preview,
                appInfo = appInfo,
                onSetWallpaper = ::setWallpaper,
                onShare = ::shareImage,
                onRate = ::rate,
            )
        }
        // A fresh open, not a recreation; the review flow needs the activity in front.
        if (savedInstanceState == null) {
            lifecycleScope.launch {
                withResumed {}
                ReviewPrompt.forActivity(this@MainActivity).onAppOpened()
            }
        }
    }

    private fun setWallpaper() {
        try {
            startActivity(WallpaperIntents.changeLiveWallpaper(this))
        } catch (_: ActivityNotFoundException) {
            startActivity(WallpaperIntents.chooser())
        }
    }

    private fun shareImage() {
        lifecycleScope.launch { share.share(::startActivity) }
    }

    private fun rate() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, STORE_URL.toUri()))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.rate_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private companion object {
        const val STORE_URL = "https://play.google.com/store/apps/details?id=com.baer.cupola"
    }
}

// The app is always dark, so bar icons stay light whatever the system theme.
internal fun ComponentActivity.enableCupolaEdgeToEdge() {
    enableEdgeToEdge(
        statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
    )
}
