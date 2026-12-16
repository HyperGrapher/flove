package com.hypergrapher.flove.core.data

import com.hypergrapher.flove.core.database.FloveDatabase
import com.hypergrapher.flove.core.datastore.UserPreferences
import javax.inject.Inject
import javax.inject.Singleton

/** Everything stored on the phone for the signed-in user; wiped on sign-out (architecture §5). */
interface LocalCache {
    suspend fun clear()
}

@Singleton
class RoomLocalCache
    @Inject
    constructor(
        private val database: FloveDatabase,
        private val preferences: UserPreferences,
    ) : LocalCache {
        override suspend fun clear() {
            database.wipe()
            preferences.clearUserData()
        }
    }
