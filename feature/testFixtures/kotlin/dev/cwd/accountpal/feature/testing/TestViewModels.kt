package dev.cwd.accountpal.feature.testing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

internal inline fun <reified Model : ViewModel> ViewModelStore.getOrCreate(
    crossinline create: () -> Model,
): Model {
    val factory = viewModelFactory {
        initializer<Model> { create() }
    }
    return ViewModelProvider.create(this, factory)[Model::class]
}
