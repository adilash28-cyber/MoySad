package com.adilfarm.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.adilfarm.app.ui.i18n.LanguageManager
import com.adilfarm.app.ui.i18n.LocalAppLanguage
import com.adilfarm.app.ui.i18n.LocalAppStrings
import com.adilfarm.app.ui.i18n.LocalSetAppLanguage
import com.adilfarm.app.ui.navigation.MoySadNavGraph
import com.adilfarm.app.ui.theme.LightBackground
import com.adilfarm.app.ui.theme.MoySadTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                Color.TRANSPARENT,
                Color.TRANSPARENT
            )
        )
        setContent {
            var currentLanguage by remember {
                mutableStateOf(LanguageManager.getSavedLanguage(this@MainActivity))
            }
            val currentStrings = remember(currentLanguage) {
                LanguageManager.stringsFor(currentLanguage)
            }
            val setLanguage: (com.adilfarm.app.ui.i18n.AppLanguage) -> Unit = { newLang ->
                currentLanguage = newLang
                LanguageManager.saveLanguage(this@MainActivity, newLang)
            }

            CompositionLocalProvider(
                LocalAppLanguage provides currentLanguage,
                LocalAppStrings provides currentStrings,
                LocalSetAppLanguage provides setLanguage
            ) {
                MoySadTheme {
                    var showSplash by remember { mutableStateOf(true) }

                    LaunchedEffect(Unit) {
                        delay(1200L)
                        showSplash = false
                    }

                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = LightBackground
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            MoySadNavGraph()

                            AnimatedVisibility(
                                visible = showSplash,
                                exit = fadeOut(animationSpec = tween(durationMillis = 350))
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.bg_splash_farm),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
