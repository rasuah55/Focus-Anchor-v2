package dev.oneapp.desktop

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.IOException
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComponent
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JPasswordField
import javax.swing.JTextField
import javax.swing.SwingUtilities
import java.awt.BorderLayout
import java.awt.GridLayout

/** The one window: the four answers, the sign-in switch and Save. A fault is shown under the form. */
class SettingsWindow(private val saver: Saver, private val current: Loaded?) {
    private val scope = CoroutineScope(Dispatchers.IO)

    fun show() {
        SwingUtilities.invokeLater { build().isVisible = true }
    }

    private fun build(): JFrame {
        val frame = JFrame("Settings")
        frame.defaultCloseOperation = JFrame.DISPOSE_ON_CLOSE

        val repo = JTextField(current?.repo.orEmpty(), 28)
        val token = JPasswordField(current?.token.orEmpty(), 28)
        val passphrase = JPasswordField(current?.passphrase.orEmpty(), 28)
        val folder = JTextField(current?.folder.orEmpty(), 28)
        val signIn = JCheckBox("Start when I sign in", current?.startAtSignIn ?: true)
        val fault = JLabel(" ")
        val save = JButton("Save")

        val form = JPanel(GridLayout(0, 2, 8, 8))
        fun row(label: String, field: JComponent) {
            form.add(JLabel(label))
            form.add(field)
        }
        row("Repository (owner/name)", repo)
        row("Key from GitHub", token)
        row("Passphrase", passphrase)
        row("Folder", folder)
        form.add(JLabel(""))
        form.add(signIn)

        save.addActionListener {
            save.isEnabled = false
            fault.text = " "
            val answers = Answers(
                repo = repo.text.trim(),
                token = token.password.concatToString().trim(),
                passphrase = passphrase.password.concatToString(),
                folder = folder.text.trim(),
                startAtSignIn = signIn.isSelected,
            )
            scope.launch {
                val sentence = try {
                    saver.save(answers)
                } catch (e: IOException) {
                    e.message ?: "I can't save the settings."
                }
                SwingUtilities.invokeLater {
                    save.isEnabled = true
                    if (sentence == null) frame.dispose() else fault.text = sentence
                }
            }
        }

        val bottom = JPanel(BorderLayout(8, 8))
        bottom.add(fault, BorderLayout.CENTER)
        bottom.add(save, BorderLayout.EAST)
        val content = JPanel(BorderLayout(12, 12))
        content.add(form, BorderLayout.CENTER)
        content.add(bottom, BorderLayout.SOUTH)
        frame.contentPane.add(content)
        frame.pack()
        frame.setLocationRelativeTo(null)
        return frame
    }
}
