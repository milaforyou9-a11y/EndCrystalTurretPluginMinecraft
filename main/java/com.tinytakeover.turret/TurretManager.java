package com.tinytakeover.turret;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound; // Tambahan untuk suara hancurnya panah
import org.bukkit.World;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TurretManager extends BukkitRunnable {

    private final EndCrystalTurretPlugin plugin;
    private final Map<UUID, UUID> turretTargets = new HashMap<>();
    private final Map<UUID, Double> turretDamage = new HashMap<>();
    private final Map<UUID, Integer> targetLostTimeout = new HashMap<>();
    private int tickCounter = 0;

    public TurretManager(EndCrystalTurretPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        tickCounter++;

        double radius = plugin.getConfig().getDouble("attack.radius", 15.0);
        int damageInterval = plugin.getConfig().getInt("attack.damage-interval-ticks", 6);
        int timeoutTicks = plugin.getConfig().getInt("attack.target-lost-timeout-ticks", 40);

        for (World world : plugin.getServer().getWorlds()) {
            for (Entity entity : world.getEntitiesByClass(EnderCrystal.class)) {
                try {
                    EnderCrystal crystal = (EnderCrystal) entity;
                    PersistentDataContainer pdc = crystal.getPersistentDataContainer();

                    if (!pdc.has(plugin.hpKey, PersistentDataType.DOUBLE)) {
                        double maxHp = plugin.getConfig().getDouble("health.max-hp", 60.0);
                        pdc.set(plugin.hpKey, PersistentDataType.DOUBLE, maxHp);
                        pdc.set(plugin.enabledKey, PersistentDataType.BYTE, (byte) 1);
                        pdc.set(plugin.meltdownKey, PersistentDataType.BYTE, (byte) 0);
                        pdc.set(plugin.lastDamageTimeKey, PersistentDataType.LONG, System.currentTimeMillis());
                        pdc.set(plugin.trustedKey, PersistentDataType.STRING, "");

                        Location holoLoc = crystal.getLocation().add(0, 2.5, 0);
                        TextDisplay hologram = (TextDisplay) crystal.getWorld().spawnEntity(holoLoc, EntityType.TEXT_DISPLAY);
                        hologram.setBillboard(Display.Billboard.CENTER);
                        pdc.set(plugin.hologramKey, PersistentDataType.STRING, hologram.getUniqueId().toString());

                        new TurretListener(plugin).updateHologram(crystal, maxHp);
                        continue;
                    }

                    Byte status = pdc.get(plugin.enabledKey, PersistentDataType.BYTE);
                    if (status == null || status != 1) {
                        turretTargets.remove(crystal.getUniqueId());
                        targetLostTimeout.remove(crystal.getUniqueId());
                        continue;
                    }

                    Byte isMeltdown = pdc.get(plugin.meltdownKey, PersistentDataType.BYTE);
                    if (isMeltdown != null && isMeltdown == (byte) 1) continue;

                    handleAutoHeal(crystal);
                    handleAttackLoop(crystal, radius, damageInterval, timeoutTicks);
                } catch (Exception e) {
                    // Mencegah satu turret error merusak loop seluruh server
                }
            }
        }
    }

    private void handleAutoHeal(EnderCrystal crystal) {
        int intervalTicks = Math.max(1, plugin.getConfig().getInt("health.auto-heal-interval-seconds", 2)) * 20;

        if (tickCounter % intervalTicks == 0) {
            PersistentDataContainer pdc = crystal.getPersistentDataContainer();
            long lastDamage = pdc.getOrDefault(plugin.lastDamageTimeKey, PersistentDataType.LONG, 0L);
            long delayMillis = plugin.getConfig().getInt("health.auto-heal-delay-seconds", 5) * 1000L;

            if (System.currentTimeMillis() - lastDamage > delayMillis) {
                double maxHp = plugin.getConfig().getDouble("health.max-hp", 60.0);
                double currentHp = pdc.getOrDefault(plugin.hpKey, PersistentDataType.DOUBLE, 60.0);
                double healAmount = plugin.getConfig().getDouble("health.auto-heal-amount", 2.0);

                if (currentHp < maxHp) {
                    double newHp = Math.min(maxHp, currentHp + healAmount);
                    pdc.set(plugin.hpKey, PersistentDataType.DOUBLE, newHp);
                    new TurretListener(plugin).updateHologram(crystal, newHp);
                    crystal.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, crystal.getLocation().add(0, 2, 0), 5, 0.3, 0.3, 0.3, 0);
                }
            }
        }
    }

    private void handleAttackLoop(EnderCrystal crystal, double radius, int damageInterval, int timeoutTicks) {
        String ownerUuid = crystal.getPersistentDataContainer().get(plugin.ownerKey, PersistentDataType.STRING);
        UUID crystalId = crystal.getUniqueId();

        LivingEntity target = getNearestTarget(crystal, radius, ownerUuid);

        if (target == null) {
            turretTargets.remove(crystalId);

            int timeLeft = targetLostTimeout.getOrDefault(crystalId, timeoutTicks);
            timeLeft--;

            if (timeLeft <= 0) {
                turretDamage.put(crystalId, plugin.getConfig().getDouble("attack.base-damage", 0.05));
                targetLostTimeout.remove(crystalId);
            } else {
                targetLostTimeout.put(crystalId, timeLeft);
            }

            // --- FITUR BARU: ANTI-PROJECTILE SHIELD (Saat Turret Idle) ---
            // Hanya mengecek setiap 2 tick untuk menghemat performa server
            if (tickCounter % 2 == 0) {
                // Cek entity dalam radius 4 blok
                for (Entity ent : crystal.getNearbyEntities(4.0, 4.0, 4.0)) {
                    if (ent instanceof Projectile proj) {
                        // Pastikan projectile sedang terbang (bukan panah yang sudah menancap di tanah)
                        if (proj.getVelocity().lengthSquared() > 0.01) {
                            proj.remove(); // Hancurkan panah/trident/snowball

                            // Efek visual dan suara hancurnya projectile
                            crystal.getWorld().spawnParticle(Particle.CRIT, proj.getLocation(), 10, 0.1, 0.1, 0.1, 0.1);
                            crystal.getWorld().playSound(proj.getLocation(), Sound.ENTITY_ARROW_HIT, 1.0f, 1.5f);
                        }
                    }
                }
            }
            // -------------------------------------------------------------
            return;
        }

        targetLostTimeout.put(crystalId, timeoutTicks);

        double currentDmg = turretDamage.getOrDefault(crystalId, plugin.getConfig().getDouble("attack.base-damage", 0.05));
        double maxDamage = plugin.getConfig().getDouble("attack.max-damage", 10.0);

        turretTargets.put(crystalId, target.getUniqueId());

        drawLaser(crystal.getLocation().add(0, 0.5, 0), target.getLocation().add(0, target.getHeight() / 2, 0), currentDmg >= maxDamage);

        if (tickCounter % damageInterval == 0) {
            target.setNoDamageTicks(0);
            target.setMaximumNoDamageTicks(0);

            double currentHealth = target.getHealth();
            double absorption = target.getAbsorptionAmount();
            double totalHealth = currentHealth + absorption;

            if (totalHealth - currentDmg <= 0) {
                target.damage(1000.0, crystal);
            } else {
                if (currentDmg <= absorption) {
                    target.setAbsorptionAmount(absorption - currentDmg);
                } else {
                    double remainingDamage = currentDmg - absorption;
                    target.setAbsorptionAmount(0);
                    target.setHealth(currentHealth - remainingDamage);
                }
                target.playHurtAnimation(0);
            }

            target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0));

            double newDmg = Math.min(maxDamage, currentDmg + plugin.getConfig().getDouble("attack.damage-increase-per-tick", 0.2));
            turretDamage.put(crystalId, newDmg);
        }
    }

    private void drawLaser(Location start, Location end, boolean isMaxPower) {
        Vector dir = end.toVector().subtract(start.toVector());
        double distance = dir.length();
        dir.normalize();

        for (double i = 0; i <= distance; i += 0.3) {
            Location point = start.clone().add(dir.clone().multiply(i));
            point.getWorld().spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
            if (isMaxPower) {
                point.getWorld().spawnParticle(Particle.FLAME, point, 1, 0.05, 0.05, 0.05, 0);
                Particle.DustOptions dust = new Particle.DustOptions(org.bukkit.Color.RED, 0.8f);
                point.getWorld().spawnParticle(Particle.DUST, point, 2, 0.1, 0.1, 0.1, 0, dust);
            }
        }
    }

    private LivingEntity getNearestTarget(EnderCrystal crystal, double radius, String ownerUuid) {
        LivingEntity closest = null;
        double closestDist = Double.MAX_VALUE;

        String trustStr = crystal.getPersistentDataContainer().getOrDefault(plugin.trustedKey, PersistentDataType.STRING, "");
        List<String> trustedNames = new ArrayList<>();
        if (!trustStr.isEmpty()) {
            for (String s : trustStr.split(",")) trustedNames.add(s.toLowerCase());
        }

        for (Entity entity : crystal.getNearbyEntities(radius, radius, radius)) {
            if (entity instanceof LivingEntity living && !(entity instanceof EnderDragon) && !(entity instanceof ArmorStand)) {

                if (living.isDead()) continue;

                if (living instanceof Player p) {
                    if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) continue;
                    if (ownerUuid != null && p.getUniqueId().toString().equals(ownerUuid)) continue;
                    if (trustedNames.contains(p.getName().toLowerCase())) continue;
                }

                if (living instanceof org.bukkit.entity.Tameable tameable) {
                    if (tameable.isTamed() && tameable.getOwner() != null) {
                        String petOwnerId = tameable.getOwner().getUniqueId().toString();
                        String petOwnerName = tameable.getOwner().getName();

                        if (ownerUuid != null && petOwnerId.equals(ownerUuid)) continue;
                        if (petOwnerName != null && trustedNames.contains(petOwnerName.toLowerCase())) continue;
                    }
                }

                double dist = crystal.getLocation().distanceSquared(living.getLocation());
                if (dist < closestDist) {
                    closestDist = dist;
                    closest = living;
                }
            }
        }
        return closest;
    }
}
