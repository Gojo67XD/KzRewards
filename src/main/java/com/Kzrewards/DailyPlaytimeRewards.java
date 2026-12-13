
package com.kzrewards;

import com.kzdaily.KzDailyAPI;
import com.kzdaily.KzDailyPlugin;
import com.kzrewards.model.PlayerData;
import com.kzrewards.model.RewardsData;
import com.kzrewards.rewards.RewardService;
import com.kzrewards.rewards.StreakProcessor;
import com.kzrewards.storage.RewardsStorage;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;

public final class DailyPlaytimeRewards {

    private final JavaPlugin plugin;
    private final RewardsStorage storage;
    private final RewardsData rewardsData;
    private final RewardService rewardService;

    private final Map<UUID, PlayerData> players;
    private final Set<LocalDate> onlineDates;

    private StreakProcessor streakProcessor;
    private KzDailyAPI dailyAPI;
    private ZoneId zone;
    private ScheduledTask processingTask;
    private boolean dataLoaded;

    private int rewardStreak = 30;
    private boolean enabled;

    public DailyPlaytimeRewards(JavaPlugin plugin) {
        this.plugin = plugin;
        this.storage = new RewardsStorage(plugin);
        this.rewardsData = new RewardsData();

        this.players = rewardsData.getPlayers();
        this.onlineDates = rewardsData.getOnlineDates();

        this.rewardService = new RewardService(
                plugin,
                storage,
                rewardsData
        );
    }

    public void start() {
        if (!loadData()) {
    plugin.getLogger().severe(
            "Streak data could not be loaded. "
                    + "KzRewards will not start to protect saved progress."
    );
    return;
}

dataLoaded = true;

        Plugin dependency = plugin.getServer()
                .getPluginManager()
                .getPlugin("KzDaily");

        if (!(dependency instanceof KzDailyPlugin dailyPlugin)
                || dailyPlugin.getApi() == null) {
            plugin.getLogger().severe(
                    "KzDaily API is unavailable. Streaks are disabled."
            );
            return;
        }

        dailyAPI = dailyPlugin.getApi();
        zone = dailyAPI.getTimezone();

        if (zone == null) {
            plugin.getLogger().severe(
                    "KzDaily returned no timezone. Streaks are disabled."
            );
            return;
        }

        rewardStreak = Math.max(
                1,
                plugin.getConfig().getInt(
                        "login-streak.reward-streak-days",
                        30
                )
        );

        streakProcessor = new StreakProcessor(
        plugin,
        dailyAPI,
        rewardsData,
        storage,
        rewardService,
        rewardStreak
);

        LocalDate today = LocalDate.now(zone);

        if (rewardsData.getTrackingStartDate() == null) {
            rewardsData.setTrackingStartDate(today);
        }

        // Record that the server has been online today.
        onlineDates.add(today);

        // Do not start processing if the initial state cannot be saved.
        if (!saveData()) {
            plugin.getLogger().severe(
                    "Could not save initial streak data. "
                            + "Streak processing is disabled."
            );
            return;
        }

        enabled = true;

        processingTask = plugin.getServer()
                .getGlobalRegionScheduler()
                .runAtFixedRate(
                        plugin,
                        task -> {
                            if (!enabled) {
                                return;
                            }

                            try {
    LocalDate currentDate = LocalDate.now(zone);
    onlineDates.add(currentDate);

    processCompletedDates();

    if (!saveData()) {
        plugin.getLogger().severe(
                "Could not save streak data during scheduled processing."
        );
    }
} catch (RuntimeException exception) {
    plugin.getLogger().severe(
            "Streak processing failed. The global checkpoint "
                    + "must not advance for an incomplete date."
    );

    plugin.getLogger().log(
            java.util.logging.Level.SEVERE,
            "Streak processing exception",
            exception
    );
}
                        },
                        1200L,
                        1200L
                );

        plugin.getLogger().info(
                "Login streaks enabled. Daily requirement: "
                        + dailyAPI.getRequiredDailySeconds()
                        + " seconds; reward streak: "
                        + rewardStreak + " days."
        );
    }

    public void shutdown() {
        enabled = false;

        if (processingTask != null) {
            processingTask.cancel();
            processingTask = null;
        }

        if (zone != null) {
            onlineDates.add(LocalDate.now(zone));
        }

        saveData();
    }

    public int getCurrentStreak(UUID uuid) {
        PlayerData player = players.get(uuid);
        return player == null ? 0 : player.getCurrentStreak();
    }

    public int getLongestStreak(UUID uuid) {
        PlayerData player = players.get(uuid);
        return player == null ? 0 : player.getLongestStreak();
    }

    public int getStreakSeasonalKeys(UUID uuid) {
    PlayerData player = players.get(uuid);
    return player == null ? 0 : player.getStreakSeasonalKeys();
}

public int getReferralSeasonalKeys(UUID uuid) {
    PlayerData player = players.get(uuid);
    return player == null ? 0 : player.getReferralSeasonalKeys();
}

    public LocalDate getLastQualifiedDate(UUID uuid) {
        PlayerData player = players.get(uuid);
        return player == null ? null : player.getLastQualifiedDate();
    }

    public int getRewardTarget() {
        return rewardStreak;
    }

    public String getPlayerName(UUID uuid) {
        PlayerData player = players.get(uuid);

        if (player != null && !player.getName().isBlank()) {
            return player.getName();
        }

        String apiName = dailyAPI == null
                ? null
                : dailyAPI.getLastKnownName(uuid);

        return apiName == null ? "Unknown" : apiName;
    }

