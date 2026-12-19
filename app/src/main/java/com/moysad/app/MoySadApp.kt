package com.moysad.app

import android.app.Application
import com.google.firebase.FirebaseApp

class MoySadApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Firebase инициализируется автоматически после добавления app/google-services.json.
        runCatching {
            if (FirebaseApp.getApps(this).isNotEmpty()) {
                FirebaseApp.initializeApp(this)
            }
        }
    }
}
