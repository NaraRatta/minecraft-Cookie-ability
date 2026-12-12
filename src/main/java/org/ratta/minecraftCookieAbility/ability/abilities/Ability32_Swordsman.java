package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 32번 - 검사
 *   고유 : [검을 들고 우클릭] 0.5초 동안 정면(좌우 90도씩, 총 180도)에서 들어오는 피해를 막음 (칼 부딪치는 소리).
 *          막을 때마다 주변(2m + 마법 3당 0.1m)에 피해 = 막은 피해 × (10% + 마법 4당 1%) + 공격력 40%
 *          쿨타임 cool_ab 1.5초
 *   보조 : [앉기 + F] 땅을 따라 앞으로 6m + 마법 10당 1m 돌진. 지나간 길에 3초 동안 불이 남고,
 *          그 위를 지나가는 적은 1초마다 공격력 20% 피해. 쿨타임 cool_ac 7초
 *   패시브 : W·A·S·D 중 하나를 누르고 0.75초 안에 달리기 키 → 0.5초 동안 모든 피해 무시(회피) + 그 방향으로 수평 이동.
 *          살짝(0.1m) 뜬 채로 위아래 움직임은 상쇄됨. 지나간 길에 잠깐 불씨. 쿨타임 cool_ps 7초
 *          (W + 달리기는 달리기를 시작하는 조작과 같아서, 달리기 시작할 때도 발동할 수 있음)
 */
