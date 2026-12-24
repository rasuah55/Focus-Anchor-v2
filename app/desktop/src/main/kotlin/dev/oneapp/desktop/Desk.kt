package dev.oneapp.desktop

import java.io.File
import java.io.IOException
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** What differs per system: keeping secrets, starting at sign-in, and opening a folder. */
interface Desk {
    /** Protects a secret for this user and this computer. The result is safe to keep in the settings file. */
    fun protect(s: String): String
    fun reveal(blob: String): String
    fun startAtSignIn(on: Boolean)
    fun open(dir: File)
}

/** Windows: DPAPI through PowerShell. Secrets go to PowerShell on stdin as base64, never on the command line. */
class WindowsDesk : Desk {
    override fun protect(s: String): String = powershell(PROTECT, base64(s)).trim()

    override fun reveal(blob: String): String = String(Base64.getDecoder().decode(powershell(REVEAL, base64(blob)).trim()), Charsets.UTF_8)

    override fun startAtSignIn(on: Boolean) {
        if (!on) {
            powershell(START_OFF, "")
            return
        }
        val app = System.getProperty("jpackage.app-path") ?: throw IOException("This program was not started from its app image.")
        powershell(START_ON, base64(app))
    }

    override fun open(dir: File) {
        ProcessBuilder("explorer.exe", dir.absolutePath).start()
    }

    private fun base64(s: String): String = Base64.getEncoder().encodeToString(s.toByteArray(Charsets.UTF_8))

    private fun powershell(script: String, input: String): String {
        val process = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", script)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        process.outputStream.use { it.write((input + "\n").toByteArray(Charsets.UTF_8)) }
        // Read on the side: reading here would wait for ever on a PowerShell that hangs, and not reading can block it.
        val out = CompletableFuture.supplyAsync { process.inputStream.bufferedReader(Charsets.UTF_8).readText() }
        if (!process.waitFor(60, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw IOException("PowerShell did not answer in time.")
        }
        if (process.exitValue() != 0) throw IOException("PowerShell failed (${process.exitValue()}).")
        return out.get()
    }

    private companion object {
        const val PROTECT = "\$p = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String([Console]::In.ReadLine())); " +
            "\$p | ConvertTo-SecureString -AsPlainText -Force | ConvertFrom-SecureString"
        const val REVEAL = "\$blob = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String([Console]::In.ReadLine())); " +
            "\$secure = \$blob | ConvertTo-SecureString; " +
            "\$ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR(\$secure); " +
            "try { \$plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR(\$ptr) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR(\$ptr) }; " +
            "[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes(\$plain))"
        const val LINK = "Join-Path ([Environment]::GetFolderPath('Startup')) 'One.lnk'"
        const val START_ON = "\$lnk = $LINK; \$t = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String([Console]::In.ReadLine())); " +
            "\$s = (New-Object -ComObject WScript.Shell).CreateShortcut(\$lnk); \$s.TargetPath = \$t; \$s.Save()"
        const val START_OFF = "Remove-Item -Path ($LINK) -ErrorAction SilentlyContinue"
    }
}
