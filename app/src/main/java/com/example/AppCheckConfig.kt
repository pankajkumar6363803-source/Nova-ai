package com.example

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

@Volatile
private var appCheckFactoryInstalled = false

@Volatile
var lastAppCheckError: String? = null

@Volatile
var lastAppCheckTokenMs: Long = -1L

/**
 * Configures Firebase App Check before any UI, ViewModel, or AI operation runs.
 * Uses synchronous commit() for debug tokens to avoid race conditions with attestation.
 * Safe to invoke from both onCreate() and onNewIntent() on singleTop activities.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            val initialized = FirebaseApp.initializeApp(context)
            if (initialized == null && FirebaseApp.getApps(context).isEmpty()) {
                lastAppCheckError = "google-services.json missing in APK"
                Log.w(TAG, "FirebaseApp could not initialize (google-services.json missing from this build).")
                return
            }
        }

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                // CRITICAL: synchronous commit() so DebugAppCheckProviderFactory sees the token immediately.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else if (prefs.getString(DEBUG_SECRET_KEY, null).isNullOrEmpty()) {
                Log.w(
                    TAG,
                    "No App Check debug token in Intent or prefs. Install a release/published build or launch with debug token."
                )
            }

            if (!appCheckFactoryInstalled) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                appCheckFactoryInstalled = true
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }
        } else if (!appCheckFactoryInstalled) {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    appCheckFactoryInstalled = true
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    lastAppCheckError = "recaptcha_site_key blank"
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                lastAppCheckError = "recaptcha_site_key missing"
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        lastAppCheckError = e.localizedMessage
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

/**
 * Warms the App Check token cache asynchronously on startup so the user's first
 * request on slow cellular networks doesn't spend its timeout waiting on attestation.
 */
fun prefetchAppCheckToken(context: Context) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) return
        val startedMs = android.os.SystemClock.elapsedRealtime()
        FirebaseAppCheck.getInstance()
            .getAppCheckToken(false)
            .addOnCompleteListener { task ->
                val elapsed = (android.os.SystemClock.elapsedRealtime() - startedMs).coerceAtLeast(1L)
                if (task.isSuccessful) {
                    lastAppCheckTokenMs = elapsed
                    lastAppCheckError = null
                    Log.d(TAG, "App Check token warmed in ${elapsed}ms.")
                } else {
                    lastAppCheckError = task.exception?.localizedMessage ?: "App Check failed"
                    Log.w(TAG, "App Check background warm-up failed (${elapsed}ms): $lastAppCheckError")
                }
            }
    } catch (e: Exception) {
        lastAppCheckError = e.localizedMessage
        Log.w(TAG, "App Check prefetch skipped", e)
    }
}
