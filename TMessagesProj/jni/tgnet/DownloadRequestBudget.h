#pragma once

#include <cstdint>
#include <map>
#include <utility>

// Rebuilt from running requests on each scheduling pass, so cancellation,
// retries and DC migration cannot leak reservations.
class DownloadRequestBudget {
public:
    // multiplier — Pengram speed boost (1/2/4): the Java-side window alone
    // cannot raise in-flight bytes past this native gate, so the boost has
    // to scale the budget itself. Clamped to [1, 4] like the settings promise.
    explicit DownloadRequestBudget(bool premium, uint32_t multiplier = 1)
            : limit((premium ? 16u : 2u) * 1024 * 1024 * clampMultiplier(multiplier)) {
    }

    void account(uint32_t dc, bool small, uint32_t bytes) {
        used[{dc, small}] += bytes;
    }

    bool acquire(uint32_t dc, bool small, uint32_t bytes) {
        if (bytes == 0) {
            return true; // Control requests must not wait behind file data.
        }
        auto &current = used[{dc, small}];
        if (bytes > limit || current > limit - bytes) {
            return false;
        }
        current += bytes;
        return true;
    }

private:
    static uint32_t clampMultiplier(uint32_t multiplier) {
        return multiplier < 1 ? 1 : (multiplier > 4 ? 4 : multiplier);
    }

    const uint32_t limit;
    std::map<std::pair<uint32_t, bool>, uint64_t> used;
};
