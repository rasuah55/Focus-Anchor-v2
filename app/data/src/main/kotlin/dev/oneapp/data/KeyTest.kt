package dev.oneapp.data

import dev.oneapp.core.net.Http
import dev.oneapp.core.net.KeyName
import dev.oneapp.core.net.Keys
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.net.UnknownHostException

/**
 * Tries a saved key with the service's cheapest call and says what came back, in words. The key is read, sent and dropped:
 * never logged, never kept. [freeUsedUp] says whether this month's free searches of a service are gone; then nothing is sent.
 * Brave's count as paid: [pay] counts its search before it is sent, and says no when this month's money doesn't allow it.
 */
class KeyTest(
    private val http: Http, private val keys: Keys,
    private val pay: suspend () -> Boolean = { true },
    private val freeUsedUp: suspend (KeyName) -> Boolean = { false },
) {
    suspend fun testKey(name: KeyName): String {
        val key = keys.get(name) ?: return NO_KEY
        if (name in SEARCHES && freeUsedUp(name)) return USED_UP
        if (name == KeyName.BRAVE && !pay()) return NO_MONEY
        return try {
            val got = call(name, key) ?: return NO_TEST
            when {
                name == KeyName.DEEPSEEK && got.ok && EMPTY.containsMatchIn(got.text) -> NOTHING_LEFT
                got.ok -> if (name == KeyName.BRAVE) ONE_PAID else if (name in SEARCHES) ONE_SEARCH else COST_NOTHING
                got.code == 401 || got.code == 403 -> REFUSED
                got.code == 402 || got.code == 429 -> NOTHING_LEFT
                else -> SAVED_NO_ANSWER
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownHostException) {
            NO_CONNECTION
        } catch (e: IOException) {
            SAVED_NO_ANSWER
        } catch (e: Exception) {
            SAVED_NO_ANSWER
        }
    }

    /** The one call of each service that proves the key. Null for a field that has no test. */
    private suspend fun call(name: KeyName, key: String) = when (name) {
        KeyName.OPENROUTER -> http.get("https://openrouter.ai/api/v1/key", mapOf("Authorization" to "Bearer $key"))
        KeyName.GITHUB, KeyName.GITHUB_READ -> http.get("https://api.github.com/user", mapOf("Authorization" to "Bearer $key"))
        KeyName.EXA -> http.post("https://api.exa.ai/search", """{"query":"weather","numResults":1}""", mapOf("x-api-key" to key))
        KeyName.TAVILY -> http.post("https://api.tavily.com/search", """{"query":"weather","max_results":1}""", mapOf("Authorization" to "Bearer $key"))
        KeyName.BRAVE -> http.get("https://api.search.brave.com/res/v1/web/search?q=weather&count=1", mapOf("X-Subscription-Token" to key))
        // What is left on the account: asking is free, a search is not.
        KeyName.DEEPSEEK -> http.get("https://api.deepseek.com/user/balance", mapOf("Authorization" to "Bearer $key"))
        KeyName.MAIL_ADDRESS, KeyName.MAIL_PASSWORD, KeyName.DESKTOP_PASSPHRASE -> null
    }

    companion object {
        private val EMPTY = Regex(""""is_available"\s*:\s*false""")
        private val SEARCHES = setOf(KeyName.EXA, KeyName.TAVILY, KeyName.BRAVE)
        const val COST_NOTHING = "Works. This test cost nothing."
        const val ONE_SEARCH = "Works. This test used 1 free search."
        const val ONE_PAID = "Works. This test counted as one paid search, under ₹1."
        const val NO_MONEY = "This month's money is used up, so I didn't test it."
        const val REFUSED = "That key wasn't accepted."
        const val NOTHING_LEFT = "That account has nothing left this month."
        const val NO_CONNECTION = "Needs a connection"
        const val SAVED_NO_ANSWER = "The service didn't answer. Your key is saved."
        const val USED_UP = "Free searches are used up, so I didn't test it."
        const val NO_KEY = "Save a key first."
        const val NO_TEST = "This field has no test."
    }
}
