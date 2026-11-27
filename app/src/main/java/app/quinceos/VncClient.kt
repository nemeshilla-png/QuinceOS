package app.quinceos

import android.graphics.Bitmap
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Socket

/** Minimal RFB client: no auth, 32bpp, raw encoding. Enough for QEMU's -vnc output. */
class VncClient(private val onFrame: (Bitmap) -> Unit, private val onStatus: (String) -> Unit) {
    @Volatile private var stop = false
    fun close() { stop = true }

    fun start(port: Int = 5900) = Thread {
        var sock: Socket? = null
        repeat(60) { if (sock == null && !stop) { try { sock = Socket("127.0.0.1", port) } catch (_: Exception) { Thread.sleep(1000) } } }
        val s = sock ?: return@Thread onStatus("No VNC connection (is QEMU running?)")
        try { run(s) } catch (e: Exception) { if (!stop) onStatus("VNC: ${e.message}") } finally { s.close() }
    }.start()

    private fun run(s: Socket) {
        val i = DataInputStream(s.getInputStream().buffered()); val o = DataOutputStream(s.getOutputStream())
        i.readFully(ByteArray(12)); o.write("RFB 003.008\n".toByteArray())
        val n = i.readUnsignedByte(); require(n > 0) { "server refused" }
        i.readFully(ByteArray(n)); o.writeByte(1); o.flush()       // security: None
        require(i.readInt() == 0) { "security failed" }
        o.writeByte(1); o.flush()                                   // ClientInit (shared)
        val w = i.readUnsignedShort(); val h = i.readUnsignedShort()
        i.readFully(ByteArray(16)); i.readFully(ByteArray(i.readInt()))
        o.writeByte(0); o.write(ByteArray(3))                       // SetPixelFormat: 32bpp BGRX little-endian
        o.writeByte(32); o.writeByte(24); o.writeByte(0); o.writeByte(1)
        o.writeShort(255); o.writeShort(255); o.writeShort(255)
        o.writeByte(16); o.writeByte(8); o.writeByte(0); o.write(ByteArray(3))
        o.writeByte(2); o.writeByte(0); o.writeShort(1); o.writeInt(0) // SetEncodings: Raw
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        onStatus("Connected ${w}x$h")
        while (!stop) {
            o.writeByte(3); o.writeByte(1); o.writeShort(0); o.writeShort(0); o.writeShort(w); o.writeShort(h); o.flush()
            when (i.readUnsignedByte()) {
                0 -> { i.readByte(); repeat(i.readUnsignedShort()) {
                    val x = i.readUnsignedShort(); val y = i.readUnsignedShort()
                    val rw = i.readUnsignedShort(); val rh = i.readUnsignedShort(); val enc = i.readInt()
                    require(enc == 0) { "unsupported encoding $enc" }
                    val buf = ByteArray(rw * rh * 4); i.readFully(buf)
                    val px = IntArray(rw * rh) { k ->
                        val b = buf[k * 4].toInt() and 255; val g = buf[k * 4 + 1].toInt() and 255; val r = buf[k * 4 + 2].toInt() and 255
                        (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                    }
                    bmp.setPixels(px, 0, rw, x, y, rw, rh)
                }; onFrame(bmp) }
                2 -> {}
                3 -> { i.readFully(ByteArray(3)); i.readFully(ByteArray(i.readInt())) }
                else -> error("unexpected server message")
            }
            Thread.sleep(33)
        }
    }
}
