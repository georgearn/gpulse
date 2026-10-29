package app.pulse.core.watch.sync

import android.content.Context
import java.io.File

/** Raw FIT files downloaded from the watch, kept so nothing is lost if parsing improves later. */
class FitStorage(context: Context) {
    private val directory = File(context.filesDir, "fit").apply { mkdirs() }

    fun has(name: String): Boolean = File(directory, name).exists()

    fun save(name: String, bytes: ByteArray): File = File(directory, name).also { it.writeBytes(bytes) }

    fun files(): List<File> = directory.listFiles().orEmpty().filter { it.extension == "fit" }.sortedBy { it.name }
}
