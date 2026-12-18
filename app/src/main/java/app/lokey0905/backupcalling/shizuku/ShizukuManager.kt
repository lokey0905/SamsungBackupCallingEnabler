package app.lokey0905.backupcalling.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import app.lokey0905.backupcalling.BuildConfig
import app.lokey0905.backupcalling.IShellService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    Checking,
    NotInstalled,
    NotRunning,
    NoPermission,
    PermissionDenied,
    Unsupported,
    Ready
}

data class ShellResult(
    val command: String,
    val code: Int,
    val stdout: String,
    val stderr: String,
    val truncated: Boolean = false,
    val timedOut: Boolean = false,
    val time: Long = System.currentTimeMillis()
) {
    val ok: Boolean get() = code == 0 && !timedOut
}

/**
 * 管理 Shizuku 連線狀態、授權與 UserService 綁定。
 */
object ShizukuManager {
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val PERMISSION_REQUEST_CODE = 7001
    private const val TAG = "ShizukuManager"

    private lateinit var appContext: Context

    private val _status = MutableStateFlow(ShizukuStatus.Checking)
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var service: IShellService? = null

    @Volatile
    private var pending: CompletableDeferred<IShellService>? = null
    private val bindMutex = Mutex()

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(appContext.packageName, ShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                val s = IShellService.Stub.asInterface(binder)
                service = s
                pending?.complete(s)
            } else {
                pending?.completeExceptionally(IllegalStateException("Shizuku 回傳了無效的服務"))
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
        }
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener { refresh() }
    private val binderDead = Shizuku.OnBinderDeadListener {
        service = null
        refresh()
    }
    private val permissionResult = Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }

    fun init(context: Context) {
        appContext = context.applicationContext
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        refresh()
    }

    fun refresh() {
        _status.value = computeStatus()
    }

    fun isShizukuInstalled(): Boolean = runCatching {
        appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
    }.isSuccess

    /** 0 = root、2000 = shell（adb / 無線偵錯）。 */
    fun serverUid(): Int? = runCatching { Shizuku.getUid() }.getOrNull()

    private fun computeStatus(): ShizukuStatus {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            return if (isShizukuInstalled()) ShizukuStatus.NotRunning else ShizukuStatus.NotInstalled
        }
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(true)) return ShizukuStatus.Unsupported
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (granted) return ShizukuStatus.Ready
        val deniedForever = runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)
        return if (deniedForever) ShizukuStatus.PermissionDenied else ShizukuStatus.NoPermission
    }

    fun requestPermission() {
        runCatching {
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                _status.value = ShizukuStatus.PermissionDenied
            } else {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
            }
        }.onFailure {
            Log.w(TAG, "requestPermission failed", it)
            refresh()
        }
    }

    private suspend fun shellService(): IShellService {
        service?.let { if (it.asBinder().pingBinder()) return it }
        return bindMutex.withLock {
            service?.let { if (it.asBinder().pingBinder()) return@withLock it }
            refresh()
            check(_status.value == ShizukuStatus.Ready) { "Shizuku 尚未就緒，請先完成步驟 1" }
            val deferred = CompletableDeferred<IShellService>()
            pending = deferred
            try {
                withContext(Dispatchers.Main) {
                    Shizuku.bindUserService(userServiceArgs, connection)
                }
                withTimeoutOrNull(20_000) { deferred.await() }
                    ?: throw IllegalStateException("連線 Shizuku 服務逾時，請重新啟動 Shizuku 後再試")
            } finally {
                pending = null
            }
        }
    }

    private suspend fun <T> withService(block: (IShellService) -> T): T = withContext(Dispatchers.IO) {
        try {
            block(shellService())
        } catch (e: RemoteException) {
            // 服務程序可能已被系統結束（例如 App 更新後），重新綁定一次。
            Log.w(TAG, "remote call failed, rebinding", e)
            service = null
            block(shellService())
        }
    }

    suspend fun exec(command: String, timeoutMs: Long = 30_000): ShellResult {
        val r: Array<String> = withService { it.exec(command, timeoutMs) } ?: emptyArray()
        return ShellResult(
            command = command,
            code = r.getOrNull(0)?.toIntOrNull() ?: -1,
            stdout = r.getOrNull(1).orEmpty(),
            stderr = r.getOrNull(2).orEmpty(),
            truncated = r.getOrNull(3) == "1",
            timedOut = r.getOrNull(4) == "1"
        )
    }

    /** 成功回傳 null，失敗回傳錯誤訊息。 */
    suspend fun writeFile(path: String, data: ByteArray): String? =
        withService { it.writeFile(path, data) }

    /**
     * 執行不會正常返回的指令（例如重新開機）。系統關機時 binder 中斷屬於預期行為。
     */
    suspend fun execFireAndForget(command: String) {
        try {
            withContext(Dispatchers.IO) { shellService().exec(command, 15_000) }
        } catch (e: RemoteException) {
            Log.i(TAG, "binder died while executing '$command' (expected for reboot)")
        }
    }
}
