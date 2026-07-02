package com.tinytakeover.turret;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPlaceEvent;
import org.bukkit.event.entity.EntityRemoveEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public class TurretListener implements Listener {

    private final EndCrystalTurretPlugin plugin;

    public TurretListener(EndCrystalTurretPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onCrystalPlace(EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof EnderCrystal crystal)) return;
        Player player = event.getPlayer();
        if (player != null) {
            setupCrystal(crystal, player);
        }
    }

    public void setupCrystal(EnderCrystal crystal, Player player) {
        PersistentDataContainer pdc = crystal.getPersistentDataContainer();

        if (player != null) {
            pdc.set(plugin.ownerKey, PersistentDataType.STRING, player.getUniqueId().toString());
        }
        pdc.set(plugin.trustedKey, PersistentDataType.STRING, "");
        pdc.set(plugin.enabledKey, PersistentDataType.BYTE, (byte) 2);

        double maxHp = plugin.getConfig().getDouble("health.max-hp", 60.0);
        pdc.set(plugin.hpKey, PersistentDataType.DOUBLE, maxHp);
        pdc.set(plugin.meltdownKey, PersistentDataType.BYTE, (byte) 0);
        pdc.set(plugin.lastDamageTimeKey, PersistentDataType.LONG, System.currentTimeMillis());

        Location holoLoc = crystal.getLocation().add(0, 2.5, 0);
        TextDisplay hologram = (TextDisplay) crystal.getWorld().spawnEntity(holoLoc, EntityType.TEXT_DISPLAY);
        hologram.setText("");
        hologram.setBillboard(Display.Billboard.CENTER);
        pdc.set(plugin.hologramKey, PersistentDataType.STRING, hologram.getUniqueId().toString());

        int bootTime = plugin.getConfig().getInt("booting.boot-time", 5);
        startBootSequence(crystal, bootTime);
    }

    private void startBootSequence(EnderCrystal crystal, int seconds) {
        new BukkitRunnable() {
            int ticksLeft = seconds * 20;
            double angle = 0;

            @Override
            public void run() {
                if (crystal.isDead() || !crystal.isValid()) { this.cancel(); return; }

                if (ticksLeft <= 0) {
                    crystal.getPersistentDataContainer().set(plugin.enabledKey, PersistentDataType.BYTE, (byte) 1);

                    double currentHp = crystal.getPersistentDataContainer().getOrDefault(plugin.hpKey, PersistentDataType.DOUBLE, 60.0);
                    updateHologram(crystal, currentHp);

                    crystal.getWorld().spawnParticle(Particle.FLAME, crystal.getLocation().add(0, 1, 0), 100, 0.5, 0.5, 0.5, 0.1);

                    String ownerUuid = crystal.getPersistentDataContainer().get(plugin.ownerKey, PersistentDataType.STRING);
                    if (ownerUuid != null) {
                        Player p = Bukkit.getPlayer(UUID.fromString(ownerUuid));
                        if (p != null) p.sendMessage(ChatColor.GREEN + "[Turret] End Crystal is now fully active!");
                    }
                    this.cancel();
                    return;
                }

                Location center = crystal.getLocation().add(0, 1.2, 0);
                double r = 1.5;
                double speed = 0.2;

                if (ticksLeft <= 40) {
                    double scale = (double) ticksLeft / 40.0;
                    r *= scale;
                    speed = 0.8;
                }
                angle += speed;

                double sin = Math.sin(angle) * r;
                double cos = Math.cos(angle) * r;

                crystal.getWorld().spawnParticle(Particle.FIREWORK, center.clone().add(cos, 0, sin), 1, 0,0,0,0);
                crystal.getWorld().spawnParticle(Particle.FIREWORK, center.clone().add(cos, sin, 0), 1, 0,0,0,0);
                crystal.getWorld().spawnParticle(Particle.FIREWORK, center.clone().add(sin, 0, cos), 1, 0,0,0,0);
                crystal.getWorld().spawnParticle(Particle.FIREWORK, center.clone().add(0, sin, cos), 1, 0,0,0,0);

                ticksLeft--;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onProjectileHit(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof EnderCrystal crystal) {
            PersistentDataContainer pdc = crystal.getPersistentDataContainer();
            if (pdc.has(plugin.enabledKey, PersistentDataType.BYTE)) {
                if (pdc.get(plugin.enabledKey, PersistentDataType.BYTE) == (byte) 2) {
                    if (event.getDamager() instanceof Projectile proj) {
                        event.setCancelled(true);
                        if (proj.getShooter() instanceof LivingEntity shooter) {
                            Vector dir = shooter.getEyeLocation().toVector().subtract(proj.getLocation().toVector()).normalize();
                            proj.setVelocity(dir.multiply(1.8));
                            crystal.getWorld().playSound(crystal.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1.0f, 1.0f);
                        }
                    }
                }
            }
        }
    }

    @EventHandler
    public void onCrystalInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!(event.getRightClicked() instanceof EnderCrystal crystal)) return;

        Player player = event.getPlayer();
        PersistentDataContainer pdc = crystal.getPersistentDataContainer();

        if (pdc.has(plugin.ownerKey, PersistentDataType.STRING)) {
            String ownerUuid = pdc.get(plugin.ownerKey, PersistentDataType.STRING);
            if (player.getUniqueId().toString().equals(ownerUuid)) {
                event.setCancelled(true);

                player.sendMessage(ChatColor.GOLD + "========================================");
                player.sendMessage(ChatColor.YELLOW + "What do you want to do with this End Crystal?");
                player.sendMessage(ChatColor.AQUA + "1. Enable or Disable Turret");
                player.sendMessage(ChatColor.AQUA + "2. Player Trust List");
                player.sendMessage(ChatColor.GRAY + "(Send a chat with the number of your choice)");
                player.sendMessage(ChatColor.GOLD + "========================================");

                plugin.activeChatSessions.put(player.getUniqueId(), new EndCrystalTurretPlugin.ChatSession(crystal.getUniqueId(), EndCrystalTurretPlugin.ChatSession.State.MAIN_MENU));
            }
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (!plugin.activeChatSessions.containsKey(player.getUniqueId())) return;

        event.setCancelled(true);
        EndCrystalTurretPlugin.ChatSession session = plugin.activeChatSessions.get(player.getUniqueId());
        String msg = event.getMessage().trim();

        Bukkit.getScheduler().runTask(plugin, () -> {
            Entity entity = Bukkit.getServer().getEntity(session.crystalId);
            if (!(entity instanceof EnderCrystal crystal)) {
                player.sendMessage(ChatColor.RED + "The End Crystal no longer exists.");
                plugin.activeChatSessions.remove(player.getUniqueId());
                return;
            }

            PersistentDataContainer pdc = crystal.getPersistentDataContainer();

            switch (session.state) {
                case MAIN_MENU:
                    if (msg.equals("1")) {
                        player.sendMessage(ChatColor.YELLOW + "Type 'true' to activate or 'false' to deactivate.");
                        session.state = EndCrystalTurretPlugin.ChatSession.State.TOGGLE_MENU;
                    } else if (msg.equals("2")) {
                        player.sendMessage(ChatColor.YELLOW + "Trust List Options (1: Add, 2: Remove)");
                        session.state = EndCrystalTurretPlugin.ChatSession.State.TRUST_MENU;
                    } else {
                        plugin.activeChatSessions.remove(player.getUniqueId());
                    }
                    break;
                case TOGGLE_MENU:
                    if (msg.equalsIgnoreCase("true")) {
                        pdc.set(plugin.enabledKey, PersistentDataType.BYTE, (byte) 1);
                        player.sendMessage(ChatColor.GREEN + "Turret is now Activated!");

                        if (!pdc.has(plugin.hologramKey, PersistentDataType.STRING)) {
                            Location holoLoc = crystal.getLocation().add(0, 2.5, 0);
                            TextDisplay hologram = (TextDisplay) crystal.getWorld().spawnEntity(holoLoc, EntityType.TEXT_DISPLAY);
                            hologram.setBillboard(Display.Billboard.CENTER);
                            pdc.set(plugin.hologramKey, PersistentDataType.STRING, hologram.getUniqueId().toString());
                        }

                        updateHologram(crystal, pdc.getOrDefault(plugin.hpKey, PersistentDataType.DOUBLE, 60.0));
                    } else if (msg.equalsIgnoreCase("false")) {
                        pdc.set(plugin.enabledKey, PersistentDataType.BYTE, (byte) 0);
                        player.sendMessage(ChatColor.RED + "Turret Deactivated. It is now a normal crystal.");
                        deleteHologram(crystal);
                    }
                    plugin.activeChatSessions.remove(player.getUniqueId());
                    break;
                case TRUST_MENU:
                    if (msg.equals("1")) {
                        player.sendMessage(ChatColor.YELLOW + "Type the exact name of the player to ADD.");
                        session.state = EndCrystalTurretPlugin.ChatSession.State.TRUST_ADD;
                    } else if (msg.equals("2")) {
                        player.sendMessage(ChatColor.YELLOW + "Type the exact name of the player to REMOVE.");
                        session.state = EndCrystalTurretPlugin.ChatSession.State.TRUST_REMOVE;
                    } else {
                        plugin.activeChatSessions.remove(player.getUniqueId());
                    }
                    break;
                case TRUST_ADD:
                    if (msg.equalsIgnoreCase(player.getName())) {
                        player.sendMessage(ChatColor.RED + "You are the owner! You cannot add yourself to the trust list.");
                        plugin.activeChatSessions.remove(player.getUniqueId());
                        break;
                    }
                    String currentList = pdc.getOrDefault(plugin.trustedKey, PersistentDataType.STRING, "");
                    List<String> listAdd = new ArrayList<>(Arrays.asList(currentList.split(",")));
                    if (!listAdd.contains(msg)) listAdd.add(msg);
                    pdc.set(plugin.trustedKey, PersistentDataType.STRING, String.join(",", listAdd));
                    player.sendMessage(ChatColor.GREEN + msg + " has been added to the trust list!");
                    plugin.activeChatSessions.remove(player.getUniqueId());
                    break;
                case TRUST_REMOVE:
                    if (msg.equalsIgnoreCase(player.getName())) {
                        player.sendMessage(ChatColor.RED + "You are the owner! You cannot remove yourself from the trust list.");
                        plugin.activeChatSessions.remove(player.getUniqueId());
                        break;
                    }
                    String cList = pdc.getOrDefault(plugin.trustedKey, PersistentDataType.STRING, "");
                    List<String> listRem = new ArrayList<>(Arrays.asList(cList.split(",")));
                    listRem.remove(msg);
                    pdc.set(plugin.trustedKey, PersistentDataType.STRING, String.join(",", listRem));
                    player.sendMessage(ChatColor.RED + msg + " has been removed!");
                    plugin.activeChatSessions.remove(player.getUniqueId());
                    break;
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCrystalDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof EnderCrystal crystal)) return;
        PersistentDataContainer pdc = crystal.getPersistentDataContainer();

        if (!pdc.has(plugin.hpKey, PersistentDataType.DOUBLE)) return;

        Byte status = pdc.get(plugin.enabledKey, PersistentDataType.BYTE);
        if (status == null || status == 0) return;

        event.setCancelled(true);
        Byte isMeltdown = pdc.get(plugin.meltdownKey, PersistentDataType.BYTE);
        if (isMeltdown != null && isMeltdown == (byte) 1) return;

        double currentHp = pdc.get(plugin.hpKey, PersistentDataType.DOUBLE);
        double damage = event.getFinalDamage();
        if (damage <= 0) return;

        double newHp = currentHp - damage;
        pdc.set(plugin.lastDamageTimeKey, PersistentDataType.LONG, System.currentTimeMillis());

        if (status == 1) {
            triggerDefenseMechanism(crystal);
        }

        if (newHp <= 0) {
            triggerMeltdown(crystal);
        } else {
            pdc.set(plugin.hpKey, PersistentDataType.DOUBLE, newHp);
            if (status == 1) updateHologram(crystal, newHp);
        }
    }

    private void triggerDefenseMechanism(EnderCrystal crystal) {
        double radius = plugin.getConfig().getDouble("defense.knockback-radius");
        double strength = plugin.getConfig().getDouble("defense.knockback-strength");
        int slowTicks = plugin.getConfig().getInt("defense.slowness-duration-ticks");

        Location loc = crystal.getLocation();
        loc.getWorld().spawnParticle(Particle.END_ROD, loc.clone().add(0, 1, 0), 50, 0.5, 0.5, 0.5, 0.2);

        for (Entity nearby : crystal.getNearbyEntities(radius, radius, radius)) {
            if (nearby instanceof LivingEntity target && !(target instanceof EnderDragon)) {
                String ownerUuid = crystal.getPersistentDataContainer().get(plugin.ownerKey, PersistentDataType.STRING);
                if (ownerUuid != null && target.getUniqueId().toString().equals(ownerUuid)) continue;

                Vector push = target.getLocation().toVector().subtract(loc.toVector()).normalize().multiply(strength);
                push.setY(Math.min(push.getY() + 0.5, 1.5));
                target.setVelocity(push);
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowTicks, 1));
            }
        }
    }

    private void triggerMeltdown(EnderCrystal crystal) {
        crystal.getPersistentDataContainer().set(plugin.meltdownKey, PersistentDataType.BYTE, (byte) 1);
        crystal.getPersistentDataContainer().set(plugin.hpKey, PersistentDataType.DOUBLE, 0.0);
        deleteHologram(crystal);

        int durationSeconds = plugin.getConfig().getInt("meltdown.duration-seconds", 3);

        new BukkitRunnable() {
            int ticks = durationSeconds * 20;
            @Override
            public void run() {
                if (crystal.isDead() || !crystal.isValid()) { this.cancel(); return; }

                if (ticks > 0) {
                    crystal.getWorld().spawnParticle(Particle.WHITE_ASH, crystal.getLocation().add(0, 1, 0), 30, 0.5, 0.5, 0.5, 0.1);
                    if (ticks % 5 == 0) crystal.getWorld().playSound(crystal.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, 1.0f);
                    if (ticks % 10 == 0) crystal.getWorld().spawnParticle(Particle.SONIC_BOOM, crystal.getLocation().add(0, 1, 0), 1);
                    ticks--;
                } else {
                    double power = plugin.getConfig().getDouble("meltdown.explosion-power", 6.0);
                    crystal.getWorld().createExplosion(crystal.getLocation(), (float) power, false, true);
                    crystal.remove();
                    this.cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    public void updateHologram(EnderCrystal crystal, double currentHp) {
        String holoId = crystal.getPersistentDataContainer().get(plugin.hologramKey, PersistentDataType.STRING);
        if (holoId == null) return;
        Entity entity = plugin.getServer().getEntity(UUID.fromString(holoId));
        if (entity instanceof TextDisplay display) {
            double maxHp = plugin.getConfig().getDouble("health.max-hp", 60.0);
            display.setText(getHpBar(currentHp, maxHp));
        }
    }

    private void deleteHologram(EnderCrystal crystal) {
        PersistentDataContainer pdc = crystal.getPersistentDataContainer();
        if (pdc.has(plugin.hologramKey, PersistentDataType.STRING)) {
            String holoIdStr = pdc.get(plugin.hologramKey, PersistentDataType.STRING);
            if (holoIdStr != null) {
                Entity holo = plugin.getServer().getEntity(UUID.fromString(holoIdStr));
                if (holo != null) holo.remove();
            }
            pdc.remove(plugin.hologramKey);
        }
    }

    @EventHandler
    public void onCrystalRemove(EntityRemoveEvent event) {
        if (event.getEntity() instanceof EnderCrystal crystal) {
            deleteHologram(crystal);
        }
    }

    private String getHpBar(double current, double max) {
        if (max <= 0) max = 60.0;
        double ratio = Math.max(0, Math.min(1, current / max));

        int totalBars = 10;
        int activeBars = (int) Math.round(ratio * totalBars);

        StringBuilder barStr = new StringBuilder(ChatColor.GREEN + "[");
        for (int i = 0; i < totalBars; i++) {
            barStr.append(i < activeBars ? "|" : ChatColor.GRAY + "|");
        }
        barStr.append(ChatColor.GREEN + "] ")
                .append(ChatColor.YELLOW)
                .append(String.format("%.0f/%.0f HP", current, max));

        return barStr.toString();
    }
}
