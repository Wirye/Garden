package com.example.garden.utils

import android.content.Context
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.net.toUri
import com.example.garden.database.entities.LinkData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

private const val TAG = "TrackLyrics"
private const val MAX_TAG_BYTES = 32 * 1024 * 1024    // ID3-тег с обложками может быть большим
private const val MAX_OGG_PACKET_BYTES = 16 * 1024 * 1024
private const val MAX_LRC_BYTES = 2L * 1024 * 1024

/** Строка с меткой времени: [mm:ss...]. По ней отличаем синхронизированный текст от обычного. */
private val LRC_LINE = Regex("""(?m)^\s*\[\d{1,3}:\d{2}""")

private class LyricsCandidate(val text: String, val synced: Boolean)

/**
 * Достаёт текст песни из файла трека. Возвращает строку в том виде, как её ждёт поле `lyrics`:
 * LRC (с метками времени), если в файле есть синхронизированный текст, иначе обычный. Нет текста - null.
 *
 * Что читается из самого файла:
 * - MP3 (и любой файл с ID3v2 в начале): кадры SYLT (синхронизированный, переводится в LRC) и USLT;
 * - FLAC: Vorbis-комментарии LYRICS / UNSYNCEDLYRICS / SYNCEDLYRICS и т.п.;
 * - OGG (Vorbis, Opus, FLAC в Ogg): те же Vorbis-комментарии;
 * - M4A/MP4/AAC: атом ©lyr.
 * Если у файла есть обычный путь (/storage/... или file://), то рядом ещё ищется одноимённый .lrc.
 *
 * Выбор: синхронизированный текст важнее обычного; из нескольких обычных берётся самый длинный.
 * Функция не бросает исключений: любая ошибка чтения - просто null.
 *
 * @param uriString путь вида /storage/... или content://... (как в LinkData.Device)
 */
suspend fun extractTrackLyrics(context: Context, uriString: String): String? =
    withContext(Dispatchers.IO) {
        val candidates = ArrayList<LyricsCandidate>()

        runCatching {
            openInput(context.applicationContext, uriString)?.use { input ->
                readEmbeddedLyrics(ChannelReader(input.channel), candidates)
            }
        }.onFailure { Log.e(TAG, "Cannot read embedded lyrics: ${it.message}") }

        runCatching { readSidecarLrc(uriString) }
            .getOrNull()
            ?.let { addCandidate(candidates, it) }

        val best = candidates.firstOrNull { it.synced }
            ?: candidates.maxByOrNull { it.text.length }
        best?.text
    }

suspend fun extractTrackLyrics(context: Context, track: LinkData.Device): String? =
    extractTrackLyrics(context, track.path)

// ───────────── доступ к файлу ─────────────

private fun openInput(context: Context, uriString: String): FileInputStream? =
    if (uriString.startsWith("/")) {
        FileInputStream(File(uriString))
    } else {
        context.contentResolver.openFileDescriptor(uriString.toUri(), "r")
            ?.let { ParcelFileDescriptor.AutoCloseInputStream(it) }
    }

/** Чтение с произвольной позиции без загрузки файла целиком (moov в MP4 может быть в конце). */
private class ChannelReader(private val channel: FileChannel) {
    val size: Long = channel.size()

    fun read(position: Long, length: Int): ByteArray? {
        if (length < 0 || position < 0 || position + length > size) return null
        val buffer = ByteBuffer.allocate(length)
        var p = position
        while (buffer.hasRemaining()) {
            val n = channel.read(buffer, p)
            if (n < 0) return null
            p += n
        }
        return buffer.array()
    }
}

