package com.example.data.backup

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.util.Base64
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.SecureRandom
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class GoogleAuthLaunchOutcome {
    data class Authenticated(
        val email: String,
        val displayName: String,
        val accessToken: String
    ) : GoogleAuthLaunchOutcome()

    data class NeedsResolution(
        val pendingIntent: PendingIntent,
        val preselectedEmail: String = "",
        val preselectedDisplayName: String = ""
    ) : GoogleAuthLaunchOutcome()

    data class Cancelled(val message: String) : GoogleAuthLaunchOutcome()

    data class Error(val message: String) : GoogleAuthLaunchOutcome()
}

object GoogleDriveAuthHelper {
    private const val TAG = "GoogleDriveAuthHelper"

    const val SCOPE_DRIVE_APPDATA = "https://www.googleapis.com/auth/drive.appdata"
    const val SCOPE_USERINFO_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
    const val SCOPE_USERINFO_PROFILE = "https://www.googleapis.com/auth/userinfo.profile"

    private val driveScopes = listOf(
        Scope(SCOPE_DRIVE_APPDATA),
        Scope(SCOPE_USERINFO_EMAIL),
        Scope(SCOPE_USERINFO_PROFILE)
    )

    fun buildAuthorizationRequest(accountEmail: String? = null): AuthorizationRequest {
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(driveScopes)
        if (!accountEmail.isNullOrBlank()) {
            builder.setAccount(Account(accountEmail.trim(), "com.google"))
        }
        return builder.build()
    }

    fun getConfiguredWebClientId(context: Context): String {
        val fromRes = runCatching {
            context.getString(R.string.google_web_client_id).trim()
        }.getOrDefault("")
        if (fromRes.isNotBlank()) return fromRes

        return runCatching {
            val buildConfigClass = Class.forName("${context.packageName}.BuildConfig")
            val field = buildConfigClass.getField("GOOGLE_WEB_CLIENT_ID")
            (field.get(null) as? String)?.trim().orEmpty()
        }.getOrDefault("")
    }

    suspend fun startSignInAndDriveAuth(activity: Activity): GoogleAuthLaunchOutcome {
        var preselectedEmail = ""
        var preselectedName = ""
        val webClientId = getConfiguredWebClientId(activity)

        // Stage 1: If a Web Client ID is configured, use Credential Manager first to get the
        // user's real-time Google ID token / Gmail ID before authorizing Google Drive scopes.
        if (webClientId.isNotBlank()) {
            val credOutcome = requestGoogleIdWithCredentialManager(activity, webClientId)
            when (credOutcome) {
                is CredentialStageResult.Success -> {
                    preselectedEmail = credOutcome.email
                    preselectedName = credOutcome.displayName
                }
                is CredentialStageResult.Cancelled -> {
                    return GoogleAuthLaunchOutcome.Cancelled(credOutcome.message)
                }
                is CredentialStageResult.FallbackToAuthClient -> {
                    Log.d(TAG, "Proceeding directly to AuthorizationClient: ${credOutcome.reason}")
                }
            }
        }

        // Stage 2: Authorize Google Drive OAuth scopes via Play Services Identity AuthorizationClient.
        return requestDriveAuthorization(
            context = activity,
            preferredEmail = preselectedEmail,
            preferredName = preselectedName
        )
    }

    suspend fun requestDriveAuthorization(
        context: Context,
        preferredEmail: String = "",
        preferredName: String = ""
    ): GoogleAuthLaunchOutcome {
        return try {
            val request = buildAuthorizationRequest(preferredEmail.ifBlank { null })
            val authResult = Identity.getAuthorizationClient(context)
                .authorize(request)
                .awaitTask()
            processAuthorizationResult(
                authResult = authResult,
                preferredEmail = preferredEmail,
                preferredName = preferredName
            )
        } catch (e: Exception) {
            Log.e(TAG, "Drive authorization failed", e)
            GoogleAuthLaunchOutcome.Error(formatPlayServicesError(context, e))
        }
    }

