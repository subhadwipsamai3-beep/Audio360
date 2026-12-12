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
    gRoomBufL.assign(8192, 0.0f);
    gRoomBufR.assign(8192, 0.0f);
    gItdIdx = 0;
    gRoomIdx = 0;
    gLpL = 0.0f;
    gLpR = 0.0f;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio360_MainActivity_processChunkInRam(
    JNIEnv* env, jobject, jbyteArray chunkArr, jint byteLen
) {
    if (gCancel.load() || byteLen < 4) return JNI_FALSE;
    if (gItdBufL.empty()) {
        gItdBufL.assign(64, 0.0f);
        gItdBufR.assign(64, 0.0f);
        gRoomBufL.assign(8192, 0.0f);
        gRoomBufR.assign(8192, 0.0f);
    }

    jbyte* rawBytes = env->GetByteArrayElements(chunkArr, nullptr);
    if (!rawBytes) return JNI_FALSE;

    int16_t* samples = reinterpret_cast<int16_t*>(rawBytes);
    int frameCount = byteLen / 4;

    const float sampleRate = 44100.0f;
    const float panHz = 0.14f; // Smooth ~7.1s full 360 rotation
    const float phaseStep = (2.0f * 3.14159265f * panHz) / sampleRate;

    for (int i = 0; i < frameCount; ++i) {
        if ((i & 4095) == 0 && gCancel.load()) {
            env->ReleaseByteArrayElements(chunkArr, rawBytes, 0);
            return JNI_FALSE;
        }

        float inL = (samples[i * 2] / 32768.0f) * 0.85f;
        float inR = (samples[i * 2 + 1] / 32768.0f) * 0.85f;

        // Store in micro Interaural Time Difference (ITD) ring buffer (0.65ms max ear delay)
        gItdBufL[gItdIdx] = inL;
        gItdBufR[gItdIdx] = inR;

        float pan = std::sin(gPhase);       // -1 (Full Left) to +1 (Full Right)
        float depth = std::cos(gPhase);     // +1 (Front) to -1 (Back of head)
        gPhase += phaseStep;
        if (gPhase > 6.2831853f) gPhase -= 6.2831853f;

        // True Binaural Ear Delay (sound reaches nearer ear slightly earlier)
        int delayL = static_cast<int>((pan + 1.0f) * 14.0f);
        int delayR = static_cast<int>((1.0f - pan) * 14.0f);
        float earInL = gItdBufL[(gItdIdx - delayL) & 63];
        float earInR = gItdBufR[(gItdIdx - delayR) & 63];
        gItdIdx = (gItdIdx + 1) & 63;

        // Equal-Power 360 Panning Gains (Quiet opposite ear when fully panned)
        float angle = (pan + 1.0f) * 0.78539816f;
        float gainL = std::cos(angle);
        float gainR = std::sin(angle);

        // Preserve stereo width while rotating cleanly around head
        float dryL = earInL * (gainL * gainL + 0.12f * gainL);
        float dryR = earInR * (gainR * gainR + 0.12f * gainR);

        // Subtle rear-head warmth when passing behind the listener
        float backAmount = 0.5f * (1.0f - depth);
        gLpL += 0.42f * (dryL - gLpL);
        gLpR += 0.42f * (dryR - gLpR);
        float posL = dryL * (1.0f - 0.28f * backAmount) + gLpL * (0.28f * backAmount);
        float posR = dryR * (1.0f - 0.28f * backAmount) + gLpR * (0.28f * backAmount);

        // Very clean, ultra-subtle studio space (no echo/slapback)
        float roomL = gRoomBufL[(gRoomIdx - 3100) & 8191] * 0.075f;
        float roomR = gRoomBufR[(gRoomIdx - 3350) & 8191] * 0.075f;
        gRoomBufL[gRoomIdx] = posL + roomL * 0.15f;
        gRoomBufR[gRoomIdx] = posR + roomR * 0.15f;
        gRoomIdx = (gRoomIdx + 1) & 8191;

        float outL = cleanLimit(posL + roomL);
        float outR = cleanLimit(posR + roomR);

        samples[i * 2] = static_cast<int16_t>(std::clamp(outL * 32767.0f, -32767.0f, 32767.0f));
        samples[i * 2 + 1] = static_cast<int16_t>(std::clamp(outR * 32767.0f, -32767.0f, 32767.0f));
    }

    env->ReleaseByteArrayElements(chunkArr, rawBytes, 0);
    return JNI_TRUE;
}
