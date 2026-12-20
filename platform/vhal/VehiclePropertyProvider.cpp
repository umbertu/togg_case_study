#include "VehiclePropertyProvider.h"

namespace toggtux::vhal {

VehiclePropertyProvider::VehiclePropertyProvider() : speedMps_(0.0f) {}

bool VehiclePropertyProvider::setVehicleSpeed(float speedMps) {
    if (!isValidVehicleSpeed(speedMps)) {
        return false;
    }

    std::vector<Listener> listeners;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        speedMps_ = speedMps;
        listeners = listeners_;
    }

    VehiclePropertySnapshot snapshot{kVehicleSpeedProperty, speedMps};
    for (const auto& listener : listeners) {
        listener(snapshot);
    }
    return true;
}

VehiclePropertySnapshot VehiclePropertyProvider::getVehicleSpeed() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return VehiclePropertySnapshot{kVehicleSpeedProperty, speedMps_};
}

void VehiclePropertyProvider::subscribe(Listener listener) {
    std::lock_guard<std::mutex> lock(mutex_);
    listeners_.push_back(std::move(listener));
}

}  // namespace toggtux::vhal
