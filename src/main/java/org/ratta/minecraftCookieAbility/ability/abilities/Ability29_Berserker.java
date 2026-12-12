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
import org.ratta.minecraftCookieAbility.ability.Patch;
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
 *            광폭화 중 우클릭 = 바라보는 방향으로 크게 넉백 (발동마다 한 번) — 2026-12-04 메모
 */
public class Ability29_Berserker implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_BONUS = Patch.of(29, "passive", "max_bonus", 1.0, "체력이 바닥일 때 추가 피해 +100%");
    private static final Patch.Val COOLDOWN = Patch.of(29, "sit F", "cooldown", 20.0, "쿨타임 (cool_ab)");
    private static final Patch.Val RAGE_MS = Patch.ofInt(29, "sit F", "rage_ms", 8000, "액티브 지속시간");
    private static final Patch.Val SPEED_BASE = Patch.of(29, "sit F", "speed_base", 0.10, "이동속도 +10% (2026-12-04 메모 : 5 → 10%)");
    private static final Patch.Val SPEED_PER_AP = Patch.ofInt(29, "sit F", "speed_per_ap", 15, "마법 15당 +1%");
    private static final Patch.Val LIFESTEAL = Patch.of(29, "sit F", "lifesteal", 0.5, "준 피해의 50% 회복");
    private static final Patch.Val LUNGE_SPEED = Patch.of(29, "right", "lunge_speed", 2.0, "광폭화 중 우클릭 넉백 세기 (블록/틱, 평지 약 10m) — 임의로 정한 값");
    // ===== 여기까지 =====
    private final java.util.Set<UUID> lunged = new java.util.HashSet<>();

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
        rageUntil.put(player.getUniqueId(), System.currentTimeMillis() + RAGE_MS.l());
        lunged.remove(player.getUniqueId());
        AttributeInstance speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) {
            removeSpeed(speed);
            double bonus = SPEED_BASE.d() + Math.floor(StatBridge.getMagic(player) / SPEED_PER_AP.i()) / 100.0;
            speed.addModifier(new AttributeModifier(speedKey, bonus, AttributeModifier.Operation.ADD_SCALAR));
        }
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.0f, 1.2f);
        player.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, player.getLocation().add(0, 2, 0), 5, 0.4, 0.2, 0.4, 0);
        manager.showActionBar(player);
        return true;
    }

    /** 광폭화 중 우클릭 : 바라보는 방향으로 크게 넉백 (발동마다 한 번) */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!raging(player) || lunged.contains(player.getUniqueId())) return false;
        if (!manager.isFreshRightClick(player)) return false;
        lunged.add(player.getUniqueId());
        org.bukkit.util.Vector dir = player.getEyeLocation().getDirection();
        player.setVelocity(dir.multiply(LUNGE_SPEED.d()).add(new org.bukkit.util.Vector(0, player.isOnGround() ? 0.25 : 0, 0)));
        player.setFallDistance(0);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_RAVAGER_ATTACK, 1.0f, 1.0f);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation().add(0, 0.5, 0), 12, 0.3, 0.2, 0.3, 0.05);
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
            manager.setCooldown(player, Cool.AB, COOLDOWN.d());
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
        event.setDamage(event.getDamage() * (1 + MAX_BONUS.d() * missing));
    }

    /** 액티브: 실제로 들어간 피해의 50% 회복 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDealt(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) damager = shooter;
        if (!(damager instanceof Player p) || event.getEntity() == p || !raging(p)) return;
        double heal = event.getFinalDamage() * LIFESTEAL.d();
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
        lunged.remove(uuid);
    }
}
