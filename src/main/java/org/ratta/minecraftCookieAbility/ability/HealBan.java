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
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 치유금지 공용 관리 (2026-12-02, 88번 Palm wine) — Root 처럼 모든 능력의 치유금지는 여기서만
 *
 *   HealBan.init(plugin)                 // 능력 생성자에서 한 번
 *   HealBan.apply(대상, 건 사람)          // 대상에게 "재생" 이 있어야 걸림 + 멀미 5초. 재생이 끝나면 (우유 · 사망 포함) 같이 끝남
 *   HealBan.pauseRegen(대상, 밀리초)      // 치유금지와 별개 : 재생 버프로 차는 체력만 멈춤
 *   HealBan.block(대상, 밀리초)          // 가벼운 것 (2027-01-01, 62번 애드온) : 치유 이벤트로 차는 체력만 막음. 피해로 안 바뀌고 건 사람 회복도 X
 *   HealBan.glassHit(대상)               // 술병으로 피해를 줌 → 위더 피해까지 30초를 다시 셈
 *   HealBan.attack(건 사람, 공격력)       // 마지막으로 던졌을 때의 공격력 기록 (위더 피해)
 *   HealBan.isBanned(대상) / HealBan.clear(대상)
 *
 * 걸린 동안
 *   - 재생 버프로는 체력이 차지 않음. 새 재생 · 연장 X (누가 주든)
 *   - 재생이 아닌 치유 (즉시 치유 · 배고픔 회복 · 능력이 setHealth 로 채우는 것) 는 그 양의 25% (최소 1) 피해로 바뀜 (방어력 무시)
 *   - 표시 = 피해 없는 위더 디버프 (재생이 남은 시간). 다른 위더 디버프 · 위더 효과 피해는 무시. 분홍 방울이 몸 둘레를 돎
 *   - 30초 동안 술병 피해를 안 받으면 2초마다 위더 피해 (방어력 무시 · 갑옷 내구도 X · 무기 효과 X)
 *   - 건 사람 : 치유금지 대상 한 명당 초당 1 회복, 합계는 초당 최대 체력 25% 까지 (건 사람도 치유금지면 X)
 */
public final class HealBan implements Listener {

    private static final double HEAL_PER_TARGET = 1, HEAL_CAP = 0.25;
    private static final double CONVERT = 0.25, CONVERT_MIN = 1;   // 막은 치유 → 피해 (2026-12-03 : 100% → 25%, 최소 1)
    private static final int NAUSEA_TICKS = 100;
    private static final long DOT_AFTER_MS = 30_000, DOT_GAP_MS = 2_000;
    private static final double DOT_MULT = 0.25;            // 공격력 25% (2026-12-02 사용자 확인)
    private static final Particle.DustOptions PINK = new Particle.DustOptions(Color.fromRGB(255, 120, 185), 1.5f);
    private static final Particle.DustOptions PALE = new Particle.DustOptions(Color.fromRGB(255, 196, 226), 0.9f);

    private static final class Ban {
        LivingEntity target;
        UUID owner;
        double health;              // 지난 틱 체력 (이보다 늘면 치유로 봄)
        double pending;             // 다음 틱에 줄 피해 (막은 치유)
        long nextDot;
    }

