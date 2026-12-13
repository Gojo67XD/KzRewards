
package com.kzrewards.placeholder;

import com.kzrewards.DailyPlaytimeRewards;
import com.kzrewards.KzRewardsPlugin;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.UUID;

public class KzRewardsExpansion extends PlaceholderExpansion {

    private final KzRewardsPlugin plugin;
    private final DailyPlaytimeRewards rewards;

    public KzRewardsExpansion(KzRewardsPlugin plugin, DailyPlaytimeRewards rewards) {
        this.plugin = plugin;
        this.rewards = rewards;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "kzrewards";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Kz1eu";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
public String onRequest(OfflinePlayer player, @NotNull String params) {
    if (player == null) {
        return "";
    }

    UUID uuid = player.getUniqueId();

    return switch (params.toLowerCase(Locale.ROOT)) {
        case "streak" ->
                String.valueOf(rewards.getCurrentStreakIncludingToday(uuid));

        case "longest_streak" ->
                String.valueOf(rewards.getLongestStreak(uuid));

        case "streak_keys" ->
                String.valueOf(rewards.getStreakSeasonalKeys(uuid));

        case "referral_keys" ->
                String.valueOf(rewards.getReferralSeasonalKeys(uuid));

        default -> null;
    };
}
}
