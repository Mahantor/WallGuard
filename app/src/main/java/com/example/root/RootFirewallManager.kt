package com.example.root

import android.content.Context
import com.example.data.repository.FirewallRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataOutputStream
import java.io.File

class RootFirewallManager(
    private val context: Context,
    private val repository: FirewallRepository
) {
    suspend fun applyRules(blockedUids: List<Int>, allowedUids: List<Int>): Boolean = withContext(Dispatchers.IO) {
        repository.log("Applying iptables rules... Blocked UIDs count: ${blockedUids.size}", "INFO", "RootFirewall")
        var process: Process? = null
        var os: DataOutputStream? = null

        try {
            process = Runtime.getRuntime().exec("su")
            os = DataOutputStream(process.outputStream)

            // Flush old custom chain if exists or clear rules
            os.writeBytes("iptables -F OUTPUT\n")
            os.writeBytes("ip6tables -F OUTPUT\n")

            // By default, allow everything
            os.writeBytes("iptables -P OUTPUT ACCEPT\n")
            os.writeBytes("ip6tables -P OUTPUT ACCEPT\n")

            // Add block rules
            for (uid in blockedUids) {
                // Block in output chain
                os.writeBytes("iptables -A OUTPUT -m owner --uid-owner $uid -j DROP\n")
                os.writeBytes("ip6tables -A OUTPUT -m owner --uid-owner $uid -j DROP\n")
            }

            os.writeBytes("exit\n")
            os.flush()

            val exitVal = process.waitFor()
            val success = exitVal == 0
            if (success) {
                repository.log("iptables rules applied successfully.", "INFO", "RootFirewall")
                saveRulesToLocalFile(blockedUids)
            } else {
                repository.log("Failed to apply iptables rules. su exit code: $exitVal", "ERROR", "RootFirewall")
            }
            success
        } catch (e: Exception) {
            repository.log("Root shell execution failed: ${e.message}", "ERROR", "RootFirewall")
            false
        } finally {
            try { os?.close() } catch (e: Exception) {}
            try { process?.destroy() } catch (e: Exception) {}
        }
    }

    suspend fun clearAllRules(): Boolean = withContext(Dispatchers.IO) {
        repository.log("Clearing all iptables rules...", "INFO", "RootFirewall")
        var process: Process? = null
        var os: DataOutputStream? = null
        try {
            process = Runtime.getRuntime().exec("su")
            os = DataOutputStream(process.outputStream)
            os.writeBytes("iptables -F OUTPUT\n")
            os.writeBytes("ip6tables -F OUTPUT\n")
            os.writeBytes("exit\n")
            os.flush()
            val exitVal = process.waitFor()
            val success = exitVal == 0
            if (success) {
                val file = File(context.filesDir, "saved_iptables_uids.txt")
                if (file.exists()) file.delete()
                repository.log("Cleared all iptables rules successfully.", "INFO", "RootFirewall")
            }
            success
        } catch (e: Exception) {
            repository.log("Failed to clear iptables rules: ${e.message}", "ERROR", "RootFirewall")
            false
        } finally {
            try { os?.close() } catch (e: Exception) {}
            try { process?.destroy() } catch (e: Exception) {}
        }
    }

    private fun saveRulesToLocalFile(uids: List<Int>) {
        try {
            val file = File(context.filesDir, "saved_iptables_uids.txt")
            file.writeText(uids.joinToString(","))
        } catch (e: Exception) {}
    }
}