    private void processCompletedDates() {
        if (!enabled || dailyAPI == null || zone == null) {
            return;
        }

        LocalDate yesterday = LocalDate.now(zone).minusDays(1);

        if (rewardsData.getLastProcessedDate() == null) {
            LocalDate trackingStart = rewardsData.getTrackingStartDate();

            if (trackingStart == null) {
                plugin.getLogger().severe(
                        "Tracking start date is missing. "
                                + "Cannot process completed dates."
                );
                return;
            }

            rewardsData.setLastProcessedDate(
                    trackingStart.minusDays(1)
            );

            if (!saveData()) {
                plugin.getLogger().severe(
                        "Could not save the initial processing checkpoint."
                );
                return;
            }
        }

        LocalDate lastProcessed =
                rewardsData.getLastProcessedDate();

        for (LocalDate date = lastProcessed.plusDays(1);
             !date.isAfter(yesterday);
             date = date.plusDays(1)) {

            if (!onlineDates.contains(date)) {
                // The server was fully offline on this date.
                rewardsData.setLastProcessedDate(date);

                if (!saveData()) {
                    rewardsData.setLastProcessedDate(
                            date.minusDays(1)
                    );

                    plugin.getLogger().severe(
                            "Could not save the checkpoint for offline date "
                                    + date + ". Processing paused."
                    );
                    return;
                }

                plugin.getLogger().info(
                        "Preserving streaks for fully offline date " + date
                );
                continue;
            }

            /*
             * StreakProcessor currently mutates player data in memory.
             * The date checkpoint is committed only if the resulting state
             * can be saved. A later step will make this transaction safer
             * by rolling back player changes if saving fails.
             */
            try {
    processDateForPlayers(date);
} catch (RuntimeException exception) {
    plugin.getLogger().log(
            java.util.logging.Level.SEVERE,
            "Could not finish processing " + date
                    + ". The global checkpoint was not advanced.",
            exception
    );
    return;
}

LocalDate previousCheckpoint =
        rewardsData.getLastProcessedDate();

rewardsData.setLastProcessedDate(date);

if (!saveData()) {
    rewardsData.setLastProcessedDate(previousCheckpoint);

    plugin.getLogger().severe(
            "Could not save the checkpoint for " + date
                    + ". Processing paused."
    );
    return;
}
        }
    }

    private void processDateForPlayers(LocalDate date) {
        if (streakProcessor != null) {
            streakProcessor.processDate(date);
        }
    }

    private boolean loadData() {
    RewardsStorage.LoadResult result = storage.load();

    if (!result.isSuccessful()) {
        return false;
    }

    RewardsData loaded = result.getRewardsData();

    players.clear();
    players.putAll(loaded.getPlayers());

    onlineDates.clear();
    onlineDates.addAll(loaded.getOnlineDates());

    rewardsData.setTrackingStartDate(
            loaded.getTrackingStartDate()
    );
    rewardsData.setLastProcessedDate(
            loaded.getLastProcessedDate()
    );

    return true;
}

    private boolean saveData() {
        return storage.save(rewardsData);
    }

    public boolean isDataLoaded() {
    return dataLoaded;
}

    public RewardsData getRewardsData() {
    return rewardsData;
}

public RewardsStorage getStorage() {
    return storage;
}

    public int getCurrentStreakIncludingToday(UUID uuid) {
        PlayerData player = players.get(uuid);

        int streak = player == null
                ? 0
                : player.getCurrentStreak();

        if (dailyAPI == null
                || zone == null
                || rewardsData.getTrackingStartDate() == null) {
            return streak;
        }

        LocalDate today = LocalDate.now(zone);

        LocalDate playerLastProcessedDate =
                player == null
                        ? null
                        : player.getLastProcessedDate();

        boolean todayAlreadyProcessed =
                playerLastProcessedDate != null
                        && !today.isAfter(playerLastProcessedDate);

        if (!todayAlreadyProcessed
                && !today.isBefore(
                        rewardsData.getTrackingStartDate()
                )
                && dailyAPI.getEligibleSeconds(uuid, today)
                        >= dailyAPI.getRequiredDailySeconds()) {
            streak++;
        }

        return streak;
    }

    public List<PendingClaim> getPendingClaims() {
    List<PendingClaim> pendingClaims = new ArrayList<>();

    for (Map.Entry<UUID, PlayerData> entry : players.entrySet()) {
        PlayerData player = entry.getValue();

        if (player.getPendingRewardId() != null) {
            pendingClaims.add(new PendingClaim(
                    entry.getKey(),
                    getPlayerName(entry.getKey()),
                    player.getPendingRewardId(),
                    player.isRewardAttempted()
            ));
        }
    }

    return List.copyOf(pendingClaims);
}

public static final class PendingClaim {
    private final UUID uuid;
    private final String playerName;
    private final String rewardId;
    private final boolean attempted;

    public PendingClaim(
            UUID uuid,
            String playerName,
            String rewardId,
            boolean attempted
    ) {
        this.uuid = uuid;
        this.playerName = playerName;
        this.rewardId = rewardId;
        this.attempted = attempted;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getPlayerName() {
        return playerName;
    }

    public String getRewardId() {
        return rewardId;
    }

    public boolean wasAttempted() {
        return attempted;
    }
}
}
