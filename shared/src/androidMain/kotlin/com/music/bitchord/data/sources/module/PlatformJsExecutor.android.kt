package com.music.bitchord.data.sources.module

actual object PlatformJsExecutor {
    private fun requireDelegate(): PlatformJsDelegate =
        AndroidJsExecutorBridge.delegate
            ?: error("AndroidJsExecutorBridge.delegate has not been initialized")

    actual suspend fun loadModule(moduleId: String, jsCode: String, fetchBase: String): Result<Unit> =
        requireDelegate().loadModule(moduleId, jsCode, fetchBase)

    actual suspend fun callExport(moduleId: String, functionName: String, args: List<String>): Result<String> =
        requireDelegate().callExport(moduleId, functionName, args)

    actual fun isLoaded(moduleId: String): Boolean =
        AndroidJsExecutorBridge.delegate?.isLoaded(moduleId) == true

    actual fun unload(moduleId: String) {
        AndroidJsExecutorBridge.delegate?.unload(moduleId)
    }

    actual fun unloadAll() {
        AndroidJsExecutorBridge.delegate?.unloadAll()
    }
}
