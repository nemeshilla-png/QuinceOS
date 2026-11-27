package app.quinceos

import android.content.Context
import java.io.File

class QemuRunner(private val ctx: Context) {
    private var proc: Process? = null
    val running get() = proc?.isAlive == true

    fun start(p: Profile, files: Map<String, String>, log: (String) -> Unit) {
        // QEMU must be shipped as app/src/main/jniLibs/arm64-v8a/<qemuBinary>; Android only allows exec from here.
        val bin = File(ctx.applicationInfo.nativeLibraryDir, p.qemuBinary)
        if (!bin.exists()) { log("QEMU binary missing: ${bin.name}. Put your aarch64 Android build in jniLibs/arm64-v8a/."); return }
        val cmd = listOf(bin.absolutePath) + buildArgs(p, files)
        log("$ " + cmd.joinToString(" "))
        proc = ProcessBuilder(cmd).directory(ctx.filesDir).redirectErrorStream(true).start()
        Thread { proc!!.inputStream.bufferedReader().forEachLine(log); log("[qemu exited]") }.start()
    }

    fun stop() { proc?.destroy(); proc = null }
}
