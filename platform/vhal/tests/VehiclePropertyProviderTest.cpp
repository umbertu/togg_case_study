#include "VehicleHalAdapter.h"
#include "VehiclePropertyMap.h"
#include "VehiclePropertyProvider.h"

#include <gtest/gtest.h>

#include <atomic>
#include <limits>
#include <thread>
#include <vector>

namespace toggtux::vhal {

TEST(VehiclePropertyProviderUnit, InitialSnapshotUsesStandardPropertyAndMetersPerSecond) {
    VehiclePropertyProvider provider;
    const auto snapshot = provider.getVehicleSpeed();
    EXPECT_EQ(snapshot.propertyId, kVehicleSpeedProperty);
    EXPECT_FLOAT_EQ(snapshot.speedMps, 0.0f);
    EXPECT_FLOAT_EQ(vehicleSpeedToKmh(10.0f), 36.0f);
}

TEST(VehiclePropertyProviderUnit, AcceptsInclusiveSpeedBoundariesAndNotifies) {
    VehiclePropertyProvider provider;
    std::vector<VehiclePropertySnapshot> updates;
    provider.subscribe([&updates](const auto& snapshot) { updates.push_back(snapshot); });
    EXPECT_TRUE(provider.setVehicleSpeed(0.0f));
    EXPECT_TRUE(provider.setVehicleSpeed(kMaximumSpeedMps));
    ASSERT_EQ(updates.size(), 2u);
    EXPECT_EQ(updates.back().propertyId, kVehicleSpeedProperty);
    EXPECT_FLOAT_EQ(updates.back().speedMps, kMaximumSpeedMps);
    EXPECT_FLOAT_EQ(provider.getVehicleSpeed().speedMps, kMaximumSpeedMps);
}

TEST(VehiclePropertyProviderUnit, RejectsInvalidValuesWithoutMutationOrNotification) {
    VehiclePropertyProvider provider;
    ASSERT_TRUE(provider.setVehicleSpeed(10.0f));
    int notificationCount = 0;
    provider.subscribe([&notificationCount](const auto&) { ++notificationCount; });
    const float invalidValues[] = {
        -1.0f, kMaximumSpeedMps + 1.0f,
        std::numeric_limits<float>::quiet_NaN(), std::numeric_limits<float>::infinity(),
    };
    for (const float invalid : invalidValues) {
        EXPECT_FALSE(provider.setVehicleSpeed(invalid));
        EXPECT_FLOAT_EQ(provider.getVehicleSpeed().speedMps, 10.0f);
    }
    EXPECT_EQ(notificationCount, 0);
}

TEST(VehiclePropertyProviderUnit, CallbackCanReadSnapshotWithoutHoldingProviderLock) {
    VehiclePropertyProvider provider;
    int notificationCount = 0;
    provider.subscribe([&](const auto& update) {
        EXPECT_FLOAT_EQ(provider.getVehicleSpeed().speedMps, update.speedMps);
        ++notificationCount;
    });
    provider.subscribe([&](const auto&) { ++notificationCount; });
    ASSERT_TRUE(provider.setVehicleSpeed(25.0f));
    EXPECT_EQ(notificationCount, 2);
}

TEST(VehiclePropertyProviderUnit, AdapterReadsAndPublishesTheSameProviderState) {
    VehiclePropertyProvider provider;
    VehicleHalAdapter adapter(provider);
    float notifiedSpeed = -1.0f;
    adapter.publishTo([&](const auto& update) { notifiedSpeed = update.speedMps; });
    ASSERT_TRUE(provider.setVehicleSpeed(12.5f));
    const auto event = adapter.readVehicleSpeed();
    EXPECT_EQ(event.propertyId, kVehicleSpeedProperty);
    EXPECT_EQ(event.status, VehicleHalStatus::Available);
    EXPECT_FLOAT_EQ(event.value, 12.5f);
    EXPECT_FLOAT_EQ(notifiedSpeed, event.value);
}

TEST(VehiclePropertyProviderUnit, ConcurrentAcceptedWritesDeliverEveryNotification) {
    VehiclePropertyProvider provider;
    std::atomic<int> notificationCount{0};
    provider.subscribe([&](const auto& update) {
        EXPECT_TRUE(isValidVehicleSpeed(update.speedMps));
        ++notificationCount;
    });
    std::vector<std::thread> writers;
    for (int writerIndex = 0; writerIndex < 4; ++writerIndex) {
        writers.emplace_back([&, writerIndex]() {
            for (int updateIndex = 0; updateIndex < 100; ++updateIndex) {
                EXPECT_TRUE(provider.setVehicleSpeed(static_cast<float>(writerIndex * 10)));
            }
        });
    }
    for (auto& writer : writers) {
        writer.join();
    }
    EXPECT_EQ(notificationCount.load(), 400);
    EXPECT_TRUE(isValidVehicleSpeed(provider.getVehicleSpeed().speedMps));
}

}  // namespace toggtux::vhal