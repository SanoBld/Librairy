// Functions of com.sanobld.suite.recorder.WhisperLibrary (Kotlin).
#include <jni.h>
#include <string>
#include "ggml-backend.h"
#include "whisper.h"

#define BRIDGE(type, name) extern "C" JNIEXPORT type JNICALL Java_com_sanobld_suite_recorder_WhisperLibrary_##name

static std::string text_of(JNIEnv *env, jstring s) {
    const char *chars = env->GetStringUTFChars(s, nullptr);
    std::string out(chars ? chars : "");
    if (chars) env->ReleaseStringUTFChars(s, chars);
    return out;
}

static whisper_context *of(jlong context) { return reinterpret_cast<whisper_context *>(context); }

BRIDGE(void, load)(JNIEnv *env, jobject, jstring folder) {
#ifdef GGML_BACKEND_DL
    ggml_backend_load_all_from_path(text_of(env, folder).c_str());
#endif
}

BRIDGE(jlong, open)(JNIEnv *env, jobject, jstring model) {
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = false;
    return reinterpret_cast<jlong>(whisper_init_from_file_with_params(text_of(env, model).c_str(), params));
}

BRIDGE(jint, run)(JNIEnv *env, jobject, jlong context, jfloatArray samples, jstring language, jint threads) {
    const std::string lang = text_of(env, language);
    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.language = lang.c_str();
    params.n_threads = threads;
    params.print_progress = false;
    params.print_timestamps = false;
    params.print_realtime = false;
    params.suppress_nst = true;
    const jsize count = env->GetArrayLength(samples);
    jfloat *data = env->GetFloatArrayElements(samples, nullptr);
    if (!data) return -1;
    const int result = whisper_full(of(context), params, data, count);
    env->ReleaseFloatArrayElements(samples, data, JNI_ABORT);
    return result;
}

BRIDGE(jint, count)(JNIEnv *, jobject, jlong context) { return whisper_full_n_segments(of(context)); }

// Bytes, not a String: Java's own UTF-8 is not the same for every character
BRIDGE(jbyteArray, text)(JNIEnv *env, jobject, jlong context, jint index) {
    const std::string text = whisper_full_get_segment_text(of(context), index);
    jbyteArray out = env->NewByteArray(static_cast<jsize>(text.size()));
    if (out) env->SetByteArrayRegion(out, 0, static_cast<jsize>(text.size()), reinterpret_cast<const jbyte *>(text.data()));
    return out;
}

BRIDGE(jlong, start)(JNIEnv *, jobject, jlong context, jint index) { return whisper_full_get_segment_t0(of(context), index); }

BRIDGE(jlong, end)(JNIEnv *, jobject, jlong context, jint index) { return whisper_full_get_segment_t1(of(context), index); }

BRIDGE(void, close)(JNIEnv *, jobject, jlong context) { whisper_free(of(context)); }
