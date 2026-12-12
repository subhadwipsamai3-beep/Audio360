#include <jni.h>
#include <cmath>
#include <vector>
#include <atomic>
#include <algorithm>
#include <cstring>

static std::atomic<bool> gCancel(false);
static float gPhase = 0.0f;
static std::vector<float> gDelayL;
static std::vector<float> gDelayR;
static int gDelayIdx = 0;
static float gLowPassL = 0.0f;
static float gLowPassR = 0.0f;

static inline float softLimit(float x) {
    if (x > 0.92f) return 0.92f + 0.08f * std::tanh((x - 0.92f) * 4.0f);
    if (x < -0.92f) return -0.92f + 0.08f * std::tanh((x + 0.92f) * 4.0f);
    return x;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio360_MainActivity_requestStop(JNIEnv*, jobject) {
    gCancel.store(true);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_audio360_MainActivity_reset8DEngine(JNIEnv*, jobject) {
    gCancel.store(false);
    gPhase = 0.0f;
    gDelayL.assign(16384, 0.0f);
    gDelayR.assign(16384, 0.0f);
    gDelayIdx = 0;
    gLowPassL = 0.0f;
    gLowPassR = 0.0f;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio360_MainActivity_processChunkInRam(
    JNIEnv* env, jobject, jbyteArray chunkArr, jint byteLen
) {
    if (gCancel.load() || byteLen < 4) return JNI_FALSE;
    if (gDelayL.empty()) {
        gDelayL.assign(16384, 0.0f);
        gDelayR.assign(16384, 0.0f);
    }

    jbyte* rawBytes = env->GetByteArrayElements(chunkArr, nullptr);
    if (!rawBytes) return JNI_FALSE;

    int16_t* samples = reinterpret_cast<int16_t*>(rawBytes);
    int frameCount = byteLen / 4;

    const float sampleRate = 44100.0f;
    const float panSpeedHz = 0.135f;
    const float phaseStep = (2.0f * 3.14159265f * panSpeedHz) / sampleRate;
    const int d1 = 2600;
    const int d2 = 5900;
    const int d3 = 9800;
    const int mask = 16383;

    for (int i = 0; i < frameCount; ++i) {
        if ((i & 4095) == 0 && gCancel.load()) {
            env->ReleaseByteArrayElements(chunkArr, rawBytes, 0);
            return JNI_FALSE;
        }

        float inL = (samples[i * 2] / 32768.0f) * 0.78f;
        float inR = (samples[i * 2 + 1] / 32768.0f) * 0.78f;
        float mono = 0.5f * (inL + inR);

        float pan = std::sin(gPhase);
        float frontBack = std::cos(gPhase);
        gPhase += phaseStep;
        if (gPhase > 6.2831853f) gPhase -= 6.2831853f;

        float angle = (pan + 1.0f) * 0.78539816f;
        float gainL = std::cos(angle);
        float gainR = std::sin(angle);

        float dryL = (inL * 0.35f + mono * 0.65f) * gainL;
        float dryR = (inR * 0.35f + mono * 0.65f) * gainR;

        float rearFactor = 0.5f * (1.0f - frontBack);
        gLowPassL += 0.38f * (dryL - gLowPassL);
        gLowPassR += 0.38f * (dryR - gLowPassR);
        float shapedL = dryL * (1.0f - 0.32f * rearFactor) + gLowPassL * (0.32f * rearFactor);
        float shapedR = dryR * (1.0f - 0.32f * rearFactor) + gLowPassR * (0.32f * rearFactor);

        int idx1 = (gDelayIdx - d1) & mask;
        int idx2 = (gDelayIdx - d2) & mask;
        int idx3 = (gDelayIdx - d3) & mask;

        float revL = 0.24f * gDelayR[idx1] + 0.16f * gDelayL[idx2] + 0.10f * gDelayR[idx3];
        float revR = 0.24f * gDelayL[idx1] + 0.16f * gDelayR[idx2] + 0.10f * gDelayL[idx3];

        gDelayL[gDelayIdx] = shapedL + revR * 0.26f;
        gDelayR[gDelayIdx] = shapedR + revL * 0.26f;
        gDelayIdx = (gDelayIdx + 1) & mask;

        float outL = softLimit(shapedL + revL);
        float outR = softLimit(shapedR + revR);

        samples[i * 2] = static_cast<int16_t>(std::clamp(outL * 32767.0f, -32767.0f, 32767.0f));
        samples[i * 2 + 1] = static_cast<int16_t>(std::clamp(outR * 32767.0f, -32767.0f, 32767.0f));
    }

    env->ReleaseByteArrayElements(chunkArr, rawBytes, 0);
    return JNI_TRUE;
}
