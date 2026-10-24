
package com.kzrewards;

import com.kzrewards.model.PlayerData;
import com.kzrewards.model.RewardsData;
import com.kzrewards.storage.RewardsStorage;
import dev.vouch.event.ReferralSuccessEvent;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.UUID;
import java.util.logging.Level;

public final class ReferralMilestoneListener implements Listener {

    private final JavaPlugin plugin;
    private final RewardsData rewardsData;
    private final RewardsStorage storage;

    public ReferralMilestoneListener(
            JavaPlugin plugin,
            RewardsData rewardsData,
            RewardsStorage storage
    ) {
        this.plugin = plugin;
        this.rewardsData = rewardsData;
        this.storage = storage;
    }

    @EventHandler
    public void onReferralSuccess(ReferralSuccessEvent event) {
        int requiredReferrals = Math.max(
                1,
                plugin.getConfig().getInt(
                        "referrals.required-qualified-referrals",
                        10
                )
        );

        if (event.getTotalReferrals() < requiredReferrals) {
            return;
        }

        UUID inviterUuid = event.getInviterUuid();

        PlayerData player = rewardsData.getPlayers()
                .computeIfAbsent(inviterUuid, uuid -> new PlayerData());

        synchronized (player) {
            if (player.isReferralMilestoneClaimed()) {
                return;
            }

            String playerName = plugin.getServer()
                    .getOfflinePlayer(inviterUuid)
                    .getName();

            if (playerName == null || playerName.isBlank()) {
                playerName = player.getName();
            }

            if (playerName == null || playerName.isBlank()) {
                playerName = inviterUuid.toString();
            }

            player.setName(playerName);
            player.setReferralMilestoneClaimed(true);

            if (!storage.save(rewardsData)) {
                player.setReferralMilestoneClaimed(false);

                plugin.getLogger().severe(
                        "Could not save the referral milestone claim for "
                                + playerName
                                + ". The reward was not dispatched."
                );
                return;
            }

            String rewardCommand = plugin.getConfig().getString(
                    "referrals.reward-command",
                    "pcrates giveKey seasonal {player} 1"
            );

            if (rewardCommand == null || rewardCommand.isBlank()) {
                plugin.getLogger().severe(
                        "The referral reward command is empty. The milestone "
                                + "for " + playerName
                                + " is marked claimed and requires manual review."
                );
                return;
            }

            rewardCommand = rewardCommand.replace(
                    "{player}",
                    playerName
            );

            try {
                ConsoleCommandSender console =
                        plugin.getServer().getConsoleSender();

                boolean dispatched = plugin.getServer().dispatchCommand(
                        console,
                        rewardCommand
                );

                if (!dispatched) {
                    plugin.getLogger().severe(
                            "The referral reward command returned false for "
                                    + playerName
                                    + ". The claim is retained to prevent "
                                    + "duplicate rewards; review it manually."
                    );
                    return;
                }

                plugin.getLogger().info(
                        "Referral milestone reward command accepted for "
                                + playerName + " at "
                                + event.getTotalReferrals()
                                + " qualified referrals."
                );
            } catch (RuntimeException exception) {
                plugin.getLogger().log(
                        Level.SEVERE,
                        "Referral reward dispatch failed for "
                                + playerName
                                + ". The claim is retained to prevent "
                                + "duplicate rewards.",
                        exception
                );
            }
        }
    }
}
