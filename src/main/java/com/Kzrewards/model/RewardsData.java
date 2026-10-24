
package com.kzrewards.model;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class RewardsData {

    private final Map<UUID, PlayerData> players = new HashMap<>();
    private final Set<LocalDate> onlineDates = new HashSet<>();

    private LocalDate trackingStartDate;
    private LocalDate lastProcessedDate;

    public Map<UUID, PlayerData> getPlayers() {
        return players;
    }

    public Set<LocalDate> getOnlineDates() {
        return onlineDates;
    }

    public LocalDate getTrackingStartDate() {
        return trackingStartDate;
    }

    public void setTrackingStartDate(LocalDate trackingStartDate) {
        this.trackingStartDate = trackingStartDate;
    }

    public LocalDate getLastProcessedDate() {
        return lastProcessedDate;
    }

    public void setLastProcessedDate(LocalDate lastProcessedDate) {
        this.lastProcessedDate = lastProcessedDate;
    }
}
