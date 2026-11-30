package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 29번 - 광전사
 *   패시브 : 체력이 낮을수록 주는 피해 증가 (체력 가득 0% ~ 체력 0 에 가까울수록 +100%)
 *   액티브 : [유틸: 앉기 + F] 8초 동안 이동속도 +5% (+ 마법 15당 1%), 그동안 준 피해의 50% 만큼 체력 회복
 *            쿨타임 cool_ab 20초 (끝난 뒤)
 */
public class Ability29_Berserker implements Ability, Listener {

    // ===== 수치 설정 =====
    private static final double MAX_BONUS = 1.0;            // 체력이 바닥일 때 추가 피해 +100%
    private static final long RAGE_MS = 8000;               // 액티브 지속시간
    private static final double SPEED_BASE = 0.05;          // 이동속도 +5%
    private static final int SPEED_PER_AP = 15;             // 마법 15당 +1%
    private static final double LIFESTEAL = 0.5;            // 준 피해의 50% 회복
    private static final double COOLDOWN = 20.0;            // 쿨타임 (cool_ab)

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey speedKey;
    private final Map<UUID, Long> rageUntil = new HashMap<>();

    public Ability29_Berserker(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.speedKey = new NamespacedKey(plugin, "ability29_speed");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 29;
    }

    @Override
    public String name() {
        return "광전사";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private boolean raging(Player p) {
        Long until = rageUntil.get(p.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (rageUntil.containsKey(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;
        rageUntil.put(player.getUniqueId(), System.currentTimeMillis() + RAGE_MS);
        AttributeInstance speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) {
            removeSpeed(speed);
            double bonus = SPEED_BASE + Math.floor(StatBridge.getMagic(player) / SPEED_PER_AP) / 100.0;
            speed.addModifier(new AttributeModifier(speedKey, bonus, AttributeModifier.Operation.ADD_SCALAR));
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.0f, 1.2f);
        player.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, player.getLocation().add(0, 2, 0), 5, 0.4, 0.2, 0.4, 0);
        manager.showActionBar(player);
        return true;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        Long until = rageUntil.get(player.getUniqueId());
        if (until == null) return;
        if (until <= System.currentTimeMillis()) {
            endRage(player);
            manager.setCooldown(player, Cool.AB, COOLDOWN);
            return;
        }
        if (Math.random() < 0.4) {
            player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 2, 0.3, 0.5, 0.3, 0,
                    new Particle.DustOptions(org.bukkit.Color.fromRGB(0xB00000), 1.0f));
        }
        manager.showActionBar(player);
    }

    private void endRage(Player player) {
        rageUntil.remove(player.getUniqueId());
        AttributeInstance speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) removeSpeed(speed);
    }

    private void removeSpeed(AttributeInstance speed) {
        for (AttributeModifier mod : new ArrayList<>(speed.getModifiers())) {
            if (mod.getKey().equals(speedKey)) speed.removeModifier(mod);
        }
    }

    /** 패시브: 잃은 체력 비율만큼 추가 피해 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeal(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) damager = shooter;
        if (!(damager instanceof Player p) || event.getEntity() == p || !owns(p)) return;
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        double maxHp = max == null ? 20 : max.getValue();
        double missing = Math.max(0, Math.min(1, 1 - p.getHealth() / maxHp));
        event.setDamage(event.getDamage() * (1 + MAX_BONUS * missing));
    }

    /** 액티브: 실제로 들어간 피해의 50% 회복 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDealt(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) damager = shooter;
        if (!(damager instanceof Player p) || event.getEntity() == p || !raging(p)) return;
        double heal = event.getFinalDamage() * LIFESTEAL;
        if (heal > 0) p.heal(heal);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Long until = rageUntil.get(player.getUniqueId());
        if (until != null) {
            double left = Math.max(0, (until - System.currentTimeMillis()) / 1000.0);
            return Component.text("광폭화 " + Cool.format(left) + "s", NamedTextColor.RED);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("광폭화 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null && rageUntil.containsKey(uuid)) endRage(p);
        rageUntil.remove(uuid);
    }
}
