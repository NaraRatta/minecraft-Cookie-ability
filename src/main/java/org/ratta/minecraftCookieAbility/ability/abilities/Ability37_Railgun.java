package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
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
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 37번 - 마법레일건
 *   [검을 들고 우클릭 + F] 2초 동안 바라보는 방향으로 흰색 조준선이 그려짐 (사거리 10m + 마법 10당 1m, 지형에 막힘).
 *       "여기로 쏠 거야!" 라는 예고선이라 시선을 따라 계속 움직임.
 *       2초 뒤 그 방향으로 하늘색 레이저 발사 → 선 위의 모든 적에게 공격력 20% + 마법 50% 피해. 쿨타임 cool_ab 3초
 *   레이저가 끝난 지점에 흰색 다이아몬드 표식이 5초 동안 남음.
 *   [앉기 + F] 표식으로 순간이동. 쿨타임 cool_ac 40초
 * 애드온 3개 (271, 사용자) : 유리구슬 (벽에 2번 반사, 한 발에 대상마다 피해 한 번) · 어그러진 총구 (피해 −30%, 0.1초 뒤 한 발 더) · 전류탄환 (90번 감전, II 까지)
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
    private static final Patch.Val BOUNCE_MAX = Patch.ofInt(37, "addon", "bounce_max", 2, "유리구슬 : 반사 횟수");
    private static final Patch.Val TWIN_DAMAGE = Patch.of(37, "addon", "twin_damage", 0.7, "어그러진 총구 : 피해 배율");
    private static final Patch.Val TWIN_TICKS = Patch.ofInt(37, "addon", "twin_ticks", 2, "어그러진 총구 : 두 번째 발까지");
    private static final Patch.Val SHOCK_MAX = Patch.ofInt(37, "addon", "shock_max", 2, "전류탄환 : 올릴 수 있는 감전 단계");
    // ===== 여기까지 =====
    private static final int MARBLE = 0, TWIN = 1, SHOCK = 2;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("유리구슬", Material.GLASS, "레이저가 벽에 2번까지 반사된다.", "한 발은 같은 대상에게 피해를 한 번만 준다."),
            AddOn.of("어그러진 총구", Material.LIGHTNING_ROD, "피해가 30% 줄어들지만", "쏘고 0.1초 뒤 그때 바라보는 방향으로 한 발 더 쏜다."),
            AddOn.of("전류탄환", Material.COPPER_INGOT, "맞힌 대상에게 감전을 걸고 한 단계씩 올린다.", "감전 II 까지만 올릴 수 있다.", "감전 I : 180초. 맞으면 약화 1초, 점프 X 1초", "감전 II : 120초. 맞으면 약화 2초, 점프 X 1초", "3초마다 20% 확률로 2초 동안 모든 엔티티를 볼 수 없다."));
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
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private static boolean has(Player p, int addOn) {
        return AddOns.on(p, 37, addOn);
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

    /** 레이저가 지나는 점들 : 눈앞 → (반사한 곳) → 끝. 사거리는 모두 합쳐서 셈 */
    private List<Vector> path(Player p, boolean firing) {
        Location eye = p.getEyeLocation();
        World world = eye.getWorld();
        Vector dir = eye.getDirection(), at = eye.toVector();
        List<Vector> points = new ArrayList<>();
        points.add(at.clone().add(dir.clone().multiply(0.6)));
        double left = range(p);
        int bounces = has(p, MARBLE) ? BOUNCE_MAX.i() : 0;
        while (true) {
            if (firing) left = WaterShot.clip(world, at, dir, left);
            RayTraceResult hit = left <= 1e-6 ? null : world.rayTraceBlocks(at.toLocation(world), dir, left, FluidCollisionMode.NEVER, true);
            if (hit == null) {
                points.add(at.clone().add(dir.clone().multiply(Math.max(0, left))));
                return points;
            }
            Vector end = hit.getHitPosition();
            points.add(end);
            left -= at.distance(end);
            if (bounces-- <= 0 || left <= 0.05 || hit.getHitBlockFace() == null) return points;
            Vector n = hit.getHitBlockFace().getDirection();
            double into = dir.dot(n);
            if (into >= 0) return points;
            dir = dir.clone().subtract(n.clone().multiply(2 * into)).normalize();
            at = end.clone().add(n.multiply(0.02));
        }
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
                if (++t < AIM_TICKS.i()) {
                    List<Vector> path = path(p, false);
                    for (int i = 1; i < path.size(); i++) line(p.getWorld(), path.get(i - 1), path.get(i), 0.35, AIM, null);   // 흰색 예고선
                    if (t % 10 == 0) p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.2f + t * 0.02f);
                    return;
                }
                cancel();
                aiming.remove(uuid);
                boolean twin = has(p, TWIN);
                double mult = twin ? TWIN_DAMAGE.d() : 1;
                fire(p, mult);
                if (twin) plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline() && !p.isDead() && plugin.getAbilityManager().getAbility(p) == Ability37_Railgun.this) fire(p, mult);
                }, TWIN_TICKS.l());
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void fire(Player p, double mult) {
        World world = p.getWorld();
        List<Vector> path = path(p, true);
        Vector to = path.getLast();
        for (int i = 1; i < path.size(); i++) {
            line(world, path.get(i - 1), path.get(i), 0.25, BEAM, BEAM_CORE);
            if (i < path.size() - 1) world.playSound(path.get(i).toLocation(world), Sound.BLOCK_GLASS_HIT, 0.9f, 1.7f);
        }
        world.spawnParticle(Particle.END_ROD, to.toLocation(world), 15, 0.2, 0.2, 0.2, 0.1);
        world.playSound(p.getLocation(), Sound.ENTITY_WARDEN_SONIC_BOOM, 0.6f, 2.0f);
        world.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1.0f, 2.0f);

        double damage = (StatBridge.getAttackDamage(p) * ATTACK_RATIO.d() + StatBridge.getMagic(p) * AP_RATIO.d()) * mult;
        boolean shock = has(p, SHOCK);
        Set<UUID> hit = new HashSet<>();                    // 반사해도 한 발에 한 번
        for (int i = 1; i < path.size(); i++) {
            Vector from = path.get(i - 1), end = path.get(i), mid = from.clone().add(end).multiply(0.5);
            for (LivingEntity e : world.getNearbyLivingEntities(mid.toLocation(world), from.distance(end) / 2 + 2)) {
                if (!AbilityUtil.canHit(p, e) || AbilityUtil.distanceToSegment(from, end, e) > BEAM_WIDTH.d()) continue;
                if (!hit.add(e.getUniqueId())) continue;
                e.setNoDamageTicks(0);
                if (shock) BulbShock.jolt(p, e, SHOCK_MAX.i());        // 막히면 그 틱의 CC 가 무효라 피해보다 먼저 (90번과 같음)
                AbilityUtil.abilityDamage(e, damage, p);
            }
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
