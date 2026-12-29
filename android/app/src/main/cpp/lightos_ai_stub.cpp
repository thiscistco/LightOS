// Cadangan saat sumber llama.cpp tidak tersedia: pustaka tetap ada, tetapi semua
// pemanggilan mengembalikan 0 / kosong sehingga LightOS memakai perintah aturan luring.
#include <jni.h>

extern "C" JNIEXPORT jlong JNICALL
Java_id_lightos_launcher_AiEngine_nativeLoad(JNIEnv *, jobject, jstring, jint) {
    return 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_id_lightos_launcher_AiEngine_nativeGenerate(JNIEnv * env, jobject, jlong, jstring, jint, jfloat) {
    return env->NewStringUTF("");
}

extern "C" JNIEXPORT void JNICALL
Java_id_lightos_launcher_AiEngine_nativeFree(JNIEnv *, jobject, jlong) {
}
