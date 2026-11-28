#include <jni.h>
#include <string>
#include <vector>
#include <mutex>
#include "llama.h"

static llama_model *g_model = nullptr;
static llama_context *g_ctx = nullptr;
static std::mutex g_mutex;

static std::string from_jstring(JNIEnv *env, jstring value) {
    const char *chars = env->GetStringUTFChars(value, nullptr);
    std::string result(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(value, chars);
    return result;
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_krik_app_MainActivity_nativeLoadModel(JNIEnv *env, jobject, jstring jpath) {
    std::lock_guard<std::mutex> lock(g_mutex);
    const std::string path = from_jstring(env, jpath);
    if (g_ctx) { llama_free(g_ctx); g_ctx = nullptr; }
    if (g_model) { llama_model_free(g_model); g_model = nullptr; }
    llama_backend_init();
    llama_model_params model_params = llama_model_default_params();
    model_params.n_gpu_layers = 0;
    g_model = llama_model_load_from_file(path.c_str(), model_params);
    if (!g_model) return env->NewStringUTF("Не удалось загрузить модель. Проверь GGUF-файл и свободную память.");
    llama_context_params ctx_params = llama_context_default_params();
    ctx_params.n_ctx = 2048;
    ctx_params.n_batch = 256;
    g_ctx = llama_init_from_model(g_model, ctx_params);
    if (!g_ctx) {
        llama_model_free(g_model); g_model = nullptr;
        return env->NewStringUTF("Не удалось создать контекст модели.");
    }
    return env->NewStringUTF("Модель загружена. Можно общаться офлайн.");
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_krik_app_MainActivity_nativeGenerate(JNIEnv *env, jobject, jstring jprompt) {
    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_model || !g_ctx) return env->NewStringUTF("Сначала загрузи модель.");
    const std::string prompt = from_jstring(env, jprompt);
    const llama_vocab *vocab = llama_model_get_vocab(g_model);
    std::string full = "<|im_start|>system\nТы KRIK, локальный ИИ-помощник. Отвечай по-русски.<|im_end|>\n<|im_start|>user\n" + prompt + "<|im_end|>\n<|im_start|>assistant\n";
    std::vector<llama_token> tokens(full.size() + 16);
    int n = llama_tokenize(vocab, full.c_str(), (int)full.size(), tokens.data(), (int)tokens.size(), true, true);
    if (n < 0) {
        tokens.resize(-n);
        n = llama_tokenize(vocab, full.c_str(), (int)full.size(), tokens.data(), (int)tokens.size(), true, true);
    }
    if (n <= 0) return env->NewStringUTF("Не удалось обработать запрос.");
    tokens.resize(n);
    llama_memory_clear(llama_get_memory(g_ctx), true);
    llama_batch batch = llama_batch_get_one(tokens.data(), (int)tokens.size());
    if (llama_decode(g_ctx, batch) != 0) return env->NewStringUTF("Ошибка обработки контекста.");
    llama_sampler *sampler = llama_sampler_chain_init(llama_sampler_chain_default_params());
    llama_sampler_chain_add(sampler, llama_sampler_init_temp(0.7f));
    llama_sampler_chain_add(sampler, llama_sampler_init_dist(LLAMA_DEFAULT_SEED));
    std::string output;
    for (int i = 0; i < 256; ++i) {
        llama_token token = llama_sampler_sample(sampler, g_ctx, -1);
        if (llama_vocab_is_eog(vocab, token)) break;
        char piece[256];
        int len = llama_token_to_piece(vocab, token, piece, sizeof(piece), 0, true);
        if (len > 0) output.append(piece, len);
        llama_sampler_accept(sampler, token);
        llama_token next = token;
        batch = llama_batch_get_one(&next, 1);
        if (llama_decode(g_ctx, batch) != 0) break;
    }
    llama_sampler_free(sampler);
    if (output.empty()) output = "Модель не вернула текст.";
    return env->NewStringUTF(output.c_str());
}
