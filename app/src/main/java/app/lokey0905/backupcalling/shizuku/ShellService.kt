package app.lokey0905.backupcalling.shizuku

import android.content.Context
import android.os.Process
import androidx.annotation.Keep
import app.lokey0905.backupcalling.IShellService
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Shizuku UserService：由 Shizuku 以 shell（或 root）身分啟動的獨立程序。
 * 這裡的程式碼「不在」App 程序內執行，所以只能使用最基本的 Java / Android API。
 */
@Keep
class ShellService() : IShellService.Stub() {

    // Shizuku 13+ 會優先呼叫帶 Context 的建構子。
    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : this()

    override fun destroy() {
        exitProcess(0)
    }

    override fun getUid(): Int = Process.myUid()

    override fun exec(command: String?, timeoutMs: Long): Array<String> {
        if (command.isNullOrBlank()) return arrayOf("-1", "", "empty command", "0", "0")
        return try {
            val r = run(command, null, timeoutMs)
            arrayOf(
                r.code.toString(),
                r.stdout,
                r.stderr,
                if (r.truncated) "1" else "0",
                if (r.timedOut) "1" else "0"
            )
        } catch (t: Throwable) {
            arrayOf("-1", "", t.toString(), "0", "0")
        }
    }

    override fun writeFile(path: String?, data: ByteArray?): String? {
        if (path.isNullOrBlank() || data == null) return "invalid arguments"
        // 先直接以 Java API 寫入；shell 身分對 /sdcard 有寫入權限。
        val direct = runCatching {
            File(path).parentFile?.mkdirs()
            FileOutputStream(path, false).use { out ->
                out.write(data)
                out.flush()
            }
        }
        if (direct.isSuccess) return null

        // 備援：透過 shell 的 cat 寫入（stdin 傳入原始位元組）。
        return try {
            val r = run("cat > ${shellQuote(path)}", data, 15_000)
            if (r.code == 0) null
            else "direct: ${direct.exceptionOrNull()} / shell: exit=${r.code} ${r.stderr}".trim()
        } catch (t: Throwable) {
            "direct: ${direct.exceptionOrNull()} / shell: $t"
        }
    }

    private class Result(
        val code: Int,
        val stdout: String,
        val stderr: String,
        val truncated: Boolean,
        val timedOut: Boolean
    )

    /** 讀取串流但只保留前 [limit] 位元組，其餘持續讀掉以免子程序卡住。 */
    private class CappedSink(private val limit: Int) {
        private val buffer = ByteArrayOutputStream()
        @Volatile var truncated = false
            private set

        fun drain(input: InputStream) {
            val chunk = ByteArray(8192)
            while (true) {
                val n = try {
                    input.read(chunk)
                } catch (_: IOException) {
                    -1
                }
                if (n < 0) break
                val remain = limit - buffer.size()
                if (remain > 0) {
                    buffer.write(chunk, 0, minOf(n, remain))
                    if (n > remain) truncated = true
                } else {
                    truncated = true
                }
            }
        }

        fun text(): String = String(buffer.toByteArray(), Charsets.UTF_8)
    }

    private fun run(command: String, stdin: ByteArray?, timeoutMs: Long): Result {
        val process = ProcessBuilder("sh", "-c", command).start()
        val out = CappedSink(MAX_STDOUT_BYTES)
        val err = CappedSink(MAX_STDERR_BYTES)
        val outThread = thread(name = "shell-stdout") { process.inputStream.use { out.drain(it) } }
        val errThread = thread(name = "shell-stderr") { process.errorStream.use { err.drain(it) } }
        try {
            process.outputStream.use { os -> if (stdin != null) os.write(stdin) }
        } catch (_: IOException) {
        }
        val finished = process.waitFor(timeoutMs.coerceIn(1_000L, 600_000L), TimeUnit.MILLISECONDS)
        if (!finished) process.destroyForcibly()
        outThread.join(3_000)
        errThread.join(3_000)
        return Result(
            code = if (finished) process.exitValue() else -1,
            stdout = out.text(),
            stderr = err.text() + if (finished) "" else "\n(timeout after ${timeoutMs}ms)",
            truncated = out.truncated,
            timedOut = !finished
        )
    }

    companion object {
        // Binder 單次交易上限約 1MB，字串以 UTF-16 傳輸，因此保守限制輸出大小。
        private const val MAX_STDOUT_BYTES = 200 * 1024
        private const val MAX_STDERR_BYTES = 32 * 1024

        fun shellQuote(s: String): String = "'" + s.replace("'", "'\\''") + "'"
    }
}
