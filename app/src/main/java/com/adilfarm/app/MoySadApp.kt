package com.adilfarm.app

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp

class MoySadApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Firebase инициализируется автоматически после добавления app/google-services.json.
        runCatching {
            if (FirebaseApp.getApps(this).isNotEmpty()) {
                FirebaseApp.initializeApp(this)
                AppCheckInstaller.install()
            }
        }.onFailure { err ->
            Log.e("MoySadApp", "Failed to initialize Firebase / App Check", err)
        }
    }
}
