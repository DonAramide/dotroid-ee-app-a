package com.dotroid.ee.integrationlab.security

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import com.dotroid.ee.integrationlab.model.LabTrustConfiguration
import com.dotroid.ee.integrationlab.model.PackageObservation
import java.security.MessageDigest

interface PackageInspector {
    fun inspect(packageName: String): PackageObservation
}

class AndroidPackageInspector(private val context: Context) : PackageInspector {
    override fun inspect(packageName: String): PackageObservation {
        val info = try {
            when {
                Build.VERSION.SDK_INT >= 33 -> context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                )
                Build.VERSION.SDK_INT >= 28 -> @Suppress("DEPRECATION") context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES,
                )
                else -> @Suppress("DEPRECATION") context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNATURES,
                )
            }
        } catch (_: PackageManager.NameNotFoundException) {
            return PackageObservation(packageName, installed = false)
        }
        val versionCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        return PackageObservation(
            packageName = packageName,
            installed = true,
            versionName = info.versionName,
            versionCode = versionCode,
            certificateSha256 = fingerprints(info),
        )
    }

    private fun fingerprints(info: android.content.pm.PackageInfo): List<String> {
        val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= 28) {
            val signing = info.signingInfo ?: return emptyList()
            if (signing.hasMultipleSigners()) signing.apkContentsSigners else signing.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures ?: emptyArray()
        }
        return signatures.map { fingerprint(it) }
    }

    private fun fingerprint(signature: Signature): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
        return digest.joinToString(":") { "%02X".format(it) }
    }
}

class ServiceResolver(private val context: Context) {
    fun resolves(action: String, packageName: String): Boolean {
        val intent = Intent(action).setPackage(packageName)
        return context.packageManager.queryIntentServices(intent, 0).isNotEmpty()
    }
}

object TrustPolicy {
    fun status(trust: LabTrustConfiguration, observed: List<String>): String = when {
        !trust.provisioned -> "UNPROVISIONED_REJECT_ALL"
        trust.matches(observed) -> "MATCH"
        else -> "MISMATCH"
    }
}
