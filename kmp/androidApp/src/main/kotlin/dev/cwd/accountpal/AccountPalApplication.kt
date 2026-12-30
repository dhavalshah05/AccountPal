package dev.cwd.accountpal

import android.app.Application
import dev.cwd.accountpal.implementation.androidAppDependencies
import dev.cwd.accountpal.implementation.networking.ApiConfig
import dev.cwd.accountpal.inbox.SharedAlertHandler

class AccountPalApplication : Application() {
    internal val alerts by lazy { SharedAlertHandler(this, dependencies) }
    val dependencies by lazy {
        androidAppDependencies(this, ApiConfig(BuildConfig.API_BASE_URL))
    }
}
