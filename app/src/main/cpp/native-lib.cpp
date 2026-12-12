#include <jni.h>
#include <cmath>
#include <vector>
#include <atomic>
#include <algorithm>

static std::atomic<bool> gCancel(false);
static float gPhase = 0.0f;
static std::vector<float> gItdBufL;
static std::vector<float> gItdBufR;
static std::vector<float> gRoomBufL;
static std::vector<float> gRoomBufR;
static int gItdIdx = 0;
static int gRoomIdx = 0;
static float gLpL = 0.0f;
static float gLpR = 0.0f;
static float gRevLpL = 0.0f;
static float gRevLpR = 0.0f;

static inline float cleanLimit(float x) {
    if (x > 0.94f) return 0.94f + 0.06f * std::tanh((x - 0.94f) * 3.0f);
    if (x < -0.94f) return -0.94f + 0.06f * std::tanh((x + 0.94f) * 3.0f);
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
    gItdBufL.assign(64, 0.0f);
    gItdBufR.assign(64, 0.0f);
    gRoomBufL.assign(16384, 0.0f);
    gRoomBufR.assign(16384, 0.0f);
    gItdIdx = 0;
    gRoomIdx = 0;
    gLpL = 0.0f;
    gLpR = 0.0f;
    gRevLpL = 0.0f;
    gRevLpR = 0.0f;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio360_MainActivity_processChunkInRam(
    JNIEnv* env, jobject, jbyteArray chunkArr, jint byteLen
) {
    if (gCancel.load() || byteLen < 4) return JNI_FALSE;
    if (gItdBufL.empty()) {
        gItdBufL.assign(64, 0.0f);
        gItdBufR.assign(64, 0.0f);
        gRoomBufL.assign(16384, 0.0f);
        gRoomBufR.assign(16384, 0.0f);
    }

    jbyte* rawBytes = env->GetByteArrayElements(chunkArr, nullptr);
    if (!rawBytes) return JNI_FALSE;

    int16_t* samples = reinterpret_cast<int16_t*>(rawBytes);
    int frameCount = byteLen / 4;

    const float sampleRate = 44100.0f;
    const float panHz = 0.135f;
    const float phaseStep = (2.0f * 3.14159265f * panHz) / sampleRate;

    for (int i = 0; i < frameCount; ++i) {
        if ((i & 4095) == 0 && gCancel.load()) {
            env->ReleaseByteArrayElements(chunkArr, rawBytes, 0);
            return JNI_FALSE;
        }

        float inL = (samples[i * 2] / 32768.0f) * 0.80f;
        float inR = (samples[i * 2 + 1] / 32768.0f) * 0.80f;
        float mono = 0.5f * (inL + inR);

        gItdBufL[gItdIdx] = inL;
        gItdBufR[gItdIdx] = inR;

        float pan = std::sin(gPhase);       // -1 (Left) to +1 (Right)
        float depth = std::cos(gPhase);     // +1 (Front) to -1 (Back)
        gPhase += phaseStep;
        if (gPhase > 6.2831853f) gPhase -= 6.2831853f;

        // Subtle Binaural Ear Delay
        int delayL = static_cast<int>((pan + 1.0f) * 12.0f);
        int delayR = static_cast<int>((1.0f - pan) * 12.0f);
        float earInL = gItdBufL[(gItdIdx - delayL) & 63];
        float earInR = gItdBufR[(gItdIdx - delayR) & 63];
        gItdIdx = (gItdIdx + 1) & 63;

        // Equal-Power 360 Panning + 24% Ambient Ear Floor
        float angle = (pan + 1.0f) * 0.78539816f;
        float gainL = 0.24f + 0.76f * std::cos(angle);
        float gainR = 0.24f + 0.76f * std::sin(angle);

        float dryL = (earInL * 0.65f + mono * 0.35f) * gainL;
        float dryR = (earInR * 0.65f + mono * 0.35f) * gainR;

        // Smooth rear-head warmth when passing behind the head
        float backAmount = 0.5f * (1.0f - depth);
        gLpL += 0.40f * (dryL - gLpL);
        gLpR += 0.40f * (dryR - gLpR);
        float posL = dryL * (1.0f - 0.26f * backAmount) + gLpL * (0.26f * backAmount);
        float posR = dryR * (1.0f - 0.26f * backAmount) + gLpR * (0.26f * backAmount);

        // Richer, Velvety Studio Hall Echo (3-Tap Cross-Reflection with Warm Smoothing)
        float rawEchoL = gRoomBufR[(gRoomIdx - 3200) & 16383] * 0.21f
                       + gRoomBufL[(gRoomIdx - 6800) & 16383] * 0.13f
                       + gRoomBufR[(gRoomIdx - 11200) & 16383] * 0.07f;
        float rawEchoR = gRoomBufL[(gRoomIdx - 3200) & 16383] * 0.21f
                       + gRoomBufR[(gRoomIdx - 6800) & 16383] * 0.13f
                       + gRoomBufL[(gRoomIdx - 11200) & 16383] * 0.07f;

        // Soften echo tail so vocals stay crystal clear without harshness
        gRevLpL += 0.55f * (rawEchoL - gRevLpL);
        gRevLpR += 0.55f * (rawEchoR - gRevLpR);

        gRoomBufL[gRoomIdx] = posL + gRevLpR * 0.24f;
        gRoomBufR[gRoomIdx] = posR + gRevLpL * 0.24f;
        gRoomIdx = (gRoomIdx + 1) & 16383;

        float outL = cleanLimit(posL + gRevLpL);
        float outR = cleanLimit(posR + gRevLpR);

        samples[i * 2] = static_cast<int16_t>(std::clamp(outL * 32767.0f, -32767.0f, 32767.0f));
        samples[i * 2 + 1] = static_cast<int16_t>(std::clamp(outR * 32767.0f, -32767.0f, 32767.0f));
    }

    env->ReleaseByteArrayElements(chunkArr, rawBytes, 0);
    return JNI_TRUE;
}
