package dev.agentx.data.changelog

import dev.agentx.BuildConfig
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import dev.agentx.i18n.L

/** One released version, from version.json at the commit that last changed it (see the generateChangelog Gradle task). */
data class ChangelogEntry(
    val versionCode: Int,
    val versionName: String,
    /** yyyy-MM-dd of that commit, or null for a version that isn't committed yet. */
    val date: String?,
    val changes: List<String>
)

/** What a line of the changelog is, guessed from its first word. */
enum class ChangeKind(private val labelText: () -> String) { NEW({ L.changelog.changelog.new }), FIXED({ L.changelog.changelog.fixed }), IMPROVED({ L.changelog.changelog.improved }), REMOVED({ L.changelog.changelog.removed });
    val label: String get() = labelText()
}

class ChangeLine(val text: String, val kind: ChangeKind)

/** A version ready to show: everything the page needs is worked out once, not while scrolling. */
class ChangelogVersion(
    val versionCode: Int,
    val versionName: String,
    /** "Nov 4, 2026", or null when not dated. */
    val dateLabel: String?,
    /** "Today", "3 days ago", "2 months ago"…, or null when not dated. */
    val relativeLabel: String?,
    /** "November 2026", or null when not dated; the page starts a month section when this changes. */
    val monthLabel: String?,
    /** "Nov 2026", or null when not dated. */
    val shortMonthLabel: String?,
    val lines: List<ChangeLine>,
    val counts: Map<ChangeKind, Int>,
    val isInstalled: Boolean,
    val isLatest: Boolean
)

object Changelog {
    /** v3.0.0-beta.10 is the first AgentX release (beta.9 and earlier were upstream). */
    const val FIRST_AGENTX_VERSION_CODE = 181

    /** Newest first. Built on first use (a few dozen entries, so it's cheap). */
    val versions: List<ChangelogVersion> by lazy { build(GeneratedChangelog.entries.filter { it.versionCode >= FIRST_AGENTX_VERSION_CODE }) }

    /** The date of the first release ("Sep 30, 2026"), for the end of the timeline. */
    val firstDateLabel: String? get() = versions.lastOrNull { it.dateLabel != null }?.dateLabel

    /** The month of the first release ("Sep 2026"), for the page header. */
    val firstMonthLabel: String? get() = versions.lastOrNull { it.shortMonthLabel != null }?.shortMonthLabel

    /** Compact plain-text feature history from beta.10 onward for read-only UI Playground context. */
    fun sandboxSummary(maxVersions: Int = 60, maxChars: Int = 10_000): String {
        val sorted = GeneratedChangelog.entries
            .filter { it.versionCode >= FIRST_AGENTX_VERSION_CODE }
            .sortedByDescending { it.versionCode }
            .take(maxVersions)
        if (sorted.isEmpty()) return ""
        val sb = StringBuilder()
        for (entry in sorted) {
            val date = entry.date?.let { " ($it)" }.orEmpty()
            val header = "v${entry.versionName}$date:\n"
            if (sb.length + header.length > maxChars) break
            sb.append(header)
            for (line in entry.changes) {
                val compact = line.trim().let { if (it.length > 160) it.take(157) + "..." else it }
                val bullet = "- $compact\n"
                if (sb.length + bullet.length > maxChars) return sb.toString().trimEnd()
                sb.append(bullet)
            }
        }
        return sb.toString().trimEnd()
    }

    private fun build(entries: List<ChangelogEntry>): List<ChangelogVersion> {
        val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getDefault() }
        val day = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        val month = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
        val shortMonth = SimpleDateFormat("MMM yyyy", Locale.getDefault())
        val today = Calendar.getInstance().apply { clearTime() }
        val newest = entries.maxOfOrNull { it.versionCode }
        return entries.sortedByDescending { it.versionCode }.map { e ->
            val parsed = e.date?.let { runCatching { iso.parse(it) }.getOrNull() }
            val lines = e.changes.map { ChangeLine(it.capitalizeFirst(), kindOf(it)) }
            ChangelogVersion(
                versionCode = e.versionCode,
                versionName = e.versionName,
                dateLabel = parsed?.let(day::format),
                relativeLabel = parsed?.let { relative(today, Calendar.getInstance().apply { time = it; clearTime() }) },
                monthLabel = parsed?.let(month::format),
                shortMonthLabel = parsed?.let(shortMonth::format),
                lines = lines,
                counts = lines.groupingBy { it.kind }.eachCount(),
                isInstalled = e.versionCode == BuildConfig.VERSION_CODE,
                isLatest = e.versionCode == newest
            )
        }
    }

    private fun kindOf(line: String): ChangeKind {
        val first = line.trim().lowercase().split(' ', '(', ':', ',').firstOrNull().orEmpty()
        return when {
            first.startsWith("add") || first.startsWith("new") || first.startsWith("introduc") || first == "initial" -> ChangeKind.NEW
            first.startsWith("fix") || first.startsWith("bug") || first == "resolved" -> ChangeKind.FIXED
            first.startsWith("remov") || first.startsWith("drop") || first.startsWith("delet") -> ChangeKind.REMOVED
            else -> ChangeKind.IMPROVED
        }
    }

    private fun relative(today: Calendar, date: Calendar): String {
        val days = ((today.timeInMillis - date.timeInMillis) / 86_400_000L).toInt()
        return when {
            days <= 0 -> L.changelog.changelog.today
            days == 1 -> L.changelog.changelog.yesterday
            days < 7 -> L.changelog.changelog.countDaysAgo(days)
            days < 14 -> L.changelog.changelog.lastWeek
            days < 31 -> L.changelog.changelog.countWeeksAgo(days / 7)
            days < 61 -> L.changelog.changelog.lastMonth
            days < 365 -> L.changelog.changelog.countMonthsAgo(days / 30)
            days < 730 -> L.changelog.changelog.lastYear
            else -> L.changelog.changelog.countYearsAgo(days / 365)
        }
    }

    private fun Calendar.clearTime() {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    private fun String.capitalizeFirst() = replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
}
