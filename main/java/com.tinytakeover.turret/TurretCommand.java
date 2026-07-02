package com.tinytakeover.turret;

import org.bukkit.ChatColor;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;

public class TurretCommand implements CommandExecutor {

    private final EndCrystalTurretPlugin plugin;

    public TurretCommand(EndCrystalTurretPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(ChatColor.RED + "Usage: /crystalturret <reload|reset>");
            return true;
        }

        // --- COMMAND RELOAD ---
        if (args[0].equalsIgnoreCase("reload")) {
            if (sender.hasPermission("crystalturret.admin")) {
                plugin.reloadConfig();
                double newMaxHp = plugin.getConfig().getDouble("health.max-hp", 60.0);

                int updatedCount = 0;
                TurretListener listener = new TurretListener(plugin);
                for (World world : plugin.getServer().getWorlds()) {
                    for (Entity entity : world.getEntitiesByClass(EnderCrystal.class)) {
                        EnderCrystal crystal = (EnderCrystal) entity;
                        PersistentDataContainer pdc = crystal.getPersistentDataContainer();
                        if (pdc.has(plugin.hpKey, PersistentDataType.DOUBLE)) {
                            pdc.set(plugin.hpKey, PersistentDataType.DOUBLE, newMaxHp);
                            listener.updateHologram(crystal, newMaxHp);
                            updatedCount++;
                        }
                    }
                }

                sender.sendMessage(ChatColor.GREEN + "[EndCrystalTurret] Configuration reloaded!");
                sender.sendMessage(ChatColor.YELLOW + "Max HP synced to: " + ChatColor.WHITE + newMaxHp);
                sender.sendMessage(ChatColor.YELLOW + "Updated " + ChatColor.WHITE + updatedCount + ChatColor.YELLOW + " turrets.");
            } else {
                sender.sendMessage(ChatColor.RED + "You do not have permission.");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("reset")) {
            if (sender.hasPermission("crystalturret.admin")) {
                File configFile = new File(plugin.getDataFolder(), "config.yml");
                if (configFile.exists()) {
                    configFile.delete();
                }
                plugin.saveDefaultConfig();
                plugin.reloadConfig(); 

                sender.sendMessage(ChatColor.GREEN + "[EndCrystalTurret] Config.yml has been reset to default!");
                sender.sendMessage(ChatColor.YELLOW + "Use " + ChatColor.WHITE + "/crystalturret reload" + ChatColor.YELLOW + " to apply changes to existing turrets.");
            } else {
                sender.sendMessage(ChatColor.RED + "You do not have permission.");
            }
            return true;
        }

        sender.sendMessage(ChatColor.RED + "Usage: /crystalturret <reload|reset>");
        return true;
    }
}
