package dev.oneapp.core.status

import dev.oneapp.core.money.Level
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StatusRulesTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0): Long = LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant().toEpochMilli()
    private val hour = 3_600_000L

    private fun facts(
        money: Level = Level.NORMAL, said: String? = null, offlineSince: Long? = null, aiOn: Boolean = false, aiFailingSince: Long? = null,
        broken: Int = 0, lastSearchOkAt: Long? = null, backupFolder: Boolean = false, lastBackupAt: Long? = null,
        desktopOn: Boolean = false, lastDesktopAt: Long? = null, desktopLateDays: Int = 3,
    ) = NoticeFacts(zone, money, said, offlineSince, aiOn, aiFailingSince, broken, lastSearchOkAt, backupFolder, lastBackupAt, desktopOn, lastDesktopAt, desktopLateDays)

    // S1.3 Keeps parts I don't use out of sight
    @Test fun noRowsShowNoPart() = assertEquals(emptySet(), shownParts(0, 0, 0, 0, 0))

    @Test fun oneGoalShowsOnlyGoals() = assertEquals(setOf(Part.GOALS), shownParts(1, 0, 0, 0, 0))

    // S4.1 Opens on where things stand
    @Test fun noMoneyGivesOnlyTheMoneyLineEvenWhenOffline() {
        val now = at(2026, 12, 23, 9)
        val n = notice(facts(money = Level.NONE, offlineSince = now - 20 * hour), now)!!
        assertEquals("This month's money is used up. The digest keeps coming, in plainer words.", n.text)
        assertEquals("2026-12:NONE:2026-12-23", n.said)
    }

    @Test fun aBackupOlderThan48HoursNamesTheDayOfTheLastOne() {
        val now = at(2026, 12, 23, 9)
        val n = notice(facts(backupFolder = true, lastBackupAt = now - 49 * hour), now)!!
        assertEquals("No backup since Monday.", n.text)
        assertNull(n.said)
    }

    @Test fun backupWithoutAFolderGivesNoLine() {
        val now = at(2026, 12, 23, 9)
        assertNull(notice(facts(backupFolder = false, lastBackupAt = now - 49 * hour), now))
    }

    @Test fun moneyComingBackOnTheFirstOfTheMonth() {
        val now = at(2027, 1, 1, 9)
        val n = notice(facts(money = Level.NORMAL, said = "2026-12:NONE:2026-12-22"), now)!!
        assertEquals("There's money again.", n.text)
        assertEquals("2027-01:NORMAL:2027-01-01", n.said)
    }

    @Test fun theMoneyLineIsSaidOnceForEachMonthAndLevel() {
        val now = at(2026, 12, 23, 9)
        assertNull(notice(facts(money = Level.NONE, said = "2026-12:NONE:2026-12-22", offlineSince = null), now))
    }

    @Test fun theMoneyLineStaysForTheDayItIsShown() {
        val now = at(2026, 12, 23, 18)
        assertEquals("2026-12:NONE:2026-12-23", notice(facts(money = Level.NONE, said = "2026-12:NONE:2026-12-23"), now)!!.said)
        val first = at(2027, 1, 1, 18)
        assertEquals("There's money again.", notice(facts(said = "2027-01:NORMAL:2027-01-01"), first)!!.text)
    }

    @Test fun lowMoneyAndTheOtherLines() {
        val now = at(2026, 12, 23, 9)
        assertEquals("Money is running low this month. Digs, paid searches and long reading are off until the 1st.", notice(facts(money = Level.TIGHT), now)!!.text)
        assertEquals("Money is running low this month. Digs are off until the 1st.", notice(facts(money = Level.CAREFUL), now)!!.text)
        assertEquals("No internet. New results will come once you're connected.", notice(facts(offlineSince = now - 12 * hour), now)!!.text)
        assertEquals("AI isn't answering. Plain rules are doing its work.", notice(facts(aiOn = true, aiFailingSince = now - 25 * hour), now)!!.text)
        assertEquals("Searching hasn't worked for a week. Have a look.", notice(facts(lastSearchOkAt = now - 8 * 24 * hour), now)!!.text)
        assertEquals("No copy on your desktop for 4 days.", notice(facts(desktopOn = true, lastDesktopAt = now - 4 * 24 * hour), now)!!.text)
    }

    @Test fun brokenSourcesAreCountedInWords() {
        val now = at(2026, 12, 23, 9)
        assertEquals("One source has been quiet for a week. Have a look.", notice(facts(broken = 1), now)!!.text)
        assertEquals("Three sources have been quiet for a week. Have a look.", notice(facts(broken = 3), now)!!.text)
        assertEquals("11 sources have been quiet for a week. Have a look.", notice(facts(broken = 11), now)!!.text)
    }

    @Test fun noLineWhenNothingHolds() = assertNull(notice(facts(), at(2026, 12, 23, 9)))

    // B3.3 Shows whether everything is running
    private fun healthFacts(backupOkAt: Long?, backupFolder: Boolean = true, digestAt: Long? = null) = HealthFacts(
        searchOkAt = null, searchFailing = false, digestAt = digestAt,
        backupFolder = backupFolder, backupOkAt = backupOkAt,
        desktopOn = false, desktopOkAt = null, desktopLateDays = 3,
        aiOn = false, aiOkAt = null, aiFailing = false,
        moneyInr = 148, limitInr = 2000, level = Level.NORMAL,
        mailOn = false, mailOkAt = null, phoneBackground = true,
    )

    @Test fun aBackupThreeHoursOldIsRunningThisMorning() {
        val now = at(2026, 12, 23, 9)
        val backup = healthFacts(backupOkAt = now - 3 * hour)
        val line = health(backup, now, zone).single { it.id == "backup" }
        assertEquals("Backed up this morning.", line.text)
        assertTrue(line.good)
    }

    @Test fun aBackupThreeDaysOldOnAThursdayIsLateSinceMonday() {
        val now = at(2026, 12, 24, 9)
        val line = health(healthFacts(backupOkAt = at(2026, 12, 21, 9)), now, zone).single { it.id == "backup" }
        assertEquals("No backup since Monday.", line.text)
        assertEquals(false, line.good)
    }

    @Test fun noFolderIsLateAndAFirstBackupStillToComeIsNot() {
        val now = at(2026, 12, 23, 9)
        fun backup(folder: Boolean, at: Long?) = health(healthFacts(backupOkAt = at, backupFolder = folder), now, zone).single { it.id == "backup" }
        assertEquals(false, backup(false, null).good)
        assertEquals("No backup yet.", backup(true, null).text)
        assertTrue(backup(true, null).good)
    }

    @Test fun olderDaysAreSaidAsTheyAre() {
        val now = at(2026, 12, 23, 9)
        fun digest(at: Long) = health(healthFacts(backupOkAt = now, digestAt = at), now, zone).single { it.id == "digest" }.text
        assertEquals("Digest ready yesterday.", digest(now - 24 * hour))
        assertEquals("No new digest since 14 December.", digest(at(2026, 12, 14, 9)))
    }

    @Test fun moneyLineShowsTheSpentAndTheLimit() {
        val now = at(2026, 12, 23, 9)
        val line = health(healthFacts(backupOkAt = now - hour), now, zone).single { it.id == "money" }
        assertEquals("₹148 of ₹2,000 this month.", line.text)
    }
}
