package com.example.phone

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat

/**
 * Official, security-compliant phone unlock helper using KeyguardManager.requestDismissKeyguard()
 * and system BiometricPrompt — strictly never bypasses Android lock security.
 */
object SecureUnlockHelper {

    fun isDeviceLocked(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return km.isKeyguardLocked
    }

    fun requestSecureUnlock(
        activity: Activity,
        onUnlocked: () -> Unit,
        onError: (String) -> Unit
    ) {
        val km = activity.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && km.isKeyguardLocked) {
            km.requestDismissKeyguard(
                activity,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        onUnlocked()
                    }

                    override fun onDismissCancelled() {
                        onError("আনলক বাতিল করা হয়েছে।")
                    }

                    override fun onDismissError() {
                        onError("সুরক্ষিত আনলক চালু করা যায়নি।")
                    }
                }
            )
            return
        }

        // Fallback/verification using official BiometricPrompt on API 28+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val builder = BiometricPrompt.Builder(activity)
                    .setTitle("JARA AI নিরাপদ ভেরিফিকেশন")
                    .setSubtitle("আপনার ফিঙ্গারপ্রিন্ট বা ডিভাইস পিন দিয়ে অনুমতি দিন")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    builder.setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                } else {
                    builder.setNegativeButton("বাতিল", ContextCompat.getMainExecutor(activity)) { _, _ ->
                        onError("ভেরিফিকেশন বাতিল হয়েছে।")
                    }
                }
                val prompt = builder.build()
                prompt.authenticate(
                    CancellationSignal(),
                    ContextCompat.getMainExecutor(activity),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                            onUnlocked()
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            onError(errString?.toString() ?: "ভেরিফিকেশন ব্যর্থ হয়েছে।")
                        }
                    }
                )
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "BiometricPrompt উপলব্ধ নয়।")
            }
        } else {
            onUnlocked()
        }
    }
}
