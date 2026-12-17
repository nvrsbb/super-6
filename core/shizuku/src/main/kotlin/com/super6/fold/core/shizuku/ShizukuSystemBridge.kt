package com.super6.fold.core.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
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

/**
 * Production [SystemBridge] backed by Shizuku's AIDL [Shizuku.UserService].
 * Degrades cleanly whenever Shizuku is absent, stopped after reboot, or unauthorized.
 */
class ShizukuSystemBridge(
    private val context: Context,
    private val appVersionCode: Int,
    private val debuggable: Boolean,
) : SystemBridge {

    private val _privilegeState = MutableStateFlow<PrivilegeState>(PrivilegeState.ShizukuNotRunning)
    override val privilegeState: StateFlow<PrivilegeState> = _privilegeState.asStateFlow()

    private val bindMutex = Mutex()
    @Volatile
    private var boundService: ISuper6ShellService? = null

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        boundService = null
        refreshState()
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
                refreshState()
            }
        }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refreshState()
    }

    override fun refreshState() {
        val installed = isShizukuInstalled()
        if (!installed) {
            _privilegeState.value = PrivilegeState.ShizukuNotInstalled
            return
        }
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!alive) {
            boundService = null
            _privilegeState.value = PrivilegeState.ShizukuNotRunning
            return
        }
        val granted = runCatching {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        _privilegeState.value = if (granted) {
            PrivilegeState.ShizukuReady
        } else {
            PrivilegeState.ShizukuPermissionRequired
        }
    }

    fun requestPermission() {
        if (runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)) {
            Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
        }
    }

    override suspend fun runCommand(command: String): CommandResult = withContext(Dispatchers.IO) {
        refreshState()
        if (_privilegeState.value != PrivilegeState.ShizukuReady) {
            return@withContext CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = "Shizuku unavailable: ${_privilegeState.value}",
            )
        }
        val service = ensureBoundService()
            ?: return@withContext CommandResult(
                exitCode = -1,
                stdout = "",
                stderr = "Timed out binding Shizuku UserService",
            )
        return@withContext runCatching {
            val raw = service.exec(command)
            val parts = raw.split(Super6ShellUserService.FIELD_DELIMITER, limit = 3)
            val code = parts.getOrNull(0)?.toIntOrNull() ?: -1
            val out = parts.getOrNull(1).orEmpty()
            val err = parts.getOrNull(2).orEmpty()
            CommandResult(exitCode = code, stdout = out, stderr = err)
        }.getOrElse { err ->
            boundService = null
            CommandResult(exitCode = -1, stdout = "", stderr = err.message ?: "IPC failure")
        }
    }

    private suspend fun ensureBoundService(): ISuper6ShellService? = bindMutex.withLock {
        boundService?.takeIf { it.asBinder().pingBinder() }?.let { return it }

        val deferred = CompletableDeferred<ISuper6ShellService?>()
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, Super6ShellUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku_shell")
            .debuggable(debuggable)
            .version(appVersionCode)

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                val svc = binder?.let { ISuper6ShellService.Stub.asInterface(it) }
                boundService = svc
                if (!deferred.isCompleted) deferred.complete(svc)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                boundService = null
                if (!deferred.isCompleted) deferred.complete(null)
            }
        }

        try {
            Shizuku.bindUserService(args, connection)
        } catch (t: Throwable) {
            return null
        }

        return withTimeoutOrNull(BIND_TIMEOUT_MS) { deferred.await() }
    }

    private fun isShizukuInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(SHIZUKU_PACKAGE_NAME, 0)
        true
    }.getOrDefault(false)

    companion object {
        const val SHIZUKU_PACKAGE_NAME = "moe.shizuku.privileged.api"
        const val SHIZUKU_PERMISSION_REQUEST_CODE = 6001
        private const val BIND_TIMEOUT_MS = 5_000L
    }
}
