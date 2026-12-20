#pragma once

#include <cstdint>

#include "VehiclePropertyProvider.h"

namespace toggtux::vhal {

enum class VehicleHalStatus : std::uint8_t {
    Available,
    Unavailable,
};

struct VehicleHalEvent {
    std::uint32_t propertyId;
    VehicleHalStatus status;
    float value;
};

class VehicleHalAdapter {
public:
    VehicleHalAdapter(VehiclePropertyProvider& provider);

    VehicleHalEvent readVehicleSpeed() const;
    void publishTo(VehiclePropertyProvider::Listener listener);

private:
    VehiclePropertyProvider& provider;
};

}  // namespace toggtux::vhal