private fun readEmbeddedLyrics(r: ChannelReader, out: MutableList<LyricsCandidate>) {
    val head = r.read(0, 12) ?: return
    var offset = 0L
    if (head.startsWithAscii("ID3")) offset = parseId3(r, out)

    val magic = r.read(offset, 8) ?: return
    when {
        magic.startsWithAscii("fLaC") -> parseFlac(r, offset, out)
        magic.startsWithAscii("OggS") -> parseOgg(r, offset, out)
        offset == 0L && String(head, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> parseMp4(r, out)
    }
}

private fun readSidecarLrc(uriString: String): String? {
    val path = when {
        uriString.startsWith("/") -> uriString
        uriString.startsWith("file://") -> uriString.toUri().path
        else -> null
    } ?: return null
    val audio = File(path)
    val lrc = File(audio.parentFile ?: return null, audio.nameWithoutExtension + ".lrc")
    return if (lrc.isFile && lrc.length() in 1L..MAX_LRC_BYTES) lrc.readText() else null
}

// ───────────── общие помощники ─────────────

private fun addCandidate(out: MutableList<LyricsCandidate>, raw: String, forceSynced: Boolean = false) {
    val text = raw
        .replace("\u0000", "")
        .replace("\uFEFF", "")
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .trim()
    if (text.isEmpty()) return
    out += LyricsCandidate(text, forceSynced || LRC_LINE.containsMatchIn(text))
}

private fun ByteArray.u8(i: Int) = this[i].toInt() and 0xFF
private fun ByteArray.beInt(i: Int) = (u8(i) shl 24) or (u8(i + 1) shl 16) or (u8(i + 2) shl 8) or u8(i + 3)
private fun ByteArray.leInt(i: Int) = u8(i) or (u8(i + 1) shl 8) or (u8(i + 2) shl 16) or (u8(i + 3) shl 24)
private fun ByteArray.syncsafe(i: Int) =
    ((u8(i) and 0x7F) shl 21) or ((u8(i + 1) and 0x7F) shl 14) or ((u8(i + 2) and 0x7F) shl 7) or (u8(i + 3) and 0x7F)

private fun ByteArray.startsWithAscii(s: String, offset: Int = 0): Boolean {
    if (size < offset + s.length) return false
    for (i in s.indices) if (this[offset + i] != s[i].code.toByte()) return false
    return true
}

/** ID3 unsynchronisation: пара FF 00 означает один байт FF. */
private fun ByteArray.deunsync(): ByteArray {
    val out = ByteArrayOutputStream(size)
    var i = 0
    while (i < size) {
        out.write(this[i].toInt())
        if (this[i] == 0xFF.toByte() && i + 1 < size && this[i + 1] == 0.toByte()) i++
        i++
    }
    return out.toByteArray()
}

// ───────────── ID3v2 (MP3 и др.) ─────────────

private fun id3Charset(enc: Int) = when (enc) {
    1 -> Charsets.UTF_16     // с BOM
    2 -> Charsets.UTF_16BE
    3 -> Charsets.UTF_8
    else -> Charsets.ISO_8859_1
}

/** Строка в кодировке enc от from до терминатора. Возвращает (строка, индекс после терминатора). */
private fun ByteArray.readId3String(from: Int, end: Int, enc: Int): Pair<String, Int> {
    val wide = enc == 1 || enc == 2
    var i = from
    if (wide) {
        while (i + 1 < end && !(this[i] == 0.toByte() && this[i + 1] == 0.toByte())) i += 2
    } else {
        while (i < end && this[i] != 0.toByte()) i++
    }
    val text = String(this, from, (i - from).coerceAtLeast(0), id3Charset(enc))
    return text to (i + if (wide) 2 else 1).coerceAtMost(end)
}

/** Читает ID3v2-тег в начале файла. Возвращает смещение первого байта после тега (0, если тега нет). */
private fun parseId3(r: ChannelReader, out: MutableList<LyricsCandidate>): Long {
    val h = r.read(0, 10) ?: return 0L
    if (!h.startsWithAscii("ID3")) return 0L
    val major = h.u8(3)
    val flags = h.u8(5)
    val tagSize = h.syncsafe(6)
    val after = 10L + tagSize
    if (major !in 2..4 || tagSize <= 0 || tagSize > MAX_TAG_BYTES) return after

    var data = r.read(10, tagSize) ?: return after
    val tagUnsync = flags and 0x80 != 0
    if (tagUnsync && major < 4) data = data.deunsync() // в v2.4 снимаем на уровне кадров

    var pos = 0
    if (major >= 3 && flags and 0x40 != 0 && data.size >= 4) {
        pos = if (major == 4) data.syncsafe(0) else data.beInt(0) + 4 // расширенный заголовок
    }
    val idLen = if (major == 2) 3 else 4
    val hdrLen = if (major == 2) 6 else 10

    while (pos >= 0 && pos + hdrLen <= data.size) {
        if (data[pos] == 0.toByte()) break // начался padding
        val id = String(data, pos, idLen, Charsets.ISO_8859_1)
        val size = when (major) {
            2 -> (data.u8(pos + 3) shl 16) or (data.u8(pos + 4) shl 8) or data.u8(pos + 5)
            3 -> data.beInt(pos + 4)
            else -> data.syncsafe(pos + 4)
        }
        val frameFlags = if (major >= 3) data.u8(pos + 9) else 0
        val start = pos + hdrLen
        val end = start + size
        if (size <= 0 || end > data.size) break
        pos = end

        val isUslt = id == "USLT" || id == "ULT"
        val isSylt = id == "SYLT" || id == "SLT"
        if (!isUslt && !isSylt) continue

        var body = data.copyOfRange(start, end)
        when (major) {
            3 -> {
                if (frameFlags and 0xC0 != 0) continue // сжатый или зашифрованный кадр
                if (frameFlags and 0x20 != 0 && body.isNotEmpty()) body = body.copyOfRange(1, body.size)
            }
            4 -> {
                if (frameFlags and 0x0C != 0) continue
                if (frameFlags and 0x40 != 0 && body.isNotEmpty()) body = body.copyOfRange(1, body.size)
                if (frameFlags and 0x01 != 0 && body.size >= 4) body = body.copyOfRange(4, body.size)
                if (tagUnsync || frameFlags and 0x02 != 0) body = body.deunsync()
            }
        }
        if (body.size < 6) continue

        if (isUslt) parseUslt(body, out) else parseSylt(body, out)
    }
    return after
}

/** USLT: кодировка(1) язык(3) описание<терминатор> текст. */
private fun parseUslt(body: ByteArray, out: MutableList<LyricsCandidate>) {
    val enc = body.u8(0)
    val (_, textStart) = body.readId3String(4, body.size, enc)
    if (textStart >= body.size) return
    addCandidate(out, String(body, textStart, body.size - textStart, id3Charset(enc)))
}

/** SYLT: кодировка(1) язык(3) формат времени(1) тип(1) описание<терминатор>, дальше пары «текст<терминатор> время(4)». */
private fun parseSylt(body: ByteArray, out: MutableList<LyricsCandidate>) {
    val enc = body.u8(0)
    val timeFormat = body.u8(4)
    if (timeFormat != 2) return // 1 = кадры MPEG: без частоты кадров в миллисекунды не перевести
    var p = body.readId3String(6, body.size, enc).second

    val sb = StringBuilder()
    while (p < body.size) {
        val (text, next) = body.readId3String(p, body.size, enc)
        if (next + 4 > body.size) break
        val ms = body.beInt(next).toLong() and 0xFFFFFFFFL
        p = next + 4
        sb.append('[').append(lrcTime(ms)).append(']').append(text.trim('\n', '\r')).append('\n')
    }
    addCandidate(out, sb.toString(), forceSynced = true)
}

private fun lrcTime(ms: Long): String {
    val minutes = ms / 60_000
    val seconds = (ms % 60_000) / 1000
    val hundredths = (ms % 1000) / 10
    return "%02d:%02d.%02d".format(minutes, seconds, hundredths)
}

// ───────────── Vorbis-комментарии (FLAC, OGG, Opus) ─────────────

private fun parseVorbisComments(b: ByteArray, from: Int, out: MutableList<LyricsCandidate>) {
    var p = from
    if (p + 4 > b.size) return
    val vendorLen = b.leInt(p)
    if (vendorLen < 0) return
    p += 4 + vendorLen
    if (p + 4 > b.size) return
    val count = b.leInt(p)
    p += 4

    repeat(count.coerceIn(0, 10_000)) {
        if (p + 4 > b.size) return
        val len = b.leInt(p)
        p += 4
        if (len < 0 || p + len > b.size) return
        val entry = String(b, p, len, Charsets.UTF_8)
        p += len
        val eq = entry.indexOf('=')
        if (eq > 0) {
            // LYRICS, UNSYNCEDLYRICS, SYNCEDLYRICS, "UNSYNCED LYRICS" и т.п.
            val key = entry.substring(0, eq).uppercase().replace(" ", "").replace("_", "")
            if ("LYRICS" in key) addCandidate(out, entry.substring(eq + 1))
        }
    }
}

private fun parseFlac(r: ChannelReader, start: Long, out: MutableList<LyricsCandidate>) {
    var pos = start + 4
    while (true) {
        val h = r.read(pos, 4) ?: return
        val last = h.u8(0) and 0x80 != 0
        val type = h.u8(0) and 0x7F
        val len = (h.u8(1) shl 16) or (h.u8(2) shl 8) or h.u8(3)
        if (type == 4) { // VORBIS_COMMENT
            val body = r.read(pos + 4, len) ?: return
            parseVorbisComments(body, 0, out)
            return
        }
        if (last) return
        pos += 4 + len
    }
}

private fun parseOgg(r: ChannelReader, start: Long, out: MutableList<LyricsCandidate>) {
    // Нужен второй пакет потока (комментарии). Он может занимать много страниц, поэтому собираем по лейсингу.
    var pos = start
    var current = ByteArrayOutputStream()
    var completed = 0
    var comment: ByteArray? = null

    while (comment == null) {
        val h = r.read(pos, 27) ?: return
        if (!h.startsWithAscii("OggS")) return
        val segCount = h.u8(26)
        val segs = r.read(pos + 27, segCount) ?: return
        val payloadLen = (0 until segCount).sumOf { segs.u8(it) }
        val payload = r.read(pos + 27 + segCount, payloadLen) ?: return
        pos += 27L + segCount + payloadLen

        var off = 0
        for (i in 0 until segCount) {
            val lace = segs.u8(i)
            current.write(payload, off, lace)
            off += lace
            if (current.size() > MAX_OGG_PACKET_BYTES) return
            if (lace < 255) { // пакет закончился
                completed++
                if (completed == 2) {
                    comment = current.toByteArray()
                    break
                }
                current = ByteArrayOutputStream()
            }
        }
    }

    val b = comment
    when {
        b.startsWithAscii("OpusTags") -> parseVorbisComments(b, 8, out)
        b.size > 7 && b[0] == 3.toByte() && b.startsWithAscii("vorbis", 1) -> parseVorbisComments(b, 7, out)
        b.isNotEmpty() && (b.u8(0) and 0x7F) == 4 -> parseVorbisComments(b, 4, out) // FLAC в Ogg
    }
}

// ───────────── MP4 / M4A ─────────────

/** Ищет бокс type среди детей в диапазоне [start, end). Возвращает (начало, конец) его содержимого. */
private fun findBox(r: ChannelReader, start: Long, end: Long, type: String): Pair<Long, Long>? {
    var pos = start
    while (pos + 8 <= end) {
        val h = r.read(pos, 8) ?: return null
        var size = h.beInt(0).toLong() and 0xFFFFFFFFL
        val t = String(h, 4, 4, Charsets.ISO_8859_1)
        var headerLen = 8
        if (size == 1L) { // 64-битный размер
            val ext = r.read(pos + 8, 8) ?: return null
            size = ((ext.beInt(0).toLong() and 0xFFFFFFFFL) shl 32) or (ext.beInt(4).toLong() and 0xFFFFFFFFL)
            headerLen = 16
        } else if (size == 0L) { // до конца контейнера
            size = end - pos
        }
        if (size < headerLen) return null
        val boxEnd = (pos + size).coerceAtMost(end)
        if (t == type) return (pos + headerLen) to boxEnd
        pos += size
    }
    return null
}

private fun parseMp4(r: ChannelReader, out: MutableList<LyricsCandidate>) {
    val moov = findBox(r, 0, r.size, "moov") ?: return
    val udta = findBox(r, moov.first, moov.second, "udta") ?: return
    val meta = findBox(r, udta.first, udta.second, "meta") ?: return
    val ilst = findBox(r, meta.first + 4, meta.second, "ilst") ?: return // у meta 4 байта версии/флагов
    val lyr = findBox(r, ilst.first, ilst.second, "\u00A9lyr") ?: return
    val data = findBox(r, lyr.first, lyr.second, "data") ?: return
    val length = (data.second - data.first - 8).toInt() // 8 байт: тип данных и локаль
    if (length <= 0) return
    val bytes = r.read(data.first + 8, length) ?: return
    addCandidate(out, String(bytes, Charsets.UTF_8))
}
