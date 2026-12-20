package io.sonora.feature.waveform

import io.sonora.core.spi.Waveform
import kmpcommon.WorkerThread
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path
import okio.buffer
import okio.use

/** One small file per measured song under [dir], named by its key's hash. */
internal class WaveformStore(private val fileSystem: FileSystem, private val dir: Path) {
    private fun file(key: String): Path = dir / (key.encodeUtf8().sha256().hex().take(32) + ".wf")

    /** A fresh path for a stream's passing copy. */
    fun scratch(key: String): Path = dir / "tmp" / key.encodeUtf8().sha256().hex().take(32)

    @WorkerThread
    fun read(key: String): Waveform? {
        val path = file(key)
        if (!fileSystem.exists(path)) return null
        return fileSystem.source(path).buffer().use { source ->
            if (source.readInt() != MAGIC) return null
            val duration = source.readLong()
            val lead = source.readLong()
            val tail = source.readLong()
            val count = source.readInt()
            if (count !in 1..4096) return null
            val bytes = source.readByteArray(count.toLong())
            Waveform(FloatArray(count) { (bytes[it].toInt() and 0xFF) / 255f }, duration, lead, tail)
        }
    }

    @WorkerThread
    fun write(key: String, waveform: Waveform) {
        fileSystem.createDirectories(dir)
        val path = file(key)
        val partial = dir / (path.name + ".part")
        fileSystem.sink(partial).buffer().use { sink ->
            sink.writeInt(MAGIC)
            sink.writeLong(waveform.durationMs)
            sink.writeLong(waveform.leadSilenceMs)
            sink.writeLong(waveform.tailSilenceMs)
            sink.writeInt(waveform.levels.size)
            for (level in waveform.levels) sink.writeByte((level.coerceIn(0f, 1f) * 255f + 0.5f).toInt())
        }
        fileSystem.atomicMove(partial, path)
    }

    @WorkerThread
    fun clearScratch() {
        fileSystem.deleteRecursively(dir / "tmp", mustExist = false)
    }

    private companion object {
        const val MAGIC = 0x534E5731
    }
}
