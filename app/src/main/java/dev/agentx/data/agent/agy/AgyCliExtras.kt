package dev.agentx.data.agent.agy

import android.content.Context
import dev.agentx.data.local.LocalEnvironmentManager
import dev.agentx.data.remote.services.AgyChatService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Helper for Antigravity Remote Control (GetRemoteControlInfo + `agy remote-control` CLI)
 * and v1.6.7 conversation cleanup (`agy conversations clean --hidden`).
 */
object AgyCliExtras {
    data class RemoteControlStatus(
        val enabled: Boolean,
        val instanceId: String = "",
        val companionOrigin: String = "",
        val cliOutput: String = ""
    )

    suspend fun getRemoteControlInfo(context: Context? = null): Result<RemoteControlStatus> =
        withContext(Dispatchers.IO) {
            val rpc = AgyChatService.instance.getRemoteControlInfo()
            if (rpc.isSuccess) {
                val info = rpc.getOrThrow()
                return@withContext Result.success(
                    RemoteControlStatus(
                        enabled = info.enabled,
                        instanceId = info.instance_id,
                        companionOrigin = info.companion_origin
                    )
                )
            }
            if (context != null) {
                val out = runAgy(context, "remote-control status")
                if (out.isSuccess) {
                    val txt = out.getOrThrow()
                    val running = txt.contains("running", ignoreCase = true) || txt.contains("connected", ignoreCase = true)
                    return@withContext Result.success(RemoteControlStatus(enabled = running, cliOutput = txt))
                }
            }
            Result.failure(rpc.exceptionOrNull() ?: IllegalStateException("Could not read Remote Control status"))
        }

    suspend fun setRemoteControl(context: Context, start: Boolean): Result<String> =
        runAgy(context, if (start) "remote-control start" else "remote-control stop")

    /**
     * Cleans hidden root conversations (such as workflow workers) using Antigravity CLI v1.6.7 filters.
     * Skips pinned, starred, and recently modified (< olderThan) conversations.
     */
    suspend fun cleanHiddenConversations(
        context: Context,
        olderThan: String = "10m",
        agents: List<String> = emptyList(),
        dryRun: Boolean = false
    ): Result<String> {
        val safeOlder = olderThan.trim().takeIf { Regex("^[0-9]+[smhd]$").matches(it) } ?: "10m"
        val args = buildList {
            add("conversations clean --hidden --older-than $safeOlder")
            agents.map { it.trim() }
                .filter { Regex("^[A-Za-z0-9._-]+$").matches(it) }
                .forEach { add("--agent $it") }
            if (dryRun) add("--dry-run")
        }.joinToString(" ")
        return runAgy(context, args)
    }

    private suspend fun runAgy(context: Context, args: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val res = LocalEnvironmentManager.executeCommand(command = "agy $args", context = context)
                val combined = res.output.trim()
                if (res.exitCode != 0 && combined.isBlank()) {
                    error("agy $args exited with code ${res.exitCode}")
                }
                combined.ifBlank { "Done (exit ${res.exitCode})" }
            }
        }
}
