package com.example.buckme

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

fun canUseFingerprint(context: Context): Boolean =
    Build.VERSION.SDK_INT >= 28 && context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)

/** Shows Android's fingerprint dialog. The app PIN remains the fallback. */
fun askFingerprint(context: Context, onSuccess: () -> Unit, onError: (String) -> Unit) {
    if (Build.VERSION.SDK_INT < 28) return
    val executor = context.mainExecutor
    BiometricPrompt.Builder(context)
        .setTitle("Unlock BuckMe")
        .setNegativeButton("Use PIN", executor) { _, _ -> }
        .build()
        .authenticate(CancellationSignal(), executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED) onError(errString.toString())
            }
        })
}
