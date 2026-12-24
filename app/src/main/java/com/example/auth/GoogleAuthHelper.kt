package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun resolveDefaultWebClientId(context: Context): String? {
    return runCatching {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (resId != 0) context.getString(resId).trim() else null
    }
        .getOrNull()
        ?.takeIf { it.isNotBlank() && !it.startsWith("000000") }
}

/**
 * Computes the running APK's signing SHA-1 fingerprint (colon-separated uppercase hex) so users
 * and developers can immediately diagnose Firebase OAuth SHA-1 mismatches on sideloaded/CI builds.
 */
@Suppress("DEPRECATION")
fun getAppSigningSha1(context: Context): String? {
    return runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            info.signingInfo?.apkContentsSigners
                ?: info.signingInfo?.signingCertificateHistory
        } else {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
        }
        val bytes = signatures?.firstOrNull()?.toByteArray() ?: return@runCatching null
        val digest = MessageDigest.getInstance("SHA-1").digest(bytes)
        digest.joinToString(":") { "%02X".format(it) }
    }.getOrNull()
}

internal fun formatGoogleSignInError(rawError: Throwable, appSha1: String?): String {
    val msg = rawError.message.orEmpty()
    val lower = msg.lowercase()
    val shaHint = if (!appSha1.isNullOrBlank()) "\nSHA-1 bản APK này: $appSha1" else ""

    return when {
        rawError is FirebaseAuthException && rawError.errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
            "Firebase chưa bật phương thức đăng nhập Google. Vào Firebase Console → Authentication → Sign-in method → bật Google."

        rawError is FirebaseAuthException && rawError.errorCode == "ERROR_INVALID_CREDENTIAL" ->
            "Token Google không hợp lệ hoặc OAuth Client chưa khớp với Firebase project.$shaHint"

        rawError is GetCredentialUnsupportedException ->
            "Thiết bị chưa hỗ trợ Credential Manager cho Google Sign-In. Hãy cập nhật Google Play Services rồi thử lại."

        rawError is GetCredentialProviderConfigurationException ->
            "Thiếu dịch vụ Google Play Services để đăng nhập Google trên máy này."

        lower.contains("developer_error") ||
            lower.contains("10:") ||
            lower.contains("[10]") ||
            lower.contains("not authorized") ||
            lower.contains("16:") ||
            lower.contains("reauth failed") ||
            lower.contains("cannot find a matching credential") ->
            "Bản APK này chưa được đăng ký SHA-1 trong Firebase Console nên Google từ chối đăng nhập.$shaHint"

        lower.contains("network") || lower.contains("timeout") || lower.contains("unable to resolve host") ->
            "Không có kết nối mạng ổn định để đăng nhập Google. Kiểm tra mạng rồi thử lại nhé."

        rawError is NoCredentialException ->
            "Không tìm thấy tài khoản Google khả dụng trên thiết bị (hoặc SHA-1 bản APK chưa khớp Firebase).$shaHint"

        else ->
            rawError.localizedMessage?.takeIf { it.isNotBlank() }
                ?.let { "Đăng nhập Google thất bại: $it" }
                ?: "Đăng nhập Google thất bại. Vui lòng thử lại."
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    val existingUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    if (existingUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

private suspend fun exchangeGoogleCredentialWithFirebase(
    activity: Activity,
    credentialManager: CredentialManager,
    request: GetCredentialRequest
): Boolean {
    val cred = credentialManager.getCredential(activity, request).credential
    if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(
            GoogleAuthProvider.getCredential(token, null)
        ).await()
        return true
    }
    return false
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Không thể mở cửa sổ đăng nhập Google vì thiếu Activity context.")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError("Bản APK này chưa cấu hình Google Sign-In (thiếu default_web_client_id). Bạn có thể tiếp tục bằng Chế độ khách hoặc thêm Web OAuth client trong Firebase.")
        return
    }

    val primaryRequest = GetCredentialRequest.Builder()
        .addCredentialOption(
            GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        )
        .build()

    val fallbackRequest = GetCredentialRequest.Builder()
        .addCredentialOption(
            GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(false)
                .build()
        )
        .build()

    scope.launch {
        try {
            val signedIn = exchangeGoogleCredentialWithFirebase(activity, credentialManager, primaryRequest)
            if (signedIn) {
                onAuthSuccess()
            } else {
                onAuthError("Loại thông tin đăng nhập Google trả về không hợp lệ.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled by user: ${e.message}")
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (primaryErr: GetCredentialException) {
            Log.w("Auth", "Primary GetSignInWithGoogleOption failed (${primaryErr.javaClass.simpleName}): ${primaryErr.message}; trying GetGoogleIdOption fallback")
            try {
                val signedInFallback = exchangeGoogleCredentialWithFirebase(activity, credentialManager, fallbackRequest)
                if (signedInFallback) {
                    onAuthSuccess()
                } else {
                    onAuthError("Loại thông tin đăng nhập Google trả về không hợp lệ.")
                }
            } catch (cancelErr: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In fallback cancelled by user: ${cancelErr.message}")
                onAuthCancelled()
            } catch (cancelCoroutine: CancellationException) {
                throw cancelCoroutine
            } catch (fallbackErr: Exception) {
                Log.e("Auth", "Google Sign-In fallback failed", fallbackErr)
                onAuthError(formatGoogleSignInError(fallbackErr, getAppSigningSha1(context)))
            }
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(formatGoogleSignInError(e, getAppSigningSha1(context)))
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onBeforeFirebaseSignOut: () -> Unit = {},
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                onBeforeFirebaseSignOut()
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}
