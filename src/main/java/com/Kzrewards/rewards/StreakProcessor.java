
package com.kzrewards.rewards;

import com.kzdaily.KzDailyAPI;
import com.kzrewards.model.PlayerData;
import com.kzrewards.model.RewardsData;
import com.kzrewards.storage.RewardsStorage;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.LocalDate;
import java.util.UUID;

public final class StreakProcessor {

    private final JavaPlugin plugin;
    private final KzDailyAPI dailyAPI;
    private final RewardsData rewardsData;
    private final RewardsStorage storage;
    private final RewardService rewardService;
    private final int rewardTarget;

    public StreakProcessor(
            JavaPlugin plugin,
            KzDailyAPI dailyAPI,
            RewardsData rewardsData,
            RewardsStorage storage,
            RewardService rewardService,
            int rewardTarget
    ) {
        this.plugin = plugin;
        this.dailyAPI = dailyAPI;
        this.rewardsData = rewardsData;
        this.storage = storage;
        this.rewardService = rewardService;
        this.rewardTarget = rewardTarget;
    }

    public void processDate(LocalDate date) {
        long requiredSeconds = dailyAPI.getRequiredDailySeconds();

        for (UUID uuid : dailyAPI.getTrackedPlayers()) {
            PlayerData player = rewardsData.getPlayers()
                    .computeIfAbsent(uuid, ignored -> new PlayerData());

            LocalDate lastProcessed = player.getLastProcessedDate();

            if (lastProcessed != null && !date.isAfter(lastProcessed)) {
                continue;
            }

            // Save the player's state before making daily changes.
            PlayerSnapshot previous = new PlayerSnapshot(player);

            String name = dailyAPI.getLastKnownName(uuid);

            if (name != null && !name.isBlank()) {
                player.setName(name);
            }

            long seconds = dailyAPI.getEligibleSeconds(uuid, date);
            boolean qualified = seconds >= requiredSeconds;

            if (qualified) {
                player.setCurrentStreak(player.getCurrentStreak() + 1);
                player.setLastQualifiedDate(date);

                if (player.getCurrentStreak() > player.getLongestStreak()) {
                    player.setLongestStreak(player.getCurrentStreak());
                }

                plugin.getLogger().info(
                        player.getName() + " qualified on " + date
                                + ". Streak: " + player.getCurrentStreak()
                );
            } else {
                if (player.getCurrentStreak() > 0) {
                    plugin.getLogger().info(
                            "Resetting " + player.getName()
                                    + "'s streak after missing " + date
                    );
                }

                player.setCurrentStreak(0);
            }

            /*
             * Persist the daily result before attempting a reward.
             * A restart can then see that this player has processed
             * this date before any reward command is dispatched.
             */
            player.setLastProcessedDate(date);

            if (!storage.save(rewardsData)) {
                // No reward attempt has happened yet, so restoring the
                // player's previous state is safe.
                previous.restore(player);

                plugin.getLogger().severe(
                        "Could not save streak data for " + player.getName()
                                + " on " + date
                                + ". The player's in-memory state was restored."
                );

                throw new IllegalStateException(
                        "Streak data save failed for " + uuid
                                + " on " + date
                );
            }

            /*
             * Only attempt the reward after the daily result is saved.
             * RewardService handles ambiguous dispatch outcomes and
             * must retain pending claims that require manual review.
             */
            if (qualified && player.getCurrentStreak() >= rewardTarget) {
                rewardService.attemptReward(uuid, player, date);
            }
        }
    }

    private static final class PlayerSnapshot {
        private final String name;
        private final int currentStreak;
        private final int longestStreak;
        private final LocalDate lastProcessedDate;
        private final LocalDate lastQualifiedDate;
        private final String pendingRewardId;
        private final boolean rewardAttempted;

        private PlayerSnapshot(PlayerData player) {
            this.name = player.getName();
            this.currentStreak = player.getCurrentStreak();
            this.longestStreak = player.getLongestStreak();
            this.lastProcessedDate = player.getLastProcessedDate();
            this.lastQualifiedDate = player.getLastQualifiedDate();
            this.pendingRewardId = player.getPendingRewardId();
            this.rewardAttempted = player.isRewardAttempted();
        }

        private void restore(PlayerData player) {
            player.setName(name);
            player.setCurrentStreak(currentStreak);
            player.setLongestStreak(longestStreak);
            player.setLastProcessedDate(lastProcessedDate);
            player.setLastQualifiedDate(lastQualifiedDate);
            player.setPendingRewardId(pendingRewardId);
            player.setRewardAttempted(rewardAttempted);
        }
    }
}
