package app.pol.client.ext

import android.Manifest
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import app.pol.core.Bytes
import app.pol.core.ext.FilesCodec
import app.pol.core.ext.FilesSource
import app.pol.core.ext.FilesStore
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.security.MessageDigest
import java.util.concurrent.Executors

/**
 * The host side of `x.tether.files` (protocol §7.10) for this app: where received files live, what picked files
 * are read from, and which local address a transfer runs on. The core library knows none of this; it is handed
 * a [FilesStore] to receive into and a [FilesSource] to send from (docs/FILES-TRANSFER.md, stage B).
 */

/** Received files in one folder, addressed by the offer's basenames; offsets make resume a store question. */
class FolderFilesStore(private val dir: File) : FilesStore {
    private fun file(name: String): File {
        require(FilesCodec.validName(name)) { "bad file name" }
        return File(dir, name)
    }

    @Synchronized override fun length(name: String): Long = file(name).let { if (it.isFile) it.length() else 0L }

    @Synchronized override fun read(name: String, offset: Long, buf: ByteArray, len: Int): Int {
        val f = file(name)
        if (!f.isFile || offset >= f.length()) return -1
        RandomAccessFile(f, "r").use { raf ->
            raf.seek(offset)
            return raf.read(buf, 0, len)
        }
    }

    @Synchronized override fun write(name: String, offset: Long, data: ByteArray, off: Int, len: Int) {
        dir.mkdirs()
        RandomAccessFile(file(name), "rw").use { raf ->
            raf.seek(offset)
            raf.write(data, off, len)
        }
    }

    /** The folder's current files (the listing the peer may browse, and the app's "received" surface). */
    fun entries(): List<FilesCodec.DirEntry> = dir.listFiles()?.filter { it.isFile }
        ?.sortedBy { it.name }?.map { FilesCodec.DirEntry(it.name, it.length(), "file") } ?: emptyList()

    fun files(): List<File> = dir.listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList()
}

/** In-memory store for `dry` (test) links: a test client must never make the app touch real files (rule 5). */
class MemoryFilesStore : FilesStore {
    private val data = HashMap<String, ByteArray>()
    @Synchronized override fun length(name: String) = data[name]?.size?.toLong() ?: 0L
    @Synchronized override fun read(name: String, offset: Long, buf: ByteArray, len: Int): Int {
        val d = data[name] ?: return -1
        if (offset >= d.size) return -1
        val n = minOf(len, d.size - offset.toInt())
        System.arraycopy(d, offset.toInt(), buf, 0, n)
        return n
    }
    @Synchronized override fun write(name: String, offset: Long, bytes: ByteArray, off: Int, len: Int) {
        val cur = data[name] ?: ByteArray(0)
        val need = offset.toInt() + len
        val grown = if (cur.size >= need) cur else cur.copyOf(need)
        System.arraycopy(bytes, off, grown, offset.toInt(), len)
        data[name] = grown
    }
}

/** One file the user picked to send: its content URI, a transferable name, its size and SHA-256. */
class PickedFile(val uri: Uri, val name: String, val size: Long, val sha256: String)

/**
 * Reads the picked files for one offer. Streams report their exact position (resume offset + bytes read), so
 * the host gets true per-file progress without the core engine knowing about UI.
 */
class UriFilesSource(
    private val resolver: ContentResolver,
    private val picked: List<PickedFile>,
    private val onProgress: (name: String, position: Long) -> Unit,
) : FilesSource {
    override fun files() = picked.map { FilesCodec.Entry(it.name, it.size, it.sha256) }

    override fun open(name: String, offset: Long): InputStream {
        val p = picked.first { it.name == name }
        val raw = resolver.openInputStream(p.uri) ?: throw java.io.IOException("cannot open $name")
        return CountingStream(raw, offset) { pos -> onProgress(name, pos) }
    }

    /** Skips to the resume offset, then counts every byte read from there. */
    private class CountingStream(private val inner: InputStream, start: Long, private val onProgress: (Long) -> Unit) : InputStream() {
        private var pos = start
        init {
            var left = start
            while (left > 0) {
                val skipped = inner.skip(left)
                if (skipped <= 0) {
                    if (inner.read() < 0) break
                    left--
                } else left -= skipped
            }
        }
        override fun read(): Int = inner.read().also { if (it >= 0) { pos++; onProgress(pos) } }
        override fun read(b: ByteArray, off: Int, len: Int): Int = inner.read(b, off, len).also { if (it > 0) { pos += it; onProgress(pos) } }
        override fun close() = inner.close()
    }
}