    suspend fun handleResolutionIntentResult(
        activity: Activity,
        resultCode: Int,
        data: Intent?,
        preferredEmail: String = "",
        preferredName: String = ""
    ): GoogleAuthLaunchOutcome {
        Log.d(TAG, "handleResolutionIntentResult: resultCode=$resultCode, hasData=${data != null}, extras=${data?.extras?.keySet()}")
        if (data == null) {
            return GoogleAuthLaunchOutcome.Cancelled("Google sign-in was cancelled.")
        }
        return try {
            val authResult = Identity.getAuthorizationClient(activity)
                .getAuthorizationResultFromIntent(data)
            val outcome = processAuthorizationResult(
                authResult = authResult,
                preferredEmail = preferredEmail,
                preferredName = preferredName
            )
            if (resultCode != Activity.RESULT_OK && outcome !is GoogleAuthLaunchOutcome.Authenticated) {
                GoogleAuthLaunchOutcome.Error(
                    "Google Drive sign-in failed (resultCode=$resultCode). Ensure package ${activity.packageName} and its SHA-1 are registered in Google Cloud Console."
                )
            } else if (outcome is GoogleAuthLaunchOutcome.NeedsResolution) {
                GoogleAuthLaunchOutcome.Error("Google Drive authorization was not completed.")
            } else {
                outcome
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse authorization result (resultCode=$resultCode)", e)
            GoogleAuthLaunchOutcome.Error(formatPlayServicesError(activity, e))
        }
    }

    private suspend fun processAuthorizationResult(
        authResult: AuthorizationResult,
        preferredEmail: String,
        preferredName: String
    ): GoogleAuthLaunchOutcome {
        val pendingIntent = authResult.pendingIntent
        if (authResult.hasResolution() && pendingIntent != null) {
            return GoogleAuthLaunchOutcome.NeedsResolution(
                pendingIntent = pendingIntent,
                preselectedEmail = preferredEmail,
                preselectedDisplayName = preferredName
            )
        }

        val accessToken = authResult.accessToken.orEmpty()
        if (accessToken.isBlank()) {
            return GoogleAuthLaunchOutcome.Error("Google did not return a Drive access token.")
        }

        val granted = authResult.grantedScopes
        Log.d(TAG, "Granted OAuth scopes: $granted")
        val hasDriveAppData = granted.any {
            it.equals(SCOPE_DRIVE_APPDATA, ignoreCase = true) ||
                it.contains("drive.appdata", ignoreCase = true)
        }
        if (!hasDriveAppData) {
            return GoogleAuthLaunchOutcome.Error(
                "Google Drive access (drive.appdata) was not granted. Please ensure https://www.googleapis.com/auth/drive.appdata is added under Google Cloud Console → Data access and tick the Google Drive checkbox on the consent screen."
            )
        }

        val signInAccount = authResult.toGoogleSignInAccount()
        var email = signInAccount?.email.orEmpty().ifBlank { preferredEmail }
        var displayName = signInAccount?.displayName.orEmpty().ifBlank { preferredName }

        // Always verify real-time Gmail ID from Google UserInfo / Drive About API if missing or to confirm
        val profile = GoogleDriveBackupManager.fetchAuthenticatedUserProfile(accessToken)
        if (profile != null) {
            if (profile.email.isNotBlank()) email = profile.email
            if (profile.displayName.isNotBlank()) displayName = profile.displayName
        }

        if (email.isBlank()) {
            return GoogleAuthLaunchOutcome.Error("Could not verify your Google account email. Please try again.")
        }

        return GoogleAuthLaunchOutcome.Authenticated(
            email = email,
            displayName = displayName,
            accessToken = accessToken
        )
    }

    suspend fun signOutGoogle(context: Context) {
        runCatching {
            CredentialManager.create(context)
                .clearCredentialState(ClearCredentialStateRequest())
        }.onFailure {
            Log.w(TAG, "clearCredentialState warning: ${it.message}")
        }
        runCatching {
            Identity.getSignInClient(context).signOut().awaitTask()
        }.onFailure {
            Log.w(TAG, "Identity signOut warning: ${it.message}")
        }
    }

    private sealed class CredentialStageResult {
        data class Success(val email: String, val displayName: String) : CredentialStageResult()
        data class Cancelled(val message: String) : CredentialStageResult()
        data class FallbackToAuthClient(val reason: String) : CredentialStageResult()
    }

    private suspend fun requestGoogleIdWithCredentialManager(
        activity: Activity,
        webClientId: String
    ): CredentialStageResult {
        val credentialManager = CredentialManager.create(activity)
        val mutableContext = ContextWrapper(activity)
        val nonce = generateSecureRandomNonce()

        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(webClientId)
                .setNonce(nonce)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()
            val response = credentialManager.getCredential(
                request = request,
                context = mutableContext
            )
            extractGoogleCredential(response.credential)
        } catch (e: GetCredentialCancellationException) {
            CredentialStageResult.Cancelled("Google sign-in was cancelled.")
        } catch (e: NoCredentialException) {
            // Try GetGoogleIdOption with filterByAuthorizedAccounts = false as fallback
            try {
                val idOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .setNonce(nonce)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(idOption)
                    .build()
                val response = credentialManager.getCredential(
                    request = request,
                    context = mutableContext
                )
                extractGoogleCredential(response.credential)
            } catch (cancel: GetCredentialCancellationException) {
                CredentialStageResult.Cancelled("Google sign-in was cancelled.")
            } catch (inner: Exception) {
                CredentialStageResult.FallbackToAuthClient(inner.message ?: "No Credential Manager credential")
            }
        } catch (e: Exception) {
            CredentialStageResult.FallbackToAuthClient(e.message ?: "Credential Manager unavailable")
        }
    }

