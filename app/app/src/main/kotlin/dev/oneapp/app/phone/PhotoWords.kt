package dev.oneapp.app.phone

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.room.RoomRawQuery
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dev.oneapp.core.model.JobState
import dev.oneapp.core.model.Tables
import dev.oneapp.core.sync.Readable
import dev.oneapp.data.Store
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** The scripts the phone reads. */
enum class Script { LATIN, DEVANAGARI }

/** Reads the text of one photo file. A fake in tests; ML Kit on the phone. */
interface WordReader {
    suspend fun read(file: File, script: Script): String
}

/**
 * Reads the words of the photos that are WAITING, one at a time, and saves them beside each photo.
 * Devanagari when that reading has a Devanagari letter, else Latin. The words are never logged.
 */
class PhotoWords(private val store: Store, private val dir: File, private val reader: WordReader = MlKitWordReader()) {
    suspend fun readWaiting() {
        val waiting = store.db.daoOf(Tables.photo).many(
            RoomRawQuery("SELECT * FROM photo WHERE wordsState = ? AND deletedAt IS NULL") { it.bindText(1, JobState.WAITING.name) },
        )
        for (photo in waiting) {
            val (words, state) = try {
                recognise(File(dir, Readable.photoName(photo)))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null to JobState.FAILED
            }
            store.quiet {
                val now = get(Tables.photo, photo.id) ?: return@quiet
                if (now.wordsState == JobState.WAITING) put(Tables.photo, now.copy(words = words, wordsState = state))
            }
        }
    }

    private suspend fun recognise(file: File): Pair<String?, JobState> {
        val devanagari = reader.read(file, Script.DEVANAGARI)
        val text = if (devanagari.any(::isDevanagariLetter)) devanagari else reader.read(file, Script.LATIN)
        return if (text.isBlank()) null to JobState.NONE else text to JobState.DONE
    }

    private fun isDevanagariLetter(c: Char): Boolean =
        Character.isLetter(c) && Character.UnicodeScript.of(c.code) == Character.UnicodeScript.DEVANAGARI
}

/** ML Kit on the phone. The photo is scaled so its longest side is at most 2,000 px. Nothing leaves the phone with the photo or its text. */
class MlKitWordReader : WordReader {
    override suspend fun read(file: File, script: Script): String = withContext(Dispatchers.IO) {
        val bitmap = scaled(file)
        val recognizer = recognizer(script)
        try {
            recognizer.process(InputImage.fromBitmap(bitmap, turn(file))).await().text
        } finally {
            recognizer.close()
            bitmap.recycle()
        }
    }

    private fun recognizer(script: Script): TextRecognizer = when (script) {
        Script.LATIN -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        Script.DEVANAGARI -> TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
    }

    /** A camera saves the picture as the sensor saw it and notes how far to turn it; unturned words can't be read. */
    private fun turn(file: File): Int =
        when (ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }

    private fun scaled(file: File): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: throw IOException("Couldn't read that photo")
        val side = maxOf(decoded.width, decoded.height)
        if (side <= MAX_SIDE) return decoded
        val factor = MAX_SIDE.toDouble() / side
        return Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * factor).toInt().coerceAtLeast(1),
            (decoded.height * factor).toInt().coerceAtLeast(1),
            true,
        ).also { decoded.recycle() }
    }

    private companion object {
        const val MAX_SIDE = 2_000
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnSuccessListener { continuation.resume(it) }
    addOnFailureListener { continuation.resumeWithException(it) }
}
