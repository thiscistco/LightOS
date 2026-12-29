// Jembatan JNI tipis ke llama.cpp. Semua kegagalan dikembalikan sebagai 0 / string kosong
// supaya sisi Kotlin bisa jatuh ke perintah aturan luring tanpa crash.

#include <jni.h>
#include <android/log.h>
#include <atomic>
#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

#include "llama.h"

#define LOG_TAG "LightOSAI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

struct Engine {
    llama_model * model = nullptr;
    llama_context * ctx = nullptr;
    llama_sampler * smpl = nullptr;
    std::mutex lock;
    std::atomic<bool> stop_requested{false};
};

std::string fromJava(JNIEnv * env, jstring value) {
    if (value == nullptr) return std::string();
    const char * chars = env->GetStringUTFChars(value, nullptr);
    std::string out(chars != nullptr ? chars : "");
    if (chars != nullptr) env->ReleaseStringUTFChars(value, chars);
    return out;
}

int32_t tokenizeAll(llama_model * model, const std::string & text, std::vector<llama_token> & out) {
    int32_t needed = -llama_tokenize(model, text.c_str(), (int32_t) text.size(), nullptr, 0, true, true);
    if (needed <= 0) return 0;
    out.resize((size_t) needed);
    int32_t n = llama_tokenize(model, text.c_str(), (int32_t) text.size(), out.data(), needed, true, true);
    if (n < 0) return 0;
    out.resize((size_t) n);
    return n;
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_id_lightos_launcher_AiEngine_nativeLoad(JNIEnv * env, jclass, jstring path, jint threads) {
    const std::string model_path = fromJava(env, path);
    if (model_path.empty()) return 0;

    llama_backend_init();

    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    llama_model * model = llama_load_model_from_file(model_path.c_str(), mp);
    if (model == nullptr) {
        LOGE("gagal memuat model: %s", model_path.c_str());
        return 0;
    }

    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = 2048;
    cp.n_batch = 512;
    cp.n_threads = threads > 0 ? threads : 4;
    cp.n_threads_batch = cp.n_threads;
    llama_context * ctx = llama_new_context_with_model(model, cp);
    if (ctx == nullptr) {
        LOGE("gagal membuat konteks");
        llama_free_model(model);
        return 0;
    }

    llama_sampler_chain_params sp = llama_sampler_chain_default_params();
    llama_sampler * smpl = llama_sampler_chain_init(sp);
    llama_sampler_chain_add(smpl, llama_sampler_init_top_k(40));
    llama_sampler_chain_add(smpl, llama_sampler_init_top_p(0.9f, 1));
    llama_sampler_chain_add(smpl, llama_sampler_init_temp(0.7f));
    llama_sampler_chain_add(smpl, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));

    auto * engine = new Engine();
    engine->model = model;
    engine->ctx = ctx;
    engine->smpl = smpl;
    return (jlong) (uintptr_t) engine;
}

