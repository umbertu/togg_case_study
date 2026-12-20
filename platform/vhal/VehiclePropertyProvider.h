#pragma once

#include <cstdint>
#include <functional>
#include <mutex>
#include <utility>
#include <vector>

#include "VehiclePropertyMap.h"

namespace toggtux::vhal {

struct VehiclePropertySnapshot {
    std::uint32_t propertyId;
    float speedMps;
};

class VehiclePropertyProvider {
public:
    using Listener = std::function<void(const VehiclePropertySnapshot&)>;

    VehiclePropertyProvider();

    bool setVehicleSpeed(float speedMps);
    VehiclePropertySnapshot getVehicleSpeed() const;
    void subscribe(Listener listener);

private:
    mutable std::mutex mutex_;
    float speedMps_;
    std::vector<Listener> listeners_;
};

}  // namespace toggtux::vhal
