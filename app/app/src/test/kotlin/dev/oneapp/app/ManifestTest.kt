package dev.oneapp.app

import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/** B1.1 check 1: the app asks for nothing outside the table in 02-architecture.md, "What Android has to allow". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManifestTest {
    private val table = setOf(
        "android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE", "android.permission.RECEIVE_BOOT_COMPLETED",
        "android.permission.WAKE_LOCK", "android.permission.VIBRATE",
        "android.permission.FOREGROUND_SERVICE", "android.permission.FOREGROUND_SERVICE_SPECIAL_USE", "android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED",
        "android.permission.USE_EXACT_ALARM", "android.permission.POST_NOTIFICATIONS", "android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS",
        "android.permission.USE_FULL_SCREEN_INTENT", "android.permission.POST_PROMOTED_NOTIFICATIONS",
    )

    @Test fun asksNothingOutsideTheTable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        // AndroidX adds the app's own signature permission for dynamic receivers. It grants nothing from outside the app; B1.1 allows a library's for the same work.
        val ownReceiverPermission = "${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
        assertEquals(emptyList(), (asked - table - ownReceiverPermission).sorted(), "permissions the table does not allow")
    }
}
