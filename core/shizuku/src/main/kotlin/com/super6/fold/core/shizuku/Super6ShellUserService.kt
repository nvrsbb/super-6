package com.super6.fold.core.shizuku

import kotlin.system.exitProcess

/**
 * Bound by Shizuku in the privileged shell (UID 2000) process.
 * Executes targeted commands and returns exit code + stdout/stderr delimited cleanly.
 */
class Super6ShellUserService : ISuper6ShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String): String {
        return try {
            val process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(false)
                .start()
            val stdout = process.inputStream.bufferedReader().use { it.readText() }
            val stderr = process.errorStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()
            "$exitCode$FIELD_DELIMITER$stdout$FIELD_DELIMITER$stderr"
        } catch (t: Throwable) {
            "-1$FIELD_DELIMITER$FIELD_DELIMITER${t.message ?: t.javaClass.simpleName}"
        }
    }

    companion object {
        const val FIELD_DELIMITER = "\u001E"
    }
}
