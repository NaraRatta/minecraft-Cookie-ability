package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 33번 - 성신
 *   [검을 들고 우클릭 + F] 조준점 방향 8m 지점(벽에 막히면 그 앞)에 성신 문양 표식 (4초). 이때 바로 쿨타임 cool_ab 18초 시작.
 *     표식(도는 원 + 성신 문양)은 항상 나를 바라보도록 돌아감
 *     → 0.75초 뒤부터 F : 표식으로 일직선 이동 (지형에 막히면 거기서 멈춤), 표식 제거.
 *          그 뒤 6초 동안 주는 피해 +30%, 피해를 줄 때 근처 적대적 대상 1명에게 70%, 그다음 1명에게 40% 연쇄 피해.
 *          피해를 줄 때마다 지속시간 +1초 (1초에 한 번까지, 최대 +4초)
 *     → 또는 우클릭 : 표식이 폭발하며 사라지고 주변(3m)에 공격력 150% 피해
 */
public class Ability33_Seongsin implements Ability, Listener {

    // ===== 수치 설정 =====
    private static final double MARK_RANGE = 8.0;
    private static final long MARK_MS = 4000;
    private static final long DASH_UNLOCK_MS = 750;
    private static final double COOLDOWN = 18.0;
    private static final double DASH_SPEED = 1.4;           // 이동 속도 (블록/틱)
    private static final long BUFF_MS = 6000;
    private static final double BUFF_BONUS = 0.3;           // 피해 +30%
    private static final double CHAIN_SECOND = 0.7;         // 두 번째 대상 70%
    private static final double CHAIN_THIRD = 0.4;          // 세 번째 대상 40%
    private static final double CHAIN_RANGE = 5.0;
    private static final long EXTEND_MS = 1000;             // 피해 시 +1초
    private static final long EXTEND_MAX_MS = 4000;         // 최대 +4초
    private static final double BURST_RATIO = 1.5;          // 폭발 = 공격력 150%
    private static final double BURST_RADIUS = 3.0;
    private static final Particle.DustOptions STAR = new Particle.DustOptions(Color.fromRGB(0xB9A6FF), 1.2f);
    private static final Particle.DustOptions EMBLEM = new Particle.DustOptions(Color.fromRGB(0xE6E9F2), 0.55f);
    private static final double EMBLEM_HEIGHT = 1.4;        // 문양 높이 (블록)
    private static final double RING_RADIUS = 1.05;         // 문양을 감싸는 원
    /** 성신 문양 (# = 점). 위쪽이 첫 줄 */
    private static final String[] EMBLEM_ROWS = {
            ".........##.........",
            ".........##.........",
            ".....#######........",
            "..####.######.......",
            "...###.######.......",
            "....#####.####......",
            "....#####..####.....",
            ".....####..####.....",
            "......####.###......",
            "..##..########.....#",
            ".###.###############",
            "#####.#############.",
            "#####.########..###.",
            "#.###..######..###..",
            "#..##..######.##....",
            "#...##..####.##.....",
            ".#...#..####.##.....",
            "...#..#..##....##...",
            "..#....#.##.....##..",
            "..#.....###.....##..",
            "..###....##...####..",
            ".....##.#######....."
    };

    private static final class Mark {
        Location at;
        long createdAt;
        BukkitRunnable task;
    }

    private static final class Buff {
        long until;
        long extended;
        long lastExtend;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Mark> marks = new HashMap<>();
    private final Map<UUID, Buff> buffs = new HashMap<>();
    private boolean chaining = false;

    public Ability33_Seongsin(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 33;
    }

    @Override
    public String name() {
        return "성신";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        Mark mark = marks.get(uuid);
        if (mark != null) {
            if (System.currentTimeMillis() - mark.createdAt >= DASH_UNLOCK_MS) dash(player, mark);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player) || !AbilityUtil.isSword(AbilityUtil.mainHand(player))) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        placeMark(player);
        manager.setCooldown(player, Cool.AB, COOLDOWN);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Mark mark = marks.get(player.getUniqueId());
        if (mark == null) return false;
        if (!manager.isFreshRightClick(player) || System.currentTimeMillis() - mark.createdAt < 300) return true;
        explode(player, mark);
        return true;
    }

    // =========================================================================
    // 표식
    // =========================================================================

