package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 37번 - 마법레일건
 *   [검을 들고 우클릭 + F] 2초 동안 바라보는 방향으로 흰색 조준선이 그려짐 (사거리 10m + 마법 10당 1m, 지형에 막힘).
 *       "여기로 쏠 거야!" 라는 예고선이라 시선을 따라 계속 움직임.
 *       2초 뒤 그 방향으로 하늘색 레이저 발사 → 선 위의 모든 적에게 공격력 20% + 마법 50% 피해. 쿨타임 cool_ab 3초
 *   레이저가 끝난 지점에 흰색 다이아몬드 표식이 5초 동안 남음.
 *   [앉기 + F] 표식으로 순간이동. 쿨타임 cool_ac 40초
 */
public class Ability37_Railgun implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(37, "right F", "cooldown", 3.0, "COOLDOWN");
    private static final Patch.Val ATTACK_RATIO = Patch.of(37, "right F", "attack_ratio", 0.2, "공격력 20%");
    private static final Patch.Val AP_RATIO = Patch.of(37, "right F", "ap_ratio", 0.5, "마법 50%");
    private static final Patch.Val BASE_RANGE = Patch.of(37, "right F", "base_range", 10.0, "BASE_RANGE");
    private static final Patch.Val RANGE_PER_AP = Patch.ofInt(37, "right F", "range_per_ap", 10, "마법 10당 +1m");
    private static final Patch.Val AIM_TICKS = Patch.ofInt(37, "right F", "aim_ticks", 40, "조준 2초");
    private static final Patch.Val BEAM_WIDTH = Patch.of(37, "right F", "beam_width", 0.7, "BEAM_WIDTH");
    private static final Patch.Val MARK_MS = Patch.ofInt(37, "right F", "mark_ms", 5000, "MARK_MS");
    private static final Patch.Val TELEPORT_COOLDOWN = Patch.of(37, "sit F", "teleport_cooldown", 40.0, "TELEPORT_COOLDOWN");
    // ===== 여기까지 =====
    private static final Particle.DustOptions AIM = new Particle.DustOptions(Color.fromRGB(0xFFFFFF), 0.5f);
    private static final Particle.DustOptions BEAM = new Particle.DustOptions(Color.fromRGB(0x7FE8FF), 1.6f);
    private static final Particle.DustOptions BEAM_CORE = new Particle.DustOptions(Color.fromRGB(0xE8FCFF), 0.9f);
    private static final Particle.DustOptions DIAMOND = new Particle.DustOptions(Color.fromRGB(0xFFFFFF), 0.9f);

    private static final class Mark {
        Location at;
        long until;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Boolean> aiming = new HashMap<>();
    private final Map<UUID, Mark> marks = new HashMap<>();

    public Ability37_Railgun(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

    @Override
    public int id() {
        return 37;
    }

    @Override
    public String name() {
        return "마법레일건";
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        if (AbilityUtil.isUtilCombo(player)) {
            teleport(player, manager);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player) || !AbilityUtil.isSword(AbilityUtil.mainHand(player))) return false;
        if (aiming.containsKey(uuid) || !manager.isReady(player, Cool.AB)) return true;
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        aim(player);
        return true;
    }

    private double range(Player p) {
        return BASE_RANGE.d() + Math.floor(StatBridge.getMagic(p) / RANGE_PER_AP.i());
    }

    /** 시선 방향 끝점 (지형에 막히면 거기까지) */
    private Vector endPoint(Player p, boolean firing) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        double range = range(p);
        if (firing) range = WaterShot.clip(eye.getWorld(), eye.toVector(), dir, range);
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        return hit != null ? hit.getHitPosition() : eye.toVector().add(dir.multiply(range));
    }

    // =========================================================================
    // 조준 → 발사
    // =========================================================================

    private void aim(Player player) {
        UUID uuid = player.getUniqueId();
        aiming.put(uuid, true);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 2.0f);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || p.isDead()) {
                    aiming.remove(uuid);
                    cancel();
                    return;
                }
                Vector from = p.getEyeLocation().toVector().add(p.getEyeLocation().getDirection().multiply(0.6));
                Vector to = endPoint(p, ++t >= AIM_TICKS.i());
                if (t < AIM_TICKS.i()) {
                    line(p.getWorld(), from, to, 0.35, AIM, null);   // 흰색 예고선
                    if (t % 10 == 0) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.2f + t * 0.02f);
                    return;
                }
                cancel();
                aiming.remove(uuid);
                fire(p, from, to);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void fire(Player p, Vector from, Vector to) {
        World world = p.getWorld();
        line(world, from, to, 0.25, BEAM, BEAM_CORE);
        world.spawnParticle(Particle.END_ROD, to.toLocation(world), 15, 0.2, 0.2, 0.2, 0.1);
        world.playSound(p.getLocation(), Sound.ENTITY_WARDEN_SONIC_BOOM, 0.6f, 2.0f);
        world.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1.0f, 2.0f);

        double damage = StatBridge.getAttackDamage(p) * ATTACK_RATIO.d() + StatBridge.getMagic(p) * AP_RATIO.d();
        Vector mid = from.clone().add(to).multiply(0.5);
        for (LivingEntity e : world.getNearbyLivingEntities(mid.toLocation(world), from.distance(to) / 2 + 2)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            if (AbilityUtil.distanceToSegment(from, to, e) > BEAM_WIDTH.d()) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, damage, p);
        }

        // 끝 지점 표식 (5초)
        Mark m = new Mark();
        m.at = to.toLocation(world);
        m.until = System.currentTimeMillis() + MARK_MS.l();
        marks.put(p.getUniqueId(), m);
        UUID uuid = p.getUniqueId();
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (marks.get(uuid) != m || System.currentTimeMillis() > m.until) {
                    if (marks.get(uuid) == m) marks.remove(uuid);
                    cancel();
                    return;
                }
                if (t++ % 3 == 0) diamond(m.at, t * 0.08);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static void line(World world, Vector from, Vector to, double step, Particle.DustOptions dust, Particle.DustOptions core) {
        Vector d = to.clone().subtract(from);
        double len = d.length();
        if (len < 0.01) return;
        d.multiply(1 / len);
        for (double t = 0; t <= len; t += step) {
            Vector p = from.clone().add(d.clone().multiply(t));
            world.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, dust);
            if (core != null) world.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0.05, 0.05, 0.05, 0, core);
        }
    }

    /** 흰색 다이아몬드(팔면체 테두리) — 천천히 돎 */
    private static void diamond(Location c, double spin) {
        World w = c.getWorld();
        double r = 0.45, h = 0.7;
        Vector top = new Vector(0, h, 0), bottom = new Vector(0, -h, 0);
        Vector[] mid = new Vector[4];
        for (int i = 0; i < 4; i++) {
            double a = spin + Math.PI / 2 * i;
            mid[i] = new Vector(Math.cos(a) * r, 0, Math.sin(a) * r);
        }
        Vector base = c.toVector().add(new Vector(0, 0.8, 0));
        for (int i = 0; i < 4; i++) {
            edge(w, base, top, mid[i]);
            edge(w, base, bottom, mid[i]);
            edge(w, base, mid[i], mid[(i + 1) % 4]);
        }
    }

    private static void edge(World w, Vector base, Vector a, Vector b) {
        for (double t = 0; t <= 1.0001; t += 0.2) {
            Vector p = base.clone().add(a.clone().multiply(1 - t)).add(b.clone().multiply(t));
            w.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, DIAMOND);
        }
    }

    // =========================================================================
    // 보조: 표식으로 순간이동
    // =========================================================================

    private void teleport(Player p, AbilityManager manager) {
        Mark m = marks.get(p.getUniqueId());
        if (m == null || System.currentTimeMillis() > m.until || !m.at.getWorld().equals(p.getWorld())) {
            manager.flashError(p, "표식이 없습니다");
            return;
        }
        if (!manager.isReady(p, Cool.AC)) return;
        manager.setCooldown(p, Cool.AC, TELEPORT_COOLDOWN.d());
        marks.remove(p.getUniqueId());
        // 표식 자리에서 몸이 들어가는 곳
        Location dest = m.at.clone();
        Vector feet = p.getLocation().toVector();
        for (double up = -1.0; up <= 1.01; up += 0.5) {
            Vector c = m.at.toVector().add(new Vector(0, up, 0));
            if (AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), c.clone().subtract(feet))) {
                dest = c.toLocation(p.getWorld());
                break;
            }
        }
        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.05);
        p.teleport(dest);
        p.setFallDistance(0);
        p.getWorld().playSound(dest, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.8f);
        p.getWorld().spawnParticle(Particle.END_ROD, dest.clone().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.05);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("레일건 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(ab > 0 ? "  |  " : "").append("순간이동 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        aiming.remove(uuid);
        marks.remove(uuid);
    }
}
