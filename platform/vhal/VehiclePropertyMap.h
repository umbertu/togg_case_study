#pragma once

#include <cmath>
#include <cstdint>

namespace toggtux::vhal {

constexpr std::uint32_t kVehicleSpeedProperty = 0x11600207;
constexpr float kMinimumSpeedMps = 0.0f;
constexpr float kMaximumSpeedMps = 83.333333f;
constexpr float kMpsToKmh = 3.6f;

inline bool isValidVehicleSpeed(float speedMps) {
    return std::isfinite(speedMps) &&
        speedMps >= kMinimumSpeedMps &&
        speedMps <= kMaximumSpeedMps;
}

inline float vehicleSpeedToKmh(float speedMps) {
    return speedMps * kMpsToKmh;
}

}  // namespace toggtux::vhal
