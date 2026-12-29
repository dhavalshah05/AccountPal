package dev.cwd.accountpal

import android.app.Application
import dev.cwd.accountpal.implementation.AppDependencies
import dev.cwd.accountpal.implementation.networking.ApiConfig

class AccountPalApplication : Application() {
    val dependencies by lazy {
        AppDependencies(ApiConfig(BuildConfig.API_BASE_URL))
    }
}
