package com.hypergrapher.flove

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * Holds one [ViewModelStore] per session key and drops the old one when the key changes (review H3).
 * It lives in the activity, so a rotation keeps the screens' state; a different account gets fresh view models.
 */
internal class SessionStores : ViewModel() {
    private val stores = HashMap<String, ViewModelStore>()

    fun storeFor(key: String): ViewModelStore {
        stores.keys.filter { it != key }.forEach { stores.remove(it)?.clear() }
        return stores.getOrPut(key) { ViewModelStore() }
    }

    override fun onCleared() {
        stores.values.forEach { it.clear() }
        stores.clear()
    }
}

private class SessionOwner(
    override val viewModelStore: ViewModelStore,
    private val base: ComponentActivity,
) : ViewModelStoreOwner,
    HasDefaultViewModelProviderFactory {
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory get() = base.defaultViewModelProviderFactory
    override val defaultViewModelCreationExtras: CreationExtras get() = base.defaultViewModelCreationExtras
}

/**
 * Everything inside gets its own view models per [key] (for example "user:{id}" or "out:2"): signing out and in as
 * someone else never shows the previous account's invite code, name or half-typed form.
 */
@Composable
internal fun SessionScope(
    key: String,
    activity: ComponentActivity,
    content: @Composable () -> Unit,
) {
    val stores = viewModel<SessionStores>(viewModelStoreOwner = activity)
    val owner = remember(key, stores) { SessionOwner(stores.storeFor(key), activity) }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { content() }
}
