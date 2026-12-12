package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.scheduler.BukkitTask;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 40번 - 신염
 *   [앉기 + F] 흡수(추가 체력) 3칸 + 마법 30당 1칸 (1칸 = 하트 1개 = 체력 2), 15초 지속. 쿨타임 cool_ab 20초
 *       (지속 중 다시 쓰면 새로 덮어씀)
 *   패시브 : 흡수가 남아 있는 동안 근접 공격(좌클릭·휩쓸기) 피해 +40%
 */
public class Ability40_DivineFlame implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(40, "sit F", "cooldown", 20.0, "cool_ab");
    private static final Patch.Val BASE_HEARTS = Patch.of(40, "sit F", "base_hearts", 3, "기본 3칸");
    private static final Patch.Val HEART_PER_AP = Patch.ofInt(40, "sit F", "heart_per_ap", 30, "마법 30당 +1칸");
    private static final Patch.Val DURATION_TICKS = Patch.ofInt(40, "sit F", "duration_ticks", 300, "15초");
    private static final Patch.Val MELEE_BONUS = Patch.of(40, "passive", "melee_bonus", 0.4, "근접 피해 +40%");
    // ===== 여기까지 =====

    private static final class Shield {
        double amount;
        long until;
        BukkitTask expire;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey key;
    private final Map<UUID, Shield> shields = new HashMap<>();

    public Ability40_DivineFlame(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "ability40_shield");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 40;
    }

    @Override
    public String name() {
        return "신염";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 앉기 + F : 흡수
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());

        removeShield(player);   // 지속 중이면 남은 것 정리 후 새로
        double hearts = BASE_HEARTS.d() + Math.floor(StatBridge.getMagic(player) / HEART_PER_AP.i());
        double amount = hearts * 2;
        AttributeInstance maxAbs = player.getAttribute(Attribute.MAX_ABSORPTION);
        if (maxAbs != null) {
            maxAbs.removeModifier(key);
            maxAbs.addModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
        }
        player.setAbsorptionAmount(player.getAbsorptionAmount() + amount);

        Shield s = new Shield();
        s.amount = amount;
        s.until = System.currentTimeMillis() + DURATION_TICKS.i() * 50L;
        UUID uuid = player.getUniqueId();
        s.expire = plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p != null) removeShield(p);
            else shields.remove(uuid);
        }, DURATION_TICKS.i());
        shields.put(uuid, s);

        player.getWorld().spawnParticle(Particle.FLAME, player.getLocation().add(0, 1, 0), 40, 0.4, 0.7, 0.4, 0.05);
        player.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, player.getLocation().add(0, 1, 0), 15, 0.4, 0.7, 0.4, 0.03);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.8f, 1.2f);
        manager.showActionBar(player);
        return true;
    }

    /** 이 능력이 준 흡수만 빼고 최대 흡수 보정 제거 */
    private void removeShield(Player p) {
        Shield s = shields.remove(p.getUniqueId());
        if (s != null) {
            if (s.expire != null) s.expire.cancel();
            p.setAbsorptionAmount(Math.max(0, p.getAbsorptionAmount() - s.amount));
        }
        AttributeInstance maxAbs = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (maxAbs != null) maxAbs.removeModifier(key);
    }

    // =========================================================================
    // 패시브 : 흡수가 있을 때 근접 피해 +40%
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || !(event.getEntity() instanceof LivingEntity) || event.getEntity() == p) return;
        EntityDamageEvent.DamageCause cause = event.getCause();
        if (cause != EntityDamageEvent.DamageCause.ENTITY_ATTACK && cause != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        if (AbilityUtil.isDealingAbilityDamage()) return;   // 기술 피해 제외
        if (!owns(p) || p.getAbsorptionAmount() <= 0) return;
        event.setDamage(event.getDamage() * (1 + MELEE_BONUS.d()));
        p.getWorld().spawnParticle(Particle.FLAME, event.getEntity().getLocation().add(0, 1, 0), 6, 0.2, 0.3, 0.2, 0.02);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Shield s = shields.get(player.getUniqueId());
        double ab = manager.get(player, Cool.AB);
        StringBuilder text = new StringBuilder();
        if (s != null) {
            double left = Math.max(0, (s.until - System.currentTimeMillis()) / 1000.0);
            text.append("신염 ").append(Cool.format(left)).append("s");
        }
        if (ab > 0) text.append(text.isEmpty() ? "" : "  |  ").append("쿨타임 ").append(Cool.format(ab)).append("s");
        if (text.isEmpty()) return null;
        return Component.text(text.toString(), s != null ? NamedTextColor.GOLD : NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null) removeShield(p);
        else {
            Shield s = shields.remove(uuid);
            if (s != null && s.expire != null) s.expire.cancel();
        }
    }
}
