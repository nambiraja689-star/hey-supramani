package com.example.core

import android.content.Context
import android.content.Intent
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

/**
 * Debug-only App Check initializer.
 * Keeping DebugAppCheckProviderFactory in the `debug` source set ensures it is
 * completely excluded from release APKs.
 */
fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appContext = context.applicationContext ?: context
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            val app = FirebaseApp.initializeApp(appContext)
            if (app == null) {
                Log.e(
                    TAG,
                    "FirebaseApp.initializeApp returned null. Verify app/google-services.json contains " +
                        "package_name '${appContext.packageName}' and the google-services plugin is applied.",
                )
                return
            }
        }

        val firebaseApp = FirebaseApp.getInstance()
        val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
        if (!debugToken.isNullOrEmpty()) {
            val persistenceKey = firebaseApp.persistenceKey
            val prefs = appContext.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE,
            )
            // Synchronous commit ensures token is persisted before DebugAppCheckProviderFactory reads it.
            prefs.edit()
                .putString(DEBUG_SECRET_KEY, debugToken)
                .commit()
            Log.d(TAG, "App Check debug secret configured from launch Intent.")
        } else {
            Log.d(
                TAG,
                "No Intent debug token provided. In Logcat filter 'DebugAppCheckProvider' to copy the generated " +
                    "token and register it in Firebase Console > App Check > Manage debug tokens.",
            )
        }

        FirebaseAppCheck.getInstance(firebaseApp).installAppCheckProviderFactory(
            DebugAppCheckProviderFactory.getInstance(),
        )
        Log.d(TAG, "DebugAppCheckProviderFactory installed for project '${firebaseApp.options.projectId}'.")
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check (debug)", e)
    }
}
