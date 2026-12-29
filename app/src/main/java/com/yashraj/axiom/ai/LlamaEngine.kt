package com.yashraj.axiom.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

interface TokenCallback {
    fun onTokenBytes(bytes: ByteArray)
}

/**
 * Thread-safe Kotlin bridge over native llama.cpp JNI (zero-copy mmap from device storage).
 */
class LlamaEngine {

    private var nativeLibraryReady = false

    @Volatile
    var loadedModelPath: String? = null
        private set

    init {
        nativeLibraryReady = runCatching {
            System.loadLibrary("axiom_llama")
            nativeIsCompiledWithLlama()
        }.getOrDefault(false)
    }

    val isNativeEngineAvailable: Boolean
        get() = nativeLibraryReady

    val isModelLoaded: Boolean
        get() = loadedModelPath != null

    suspend fun loadModel(modelPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        if (!nativeLibraryReady) {
            return@withContext Result.failure(
                IllegalStateException("Native llama.cpp engine was not bundled in this build.")
            )
        }
        val file = File(modelPath)
        if (!file.exists() || !file.canRead()) {
            return@withContext Result.failure(
                IllegalStateException("Cannot read model file. Grant All-Files Access in Settings.")
            )
        }
        val ok = nativeLoadModel(modelPath)
        if (ok) {
            loadedModelPath = modelPath
            Result.success(Unit)
        } else {
            loadedModelPath = null
            Result.failure(IllegalStateException("llama.cpp failed to load ${file.name}."))
        }
    }

    suspend fun unloadModel() = withContext(Dispatchers.IO) {
        if (nativeLibraryReady) {
            nativeUnloadModel()
        }
        loadedModelPath = null
    }

    fun stopGeneration() {
        if (nativeLibraryReady) {
            nativeStopGeneration()
        }
    }

    fun generateStream(
        prompt: String,
        nCtx: Int,
        nThreads: Int,
        maxTokens: Int,
        temperature: Float
    ): Flow<String> = callbackFlow {
        if (!nativeLibraryReady || loadedModelPath == null) {
            close(IllegalStateException("No on-device GGUF model is currently loaded."))
            return@callbackFlow
        }

        // Accumulate partial UTF-8 byte sequences safely across BPE tokens
        val pendingBytes = ByteArrayOutputStream()

        val callback = object : TokenCallback {
            override fun onTokenBytes(bytes: ByteArray) {
                pendingBytes.write(bytes)
                val current = pendingBytes.toByteArray()
                val text = String(current, Charsets.UTF_8)
                // Emit immediately unless the final char is a UTF-8 replacement from an incomplete sequence
                if (!text.endsWith('�') || current.size >= 4) {
                    pendingBytes.reset()
                    trySend(text)
                }
            }
        }

        val ok = nativeGenerate(prompt, nCtx, nThreads, maxTokens, temperature, callback)
        if (pendingBytes.size() > 0) {
            trySend(String(pendingBytes.toByteArray(), Charsets.UTF_8))
        }
        if (!ok) {
            close(IllegalStateException("On-device generation failed."))
        } else {
            close()
        }

        awaitClose {
            nativeStopGeneration()
        }
    }.flowOn(Dispatchers.IO)

    private external fun nativeIsCompiledWithLlama(): Boolean
    private external fun nativeLoadModel(modelPath: String): Boolean
    private external fun nativeUnloadModel()
    private external fun nativeStopGeneration()
    private external fun nativeGenerate(
        prompt: String,
        nCtx: Int,
        nThreads: Int,
        maxTokens: Int,
        temperature: Float,
        callback: TokenCallback
    ): Boolean
}
