package dev.oneapp.desktop

import dev.oneapp.core.AppClock
import dev.oneapp.core.dayOf
import dev.oneapp.core.today
import java.awt.Color
import java.awt.Font
import java.awt.MenuItem
import java.awt.PopupMenu
import java.awt.RenderingHints
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.image.BufferedImage
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.swing.JFileChooser
import javax.swing.JOptionPane
import javax.swing.SwingUtilities

const val NO_COPY = "No copy has arrived yet."
const val CANT_WRITE = "I can't write to that folder."
private const val USE_NEW = "Use the new phone"

/** What the tray knows after the last look. */
data class TrayState(val lastCopy: Long? = null, val fault: String? = null, val unusable: List<String> = emptyList(), val ask: Applied.Ask? = null)

enum class Choice { OPEN, CHECK, SETTINGS, NEW_PHONE_FILE, UNUSABLE, USE_NEW_PHONE, QUIT }

/** One line of the menu; without a choice it only says something. */
data class MenuLine(val words: String, val choice: Choice? = null)

/** The menu's words, in their order. */
fun menu(state: TrayState, clock: AppClock): List<MenuLine> = buildList {
    add(MenuLine(state.lastCopy?.let { "Last copy: ${whenCopied(it, clock)}" } ?: "No copy yet"))
    state.fault?.let { add(MenuLine(it)) }
    state.ask?.let {
        add(MenuLine(askWords(it)))
        add(MenuLine(USE_NEW, Choice.USE_NEW_PHONE))
    }
    add(MenuLine("Open the folder", Choice.OPEN))
    add(MenuLine("Check now", Choice.CHECK))
    add(MenuLine("Settings", Choice.SETTINGS))
    add(MenuLine("Make a file for a new phone", Choice.NEW_PHONE_FILE))
    val bad = state.unusable.size
    if (bad > 0) add(MenuLine("I can't use $bad ${if (bad == 1) "file" else "files"}", Choice.UNUSABLE))
    add(MenuLine("Quit", Choice.QUIT))
}

fun askWords(ask: Applied.Ask): String =
    "A different phone is sending, with ${ask.newNotes} ${if (ask.newNotes == 1) "note" else "notes"}. Your folder has ${ask.oldNotes}."

/** What is said before the file for a new phone is made. */
fun newPhoneWords(madeAt: Long, clock: AppClock): String =
    "This has everything up to ${day(clock.dayOf(madeAt), clock)}, ${time(madeAt, clock)}. " +
        "What you added on the old phone after that isn't in it. The file isn't encrypted."

fun zipName(madeAt: Long, clock: AppClock): String = "For a new phone ${clock.dayOf(madeAt)}.zip"

/** The chosen name with ".zip", and a number behind it when a file of that name is there: nothing is written over. */
fun freeZip(chosen: File): File {
    val name = chosen.name
    val stem = if (name.endsWith(".zip", ignoreCase = true)) name.dropLast(4) else name
    var file = File(chosen.absoluteFile.parentFile, "$stem.zip")
    var n = 2
    while (file.exists()) file = File(chosen.absoluteFile.parentFile, "$stem (${n++}).zip")
    return file
}

/** "today at 08:12", "yesterday at 08:12", else "4 January at 08:12". */
private fun whenCopied(at: Long, clock: AppClock): String {
    val day = clock.dayOf(at)
    val said = when (day) {
        clock.today() -> "today"
        clock.today().minusDays(1) -> "yesterday"
        else -> day(day, clock)
    }
    return "$said at ${time(at, clock)}"
}

private fun day(day: LocalDate, clock: AppClock): String =
    day.format(DateTimeFormatter.ofPattern(if (day.year == clock.today().year) "d MMMM" else "d MMMM yyyy", Locale.ENGLISH))

private fun time(at: Long, clock: AppClock): String = DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(at).atZone(clock.zone()))

/** The icon beside the clock, its menu and its questions. All of it runs on Swing's thread. */
class Tray(private val clock: AppClock) {
    private var choose: (Choice) -> Unit = {}
    private var icon: TrayIcon? = null
    private var asked = false

    fun start(choose: (Choice) -> Unit) {
        this.choose = choose
        SwingUtilities.invokeAndWait {
            icon = TrayIcon(picture(SystemTray.getSystemTray().trayIconSize.width), "One", PopupMenu()).also {
                it.isImageAutoSize = true
                SystemTray.getSystemTray().add(it)
            }
        }
        show(TrayState())
    }

    fun show(state: TrayState) = SwingUtilities.invokeLater {
        val icon = icon ?: return@invokeLater
        val menu = icon.popupMenu
        menu.removeAll()
        for (line in menu(state, clock)) {
            val item = MenuItem(line.words)
            val choice = line.choice
            if (choice == null) item.isEnabled = false else item.addActionListener { choose(choice) }
            menu.add(item)
        }
        icon.toolTip = menu(state, clock).first().words
        // Asked once; "Not yet" leaves the question in the menu.
        val ask = state.ask
        if (ask == null) {
            asked = false
        } else if (!asked) {
            asked = true
            question(ask)
        }
    }

    fun tell(words: String) = SwingUtilities.invokeLater { JOptionPane.showMessageDialog(null, words, "One", JOptionPane.PLAIN_MESSAGE) }

    fun list(names: List<String>) = tell("I can't use these:\n" + names.joinToString("\n"))

    fun newPhoneFile(madeAt: Long?, save: (File) -> Unit) = SwingUtilities.invokeLater {
        if (madeAt == null) {
            tell(NO_COPY)
            return@invokeLater
        }
        val go = JOptionPane.showConfirmDialog(null, newPhoneWords(madeAt, clock), "One", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE)
        if (go != JOptionPane.OK_OPTION) return@invokeLater
        val chooser = JFileChooser()
        chooser.selectedFile = File(chooser.currentDirectory, zipName(madeAt, clock))
        if (chooser.showSaveDialog(null) == JFileChooser.APPROVE_OPTION) save(chooser.selectedFile)
    }

    private fun question(ask: Applied.Ask) {
        val answers = arrayOf(USE_NEW, "Not yet")
        val answer = JOptionPane.showOptionDialog(
            null, askWords(ask), "One", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, answers, answers[1],
        )
        if (answer == 0) choose(Choice.USE_NEW_PHONE)
    }

    /** Drawn, so that no picture file is needed. */
    private fun picture(size: Int): BufferedImage = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB).also { image ->
        val g = image.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(0x1F, 0x5F, 0xAF)
        g.fillOval(0, 0, size, size)
        g.color = Color.WHITE
        g.font = Font(Font.SANS_SERIF, Font.BOLD, size * 3 / 4)
        val width = g.fontMetrics.stringWidth("1")
        g.drawString("1", (size - width) / 2, (size - g.fontMetrics.height) / 2 + g.fontMetrics.ascent)
        g.dispose()
    }
}
