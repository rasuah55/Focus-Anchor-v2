package dev.oneapp.app.phone

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/** The first start's pages, in their order. `page` is the name kept in status as "first:<page>". */
enum class Step(val page: String) {
    WHAT("what"), NOTIFY("notify"), BATTERY("battery"), MAKER("maker"), FOLDER("folder"), NOTES("notes"), FOLLOW("follow");

    companion object {
        /** The step a status page name stands for, or null for "end" and anything unknown. */
        fun of(page: String): Step? = entries.firstOrNull { it.page == page }
    }
}

/** Makers that have a page of their own. Any other maker's page is skipped. */
private val MAKERS_WITH_PAGE = setOf("samsung", "xiaomi", "redmi", "poco", "oneplus", "oppo", "realme", "vivo")

/**
 * The next page not yet answered (done or skipped), in order. The maker page is left out for a maker without one, so the folder page follows the battery page.
 * null = every page is answered.
 */
fun nextStep(done: Set<Step>, maker: String): Step? = Step.entries.firstOrNull { step ->
    step !in done && (step != Step.MAKER || maker in MAKERS_WITH_PAGE)
}

/**
 * The intents of the maker page, tried in order: the first that opens wins. The last is always the app's own settings page.
 * Samsung: its "Never sleeping" list (activity_type 2). Xiaomi and Redmi and Poco: the autostart screen, then app details. Others: app details.
 * An empty list is a maker without a page.
 */
fun makerIntents(maker: String, pkg: String): List<Intent> {
    val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
    return when (maker) {
        "samsung" -> listOf(
            Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").setPackage("com.samsung.android.lool").putExtra("activity_type", 2),
            details,
        )
        "xiaomi", "redmi", "poco" -> listOf(
            Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
            details,
        )
        "oneplus", "oppo", "realme", "vivo" -> listOf(details)
        else -> emptyList()
    }
}
