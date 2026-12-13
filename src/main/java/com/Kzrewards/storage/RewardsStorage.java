
package com.kzrewards.storage;

import com.kzrewards.model.PlayerData;
import com.kzrewards.model.RewardsData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import java.util.logging.Level;

public final class RewardsStorage {

    private final JavaPlugin plugin;
    private final File dataFile;

    public RewardsStorage(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(
                plugin.getDataFolder(),
                "streak-data.yml"
        );
    }

    public LoadResult load() {
        if (!plugin.getDataFolder().exists()
                && !plugin.getDataFolder().mkdirs()) {
            return loadFailure(
                    "Could not create the KzRewards data folder.",
                    null
            );
        }

        YamlConfiguration data = new YamlConfiguration();

        if (dataFile.exists()) {
            try {
                String contents = Files.readString(
                        dataFile.toPath(),
                        StandardCharsets.UTF_8
                );

                data.loadFromString(contents);
            } catch (IOException | InvalidConfigurationException exception) {
                return loadFailure(
                        "Could not read streak-data.yml. "
                                + "The existing file was not replaced.",
                        exception
                );
            }
        }

        RewardsData rewardsData = new RewardsData();

        if (hasInvalidDate(data, "tracking-start-date")
                || hasInvalidDate(data, "last-processed-date")) {
            return loadFailure(
                    "streak-data.yml contains an invalid tracking date.",
                    null
            );
        }

        rewardsData.setTrackingStartDate(
                parseDate(data.getString("tracking-start-date"))
        );

        rewardsData.setLastProcessedDate(
                parseDate(data.getString("last-processed-date"))
        );

        ConfigurationSection dates =
                data.getConfigurationSection("online-dates");

        if (dates != null) {
            for (String dateText : dates.getKeys(false)) {
                LocalDate date = parseDate(dateText);

                if (date == null) {
                    return loadFailure(
                            "Invalid date under online-dates: " + dateText,
                            null
                    );
                }

                if (dates.getBoolean(dateText)) {
                    rewardsData.getOnlineDates().add(date);
                }
            }
        }

        ConfigurationSection playersSection =
                data.getConfigurationSection("players");

        if (playersSection != null) {
            for (String uuidText : playersSection.getKeys(false)) {
                UUID uuid;

                try {
                    uuid = UUID.fromString(uuidText);
                } catch (IllegalArgumentException exception) {
                    return loadFailure(
                            "Invalid player UUID in streak-data.yml: "
                                    + uuidText,
                            exception
                    );
                }

                ConfigurationSection playerSection =
                        playersSection.getConfigurationSection(uuidText);

                if (playerSection == null) {
                    return loadFailure(
                            "Player entry is not a section: " + uuidText,
                            null
                    );
                }

                if (hasInvalidDate(
                        playerSection,
                        "last-processed-date"
                ) || hasInvalidDate(
                        playerSection,
                        "last-qualified-date"
                )) {
                    return loadFailure(
                            "Invalid saved date for player " + uuidText,
                            null
                    );
                }

                PlayerData player = new PlayerData();

                player.setName(playerSection.getString("name", ""));

                player.setCurrentStreak(
                        playerSection.getInt("current-streak", 0)
                );

                player.setLongestStreak(
                        Math.max(
                                player.getCurrentStreak(),
                                playerSection.getInt("longest-streak", 0)
                        )
                );

                player.setLastProcessedDate(
                        parseDate(
                                playerSection.getString("last-processed-date")
                        )
                );

                player.setLastQualifiedDate(
                        parseDate(
                                playerSection.getString("last-qualified-date")
                        )
                );

                player.setPendingRewardId(
                        playerSection.getString("pending-reward-id")
                );

                player.setRewardAttempted(
                        playerSection.getBoolean("reward-attempted", false)
                );

                player.setReferralMilestoneClaimed(
        playerSection.getBoolean("referral-milestone-claimed", false)
);
                player.setStreakSeasonalKeys(
    playerSection.getInt("streak-seasonal-keys", 0)
);

player.setReferralSeasonalKeys(
    playerSection.getInt("referral-seasonal-keys", 0)
);

                rewardsData.getPlayers().put(uuid, player);
            }
        }

        return LoadResult.success(rewardsData);
    }

