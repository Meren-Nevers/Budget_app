package com.merennevers.budget

import android.app.Application
import android.util.Log
import com.getkeepsafe.relinker.ReLinker
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class BudgetApp : Application() {

    override fun onCreate() {
        super.onCreate()
        try {
            System.loadLibrary("sqlcipher")
        } catch (t: Throwable) {
            Log.w("BudgetApp", "System.loadLibrary(sqlcipher) a echoue, fallback ReLinker", t)
            ReLinker.loadLibrary(this, "sqlcipher")
        }
    }
}
