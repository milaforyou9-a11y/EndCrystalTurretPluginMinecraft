package com.tinytakeover.turret;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class EndCrystalTurretPlugin extends JavaPlugin {

    public NamespacedKey ownerKey;
    public NamespacedKey hpKey;
    public NamespacedKey hologramKey;
    public NamespacedKey meltdownKey;
    public NamespacedKey lastDamageTimeKey;
    public NamespacedKey enabledKey;
    public NamespacedKey trustedKey;

    // Menyimpan sesi chat saat owner berinteraksi dengan Crystal
    public Map<UUID, ChatSession> activeChatSessions = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();

        // Inisialisasi Keys
        ownerKey = new NamespacedKey(this, "turret_owner");
        hpKey = new NamespacedKey(this, "turret_hp");
        hologramKey = new NamespacedKey(this, "turret_hologram");
        meltdownKey = new NamespacedKey(this, "turret_meltdown");
        lastDamageTimeKey = new NamespacedKey(this, "turret_last_damage");
        enabledKey = new NamespacedKey(this, "turret_enabled");
        trustedKey = new NamespacedKey(this, "turret_trusted");

        getServer().getPluginManager().registerEvents(new TurretListener(this), this);
        new TurretManager(this).runTaskTimer(this, 1L, 1L); // Run every tick

        if (getCommand("crystalturret") != null) {
            getCommand("crystalturret").setExecutor(new TurretCommand(this));
        }

        getLogger().info("EndCrystalTurret loaded successfully with advanced features!");
    }

    public static class ChatSession {
        public UUID crystalId;
        public State state;

        public ChatSession(UUID crystalId, State state) {
            this.crystalId = crystalId;
            this.state = state;
        }

        public enum State {
            MAIN_MENU, TOGGLE_MENU, TRUST_MENU, TRUST_ADD, TRUST_REMOVE
        }
    }
}
