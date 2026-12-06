package com.music.bitchord.data.sources.module

/**
 * Cross-platform sandboxed JavaScript module executor.
 *
 * - On Android (`app/`), delegates to `QuickJsExecutor` (`quickjs-kt-android`),
 *   preserving Android's native QuickJS VM pool.
 * - On Desktop JVM, runs `quickjs-kt-jvm` (`actual` in `jvmMain`) honoring
 *   [ModuleSandboxPolicy] (SSRF DNS guard, HTTPS enforcement, 64MB heap,
 *   8MB response cap, 60s evaluation timeout, manual redirect scrubbing).
 */
expect object PlatformJsExecutor {
    suspend fun loadModule(moduleId: String, jsCode: String, fetchBase: String = ""): Result<Unit>
    suspend fun callExport(moduleId: String, functionName: String, args: List<String>): Result<String>
    fun isLoaded(moduleId: String): Boolean
    fun unload(moduleId: String)
    fun unloadAll()
}

/**
 * Delegate wired by `QuickJsExecutor` on Android so shared source code can invoke
 * Android's existing QuickJS engine pool without duplicating it.
 */
interface PlatformJsDelegate {
    suspend fun loadModule(moduleId: String, jsCode: String, fetchBase: String = ""): Result<Unit>
    suspend fun callExport(moduleId: String, functionName: String, args: List<String>): Result<String>
    fun isLoaded(moduleId: String): Boolean
    fun unload(moduleId: String)
    fun unloadAll()
}

object AndroidJsExecutorBridge {
    @Volatile
    var delegate: PlatformJsDelegate? = null
}
