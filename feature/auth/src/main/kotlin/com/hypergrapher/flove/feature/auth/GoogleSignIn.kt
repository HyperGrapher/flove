package com.hypergrapher.flove.feature.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject

sealed interface GoogleResult {
    /** [rawNonce] goes to Supabase; Google received only its SHA-256. */
    data class Success(
        val idToken: String,
        val rawNonce: String,
    ) : GoogleResult

    /** The user closed the account picker: not an error. */
    data object Cancelled : GoogleResult

    data object NoAccount : GoogleResult

    data object Failed : GoogleResult
}

/** Seam over Credential Manager so view models can be tested without a phone. */
interface GoogleIdTokenProvider {
    suspend fun request(
        context: Context,
        webClientId: String,
    ): GoogleResult
}

object Nonce {
    private const val BYTES = 32
    private const val HEX_MASK = 0xff

    /** 32 random bytes as hex. */
    fun generate(random: SecureRandom = SecureRandom()): String =
        ByteArray(BYTES).also(random::nextBytes).joinToString("") { "%02x".format(it.toInt() and HEX_MASK) }

    /** Lower-case hex SHA-256, the form Supabase compares against the token's `nonce` claim. */
    fun sha256Hex(raw: String): String =
        MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") {
            "%02x".format(it.toInt() and HEX_MASK)
        }
}

class CredentialManagerGoogleProvider
    @Inject
    constructor() : GoogleIdTokenProvider {
        override suspend fun request(
            context: Context,
            webClientId: String,
        ): GoogleResult {
            val rawNonce = Nonce.generate()
            val option =
                GetSignInWithGoogleOption
                    .Builder(webClientId)
                    .setNonce(Nonce.sha256Hex(rawNonce))
                    .build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            return try {
                val credential = CredentialManager.create(context).getCredential(context, request).credential
                if (credential is CustomCredential &&
                    credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    GoogleResult.Success(GoogleIdTokenCredential.createFrom(credential.data).idToken, rawNonce)
                } else {
                    GoogleResult.Failed
                }
            } catch (_: GetCredentialCancellationException) {
                GoogleResult.Cancelled
            } catch (_: NoCredentialException) {
                GoogleResult.NoAccount
            } catch (_: GetCredentialException) {
                GoogleResult.Failed
            }
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class GoogleModule {
    @Binds
    abstract fun googleProvider(impl: CredentialManagerGoogleProvider): GoogleIdTokenProvider
}