    private static HealBan instance;
    private static final Map<UUID, Ban> bans = new HashMap<>();
    private static final Map<UUID, Long> regenPaused = new HashMap<>();
    private static final Map<UUID, Long> blocked = new HashMap<>();
    private static final Map<UUID, Double> lastAttack = new HashMap<>();
    private static boolean ours;                             // 지금 주는 위더 효과 · 피해가 여기서 나온 것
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
        if (bans.containsKey(target.getUniqueId()) || !target.hasPotionEffect(PotionEffectType.REGENERATION) || AbilityUtil.isCcImmune(target) || Cc.blocked(target, Cc.Type.HEAL_BAN)) return false;
        Ban b = new Ban();
        b.target = target;
        b.owner = owner.getUniqueId();
        b.health = target.getHealth();
        b.nextDot = System.currentTimeMillis() + DOT_AFTER_MS;
        bans.put(target.getUniqueId(), b);
        showWither(target);
        target.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, NAUSEA_TICKS, 0));
        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 1f, 0.7f);
        target.getWorld().spawnParticle(Particle.DUST, target.getLocation().add(0, target.getHeight() / 2, 0), 30, 0.4, 0.5, 0.4, 0, PINK);
        return true;
    }

    public static boolean isBanned(Entity e) {
        return e != null && bans.containsKey(e.getUniqueId());
    }

    /** 치유 이벤트만 막기 (겹치면 더 긴 쪽). @return 걸렸으면 true */
    public static boolean block(LivingEntity e, long ms) {
        if (AbilityUtil.isCcImmune(e) || Cc.blocked(e, Cc.Type.HEAL_BAN)) return false;
        blocked.merge(e.getUniqueId(), System.currentTimeMillis() + ms, Math::max);
        return true;
    }

    public static boolean isBlocked(Entity e) {
        Long until = e == null ? null : blocked.get(e.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    public static void clear(Entity e) {
        if (e != null) blocked.remove(e.getUniqueId());
        if (e != null && bans.remove(e.getUniqueId()) != null && e instanceof LivingEntity le) le.removePotionEffect(PotionEffectType.WITHER);
    }

    public static void pauseRegen(LivingEntity e, long ms) {
        regenPaused.put(e.getUniqueId(), System.currentTimeMillis() + ms);
    }

    public static void glassHit(LivingEntity e) {
        Ban b = bans.get(e.getUniqueId());
        if (b != null) b.nextDot = System.currentTimeMillis() + DOT_AFTER_MS;
    }

    public static void attack(Player owner, double attack) {
        lastAttack.put(owner.getUniqueId(), attack);
    }

    /** 피해 없는 위더 디버프 : 재생이 남은 시간만큼 (이미 있던 위더는 덮음) */
    private static void showWither(LivingEntity e) {
        PotionEffect regen = e.getPotionEffect(PotionEffectType.REGENERATION);
        if (regen == null) return;
        ours = true;
        try {
            e.removePotionEffect(PotionEffectType.WITHER);
            e.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, regen.isInfinite() ? PotionEffect.INFINITE_DURATION : regen.getDuration(), 0, false, false, true));
        } finally {
            ours = false;
        }
    }

    private static void tick() {
        tickNo++;
        long now = System.currentTimeMillis();
        Map<UUID, Integer> healers = new HashMap<>();
        for (Map.Entry<UUID, Ban> en : new ArrayList<>(bans.entrySet())) {      // 피해로 죽으면 목록에서 빠지므로 복사본으로
            Ban b = en.getValue();
            if (b.target instanceof Player) {
                Player p = Bukkit.getPlayer(en.getKey());
                if (p == null) continue;                    // 나간 동안 그대로 (재생도 저장됨) → 나갔다 들어와서 풀 수 없음
                if (p != b.target) {                        // 다시 들어옴 (나갈 때 위더 표시는 지웠음)
                    b.target = p;
                    b.health = p.getHealth();
                    showWither(p);
                }
            } else if (!b.target.isValid()) {
                bans.remove(en.getKey());
                continue;
            }
            LivingEntity e = b.target;
            if (e.isDead() || !e.hasPotionEffect(PotionEffectType.REGENERATION)) {
                clear(e);
                continue;
            }
            if (Unstoppable.is(e)) {                         // 저지불가 = 치유금지를 멈춰 둠
                b.health = e.getHealth();
                b.pending = 0;
                continue;
            }
            double h = e.getHealth();
            if (h > b.health + 1e-4) {                       // setHealth 로 채운 치유 → 되돌리고 피해로
                b.pending += h - b.health;
                e.setHealth(b.health);
            }
            if (b.pending > 0) {
                double dmg = b.pending;
                b.pending = 0;
                hurt(b, Math.max(CONVERT_MIN, dmg * CONVERT));
            }
            if (!e.isDead() && now >= b.nextDot) {
                b.nextDot = now + DOT_GAP_MS;
                double atk = lastAttack.getOrDefault(b.owner, 0.0);
                if (atk > 0) hurt(b, atk * DOT_MULT);
            }
            if (e.isDead() || !bans.containsKey(en.getKey())) continue;
            b.health = e.getHealth();
            healers.merge(b.owner, 1, Integer::sum);
            if (tickNo % 3 == 0) bubbles(e);
        }
        if (tickNo % 20 == 0) {
            for (Map.Entry<UUID, Integer> en : healers.entrySet()) {
                Player o = Bukkit.getPlayer(en.getKey());
                if (o == null || o.isDead() || isBanned(o)) continue;
                AttributeInstance max = o.getAttribute(Attribute.MAX_HEALTH);
                o.heal(Math.min(en.getValue() * HEAL_PER_TARGET, (max == null ? 20 : max.getValue()) * HEAL_CAP), EntityRegainHealthEvent.RegainReason.CUSTOM);
            }
            regenPaused.values().removeIf(t -> t <= now);
            blocked.values().removeIf(t -> t <= now);
        }
    }

    /** 건 사람이 때린 피해 (2026-12-03) : 방어력 무시, 갑옷 내구도 X, 무기 효과 X. 무적 시간은 건드리지 않음 */
    private static void hurt(Ban b, double dmg) {
        LivingEntity e = b.target;
        int ticks = e.getNoDamageTicks();
        double last = e.getLastDamage();
        Player o = Bukkit.getPlayer(b.owner);
        ours = true;
        try {
            e.setNoDamageTicks(0);
            try (var look = DamageLook.minor(o)) {
                org.ratta.minecraftCookieAbility.auric.AuricGear.withoutEffects(() -> AbilityUtil.pierceDamage(e, dmg, o));
            }
        } finally {
            ours = false;
        }
        if (e.isDead()) return;
        e.setNoDamageTicks(ticks);
        e.setLastDamage(last);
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

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHeal(EntityRegainHealthEvent event) {
        if (Unstoppable.is(event.getEntity())) return;
        UUID id = event.getEntity().getUniqueId();
        boolean regen = event.getRegainReason() == EntityRegainHealthEvent.RegainReason.MAGIC_REGEN;
        Ban b = bans.get(id);
        if (b != null) {
            event.setCancelled(true);
            if (!regen) b.pending += event.getAmount();
            return;
        }
        if (isBlocked(event.getEntity())) {
            event.setCancelled(true);
            return;
        }
        Long until = regen ? regenPaused.get(id) : null;
        if (until != null && until > System.currentTimeMillis()) event.setCancelled(true);
    }

    /** 새 재생 · 연장 X, 다른 위더 디버프 X (걸려 있던 것이 끝나거나 지워지는 건 그대로) */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (ours || !bans.containsKey(event.getEntity().getUniqueId())) return;
        PotionEffectType t = event.getModifiedType();
        if (t != PotionEffectType.REGENERATION && t != PotionEffectType.WITHER) return;
        if (event.getCause() == EntityPotionEffectEvent.Cause.EXPIRATION) return;
        if (event.getAction() == EntityPotionEffectEvent.Action.ADDED || event.getAction() == EntityPotionEffectEvent.Action.CHANGED) event.setCancelled(true);
    }

    /** 표시용 위더는 피해 X */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onWither(EntityDamageEvent event) {
        if (!ours && event.getCause() == EntityDamageEvent.DamageCause.WITHER && isBanned(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        bans.remove(event.getEntity().getUniqueId());
        regenPaused.remove(event.getEntity().getUniqueId());
        blocked.remove(event.getEntity().getUniqueId());
    }

    /** 나가면 표시용 위더만 지움 (서버가 꺼졌다 켜지면 진짜 위더 피해가 되지 않게). 다시 들어오면 다시 표시 */
    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (isBanned(event.getPlayer())) event.getPlayer().removePotionEffect(PotionEffectType.WITHER);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (instance == null || !event.getPlugin().getName().equals(org.bukkit.plugin.java.JavaPlugin.getProvidingPlugin(HealBan.class).getName())) return;
        for (Ban b : new ArrayList<>(bans.values())) b.target.removePotionEffect(PotionEffectType.WITHER);
        bans.clear();
    }
}
