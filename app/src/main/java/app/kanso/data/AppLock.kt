package app.kanso.data

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal

/** Impronta o volto per il blocco app, con le API di sistema: niente librerie in più. */
object AppLock {
    fun biometricAvailable(c: Context): Boolean = runCatching {
        when {
            Build.VERSION.SDK_INT >= 30 -> c.getSystemService(BiometricManager::class.java)
                .canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
            Build.VERSION.SDK_INT == 29 -> @Suppress("DEPRECATION") c.getSystemService(BiometricManager::class.java).canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
            else -> c.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT)
        }
    }.getOrDefault(false)

    /** Mostra la richiesta di sistema; [onSuccess] solo se riconosce. Annullata o fallita, resta il PIN. */
    fun authenticate(c: Context, title: String, onSuccess: () -> Unit) {
        runCatching {
            BiometricPrompt.Builder(c).setTitle(title)
                .setNegativeButton("Usa il PIN", c.mainExecutor) { _, _ -> }
                .build()
                .authenticate(CancellationSignal(), c.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                })
        }
    }
}
