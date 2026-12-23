package com.hypergrapher.flove.core.network

import io.github.jan.supabase.functions.functions
import io.ktor.client.plugins.timeout
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds

/** The account's Edge Functions. They collect or delete files, so they get more time than a normal call. */
@Singleton
class SupabaseAccountDataSource
    @Inject
    constructor(
        private val supabase: FloveSupabase,
    ) : AccountDataSource {
        override suspend fun requestExport(): String {
            val answer = Json.parseToJsonElement(call("export-data").bodyAsText()).jsonObject
            return checkNotNull(answer["url"]).jsonPrimitive.content
        }

        /** The link is signed, so this goes out without the session. */
        override suspend fun download(url: String): ByteArray =
            withContext(Dispatchers.IO) {
                val connection = URL(url).openConnection() as HttpURLConnection
                try {
                    connection.connectTimeout = CALL_TIME.inWholeMilliseconds.toInt()
                    connection.readTimeout = CALL_TIME.inWholeMilliseconds.toInt()
                    if (connection.responseCode !=
                        HttpURLConnection.HTTP_OK
                    ) {
                        throw IOException("export download failed")
                    }
                    connection.inputStream.use { it.readBytes() }
                } finally {
                    connection.disconnect()
                }
            }

        override suspend fun deleteAccount() {
            call("delete-account")
        }

        private suspend fun call(function: String): HttpResponse =
            checkNotNull(supabase.client) { "Backend not configured" }.functions.invoke(function) {
                timeout {
                    requestTimeoutMillis = CALL_TIME.inWholeMilliseconds
                    socketTimeoutMillis = CALL_TIME.inWholeMilliseconds
                }
            }

        private companion object {
            val CALL_TIME = 90.seconds
        }
    }

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
abstract class AccountDataSourceModule {
    @dagger.Binds
    abstract fun account(impl: SupabaseAccountDataSource): AccountDataSource
}
