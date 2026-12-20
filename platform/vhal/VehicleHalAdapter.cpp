#include "VehicleHalAdapter.h"

#include "VehiclePropertyMap.h"

namespace toggtux::vhal {

VehicleHalAdapter::VehicleHalAdapter(VehiclePropertyProvider& provider)
    : provider(provider) {}

VehicleHalEvent VehicleHalAdapter::readVehicleSpeed() const {
    const VehiclePropertySnapshot snapshot = provider.getVehicleSpeed();
    if (!isValidVehicleSpeed(snapshot.speedMps)) {
        return VehicleHalEvent{snapshot.propertyId, VehicleHalStatus::Unavailable, 0.0f};
    }
    return VehicleHalEvent{snapshot.propertyId, VehicleHalStatus::Available, snapshot.speedMps};
}

void VehicleHalAdapter::publishTo(VehiclePropertyProvider::Listener listener) {
    provider.subscribe(std::move(listener));
}

}  // namespace toggtux::vhal