extern "C" JNIEXPORT jstring JNICALL
Java_id_lightos_launcher_AiEngine_nativeGenerate(
        JNIEnv * env, jclass, jlong handle, jstring prompt, jint max_tokens, jfloat temperature) {
    auto * engine = (Engine *) (uintptr_t) handle;
    if (engine == nullptr || engine->ctx == nullptr) return env->NewStringUTF("");
    (void) temperature;

    const std::string text = fromJava(env, prompt);
    if (text.empty()) return env->NewStringUTF("");

    std::lock_guard<std::mutex> guard(engine->lock);
    llama_kv_cache_clear(engine->ctx);
    llama_sampler_reset(engine->smpl);

    std::vector<llama_token> tokens;
    if (tokenizeAll(engine->model, text, tokens) <= 0) {
        LOGE("tokenisasi gagal");
        return env->NewStringUTF("");
    }
    if (llama_decode(engine->ctx, llama_batch_get_one(tokens.data(), (int32_t) tokens.size())) != 0) {
        LOGE("decode prompt gagal");
        return env->NewStringUTF("");
    }

    std::string out;
    const int32_t limit = max_tokens > 0 ? max_tokens : 128;
    for (int32_t i = 0; i < limit; ++i) {
        llama_token id = llama_sampler_sample(engine->smpl, engine->ctx, -1);
        if (llama_token_is_eog(engine->model, id)) break;
        char piece[512];
        int32_t len = llama_token_to_piece(engine->model, id, piece, (int32_t) sizeof(piece), 0, true);
        if (len > 0) out.append(piece, (size_t) len);
        if (out.size() > 4000) break;
        if (llama_decode(engine->ctx, llama_batch_get_one(&id, 1)) != 0) break;
    }
    return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_id_lightos_launcher_AiEngine_nativeStop(JNIEnv *, jclass, jlong handle) {
    auto * engine = (Engine *) (uintptr_t) handle;
    if (engine == nullptr) return;
    engine->stop_requested.store(true);
}

// Generasi bertahap: setiap potongan teks dikirim langsung ke callback Kotlin
// (AiEngine.TokenSink.onToken) supaya jawaban muncul kata demi kata.
extern "C" JNIEXPORT jstring JNICALL
Java_id_lightos_launcher_AiEngine_nativeGenerateStream(
        JNIEnv * env, jclass, jlong handle, jstring prompt, jint max_tokens, jobject callback) {
    auto * engine = (Engine *) (uintptr_t) handle;
    if (engine == nullptr || engine->ctx == nullptr || callback == nullptr) {
        return env->NewStringUTF("");
    }

    jclass sink_class = env->GetObjectClass(callback);
    jmethodID on_token = env->GetMethodID(sink_class, "onToken", "(Ljava/lang/String;)V");
    if (on_token == nullptr) return env->NewStringUTF("");

    const std::string text = fromJava(env, prompt);
    if (text.empty()) return env->NewStringUTF("");

    std::lock_guard<std::mutex> guard(engine->lock);
    engine->stop_requested.store(false);
    llama_kv_cache_clear(engine->ctx);
    llama_sampler_reset(engine->smpl);

    std::vector<llama_token> tokens;
    if (tokenizeAll(engine->model, text, tokens) <= 0) return env->NewStringUTF("");
    if (llama_decode(engine->ctx, llama_batch_get_one(tokens.data(), (int32_t) tokens.size())) != 0) {
        return env->NewStringUTF("");
    }

    std::string out;
    const int32_t limit = max_tokens > 0 ? max_tokens : 96;
    for (int32_t i = 0; i < limit; ++i) {
        if (engine->stop_requested.load()) break;
        llama_token id = llama_sampler_sample(engine->smpl, engine->ctx, -1);
        if (llama_token_is_eog(engine->model, id)) break;
        char piece[512];
        int32_t len = llama_token_to_piece(engine->model, id, piece, (int32_t) sizeof(piece), 0, true);
        if (len > 0) {
            out.append(piece, (size_t) len);
            jstring chunk = env->NewStringUTF(std::string(piece, (size_t) len).c_str());
            env->CallVoidMethod(callback, on_token, chunk);
            env->DeleteLocalRef(chunk);
        }
        if (out.size() > 4000) break;
        if (llama_decode(engine->ctx, llama_batch_get_one(&id, 1)) != 0) break;
    }
    return env->NewStringUTF(out.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_id_lightos_launcher_AiEngine_nativeFree(JNIEnv *, jclass, jlong handle) {
    auto * engine = (Engine *) (uintptr_t) handle;
    if (engine == nullptr) return;
    if (engine->smpl != nullptr) llama_sampler_free(engine->smpl);
    if (engine->ctx != nullptr) llama_free(engine->ctx);
    if (engine->model != nullptr) llama_free_model(engine->model);
    delete engine;
}
