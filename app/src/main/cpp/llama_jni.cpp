#include <jni.h>
#include <android/log.h>
#include <atomic>
#include <algorithm>
#include <mutex>
#include <string>
#include <vector>

#define LOG_TAG "AxiomLlamaJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

#if AXIOM_HAS_LLAMA
#include "llama.h"

namespace {
    std::mutex g_model_mutex;
    llama_model* g_model = nullptr;
    std::atomic<bool> g_backend_ready{false};
    std::atomic<bool> g_stop_requested{false};
    std::string g_loaded_path;
}
#endif

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_yashraj_axiom_ai_LlamaEngine_nativeIsCompiledWithLlama(JNIEnv*, jobject) {
#if AXIOM_HAS_LLAMA
    return JNI_TRUE;
#else
    return JNI_FALSE;
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_yashraj_axiom_ai_LlamaEngine_nativeLoadModel(
        JNIEnv* env,
        jobject,
        jstring jModelPath) {
#if AXIOM_HAS_LLAMA
    if (jModelPath == nullptr) return JNI_FALSE;
    const char* cPath = env->GetStringUTFChars(jModelPath, nullptr);
    if (cPath == nullptr) return JNI_FALSE;
    std::string modelPath(cPath);
    env->ReleaseStringUTFChars(jModelPath, cPath);

    std::lock_guard<std::mutex> lock(g_model_mutex);

    if (!g_backend_ready.exchange(true)) {
        llama_backend_init();
    }

    if (g_model != nullptr) {
        if (g_loaded_path == modelPath) {
            return JNI_TRUE;
        }
        llama_model_free(g_model);
        g_model = nullptr;
        g_loaded_path.clear();
    }

    LOGI("Loading GGUF model directly via mmap (zero-copy): %s", modelPath.c_str());
    llama_model_params mparams = llama_model_default_params();
    mparams.use_mmap = true;
    mparams.use_mlock = false;
    mparams.n_gpu_layers = 0;

    g_model = llama_model_load_from_file(modelPath.c_str(), mparams);
    if (g_model == nullptr) {
        LOGE("Failed to load GGUF model from %s", modelPath.c_str());
        return JNI_FALSE;
    }

    g_loaded_path = modelPath;
    LOGI("Successfully loaded GGUF model: %s", modelPath.c_str());
    return JNI_TRUE;
#else
    (void)env;
    (void)jModelPath;
    return JNI_FALSE;
#endif
}

JNIEXPORT void JNICALL
Java_com_yashraj_axiom_ai_LlamaEngine_nativeUnloadModel(JNIEnv*, jobject) {
#if AXIOM_HAS_LLAMA
    g_stop_requested.store(true);
    std::lock_guard<std::mutex> lock(g_model_mutex);
    if (g_model != nullptr) {
        llama_model_free(g_model);
        g_model = nullptr;
        g_loaded_path.clear();
        LOGI("Unloaded GGUF model");
    }
#endif
}

JNIEXPORT void JNICALL
Java_com_yashraj_axiom_ai_LlamaEngine_nativeStopGeneration(JNIEnv*, jobject) {
#if AXIOM_HAS_LLAMA
    g_stop_requested.store(true);
#endif
}

JNIEXPORT jboolean JNICALL
Java_com_yashraj_axiom_ai_LlamaEngine_nativeGenerate(
        JNIEnv* env,
        jobject,
        jstring jPrompt,
        jint nCtx,
        jint nThreads,
        jint maxTokens,
        jfloat temperature,
        jobject callback) {
#if AXIOM_HAS_LLAMA
    if (jPrompt == nullptr || callback == nullptr) return JNI_FALSE;

    const char* cPrompt = env->GetStringUTFChars(jPrompt, nullptr);
    if (cPrompt == nullptr) return JNI_FALSE;
    std::string prompt(cPrompt);
    env->ReleaseStringUTFChars(jPrompt, cPrompt);

    std::lock_guard<std::mutex> lock(g_model_mutex);
    if (g_model == nullptr) {
        LOGE("nativeGenerate called without a loaded model");
        return JNI_FALSE;
    }

    g_stop_requested.store(false);

    jclass cbClass = env->GetObjectClass(callback);
    jmethodID onBytesMethod = env->GetMethodID(cbClass, "onTokenBytes", "([B)V");
    if (onBytesMethod == nullptr) {
        LOGE("Could not find onTokenBytes([B)V on callback");
        return JNI_FALSE;
    }

    const llama_vocab* vocab = llama_model_get_vocab(g_model);
    if (vocab == nullptr) return JNI_FALSE;

    llama_context_params cparams = llama_context_default_params();
    cparams.n_ctx = static_cast<uint32_t>(std::max<int>(512, nCtx));
    cparams.n_batch = 512;
    cparams.n_threads = std::max<int>(1, nThreads);
    cparams.n_threads_batch = std::max<int>(1, nThreads);

    llama_context* ctx = llama_init_from_model(g_model, cparams);
    if (ctx == nullptr) {
        LOGE("Failed to initialize llama_context");
        return JNI_FALSE;
    }

    int nPrompt = -llama_tokenize(
            vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
            nullptr, 0, true, true);
    if (nPrompt <= 0) {
        llama_free(ctx);
        return JNI_FALSE;
    }

    std::vector<llama_token> promptTokens(static_cast<size_t>(nPrompt));
    if (llama_tokenize(
            vocab, prompt.c_str(), static_cast<int32_t>(prompt.size()),
            promptTokens.data(), nPrompt, true, true) < 0) {
        llama_free(ctx);
        return JNI_FALSE;
    }

    // Ensure prompt fits inside context window with room for generation
    const int maxPromptTokens = std::max<int>(256, static_cast<int>(cparams.n_ctx) - 128);
    if (static_cast<int>(promptTokens.size()) > maxPromptTokens) {
        promptTokens.erase(
            promptTokens.begin(),
            promptTokens.begin() + (promptTokens.size() - maxPromptTokens)
        );
    }

    // Evaluate prompt in batches
    const int batchSize = static_cast<int>(cparams.n_batch);
    for (size_t i = 0; i < promptTokens.size(); i += static_cast<size_t>(batchSize)) {
        if (g_stop_requested.load()) break;
        int chunk = std::min<int>(batchSize, static_cast<int>(promptTokens.size() - i));
        llama_batch batch = llama_batch_get_one(promptTokens.data() + i, chunk);
        if (llama_decode(ctx, batch) != 0) {
            LOGE("llama_decode failed during prompt eval");
            llama_free(ctx);
            return JNI_FALSE;
        }
    }

    auto sparams = llama_sampler_chain_default_params();
    llama_sampler* smpl = llama_sampler_chain_init(sparams);
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.92f, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(std::max<float>(0.05f, temperature)));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    const int limit = std::min<int>(
        std::max<int>(32, maxTokens),
        std::max<int>(64, static_cast<int>(cparams.n_ctx) - static_cast<int>(promptTokens.size()) - 8)
    );

    char pieceBuf[256];
    for (int step = 0; step < limit; ++step) {
        if (g_stop_requested.load()) break;

        llama_token nextToken = llama_sampler_sample(smpl, ctx, -1);
        if (llama_vocab_is_eog(vocab, nextToken)) {
            break;
        }

        int nBytes = llama_token_to_piece(vocab, nextToken, pieceBuf, sizeof(pieceBuf), 0, true);
        if (nBytes > 0) {
            jbyteArray jBytes = env->NewByteArray(nBytes);
            if (jBytes != nullptr) {
                env->SetByteArrayRegion(jBytes, 0, nBytes, reinterpret_cast<const jbyte*>(pieceBuf));
                env->CallVoidMethod(callback, onBytesMethod, jBytes);
                env->DeleteLocalRef(jBytes);
            }
        }

        llama_batch nextBatch = llama_batch_get_one(&nextToken, 1);
        if (llama_decode(ctx, nextBatch) != 0) {
            LOGE("llama_decode failed at generation step %d", step);
            break;
        }
    }

    llama_sampler_free(smpl);
    llama_free(ctx);
    return JNI_TRUE;
#else
    (void)env;
    (void)jPrompt;
    (void)nCtx;
    (void)nThreads;
    (void)maxTokens;
    (void)temperature;
    (void)callback;
    return JNI_FALSE;
#endif
}

} // extern "C"