public class Ability32_Swordsman implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val PARRY_COOLDOWN = Patch.of(32, "right parry", "parry_cooldown", 1.5, "PARRY_COOLDOWN");
    private static final Patch.Val PARRY_MS = Patch.ofInt(32, "right parry", "parry_ms", 500, "막기 시간");
    private static final Patch.Val PARRY_HALF_ANGLE = Patch.of(32, "right parry", "parry_half_angle", 90.0, "정면 좌우 90도");
    private static final Patch.Val COUNTER_RADIUS = Patch.of(32, "right parry", "counter_radius", 2.0, "반격 범위");
    private static final Patch.Val COUNTER_RADIUS_PER_3AP = Patch.of(32, "right parry", "counter_radius_per_3ap", 0.1, "COUNTER_RADIUS_PER_3AP");
    private static final Patch.Val COUNTER_BLOCKED_RATIO = Patch.of(32, "right parry", "counter_blocked_ratio", 0.10, "막은 피해의 10%");
    private static final Patch.Val COUNTER_PER_4AP = Patch.of(32, "right parry", "counter_per_4ap", 0.01, "마법 4당 +1%");
    private static final Patch.Val COUNTER_ATTACK_RATIO = Patch.of(32, "right parry", "counter_attack_ratio", 0.4, "+ 공격력 40%");
    private static final Patch.Val RUSH_COOLDOWN = Patch.of(32, "sit F", "rush_cooldown", 7.0, "RUSH_COOLDOWN");
    private static final Patch.Val RUSH_BASE = Patch.of(32, "sit F", "rush_base", 6.0, "돌진 거리");
    private static final Patch.Val RUSH_PER_AP = Patch.ofInt(32, "sit F", "rush_per_ap", 10, "마법 10당 +1m");
    private static final Patch.Val FIRE_TRAIL_TICKS = Patch.ofInt(32, "sit F", "fire_trail_ticks", 60, "불길 3초");
    private static final Patch.Val FIRE_RATIO = Patch.of(32, "sit F", "fire_ratio", 0.2, "1초마다 공격력 20%");
    private static final Patch.Val FIRE_RADIUS = Patch.of(32, "sit F", "fire_radius", 0.9, "FIRE_RADIUS");
    private static final Patch.Val DODGE_COOLDOWN = Patch.of(32, "passive dodge", "dodge_cooldown", 7.0, "DODGE_COOLDOWN");
    private static final Patch.Val DODGE_COMBO_MS = Patch.ofInt(32, "passive dodge", "dodge_combo_ms", 750, "방향키 후 달리기 키까지");
    private static final Patch.Val DODGE_TICKS = Patch.ofInt(32, "passive dodge", "dodge_ticks", 10, "피해 무시 0.5초");
    private static final Patch.Val DODGE_DISTANCE = Patch.of(32, "passive dodge", "dodge_distance", 4.0, "회피 이동 거리");
    // ===== 여기까지 =====
    private static final int RUSH_TICKS = 8;
    private static final int DODGE_MOVE_TICKS = 5;          // 이동은 0.25초 만에 (빠르게)

    private static final class Keys {
        boolean w, a, s, d, sprint;
        long wAt, aAt, sAt, dAt;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Long> parryUntil = new HashMap<>();
    private final Map<UUID, Long> dodgeUntil = new HashMap<>();
    private final Map<UUID, Keys> keys = new HashMap<>();

    public Ability32_Swordsman(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 32;
    }

    @Override
    public String name() {
        return "검사";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 고유: 막기
    // =========================================================================

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!AbilityUtil.isSword(AbilityUtil.mainHand(player))) return false;
        if (!manager.isFreshRightClick(player) || !manager.isReady(player, Cool.AB)) return false;
        parryUntil.put(player.getUniqueId(), System.currentTimeMillis() + PARRY_MS.l());
        manager.setCooldown(player, Cool.AB, PARRY_COOLDOWN.d());
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.8f, 1.6f);
        player.getWorld().spawnParticle(Particle.CRIT, player.getEyeLocation().add(player.getEyeLocation().getDirection()), 8,
                0.3, 0.3, 0.3, 0.05);
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        long now = System.currentTimeMillis();

        // 패시브 회피 중: 모든 피해 무시
        Long dodge = dodgeUntil.get(p.getUniqueId());
        if (dodge != null && dodge > now) {
            event.setCancelled(true);
            return;
        }

        // 막기: 정면에서 온 피해만
        Long parry = parryUntil.get(p.getUniqueId());
        if (parry == null || parry < now || !(event instanceof EntityDamageByEntityEvent byEntity)) return;
        Entity src = byEntity.getDamager();
        Vector to = src.getLocation().toVector().subtract(p.getLocation().toVector()).setY(0);
        if (to.lengthSquared() > 1e-6 && AbilityUtil.horizontalForward(p).angle(to) > Math.toRadians(PARRY_HALF_ANGLE.d())) return;

        double blocked = event.getDamage();
        event.setCancelled(true);
        if (src instanceof Projectile proj) proj.remove();
        World world = p.getWorld();
        world.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.6f, 1.9f);       // 챙!
        world.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 1.4f);
        world.spawnParticle(Particle.ELECTRIC_SPARK, p.getEyeLocation().add(AbilityUtil.horizontalForward(p).multiply(0.8)),
                15, 0.2, 0.3, 0.2, 0.15);

        double ap = StatBridge.getMagic(p);
        double radius = COUNTER_RADIUS.d() + Math.floor(ap / 3) * COUNTER_RADIUS_PER_3AP.d();
        double damage = blocked * (COUNTER_BLOCKED_RATIO.d() + Math.floor(ap / 4) * COUNTER_PER_4AP.d())
                + StatBridge.getAttackDamage(p) * COUNTER_ATTACK_RATIO.d();
        for (LivingEntity e : world.getNearbyLivingEntities(p.getLocation(), radius)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            if (AbilityUtil.distanceToBody(p.getLocation().toVector().add(new Vector(0, 1, 0)), e) > radius) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, damage, p);
        }
        world.spawnParticle(Particle.SWEEP_ATTACK, p.getLocation().add(0, 1, 0), 6, radius * 0.5, 0.2, radius * 0.5, 0);
    }

    // =========================================================================
    // 보조: 불길 돌진
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (!manager.isReady(player, Cool.AC)) return true;
        manager.setCooldown(player, Cool.AC, RUSH_COOLDOWN.d());
        double distance = RUSH_BASE.d() + Math.floor(StatBridge.getMagic(player) / RUSH_PER_AP.i());
        Vector dir = AbilityUtil.horizontalForward(player);
        Vector perTick = dir.clone().multiply(distance / RUSH_TICKS);
        UUID uuid = player.getUniqueId();
        List<Location> trail = new ArrayList<>();
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1.0f, 1.2f);

        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || t++ >= RUSH_TICKS) {
                    cancel();
                    if (p != null) fireTrail(p, trail);
                    return;
                }
                Vector v = perTick.clone();
                v.setY(Math.min(p.getVelocity().getY(), 0)); // 땅을 따라
                // 2026-11-28 : 돌진이 안 움직이던 버그 — 앉은 채 땅에 붙어 마찰에 막힘 → 처음에 살짝 띄움 (오리사 돌진과 같은 방식)
                if (t == 1) v.setY(0.2);
                else if (p.isOnGround() && !AbilityUtil.canFit(p.getWorld(), p.getBoundingBox().shift(0, 0.05, 0), perTick)) v.setY(0.42); // 턱은 넘기
                p.setVelocity(v);
                trail.add(p.getLocation());
            }
        }.runTaskTimer(plugin, 0L, 1L);
        return true;
    }

    /** 지나간 길에 3초 동안 불: 적마다 1초에 한 번 공격력 20% */
    private void fireTrail(Player owner, List<Location> trail) {
        UUID ownerId = owner.getUniqueId();
        Map<UUID, Integer> lastHit = new HashMap<>();
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(ownerId);
                if (p == null || t++ >= FIRE_TRAIL_TICKS.i() || trail.isEmpty()) {
                    cancel();
                    return;
                }
                World world = trail.get(0).getWorld();
                for (Location at : trail) {
                    if (t % 2 == 0) world.spawnParticle(Particle.FLAME, at.getX(), at.getY() + 0.1, at.getZ(), 2, 0.3, 0.05, 0.3, 0.01);
                    if (t % 6 == 0) world.spawnParticle(Particle.SMALL_FLAME, at.getX(), at.getY() + 0.3, at.getZ(), 1, 0.2, 0.1, 0.2, 0.01);
                }
                if (t % 4 != 0) return;
                double damage = StatBridge.getAttackDamage(p) * FIRE_RATIO.d();
                for (LivingEntity e : world.getNearbyLivingEntities(trail.get(trail.size() / 2), 12)) {
                    if (!AbilityUtil.canHit(p, e)) continue;
                    Integer last = lastHit.get(e.getUniqueId());
                    if (last != null && t - last < 20) continue;
                    for (Location at : trail) {
                        if (e.getLocation().distanceSquared(at) <= FIRE_RADIUS.d() * FIRE_RADIUS.d() + 0.5) {
                            lastHit.put(e.getUniqueId(), t);
                            e.setNoDamageTicks(0);
                            AbilityUtil.abilityDamage(e, damage, p, AbilityUtil.Kind.EXTRA);
                            break;
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // =========================================================================
    // 패시브: 회피 이동
    // =========================================================================

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        Keys k = keys.computeIfAbsent(p.getUniqueId(), id -> new Keys());
        Input in = event.getInput();
        long now = System.currentTimeMillis();
        if (in.isForward() && !k.w) k.wAt = now;
        if (in.isLeft() && !k.a) k.aAt = now;
        if (in.isBackward() && !k.s) k.sAt = now;
        if (in.isRight() && !k.d) k.dAt = now;
        boolean sprintPressed = in.isSprint() && !k.sprint;
        k.w = in.isForward();
        k.a = in.isLeft();
        k.s = in.isBackward();
        k.d = in.isRight();
        k.sprint = in.isSprint();
        if (!sprintPressed) return;

        // 0.75초 안에 가장 최근에 누른 방향키
        Vector forward = AbilityUtil.horizontalForward(p), right = AbilityUtil.horizontalRight(p);
        Vector dir = null;
        long best = 0;
        if (now - k.wAt <= DODGE_COMBO_MS.l() && k.wAt > best) { best = k.wAt; dir = forward.clone(); }
        if (now - k.aAt <= DODGE_COMBO_MS.l() && k.aAt > best) { best = k.aAt; dir = right.clone().multiply(-1); }
        if (now - k.sAt <= DODGE_COMBO_MS.l() && k.sAt > best) { best = k.sAt; dir = forward.clone().multiply(-1); }
        if (now - k.dAt <= DODGE_COMBO_MS.l() && k.dAt > best) { best = k.dAt; dir = right.clone(); }
        if (dir == null) return;
        AbilityManager manager = plugin.getAbilityManager();
        if (!manager.isReady(p, Cool.PS)) return;
        manager.setCooldown(p, Cool.PS, DODGE_COOLDOWN.d());
        dodge(p, dir);
    }

    private void dodge(Player p, Vector dir) {
        UUID uuid = p.getUniqueId();
        dodgeUntil.put(uuid, System.currentTimeMillis() + DODGE_TICKS.i() * 50L);
        Vector perTick = dir.clone().multiply(DODGE_DISTANCE.d() / DODGE_MOVE_TICKS);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.7f, 1.6f);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || t++ >= DODGE_MOVE_TICKS) {
                    if (q != null) q.setVelocity(q.getVelocity().multiply(0.3)); // 끝나면 바로 멈춤
                    cancel();
                    return;
                }
                Vector v = perTick.clone();
                v.setY(t == 1 ? 0.12 : 0); // 처음에 0.1m 정도 띄우고, 그 뒤로 위아래 움직임은 상쇄
                q.setVelocity(v);
                q.setFallDistance(0);
                q.getWorld().spawnParticle(Particle.SMALL_FLAME, q.getLocation().add(0, 0.2, 0), 2, 0.15, 0.05, 0.15, 0.005);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC), ps = manager.get(player, Cool.PS);
        if (ab <= 0 && ac <= 0 && ps <= 0) return null;
        List<String> parts = new ArrayList<>();
        if (ab > 0) parts.add("막기 " + Cool.format(ab) + "s");
        if (ac > 0) parts.add("돌진 " + Cool.format(ac) + "s");
        if (ps > 0) parts.add("회피 " + Cool.format(ps) + "s");
        return Component.text(String.join("  |  ", parts), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        parryUntil.remove(uuid);
        dodgeUntil.remove(uuid);
        keys.remove(uuid);
    }
}