/** Picks the files to offer from content URIs: display name, size and SHA-256 (streamed once, here). */
fun digestPicked(resolver: ContentResolver, uris: List<Uri>): List<PickedFile> {
    val out = ArrayList<PickedFile>()
    val used = HashSet<String>()
    for (uri in uris) {
        var name = "file"
        var size = -1L
        resolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                val si = c.getColumnIndex(android.provider.OpenableColumns.SIZE)
                if (ni >= 0) c.getString(ni)?.takeIf { it.isNotBlank() }?.let { name = it }
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
            }
        }
        name = transferableName(name, used)
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        resolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
                total += n
            }
        } ?: continue
        out += PickedFile(uri, name, if (size >= 0) size else total, Bytes.b64url(digest.digest()))
    }
    return out
}

/** A name the protocol allows (§7.10: a basename), made unique within one offer. */
private fun transferableName(raw: String, used: MutableSet<String>): String {
    var name = raw.substringAfterLast('/').substringAfterLast('\\')
        .map { c -> if (c == '/' || c == '\\' || c.code < 0x20) '_' else c }.joinToString("").trim()
    if (name.isEmpty() || name == "." || name == "..") name = "file"
    if (name.toByteArray().size > FilesCodec.MAX_NAME_BYTES) name = name.take(60)
    var candidate = name
    var n = 2
    while (!used.add(candidate)) {
        val dot = name.lastIndexOf('.')
        candidate = if (dot > 0) "${name.substring(0, dot)} (${n++})${name.substring(dot)}" else "$name (${n++})"
    }
    return candidate
}

/**
 * This device's address on the local network the peer can dial: the Wi-Fi (client) or hotspot interface's IPv4.
 * File transfer needs both devices on the same network (or one on the other's hotspot); null when there is no
 * such address, which the UI turns into that hint instead of a failed transfer.
 */
object LocalAddress {
    fun current(): InetAddress? {
        val ifaces = try { NetworkInterface.getNetworkInterfaces().toList() } catch (t: Throwable) { return null }
        var hotspot: InetAddress? = null
        var fallback: InetAddress? = null
        for (ni in ifaces) {
            if (!ni.isUp || ni.isLoopback) continue
            // Rank by role, like iOS does (Wi-Fi station first, then the hotspot bridge): the station
            // interface is the address a peer on the same network can dial, while the hotspot and
            // secondary interfaces (ap*, swlan*) carry their own subnet — advertising one of those on
            // a shared network gives the peer an address its packets can never reach, and the transfer
            // dies at the connect with a bare "io". Enumeration order alone cannot be trusted to put
            // the station first, so a station address wins wherever it appears in the walk.
            val station = ni.name.startsWith("wlan")
            val softAp = ni.name.startsWith("ap") || ni.name.startsWith("swlan")
            for (a in ni.inetAddresses.toList()) {
                if (a !is Inet4Address || a.isLoopbackAddress || !a.isSiteLocalAddress) continue
                if (station) return a
                if (softAp) { if (hotspot == null) hotspot = a }
                else if (fallback == null) fallback = a
            }
        }
        return hotspot ?: fallback
    }
}

/**
 * Publishes freshly received files where the owner can actually see them. The received folder is
 * app-private (under Android/data), so on its own a received photo never appears in the gallery and a
 * document sits where no file manager looks. On Android 10+ every completed file is also written
 * through MediaStore — photos into Pictures/Pol, videos into Movies/Pol (both show in the gallery),
 * everything else into Download/Pol (Downloads). On older Android the same public folders are used
 * when the storage permission is already held. Best-effort throughout: a failure leaves the file in
 * the received folder and in the app's received list, and never fails the transfer itself.
 */
object ReceivedPublisher {
    private val io = Executors.newSingleThreadExecutor { r -> Thread(r, "files-publish").apply { isDaemon = true } }

    fun publish(context: Context, dir: File, names: List<String>) {
        if (names.isEmpty()) return
        val appContext = context.applicationContext
        io.execute { for (name in names) runCatching { publishOne(appContext, File(dir, name)) } }
    }

    private fun publishOne(context: Context, file: File) {
        if (!file.isFile) return
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
            ?: "application/octet-stream"
        if (Build.VERSION.SDK_INT >= 29) publishViaStore(context, file, mime) else publishLegacy(context, file, mime)
    }

    private fun publishViaStore(context: Context, file: File, mime: String) {
        val (collection, relativePath) = when {
            mime.startsWith("image/") ->
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "Pictures/Pol"
            mime.startsWith("video/") ->
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "Movies/Pol"
            else ->
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to "Download/Pol"
        }
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return
        try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("no output stream for $uri")
            out.use { o -> file.inputStream().use { it.copyTo(o) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    private fun publishLegacy(context: Context, file: File, mime: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE)
            != PackageManager.PERMISSION_GRANTED) return
        val base = when {
            mime.startsWith("image/") -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            mime.startsWith("video/") -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
            else -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        }
        val dir = File(base, "Pol").apply { mkdirs() }
        val target = File(dir, file.name)
        file.copyTo(target, overwrite = true)
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
    }
}
