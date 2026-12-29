package com.example.voice

import android.content.Context
import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Unpacks the bundled offline Vosk Indian-English acoustic model from APK assets
 * into app-private storage once (validated by its uuid marker).
 */
object VoskModelStore {
    const val ASSET_MODEL_DIR = "model-en-in"
    private const val TARGET_DIR_NAME = "vosk-model-en-in"
    private val unpackMutex = Mutex()

    suspend fun ensureUnpacked(context: Context): Result<File> = withContext(Dispatchers.IO) {
        unpackMutex.withLock {
            runCatching {
                val targetDir = File(context.filesDir, TARGET_DIR_NAME)
                val expectedUuid = readAssetText(context.assets, "$ASSET_MODEL_DIR/uuid")?.trim().orEmpty()
                val installedUuidFile = File(targetDir, "uuid")
                val modelFile = File(targetDir, "am/final.mdl")
                val graphFile = File(targetDir, "graph/Gr.fst")

                if (expectedUuid.isNotEmpty() &&
                    installedUuidFile.exists() &&
                    installedUuidFile.readText().trim() == expectedUuid &&
                    modelFile.exists() &&
                    graphFile.exists()
                ) {
                    return@runCatching targetDir
                }

                // Fresh unpack (clean previous partial/outdated folder)
                if (targetDir.exists()) targetDir.deleteRecursively()
                copyAssetDir(context.assets, ASSET_MODEL_DIR, targetDir)

                if (!modelFile.exists() || !graphFile.exists()) {
                    throw IllegalStateException("Bundled offline wake-word model is incomplete.")
                }
                targetDir
            }
        }
    }

    private fun readAssetText(assets: AssetManager, path: String): String? = runCatching {
        assets.open(path).bufferedReader().use { it.readText() }
    }.getOrNull()

    private fun copyAssetDir(assets: AssetManager, assetPath: String, destDir: File) {
        val entries = assets.list(assetPath).orEmpty()
        if (entries.isEmpty()) {
            // Leaf file
            destDir.parentFile?.mkdirs()
            assets.open(assetPath).use { input ->
                FileOutputStream(destDir).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            return
        }
        destDir.mkdirs()
        for (entry in entries) {
            copyAssetDir(assets, "$assetPath/$entry", File(destDir, entry))
        }
    }
}
