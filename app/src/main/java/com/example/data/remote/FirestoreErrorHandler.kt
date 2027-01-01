package com.example.data.remote

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()

    val providerIdList = currentUser?.providerData?.map { it.providerId } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("isSignedIn", currentUser != null)
        put("emailVerified", currentUser?.isEmailVerified ?: false)
        put("providerIds", JSONArray(providerIdList))
    }

    val sanitizedPath = path?.split("/")?.mapIndexed { idx, seg ->
        if (idx > 0 && seg.length >= 20) "<redacted>" else seg
    }?.joinToString("/")

    val errorInfoJson = JSONObject().apply {
        put("error", redactDiagnosticMessage(rootError.message ?: rootError.javaClass.simpleName))
        put("operationType", operationType.value)
        put("path", sanitizedPath)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
private val LONG_TOKEN_REGEX = Regex("\\b[A-Za-z0-9_-]{24,}\\b")

internal fun redactDiagnosticMessage(raw: String, maxLen: Int = 220): String {
    return raw
        .replace(EMAIL_REGEX, "<email>")
        .replace(LONG_TOKEN_REGEX, "<redacted>")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(maxLen)
}
