#include <jni.h>
#include <fstream>
#include <vector>
#include <cmath>
#include <atomic>
using namespace std;

atomic<bool> stopReq(false);
extern "C" JNIEXPORT void JNICALL Java_com_example_audio360_MainActivity_requestStop(JNIEnv*, jobject) { stopReq.store(true); }

extern "C" JNIEXPORT jboolean JNICALL Java_com_example_audio360_MainActivity_convertTo360(JNIEnv* env, jobject, jstring inJ, jstring outJ) {
    stopReq.store(false);
    const char* inP = env->GetStringUTFChars(inJ, nullptr); const char* outP = env->GetStringUTFChars(outJ, nullptr);
    ifstream inFile(inP, ios::binary);
    if (!inFile) { env->ReleaseStringUTFChars(inJ, inP); env->ReleaseStringUTFChars(outJ, outP); return JNI_FALSE; }
    vector<char> d((istreambuf_iterator<char>(inFile)), istreambuf_iterator<char>()); inFile.close();
    if (d.size() <= 44 || stopReq.load()) { env->ReleaseStringUTFChars(inJ, inP); env->ReleaseStringUTFChars(outJ, outP); return JNI_FALSE; }

    short* s = (short*)(&d[44]); size_t tot = (d.size() - 44) / 2;
    vector<short> dry(s, s + tot);
    for (size_t i = 7000; i < tot; i++) {
        if (i % 50000 == 0 && stopReq.load()) { env->ReleaseStringUTFChars(inJ, inP); env->ReleaseStringUTFChars(outJ, outP); return JNI_FALSE; }
        int m = (int)(dry[i] * 0.82 + dry[i - 7000] * 0.22);
        s[i] = (short)(m > 32767 ? 32767 : (m < -32768 ? -32768 : m));
    }

    size_t fc = tot / 2; vector<short> L(fc), R(fc);
    for (size_t f = 0; f < fc; f++) { L[f] = s[f * 2]; R[f] = s[f * 2 + 1]; }
    double ang = 0.0, pL = 0.0, pR = 0.0;
    for (size_t f = 35; f < fc; f++) {
        if (f % 25000 == 0 && stopReq.load()) { env->ReleaseStringUTFChars(inJ, inP); env->ReleaseStringUTFChars(outJ, outP); return JNI_FALSE; }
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
    if (stopReq.load()) { env->ReleaseStringUTFChars(inJ, inP); env->ReleaseStringUTFChars(outJ, outP); return JNI_FALSE; }
    ofstream outFile(outP, ios::binary); outFile.write(d.data(), d.size()); outFile.close();
    env->ReleaseStringUTFChars(inJ, inP); env->ReleaseStringUTFChars(outJ, outP); return JNI_TRUE;
}