    private void placeMark(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, dir, MARK_RANGE, FluidCollisionMode.NEVER, true);
        Vector at = hit != null ? hit.getHitPosition().subtract(dir.clone().multiply(0.5)) : eye.toVector().add(dir.multiply(MARK_RANGE));
        Mark m = new Mark();
        m.at = at.toLocation(p.getWorld());
        m.createdAt = System.currentTimeMillis();
        UUID uuid = p.getUniqueId();
        marks.put(uuid, m);
        p.getWorld().playSound(m.at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.2f, 1.6f);

        m.task = new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (System.currentTimeMillis() - m.createdAt > MARK_MS || marks.get(uuid) != m) {
                    if (marks.get(uuid) == m) marks.remove(uuid);
                    cancel();
                    return;
                }
                t++;
                World w = m.at.getWorld();
                Player p2 = plugin.getServer().getPlayer(uuid);
                // 표식이 나를 바라보도록: 표식 → 나 방향에 수직인 평면에 그림
                Vector facing = p2 != null && p2.getWorld().equals(w)
                        ? p2.getEyeLocation().toVector().subtract(m.at.toVector()) : new Vector(0, 0, 1);
                facing.setY(0);
                if (facing.lengthSquared() < 1e-6) facing = new Vector(0, 0, 1);
                facing.normalize();
                Vector right = new Vector(facing.getZ(), 0, -facing.getX()); // 나에게서 봤을 때 오른쪽
                Vector up = new Vector(0, 1, 0);
                // 도는 원
                for (int i = 0; i < 6; i++) {
                    double a = t * 0.15 + Math.PI * 2 * i / 6;
                    Vector p = m.at.toVector().add(right.clone().multiply(Math.cos(a) * RING_RADIUS)).add(up.clone().multiply(Math.sin(a) * RING_RADIUS));
                    w.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, STAR);
                }
                // 성신 문양 (0.2초마다)
                if (t % 4 == 1) drawEmblem(w, m.at.toVector(), right, up);
                if (t % 3 == 0) w.spawnParticle(Particle.END_ROD, m.at, 1, 0.1, 0.1, 0.1, 0.01);
                if (p2 != null) plugin.getAbilityManager().showActionBar(p2);
            }
        };
        m.task.runTaskTimer(plugin, 0L, 1L);
    }

    private static void drawEmblem(World w, Vector center, Vector right, Vector up) {
        int rowsN = EMBLEM_ROWS.length;
        double cell = EMBLEM_HEIGHT / rowsN;
        int cols = EMBLEM_ROWS[0].length();
        for (int y = 0; y < rowsN; y++) {
            String row = EMBLEM_ROWS[y];
            for (int x = 0; x < cols; x++) {
                if (row.charAt(x) != '#') continue;
                double ox = (x - (cols - 1) / 2.0) * cell;
                double oy = ((rowsN - 1) / 2.0 - y) * cell;
                Vector p = center.clone().add(right.clone().multiply(ox)).add(up.clone().multiply(oy));
                w.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, EMBLEM);
            }
        }
    }

    private void removeMark(UUID uuid) {
        Mark m = marks.remove(uuid);
        if (m != null && m.task != null) m.task.cancel();
    }

    private void explode(Player p, Mark m) {
        removeMark(p.getUniqueId());
        World w = m.at.getWorld();
        double damage = StatBridge.getAttackDamage(p) * BURST_RATIO;
        for (LivingEntity e : w.getNearbyLivingEntities(m.at, BURST_RADIUS)) {
            if (!AbilityUtil.canHit(p, e) || AbilityUtil.distanceToBody(m.at.toVector(), e) > BURST_RADIUS) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, damage, p);
        }
        w.spawnParticle(Particle.DUST, m.at, 60, 1.2, 1.2, 1.2, 0, STAR);
        w.spawnParticle(Particle.END_ROD, m.at, 30, 0.3, 0.3, 0.3, 0.2);
        w.playSound(m.at, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.2f, 1.2f);
        w.playSound(m.at, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1.2f, 0.8f);
    }

    private void dash(Player p, Mark m) {
        UUID uuid = p.getUniqueId();
        removeMark(uuid);
        Location target = m.at.clone();
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.4f);
        new BukkitRunnable() {
            private int t = 0;
            private Location last = p.getLocation();
            private int stuck = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || !q.getWorld().equals(target.getWorld())) {
                    cancel();
                    return;
                }
                Vector to = target.toVector().subtract(q.getLocation().add(0, 0.9, 0).toVector());
                boolean arrived = to.length() <= DASH_SPEED;
                // 2026-11-28 : F 를 눌러도 이동 안 하던 버그 — 처음 몇 틱은 서버 위치가 핑만큼 늦게 바뀌어
                //   "2틱 안 움직임 = 막힘" 에 바로 걸려 취소됨 → 5틱 지난 뒤부터, 3틱 연속일 때만 막힘으로
                t++;
                if (q.getLocation().distanceSquared(last) < 0.01) stuck++;
                else stuck = 0;
                last = q.getLocation();
                if (arrived || (t > 5 && stuck >= 3) || t > 40) { // 도착 또는 지형에 막힘
                    q.setVelocity(q.getVelocity().multiply(0.2));
                    q.setFallDistance(0);
                    cancel();
                    startBuff(q);
                    return;
                }
                q.setVelocity(to.normalize().multiply(DASH_SPEED));
                q.setFallDistance(0);
                q.getWorld().spawnParticle(Particle.DUST, q.getLocation().add(0, 1, 0), 3, 0.2, 0.3, 0.2, 0, STAR);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 버프: +30% · 연쇄
    // =========================================================================

    private void startBuff(Player p) {
        Buff b = new Buff();
        b.until = System.currentTimeMillis() + BUFF_MS;
        buffs.put(p.getUniqueId(), b);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private boolean buffed(Player p) {
        Buff b = buffs.get(p.getUniqueId());
        return b != null && b.until > System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeal(EntityDamageByEntityEvent event) {
        if (chaining) return;
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity s) damager = s;
        if (!(damager instanceof Player p) || !buffed(p) || !(event.getEntity() instanceof LivingEntity first) || first == p) return;

        event.setDamage(event.getDamage() * (1 + BUFF_BONUS));
        double base = event.getDamage();

        // 지속시간 +1초 (1초에 한 번, 최대 +4초)
        Buff b = buffs.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (b.extended < EXTEND_MAX_MS && now - b.lastExtend >= 1000) {
            b.until += EXTEND_MS;
            b.extended += EXTEND_MS;
            b.lastExtend = now;
        }

        // 연쇄: 근처 적대적 대상 2명
        Set<UUID> done = new HashSet<>();
        done.add(first.getUniqueId());
        LivingEntity from = first;
        double[] ratios = {CHAIN_SECOND, CHAIN_THIRD};
        for (double ratio : ratios) {
            LivingEntity next = nearestEnemy(from, done);
            if (next == null) break;
            done.add(next.getUniqueId());
            line(from.getLocation().add(0, 1, 0), next.getLocation().add(0, 1, 0));
            chaining = true;
            try {
                next.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(next, base * ratio, p);
            } finally {
                chaining = false;
            }
            from = next;
        }
    }

    private static LivingEntity nearestEnemy(LivingEntity from, Set<UUID> exclude) {
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity e : from.getWorld().getNearbyLivingEntities(from.getLocation(), CHAIN_RANGE)) {
            if (!(e instanceof Enemy) || e.isDead() || exclude.contains(e.getUniqueId())) continue;
            double d = e.getLocation().distanceSquared(from.getLocation());
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        return best;
    }

    private static void line(Location a, Location b) {
        Vector d = b.toVector().subtract(a.toVector());
        double len = d.length();
        if (len < 0.01) return;
        d.multiply(1 / len);
        for (double t = 0; t <= len; t += 0.3) {
            Location p = a.clone().add(d.clone().multiply(t));
            a.getWorld().spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, STAR);
        }
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        Buff b = buffs.get(player.getUniqueId());
        if (b == null) return;
        if (b.until <= System.currentTimeMillis()) {
            buffs.remove(player.getUniqueId());
            return;
        }
        if (Math.random() < 0.3) player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 1, 0.3, 0.5, 0.3, 0, STAR);
        manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        long now = System.currentTimeMillis();
        Mark m = marks.get(player.getUniqueId());
        Buff b = buffs.get(player.getUniqueId());
        StringBuilder text = new StringBuilder();
        if (m != null) text.append("표식 ").append(Cool.format(Math.max(0, (MARK_MS - (now - m.createdAt)) / 1000.0)))
                .append("s  F: 이동  우클릭: 폭발");
        else if (b != null && b.until > now) text.append("성신 ").append(Cool.format((b.until - now) / 1000.0)).append("s");
        double ab = manager.get(player, Cool.AB);
        if (ab > 0) text.append(text.isEmpty() ? "" : "  |  ").append("쿨타임 ").append(Cool.format(ab)).append("s");
        if (text.isEmpty()) return null;
        return Component.text(text.toString(), NamedTextColor.LIGHT_PURPLE);
    }

    @Override
    public void clear(UUID uuid) {
        removeMark(uuid);
        buffs.remove(uuid);
    }
}
