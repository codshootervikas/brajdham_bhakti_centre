package com.vikas.brajdhambhakticentre.data

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.vikas.brajdhambhakticentre.BuildConfig
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class GoogleSignInCredentialResult(
    val idToken: String,
    val rawNonce: String,
    val email: String,
    val fullName: String,
    val profilePictureUrl: String
)

class GoogleSignInCancelledException : Exception("Google sign-in was cancelled.")

object GoogleAuthHelper {

    fun isConfigured(): Boolean = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    suspend fun requestGoogleIdToken(context: Context): Result<GoogleSignInCredentialResult> {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (webClientId.isBlank()) {
            return Result.failure(
                IllegalStateException(
                    "GOOGLE_WEB_CLIENT_ID is not configured in gradle.properties. " +
                        "See GOOGLE_AUTH_SETUP.md to add your Web OAuth Client ID."
                )
            )
        }

        val rawNonce = generateRawNonce()
        val hashedNonce = sha256Hex(rawNonce)

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .setNonce(hashedNonce)
            .build()

        val bottomSheetRequest = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .setNonce(hashedNonce)
            .build()

        val fallbackRequest = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        val credentialManager = CredentialManager.create(context)

        return try {
            val response = try {
                credentialManager.getCredential(
                    context = context,
                    request = bottomSheetRequest
                )
            } catch (_: NoCredentialException) {
                // Fallback to explicit Google Sign-In button dialog (bypasses Credential Manager cooldown/empty cache)
                credentialManager.getCredential(
                    context = context,
                    request = fallbackRequest
                )
            }
            val credential = response.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCredential = GoogleIdTokenCredential.createFrom(credential.data)
                Result.success(
                    GoogleSignInCredentialResult(
                        idToken = googleCredential.idToken,
                        rawNonce = rawNonce,
                        email = googleCredential.id,
                        fullName = googleCredential.displayName.orEmpty(),
                        profilePictureUrl = googleCredential.profilePictureUri?.toString().orEmpty()
                    )
                )
            } else {
                Result.failure(IllegalStateException("Unexpected credential type received."))
            }
        } catch (_: GetCredentialCancellationException) {
            Result.failure(GoogleSignInCancelledException())
        } catch (_: NoCredentialException) {
            Result.failure(
                IllegalStateException(
                    "Could not open Google Account picker right now. Please try again in a moment, or sign in with Email & Password."
                )
            )
        } catch (e: GoogleIdTokenParsingException) {
            Result.failure(IllegalStateException("Invalid Google ID token: ${e.message}"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearCredentialState(context: Context) {
        runCatching {
            CredentialManager.create(context)
                .clearCredentialState(ClearCredentialStateRequest())
        }
    }

    private fun generateRawNonce(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