    private fun extractGoogleCredential(credential: androidx.credentials.Credential): CredentialStageResult {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdCred = GoogleIdTokenCredential.createFrom(credential.data)
            return CredentialStageResult.Success(
                email = googleIdCred.id,
                displayName = googleIdCred.displayName.orEmpty()
            )
        }
        return CredentialStageResult.FallbackToAuthClient("Unexpected credential type")
    }

    private fun generateSecureRandomNonce(byteLength: Int = 32): String {
        val randomBytes = ByteArray(byteLength)
        SecureRandom().nextBytes(randomBytes)
        return Base64.encodeToString(randomBytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)
    }

    fun formatPlayServicesError(context: Context, error: Exception): String {
        if (error is ApiException) {
            val rawMsg = error.localizedMessage.orEmpty()
            if (rawMsg.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true) ||
                error.statusCode == CommonStatusCodes.DEVELOPER_ERROR ||
                error.statusCode == CommonStatusCodes.INTERNAL_ERROR
            ) {
                return "Google OAuth not registered in Google Cloud Console for ${context.packageName} (code ${error.statusCode}). Add an Android OAuth 2.0 Client ID with your debug SHA-1 and enable Google Drive API."
            }
            return when (error.statusCode) {
                CommonStatusCodes.SIGN_IN_REQUIRED ->
                    "Google Sign-In required. Please connect your Google account again."
                CommonStatusCodes.NETWORK_ERROR ->
                    "Network error while contacting Google. Please check your internet connection."
                CommonStatusCodes.CANCELED ->
                    "Google sign-in was cancelled."
                else ->
                    "Google Sign-In failed (${error.statusCode}): ${rawMsg.ifBlank { "Unknown error" }}"
            }
        }
        return error.localizedMessage ?: "Google Sign-In failed."
    }
}

suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exception ->
        if (cont.isActive) cont.resumeWithException(exception)
    }
    addOnCanceledListener {
        if (cont.isActive) cont.cancel()
    }
}
