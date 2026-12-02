package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 치유금지 공용 관리 (2026-12-02, 88번 Palm wine) — Root 처럼 모든 능력의 치유금지는 여기서만
 *
 *   HealBan.init(plugin)                 // 능력 생성자에서 한 번
 *   HealBan.apply(대상, 건 사람)          // 대상에게 "재생" 이 있어야 걸림. 재생이 끝나면 (우유 · 사망 포함) 같이 끝남
 *   HealBan.isBanned(대상) / HealBan.owner(대상) / HealBan.clear(대상)
 *
 * 걸린 동안 : 재생 버프는 남아 있지만 체력이 차지 않음. 새 재생을 받거나 연장할 수 없음 (누가 주든).
 *   막힌 치유는 건 사람에게 돌아감 : 대상 한 명당 초당 최대 4 (대상이 둘이면 8). 건 사람도 치유금지면 돌려받지 못함
 *   능력이 setHealth 로 채우는 치유도 막음 (매 틱 체력이 늘었으면 되돌림). 분홍 방울이 몸 둘레를 돎
 */
public final class HealBan implements Listener {

    private static final double RETURN_PER_SEC = 4;
    private static final Particle.DustOptions PINK = new Particle.DustOptions(Color.fromRGB(255, 120, 185), 1.5f);
    private static final Particle.DustOptions PALE = new Particle.DustOptions(Color.fromRGB(255, 196, 226), 0.9f);

    private static final class Ban {
        LivingEntity target;
        UUID owner;
        double health;              // 지난 틱 체력 (이보다 늘면 치유로 봄)
        long windowStart;           // 되돌려주기 한도 (1초 단위)
        double returned;
    }

    private static HealBan instance;
    private static final Map<UUID, Ban> bans = new HashMap<>();
    private static int tickNo;

    private HealBan() {
    }

    public static void init(JavaPlugin plugin) {
        if (instance != null) return;
        instance = new HealBan();
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, HealBan::tick, 1L, 1L);
    }

    /** @return 걸렸으면 true (재생이 없거나 · 이미 걸렸거나 · 상태이상 면역이면 false) */
    public static boolean apply(LivingEntity target, Player owner) {
        if (bans.containsKey(target.getUniqueId()) || !target.hasPotionEffect(PotionEffectType.REGENERATION) || AbilityUtil.isCcImmune(target)) return false;
        Ban b = new Ban();
        b.target = target;
        b.owner = owner.getUniqueId();
        b.health = target.getHealth();
        bans.put(target.getUniqueId(), b);
        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 1f, 0.7f);
        target.getWorld().spawnParticle(Particle.DUST, target.getLocation().add(0, target.getHeight() / 2, 0), 30, 0.4, 0.5, 0.4, 0, PINK);
        return true;
    }

    public static boolean isBanned(Entity e) {
        return e != null && bans.containsKey(e.getUniqueId());
    }

    /** 치유금지를 건 사람 (없으면 null) */
    public static UUID owner(Entity e) {
        Ban b = e == null ? null : bans.get(e.getUniqueId());
        return b == null ? null : b.owner;
    }

    public static void clear(Entity e) {
        if (e != null) bans.remove(e.getUniqueId());
    }

    private static void tick() {
        tickNo++;
        for (Iterator<Map.Entry<UUID, Ban>> it = bans.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Ban> en = it.next();
            Ban b = en.getValue();
            if (b.target instanceof Player) {
                Player p = Bukkit.getPlayer(en.getKey());
                if (p == null) continue;                    // 나간 동안 그대로 (재생도 저장됨) → 나갔다 들어와서 풀 수 없음
                if (p != b.target) {                        // 다시 들어옴
                    b.target = p;
                    b.health = p.getHealth();
                }
            } else if (!b.target.isValid()) {
                it.remove();
                continue;
            }
            LivingEntity e = b.target;
            if (e.isDead() || !e.hasPotionEffect(PotionEffectType.REGENERATION)) {
                it.remove();
                continue;
            }
            double now = e.getHealth();
            if (now > b.health + 1e-4) {                     // setHealth 로 채운 치유
                e.setHealth(b.health);
                giveBack(b, now - b.health);
            }
            b.health = e.getHealth();
            if (tickNo % 3 == 0) bubbles(e);
        }
    }

    /** 몸 둘레를 도는 분홍 방울 */
    private static void bubbles(LivingEntity e) {
        Location c = e.getLocation();
        double r = e.getWidth() / 2 + 0.35, h = e.getHeight();
        for (int i = 0; i < 3; i++) {
            double a = tickNo * 0.12 + i * Math.PI * 2 / 3;
            double y = h * (0.5 + 0.38 * Math.sin(tickNo * 0.07 + i * 2.1));
            Location at = c.clone().add(Math.cos(a) * r, y, Math.sin(a) * r);
            e.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, PINK);
            e.getWorld().spawnParticle(Particle.DUST, at.add(0, 0.16, 0), 1, 0.03, 0.03, 0.03, 0, PALE);
        }
    }

    /** 막힌 치유를 건 사람에게 (대상 한 명당 초당 4 까지) */
    private static void giveBack(Ban b, double amount) {
        long now = System.currentTimeMillis();
        if (now - b.windowStart >= 1000) {
            b.windowStart = now;
            b.returned = 0;
        }
        double give = Math.min(amount, RETURN_PER_SEC - b.returned);
        if (give <= 0) return;
        Player o = Bukkit.getPlayer(b.owner);
        if (o == null || o.isDead() || isBanned(o)) return;
        b.returned += give;
        o.heal(give, EntityRegainHealthEvent.RegainReason.CUSTOM);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHeal(EntityRegainHealthEvent event) {
        Ban b = bans.get(event.getEntity().getUniqueId());
        if (b == null || !(event.getEntity() instanceof LivingEntity e)) return;
        event.setCancelled(true);
        AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
        double missing = max == null ? event.getAmount() : max.getValue() - e.getHealth();
        giveBack(b, Math.min(event.getAmount(), missing));
    }

    /** 새 재생 · 연장 X (걸려 있던 재생이 끝나거나 지워지는 건 그대로) */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (!bans.containsKey(event.getEntity().getUniqueId()) || event.getModifiedType() != PotionEffectType.REGENERATION) return;
        if (event.getCause() == EntityPotionEffectEvent.Cause.EXPIRATION) return;
        if (event.getAction() == EntityPotionEffectEvent.Action.ADDED || event.getAction() == EntityPotionEffectEvent.Action.CHANGED) event.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        bans.remove(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        bans.clear();
    }
}
