#include <jni.h>
#include <vector>
#include <cmath>
#include <atomic>
using namespace std;

atomic<bool> stopReq(false);
extern "C" JNIEXPORT void JNICALL Java_com_example_audio360_MainActivity_requestStop(JNIEnv*, jobject) { stopReq.store(true); }

extern "C" JNIEXPORT jboolean JNICALL Java_com_example_audio360_MainActivity_processPcmInRam(JNIEnv* env, jobject, jbyteArray pcmArray) {
    stopReq.store(false);
    jsize len = env->GetArrayLength(pcmArray);
    if (len <= 0 || stopReq.load()) return JNI_FALSE;

    jbyte* rawBytes = env->GetByteArrayElements(pcmArray, nullptr);
    short* s = (short*)rawBytes;
    size_t tot = len / 2;

    vector<short> dry(s, s + tot);
    for (size_t i = 7000; i < tot; i++) {
        if (i % 50000 == 0 && stopReq.load()) { env->ReleaseByteArrayElements(pcmArray, rawBytes, JNI_ABORT); return JNI_FALSE; }
        int m = (int)(dry[i] * 0.82 + dry[i - 7000] * 0.22);
        s[i] = (short)(m > 32767 ? 32767 : (m < -32768 ? -32768 : m));
    }

    size_t fc = tot / 2;
    vector<short> L(fc), R(fc);
    for (size_t f = 0; f < fc; f++) { L[f] = s[f * 2]; R[f] = s[f * 2 + 1]; }
    double ang = 0.0, pL = 0.0, pR = 0.0;
    for (size_t f = 35; f < fc; f++) {
        if (f % 25000 == 0 && stopReq.load()) { env->ReleaseByteArrayElements(pcmArray, rawBytes, JNI_ABORT); return JNI_FALSE; }
        double pan = sin(ang), front = cos(ang); int off = (int)(pan * 28.0);
        double rL = L[off > 0 ? f - off : f], rR = R[off < 0 ? f + off : f];
        double sm = 0.15 + 0.55 * ((1.0 - front) / 2.0);
        pL += (1.0 - sm) * (rL - pL); pR += (1.0 - sm) * (rR - pR);
        double dv = 0.85 + 0.15 * front;
        int oL = (int)(pL * (0.28 + 0.72 * ((1.0 - pan) / 2.0)) * dv);
        int oR = (int)(pR * (0.28 + 0.72 * ((1.0 + pan) / 2.0)) * dv);
        s[f * 2] = (short)(oL > 32767 ? 32767 : (oL < -32768 ? -32768 : oL));
        s[f * 2 + 1] = (short)(oR > 32767 ? 32767 : (oR < -32768 ? -32768 : oR));
        ang += 0.00003;
    }

    if (stopReq.load()) { env->ReleaseByteArrayElements(pcmArray, rawBytes, JNI_ABORT); return JNI_FALSE; }
    env->ReleaseByteArrayElements(pcmArray, rawBytes, 0);
    return JNI_TRUE;
}
