
package com.kzrewards.model;

import java.time.LocalDate;

public final class PlayerData {

    private String name = "";
    private int currentStreak;
    private int longestStreak;
    private LocalDate lastProcessedDate;
    private LocalDate lastQualifiedDate;
    private String pendingRewardId;
    private boolean rewardAttempted;
    private boolean referralMilestoneClaimed;

    public PlayerData() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name == null ? "" : name;
    }

    public int getCurrentStreak() {
        return currentStreak;
    }

    public void setCurrentStreak(int currentStreak) {
        this.currentStreak = Math.max(0, currentStreak);
    }

    public int getLongestStreak() {
        return longestStreak;
    }

    public void setLongestStreak(int longestStreak) {
        this.longestStreak = Math.max(0, longestStreak);
    }

    public LocalDate getLastProcessedDate() {
        return lastProcessedDate;
    }

    public void setLastProcessedDate(LocalDate lastProcessedDate) {
        this.lastProcessedDate = lastProcessedDate;
    }

    public LocalDate getLastQualifiedDate() {
        return lastQualifiedDate;
    }

    public void setLastQualifiedDate(LocalDate lastQualifiedDate) {
        this.lastQualifiedDate = lastQualifiedDate;
    }

    public String getPendingRewardId() {
        return pendingRewardId;
    }

    public void setPendingRewardId(String pendingRewardId) {
        this.pendingRewardId = pendingRewardId;
    }

    public boolean isRewardAttempted() {
        return rewardAttempted;
    }

    public void setRewardAttempted(boolean rewardAttempted) {
        this.rewardAttempted = rewardAttempted;
    }
    public boolean isReferralMilestoneClaimed() {
    return referralMilestoneClaimed;
}

public void setReferralMilestoneClaimed(boolean referralMilestoneClaimed) {
    this.referralMilestoneClaimed = referralMilestoneClaimed;
}
}
