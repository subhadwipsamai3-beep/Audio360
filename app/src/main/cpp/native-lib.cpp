#include <jni.h>
#include <fstream>
#include <vector>
#include <cmath>

using namespace std;

extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_audio360_MainActivity_convertTo360(
        JNIEnv* env,
        jobject /* this */,
        jstring inputPathJ,
        jstring outputPathJ) {

    const char* inputPath = env->GetStringUTFChars(inputPathJ, nullptr);
    const char* outputPath = env->GetStringUTFChars(outputPathJ, nullptr);

    ifstream inFile(inputPath, ios::binary);
    if (!inFile) {
        env->ReleaseStringUTFChars(inputPathJ, inputPath);
        env->ReleaseStringUTFChars(outputPathJ, outputPath);
        return JNI_FALSE;
    }

    vector<char> fileData((istreambuf_iterator<char>(inFile)), istreambuf_iterator<char>());
    inFile.close();

    size_t dataStart = 44;
    if (fileData.size() <= dataStart) {
        env->ReleaseStringUTFChars(inputPathJ, inputPath);
        env->ReleaseStringUTFChars(outputPathJ, outputPath);
        return JNI_FALSE;
    }

    short* samples = (short*)(&fileData[dataStart]);
    size_t totalSamples = (fileData.size() - dataStart) / sizeof(short);

    // ১. হলঘরের প্রতিধ্বনি (Room Reverb)
    vector<short> dryAudio(samples, samples + totalSamples);
    size_t reverbDelay = 7000;
    for (size_t i = reverbDelay; i < totalSamples; i++) {
        int mixed = (int)(dryAudio[i] * 0.82 + dryAudio[i - reverbDelay] * 0.22);
        if (mixed > 32767) mixed = 32767;
        if (mixed < -32768) mixed = -32768;
        samples[i] = (short)mixed;
    }

    // ২. বাম ও ডান চ্যানেল আলাদা করা
    size_t frameCount = totalSamples / 2;
    vector<short> leftChannel(frameCount);
    vector<short> rightChannel(frameCount);
    for (size_t f = 0; f < frameCount; f++) {
        leftChannel[f]  = samples[f * 2];
        rightChannel[f] = samples[f * 2 + 1];
    }

    // ৩. ৩৬০° বৃত্তাকার গতি (ITD Time Delay + Head Shadow + Circular Volume)
    double angle = 0.0;
    double prevLeft = 0.0, prevRight = 0.0;

    for (size_t f = 35; f < frameCount; f++) {
        double pan   = sin(angle);
        double front = cos(angle);

        int delayOffset = (int)(pan * 28.0);
        size_t leftIdx  = (delayOffset > 0) ? (f - delayOffset) : f;
        size_t rightIdx = (delayOffset < 0) ? (f + delayOffset) : f;

        double rawL = leftChannel[leftIdx];
        double rawR = rightChannel[rightIdx];

        double backFactor = (1.0 - front) / 2.0;
        double smooth = 0.15 + 0.55 * backFactor;

        double filteredL = prevLeft  + (1.0 - smooth) * (rawL - prevLeft);
        double filteredR = prevRight + (1.0 - smooth) * (rawR - prevRight);
        prevLeft  = filteredL;
        prevRight = filteredR;

        double depthVolume = 0.85 + 0.15 * front;
        double leftGain    = (0.28 + 0.72 * ((1.0 - pan) / 2.0)) * depthVolume;
        double rightGain   = (0.28 + 0.72 * ((1.0 + pan) / 2.0)) * depthVolume;

        int outL = (int)(filteredL * leftGain);
        int outR = (int)(filteredR * rightGain);

        if (outL > 32767) outL = 32767; else if (outL < -32768) outL = -32768;
        if (outR > 32767) outR = 32767; else if (outR < -32768) outR = -32768;

        samples[f * 2]     = (short)outL;
        samples[f * 2 + 1] = (short)outR;

        angle += 0.00003;
    }

    ofstream outFile(outputPath, ios::binary);
    outFile.write(fileData.data(), fileData.size());
    outFile.close();

    env->ReleaseStringUTFChars(inputPathJ, inputPath);
    env->ReleaseStringUTFChars(outputPathJ, outputPath);
    return JNI_TRUE;
}
