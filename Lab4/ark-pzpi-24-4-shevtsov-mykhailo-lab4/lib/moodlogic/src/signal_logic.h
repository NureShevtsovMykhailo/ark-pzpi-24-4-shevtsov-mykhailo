// Business logic of the tracker: pure C++ without Arduino dependencies.
#pragma once
#include <stddef.h>
#include <stdint.h>

namespace mood {

constexpr int SAMPLE_HZ = 25;
constexpr int SAMPLES_PER_PACKET = 250;  // 10 s
constexpr int FLAGS_PER_PACKET = 10;     // one per second

enum class Activity { REST, LIGHT, ACTIVE };

struct Thresholds {
    float rest = 0.05f;     // motion below this value (g) is rest
    float active = 0.20f;   // motion from this value (g) is high activity
    float step = 0.15f;     // peak height above the mean that counts as a step (g)
    float quality = 0.6f;   // minimal share of good skin contact
};

struct Analysis {
    float motion;          // standard deviation of acceleration magnitude, g
    int steps;             // step-like impulses
    float contactQuality;  // 0..1
    int pulse;             // median pulse, 0 = no data
    Activity activity;
    bool goodQuality;
};

float magnitude(const float a[3]);
float stdDev(const float* values, size_t n);
int countSteps(const float* magnitudes, size_t n, float threshold);
float contactQuality(const uint8_t* flags, size_t n);
int medianPulse(const uint16_t* hr, size_t n);
Activity classify(float motion, const Thresholds& t);
Analysis analyze(const float accel[][3], size_t samples, const uint8_t* contact,
                 const uint16_t* hr, size_t flags, const Thresholds& t);
bool validThresholds(const Thresholds& t);
const char* activityName(Activity a);

}  // namespace mood