    public boolean save(RewardsData rewardsData) {
        if (!plugin.getDataFolder().exists()
                && !plugin.getDataFolder().mkdirs()) {
            plugin.getLogger().severe(
                    "Could not create the KzRewards data folder."
            );
            return false;
        }

        YamlConfiguration data = new YamlConfiguration();

        // Preserve existing unrelated YAML keys.
        if (dataFile.exists()) {
            try {
                data.loadFromString(
                        Files.readString(
                                dataFile.toPath(),
                                StandardCharsets.UTF_8
                        )
                );
            } catch (IOException | InvalidConfigurationException exception) {
                plugin.getLogger().log(
                        Level.SEVERE,
                        "Refusing to overwrite unreadable streak-data.yml.",
                        exception
                );
                return false;
            }
        }

        data.set(
                "tracking-start-date",
                dateString(rewardsData.getTrackingStartDate())
        );

        data.set(
                "last-processed-date",
                dateString(rewardsData.getLastProcessedDate())
        );

        // Replace the plugin-owned online-date section.
        data.set("online-dates", null);

        for (LocalDate date : rewardsData.getOnlineDates()) {
            data.set("online-dates." + date, true);
        }

        /*
         * Update the player records currently in memory.
         * Existing unrelated YAML keys are preserved.
         */
        for (var entry : rewardsData.getPlayers().entrySet()) {
            String path = "players." + entry.getKey();
            PlayerData player = entry.getValue();

            data.set(path + ".name", player.getName());

            data.set(
                    path + ".current-streak",
                    player.getCurrentStreak()
            );

            data.set(
                    path + ".longest-streak",
                    player.getLongestStreak()
            );

            data.set(
                    path + ".last-processed-date",
                    dateString(player.getLastProcessedDate())
            );

            data.set(
                    path + ".last-qualified-date",
                    dateString(player.getLastQualifiedDate())
            );

            data.set(
                    path + ".pending-reward-id",
                    player.getPendingRewardId()
            );

            data.set(
                    path + ".reward-attempted",
                    player.isRewardAttempted()
            );

            data.set(
        path + ".referral-milestone-claimed",
        player.isReferralMilestoneClaimed()
);

data.set(path + ".streak-seasonal-keys", player.getStreakSeasonalKeys());
data.set(path + ".referral-seasonal-keys", player.getReferralSeasonalKeys());
        }

        File temporaryFile = new File(
                plugin.getDataFolder(),
                "streak-data.yml.tmp"
        );

        boolean temporaryFileWritten = false;

        try {
            data.save(temporaryFile);
            temporaryFileWritten = true;

            try {
                Files.move(
                        temporaryFile.toPath(),
                        dataFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE
                );
            } catch (AtomicMoveNotSupportedException exception) {
                plugin.getLogger().warning(
                        "Atomic file replacement is not supported. "
                                + "Using a non-atomic replacement for "
                                + "streak-data.yml."
                );

                Files.move(
                        temporaryFile.toPath(),
                        dataFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING
                );
            }

            return true;
        } catch (IOException exception) {
            plugin.getLogger().log(
                    Level.SEVERE,
                    "Could not safely save streak data. "
                            + (temporaryFileWritten
                            ? "The temporary file is being retained "
                                    + "if it still exists, for recovery."
                            : "The temporary file may be incomplete."),
                    exception
            );

            /*
             * If writing failed, the temporary file may be incomplete.
             * If writing completed but replacement failed, retain it
             * for possible recovery.
             */
            if (!temporaryFileWritten) {
                try {
                    Files.deleteIfExists(temporaryFile.toPath());
                } catch (IOException cleanupException) {
                    plugin.getLogger().log(
                            Level.WARNING,
                            "Could not remove incomplete temporary data.",
                            cleanupException
                    );
                }
            }

            return false;
        }
    }

    private LoadResult loadFailure(
            String message,
            Exception exception
    ) {
        if (exception == null) {
            plugin.getLogger().severe(message);
        } else {
            plugin.getLogger().log(Level.SEVERE, message, exception);
        }

        return LoadResult.failure();
    }

    private boolean hasInvalidDate(
            ConfigurationSection section,
            String key
    ) {
        String value = section.getString(key);

        return value != null
                && !value.isBlank()
                && parseDate(value) == null;
    }

    private String dateString(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }

    public static final class LoadResult {

        private final boolean successful;
        private final RewardsData rewardsData;

        private LoadResult(
                boolean successful,
                RewardsData rewardsData
        ) {
            this.successful = successful;
            this.rewardsData = rewardsData;
        }

        public static LoadResult success(RewardsData rewardsData) {
            return new LoadResult(true, rewardsData);
        }

        public static LoadResult failure() {
            return new LoadResult(false, null);
        }

        public boolean isSuccessful() {
            return successful;
        }

        public RewardsData getRewardsData() {
            return rewardsData;
        }
    }
}
