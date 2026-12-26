package dev.oneapp.core.net

/** Every key the app may hold. Kept on the phone only: never in the database, a backup, a copy, a log or a report. */
enum class KeyName { OPENROUTER, EXA, TAVILY, BRAVE, DEEPSEEK, GITHUB, GITHUB_READ, MAIL_ADDRESS, MAIL_PASSWORD, DESKTOP_PASSPHRASE }

/** Reads a key by name. Null = not set (or not readable: the field then asks for it again). */
interface Keys {
    fun get(name: KeyName): String?
}
