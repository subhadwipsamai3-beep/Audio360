#include <jni.h>
#include <vector>
#include <cmath>
#include <atomic>
using namespace std;

atomic<bool> stopReq(false);
double gAngle = 0.0, gPrevL = 0.0, gPrevR = 0.0;
vector<short> gRingL(4410, 0), gRingR(4410, 0);
size_t gRingIdx = 0;

extern "C" JNIEXPORT void JNICALL Java_com_example_audio360_MainActivity_requestStop(JNIEnv*, jobject) { stopReq.store(true); }

extern "C" JNIEXPORT void JNICALL Java_com_example_audio360_MainActivity_reset8DEngine(JNIEnv*, jobject) {
    stopReq.store(false);
    gAngle = 0.0; gPrevL = 0.0; gPrevR = 0.0; gRingIdx = 0;
    fill(gRingL.begin(), gRingL.end(), 0);
    fill(gRingR.begin(), gRingR.end(), 0);
}

extern "C" JNIEXPORT jboolean JNICALL Java_com_example_audio360_MainActivity_processChunkInRam(JNIEnv* env, jobject, jbyteArray chunkArr, jint byteLen) {
    if (byteLen < 4 || stopReq.load()) return JNI_TRUE;
    jbyte* raw = env->GetByteArrayElements(chunkArr, nullptr);
    if (!raw) return JNI_FALSE;
    short* s = (short*)raw;
    size_t fc = byteLen / 4;
    if (fc == 0) { env->ReleaseByteArrayElements(chunkArr, raw, 0); return JNI_TRUE; }

    vector<short> L(fc), R(fc);
    for (size_t f = 0; f < fc; f++) {
        short curL = s[f * 2];
        short curR = s[f * 2 + 1];
        int mL = (int)(curL * 0.82 + gRingL[gRingIdx] * 0.20);
        int mR = (int)(curR * 0.82 + gRingR[gRingIdx] * 0.20);
        gRingL[gRingIdx] = curL;
        gRingR[gRingIdx] = curR;
        gRingIdx = (gRingIdx + 1) % 4410;
        L[f] = (short)(mL > 32767 ? 32767 : (mL < -32768 ? -32768 : mL));
        R[f] = (short)(mR > 32767 ? 32767 : (mR < -32768 ? -32768 : mR));
    }

    int maxIdx = (int)fc - 1;
    for (size_t f = 0; f < fc; f++) {
        double pan = sin(gAngle), front = cos(gAngle);
        int off = (int)(pan * 26.0);
        int lIdx = (int)f - (off > 0 ? off : 0);
        int rIdx = (int)f + (off < 0 ? off : 0);
        if (lIdx < 0) lIdx = 0; else if (lIdx > maxIdx) lIdx = maxIdx;
        if (rIdx < 0) rIdx = 0; else if (rIdx > maxIdx) rIdx = maxIdx;

        double sm = 0.15 + 0.55 * ((1.0 - front) / 2.0);
        gPrevL += (1.0 - sm) * ((double)L[lIdx] - gPrevL);
        gPrevR += (1.0 - sm) * ((double)R[rIdx] - gPrevR);

        double dv = 0.85 + 0.15 * front;
        int oL = (int)(gPrevL * (0.28 + 0.72 * ((1.0 - pan) / 2.0)) * dv);
        int oR = (int)(gPrevR * (0.28 + 0.72 * ((1.0 + pan) / 2.0)) * dv);
        s[f * 2] = (short)(oL > 32767 ? 32767 : (oL < -32768 ? -32768 : oL));
        s[f * 2 + 1] = (short)(oR > 32767 ? 32767 : (oR < -32768 ? -32768 : oR));
        gAngle += 0.00003;
    }

    env->ReleaseByteArrayElements(chunkArr, raw, 0);
    return stopReq.load() ? JNI_FALSE : JNI_TRUE;
}
