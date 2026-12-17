package com.hypergrapher.flove.feature.auth

import com.hypergrapher.flove.core.data.AuthRepository
import com.hypergrapher.flove.core.data.LocalCache
import com.hypergrapher.flove.core.data.SessionRepository
import com.hypergrapher.flove.core.model.SessionState
import com.hypergrapher.flove.core.testing.FakeAuthDataSource
import kotlinx.coroutines.CoroutineScope

/** An [AuthRepository] on a fake data source, without Room. */
class AuthTestEnv(
    scope: CoroutineScope,
) {
    val source = FakeAuthDataSource(SessionState.SignedOut)
    private val cache =
        object : LocalCache {
            override suspend fun clear() = Unit
        }
    private val preferences =
        com.hypergrapher.flove.core.testing
            .FakeUserPreferences()
    val session = SessionRepository(source, cache, preferences, scope)
    val repository =
        AuthRepository(
            source,
            session,
            com.hypergrapher.flove.core.testing
                .FakeDeviceSettings(),
            preferences,
            scope,
        )
}
