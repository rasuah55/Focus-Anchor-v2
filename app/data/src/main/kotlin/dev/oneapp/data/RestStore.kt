package dev.oneapp.data

import dev.oneapp.core.net.RestBook

/**
 * Keeps each host's rest in `status` as "rest:<host>", so a rest is still there after a restart or a new RestBook.
 * The detail is the time the rest ends, in milliseconds.
 */
class RestStore(private val status: StatusBook) : RestBook {
    override suspend fun until(host: String): Long? = status.get(idOf(host))?.takeIf { !it.ok }?.detail?.toLongOrNull()

    override suspend fun rest(host: String, until: Long) = status.bad(idOf(host), until.toString())

    private fun idOf(host: String) = "rest:$host"
}
