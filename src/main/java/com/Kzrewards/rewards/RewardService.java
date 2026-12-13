
package com.kzrewards.rewards;

import com.kzrewards.model.PlayerData;
import com.kzrewards.model.RewardsData;
import com.kzrewards.storage.RewardsStorage;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.LocalDate;
import java.util.UUID;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

public final class RewardService {

    private final JavaPlugin plugin;
    private final RewardsStorage storage;
    private final RewardsData rewardsData;

    public RewardService(
            JavaPlugin plugin,
            RewardsStorage storage,
            RewardsData rewardsData
    ) {
        this.plugin = plugin;
        this.storage = storage;
        this.rewardsData = rewardsData;
    }

    /**
     * Attempts to dispatch a reward for a qualified player.
     *
     * A claim is persisted before dispatch. If dispatch may have occurred,
     * the claim is not automatically retried.
     *
     * @return true if the command was accepted by the dispatcher;
     *         false if dispatch did not occur or needs manual review.
     */
    public boolean attemptReward(
            UUID uuid,
            PlayerData player,
            LocalDate date
    ) {
        // An existing attempted claim is ambiguous. Never retry it.
        if (player.getPendingRewardId() != null
                && player.isRewardAttempted()) {
            plugin.getLogger().severe(
                    "Reward claim " + player.getPendingRewardId()
                            + " for " + player.getName()
                            + " requires manual review. Not retrying."
            );
            return false;
        }

        if (player.getPendingRewardId() == null) {
            player.setPendingRewardId(uuid + ":" + date);
        }

        String rewardCommand = plugin.getConfig().getString(
                "rewards.seasonal-key.command",
                "pcrates giveKey seasonal {player} 1"
        );

        if (rewardCommand == null || rewardCommand.isBlank()) {
            plugin.getLogger().severe(
                    "Reward command is empty. No reward was dispatched for "
                            + player.getName() + "."
            );
            return false;
        }

        rewardCommand = rewardCommand.replace(
                "{player}",
                player.getName()
        );

        // Persist the attempted state before dispatching.
        player.setRewardAttempted(true);

        if (!storage.save(rewardsData)) {
            // The command has not been dispatched by this invocation.
            player.setRewardAttempted(false);

            plugin.getLogger().severe(
                    "Could not persist the reward attempt for "
                            + player.getName()
                            + ". The command was not dispatched."
            );
            return false;
        }

        boolean dispatched;

        try {
            ConsoleCommandSender console =
                    plugin.getServer().getConsoleSender();

            dispatched = plugin.getServer().dispatchCommand(
                    console,
                    rewardCommand
            );
        } catch (RuntimeException exception) {
            // Dispatch may have begun before the exception occurred.
            // Preserve the attempted claim to prevent a duplicate.
            plugin.getLogger().severe(
                    "An exception occurred while dispatching the reward for "
                            + player.getName()
                            + ". Claim " + player.getPendingRewardId()
                            + " requires manual review. Not retrying."
            );

            plugin.getLogger().severe(
                    "Reward dispatch exception: " + exception.getMessage()
            );

            return false;
        }

        if (!dispatched) {
            // Keep the attempted claim for manual review. Do not retry
            // automatically because the provider's result may be ambiguous.
            plugin.getLogger().severe(
                    "The reward command returned false for "
                            + player.getName()
                            + ". Claim " + player.getPendingRewardId()
                            + " requires manual review."
            );
            return false;
        }

         /*
         * The dispatcher accepted the command.
         * Record the seasonal key and reset the streak.
         */
        notifyStreakReward(uuid);
        player.setStreakSeasonalKeys(
                player.getStreakSeasonalKeys() + 1
        );

        player.setCurrentStreak(0);

        if (!storage.save(rewardsData)) {
            // Keep pendingRewardId and rewardAttempted=true in memory.
            // A later save must not erase the record of this uncertain claim.
            plugin.getLogger().severe(
                    "The reward command was accepted for "
                            + player.getName()
                            + ", but the updated streak could not be saved. "
                            + "The pending claim has been retained for review."
            );
            return true;
        }

        /*
         * The reset and attempted claim are now durable. Clear the claim
         * in a separate save. If that save fails, the previous persisted
         * file still contains the attempted claim.
         */
        String completedRewardId = player.getPendingRewardId();

        player.setPendingRewardId(null);
        player.setRewardAttempted(false);

        if (!storage.save(rewardsData)) {
            // Restore the manual-review record in memory as well.
            player.setPendingRewardId(completedRewardId);
            player.setRewardAttempted(true);

            plugin.getLogger().severe(
                    "The reward command was accepted for "
                            + player.getName()
                            + ", but clearing claim " + completedRewardId
                            + " could not be saved. The claim remains pending "
                            + "for manual review. It will not be retried."
            );
            return true;
        }

        plugin.getLogger().info(
                "The reward command was accepted for "
                        + player.getName() + " on " + date
                        + ". The streak reset was saved."
        );

        return true;
    }

    private void notifyStreakReward(UUID uuid) {

    if (!plugin.getConfig().getBoolean("notifications.streak-reward.enabled", true)) {
        return;
    }

    String message = plugin.getConfig().getString(
            "notifications.streak-reward.message",
            "&6&lStreak Reward! &7You've received &e1 Seasonal Key!"
    );

    if (message == null || message.isBlank()) {
        return;
    }

    Player player = plugin.getServer().getPlayer(uuid);

    if (player == null || !player.isOnline()) {
        return;
    }

    String formattedMessage = ChatColor.translateAlternateColorCodes('&', message);

    player.getScheduler().run(
            plugin,
            task -> player.sendMessage(formattedMessage),
            () -> {}
    );
}
}
