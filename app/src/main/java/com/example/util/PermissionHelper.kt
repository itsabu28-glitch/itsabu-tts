package com.example.util

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.core.content.ContextCompat
import com.example.service.SadoAccessibilityService

data class PermissionSnapshot(
    val recordAudio: Boolean,
    val notifications: Boolean,
    val overlay: Boolean,
    val accessibility: Boolean,
)

object PermissionHelper {

    fun checkAll(context: Context): PermissionSnapshot = PermissionSnapshot(
        recordAudio = hasRecordAudio(context),
        notifications = hasNotifications(context),
        overlay = canDrawOverlays(context),
        accessibility = isAccessibilityEnabled(context),
    )

    fun hasRecordAudio(context: Context): Boolean = runCatching {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun hasNotifications(context: Context): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }.getOrDefault(false)

    fun canDrawOverlays(context: Context): Boolean = runCatching {
        Settings.canDrawOverlays(context)
    }.getOrDefault(false)

    fun isAccessibilityEnabled(context: Context): Boolean = runCatching {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return@runCatching false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        val expectedPackage = context.packageName
        val expectedClass = SadoAccessibilityService::class.java.name
        enabledServices.any { info ->
            val si = info.resolveInfo?.serviceInfo
            si?.packageName == expectedPackage && si.name == expectedClass
        }
    }.getOrDefault(false)

    fun openOverlaySettings(context: Context): Boolean {
        return try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            CrashReporter.appendError(
                context = context,
                source = "PermissionHelper.openOverlaySettings",
                message = "Could not open overlay settings",
                throwable = t,
            )
            // Fallback to general App Info screen
            openAppInfoSettings(context)
            false
        }
    }

    fun openAccessibilitySettings(context: Context): Boolean {
        return try {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            CrashReporter.appendError(
                context = context,
                source = "PermissionHelper.openAccessibilitySettings",
                message = "Could not open accessibility settings (possibly restricted)",
                throwable = t,
            )
            false
        }
    }

    fun openAppInfoSettings(context: Context): Boolean {
        return try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (t: Throwable) {
            CrashReporter.appendError(
                context = context,
                source = "PermissionHelper.openAppInfoSettings",
                message = "Could not open app info settings",
                throwable = t,
            )
            false
        }
    }
}
