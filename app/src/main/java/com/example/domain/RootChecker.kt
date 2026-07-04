package com.example.domain

import java.io.File

object RootChecker {
    fun isDeviceRooted(): Boolean {
        // Method 1: Check build tags
        val buildTags = android.os.Build.TAGS
        if (buildTags != null && (buildTags.contains("test-keys") || buildTags.contains("dev-keys"))) {
            return true
        }

        // Method 2: Check common su file locations
        val suPaths = arrayOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su",
            "/su/bin/su",
            "/vendor/bin/su",
            "/su/bin"
        )
        for (path in suPaths) {
            if (File(path).exists()) {
                return true
            }
        }

        // Method 3: Check system PATH directories for 'su'
        try {
            val pathEnv = System.getenv("PATH")
            if (pathEnv != null) {
                for (dir in pathEnv.split(":")) {
                    if (File(dir, "su").exists()) {
                        return true
                    }
                }
            }
        } catch (e: Exception) {}

        // Method 4: Use 'which su' command
        var process: Process? = null
        try {
            process = Runtime.getRuntime().exec(arrayOf("which", "su"))
            val reader = process.inputStream.bufferedReader()
            val line = reader.readLine()
            if (line != null && line.trim().isNotEmpty()) {
                return true
            }
        } catch (t: Throwable) {
            // ignore
        } finally {
            process?.destroy()
        }

        // Method 5: Attempt to execute su binary
        var suProcess: Process? = null
        try {
            suProcess = Runtime.getRuntime().exec("su")
            val os = suProcess.outputStream
            os.write("id\n".toByteArray())
            os.write("exit\n".toByteArray())
            os.flush()
            suProcess.waitFor()
            return true
        } catch (e: Exception) {
            // su not found or access denied
        } finally {
            suProcess?.destroy()
        }

        return false
    }
}

