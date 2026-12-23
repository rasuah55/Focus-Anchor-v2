package dev.oneapp.core.mail

import java.io.ByteArrayInputStream
import java.util.Properties
import javax.mail.AuthenticationFailedException
import javax.mail.Part
import javax.mail.Session
import javax.mail.internet.ContentType
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

/** One mail, taken apart. body = its HTML, or its plain text when it has no HTML. What a mail doesn't say is null. */
class Letter(
    val messageId: String?, val fromName: String?, val fromAddress: String, val listId: String?, val subject: String, val sentAt: Long?,
    val body: String, val unsubscribe: String?, val unsubscribePost: String?, val authResults: String?,
) {
    companion object {
        /** Null when the bytes are no mail that can be read: no sender, or no text in it. */
        fun read(raw: ByteArray): Letter? = runCatching {
            val message = MimeMessage(Session.getInstance(Properties()), ByteArrayInputStream(raw))
            val from = message.from?.firstOrNull() as? InternetAddress ?: return null
            val address = from.address?.trim()?.takeIf { '@' in it } ?: return null
            val body = textOf(message, "text/html") ?: textOf(message, "text/plain") ?: return null
            fun header(name: String) = message.getHeader(name)?.firstOrNull()?.trim()?.ifEmpty { null }
            val list = header("List-Id")?.let { it.substringAfterLast('<').substringBefore('>').trim().ifEmpty { null } }
            // Only the topmost Authentication-Results is the receiving server's own; a sender can write any below it.
            Letter(
                message.messageID, from.personal?.trim()?.ifEmpty { null }, address, list, message.subject.orEmpty().trim(), message.sentDate?.time,
                body, header("List-Unsubscribe"), header("List-Unsubscribe-Post"), header("Authentication-Results"),
            )
        }.getOrNull()

        private fun textOf(part: Part, type: String): String? {
            if (Part.ATTACHMENT.equals(part.disposition, ignoreCase = true)) return null
            if (part.isMimeType("multipart/*")) {
                val parts = MimeMultipart(part.dataHandler.dataSource)
                return (0 until parts.count).firstNotNullOfOrNull { textOf(parts.getBodyPart(it), type) }
            }
            if (!part.isMimeType(type)) return null
            val charset = runCatching { charset(ContentType(part.contentType).getParameter("charset")) }.getOrDefault(Charsets.UTF_8)
            return String(part.inputStream.readBytes(), charset).ifBlank { null }
        }
    }
}

/** The mailbox refused the password, as opposed to any other fault. */
fun Throwable.isWrongPassword(): Boolean = generateSequence(this) { it.cause }.any { it is AuthenticationFailedException }
