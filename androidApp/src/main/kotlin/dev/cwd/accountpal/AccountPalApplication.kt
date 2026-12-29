package dev.cwd.accountpal

import android.app.Application
import dev.cwd.accountpal.implementation.androidAppDependencies
import dev.cwd.accountpal.implementation.networking.ApiConfig

class AccountPalApplication : Application() {
    val dependencies by lazy {
        androidAppDependencies(this, ApiConfig(BuildConfig.API_BASE_URL))
    }
}
