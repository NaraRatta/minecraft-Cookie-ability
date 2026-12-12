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
import org.bukkit.inventory.ItemStack;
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
 *   성신 연격 (2026-12-07 사용자) : 표식으로 이동한 뒤 버프 동안 평타 = 5연타 (간격 = 공격 속도, 괄호 = 시전 시간, 사정거리 = 공격 사거리 기준)
 *     1타 찌르기 +17% · 100% (0.15초) / 2타 오른쪽 뒤에서 시계 방향 300도 +10% · 110% (0.2초) / 3타 400도 +10% · 135% (0.2초)
 *     4타 나를 감싼 원 두 개 X 자 +15% · 220% (후딜 +0.3초) / 5타 일자 돌진 +30% · 235% (0.3초, 후딜 +0.65초 고정)
 *     우클릭 = 강공격 (평타 시전 · 후딜 중 X, 연타 숫자 처음부터) : 0.1초 뒤 앞 180도 X 자, +15% · 200%, 2초에 한 번
 */
public class Ability33_Seongsin implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(33, "right F", "cooldown", 18.0, "COOLDOWN");
    private static final Patch.Val MARK_RANGE = Patch.of(33, "right F", "mark_range", 8.0, "MARK_RANGE");
    private static final Patch.Val MARK_MS = Patch.ofInt(33, "right F", "mark_ms", 4000, "MARK_MS");
    private static final Patch.Val DASH_UNLOCK_MS = Patch.ofInt(33, "F move", "dash_unlock_ms", 750, "DASH_UNLOCK_MS");
    private static final Patch.Val DASH_SPEED = Patch.of(33, "F move", "dash_speed", 1.4, "이동 속도 (블록/틱)");
    private static final Patch.Val BUFF_MS = Patch.ofInt(33, "F move", "buff_ms", 6000, "BUFF_MS");
    private static final Patch.Val BUFF_BONUS = Patch.of(33, "F move", "buff_bonus", 0.3, "피해 +30%");
    private static final Patch.Val CHAIN_SECOND = Patch.of(33, "F move", "chain_second", 0.7, "두 번째 대상 70%");
    private static final Patch.Val CHAIN_THIRD = Patch.of(33, "F move", "chain_third", 0.4, "세 번째 대상 40%");
    private static final Patch.Val CHAIN_RANGE = Patch.of(33, "F move", "chain_range", 5.0, "CHAIN_RANGE");
    private static final Patch.Val EXTEND_MS = Patch.ofInt(33, "F move", "extend_ms", 1000, "피해 시 +1초");
    private static final Patch.Val EXTEND_MAX_MS = Patch.ofInt(33, "F move", "extend_max_ms", 4000, "최대 +4초");
    private static final Patch.Val BURST_RATIO = Patch.of(33, "right burst", "burst_ratio", 1.5, "폭발 = 공격력 150%");
    private static final Patch.Val BURST_RADIUS = Patch.of(33, "right burst", "burst_radius", 3.0, "BURST_RADIUS");
    private static final Patch.Val SWORD_GAP_MS = Patch.ofInt(33, "buff left combo", "sword_gap_ms", 625, "검 공격 간격 (공격 속도 1.6) 기준 → 공격 속도에 맞춰 줄고 늚");
    private static final Patch.Val HIT_RATIO = Patch.ofList(33, "buff left combo", "hit_ratio", new double[]{1.0, 1.1, 1.35, 2.2, 2.35}, "HIT_RATIO");
    private static final Patch.Val HIT_REACH = Patch.ofList(33, "buff left combo", "hit_reach", new double[]{1.17, 1.10, 1.10, 1.15, 1.30}, "사정거리 × (1 + n%)");
    private static final Patch.Val CAST_TICKS = Patch.ofIntList(33, "buff left combo", "cast_ticks", new int[]{3, 4, 4, 4, 6}, "시전 0.15 · 0.2 · 0.2 · 0.2 (4타 — 임의로 정한 값) · 0.3초");
    private static final Patch.Val EXTRA_DELAY_MS = Patch.ofIntList(33, "buff left combo", "extra_delay_ms", new long[]{0, 0, 0, 300, 650}, "4타 후딜 +0.3초, 5타 +0.65초 (고정, 공격 속도 영향 X)");
    private static final Patch.Val COMBO_RESET_MS = Patch.ofInt(33, "buff left combo", "combo_reset_ms", 1500, "다음 타를 이만큼 안 치면 1타부터 — 임의로 정한 값");
    private static final Patch.Val HEAVY_RATIO = Patch.of(33, "buff right heavy", "heavy_ratio", 2.0, "강공격 200%, 사정거리 +15%");
    private static final Patch.Val HEAVY_REACH = Patch.of(33, "buff right heavy", "heavy_reach", 1.15, "강공격 200%, 사정거리 +15%");
    private static final Patch.Val HEAVY_DELAY_TICKS = Patch.ofInt(33, "buff right heavy", "heavy_delay_ticks", 2, "0.1초 뒤");
    private static final Patch.Val HEAVY_GAP_MS = Patch.ofInt(33, "buff right heavy", "heavy_gap_ms", 2000, "2초에 한 번");
    // ===== 여기까지 =====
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
            if (System.currentTimeMillis() - mark.createdAt >= DASH_UNLOCK_MS.l()) dash(player, mark);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player) || !AbilityUtil.isSword(AbilityUtil.mainHand(player))) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        placeMark(player);
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Mark mark = marks.get(player.getUniqueId());
        if (mark == null) {
            if (!buffed(player)) return false;
            if (!manager.isFreshRightClick(player)) return true;
            return heavy(player, manager);                         // 성신 연격 중 우클릭 = 강공격
        }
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
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, dir, MARK_RANGE.d(), FluidCollisionMode.NEVER, true);
        Vector at = hit != null ? hit.getHitPosition().subtract(dir.clone().multiply(0.5)) : eye.toVector().add(dir.multiply(MARK_RANGE.d()));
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
                if (System.currentTimeMillis() - m.createdAt > MARK_MS.l() || marks.get(uuid) != m) {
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
        double damage = StatBridge.getAttackDamage(p) * BURST_RATIO.d();
        for (LivingEntity e : w.getNearbyLivingEntities(m.at, BURST_RADIUS.d())) {
            if (!AbilityUtil.canHit(p, e) || AbilityUtil.distanceToBody(m.at.toVector(), e) > BURST_RADIUS.d()) continue;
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
                boolean arrived = to.length() <= DASH_SPEED.d();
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
                q.setVelocity(to.normalize().multiply(DASH_SPEED.d()));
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
        b.until = System.currentTimeMillis() + BUFF_MS.l();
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

        event.setDamage(event.getDamage() * (1 + BUFF_BONUS.d()));
        double base = event.getDamage();

        // 지속시간 +1초 (1초에 한 번, 최대 +4초)
        Buff b = buffs.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (b.extended < EXTEND_MAX_MS.l() && now - b.lastExtend >= 1000) {
            b.until += EXTEND_MS.l();
            b.extended += EXTEND_MS.l();
            b.lastExtend = now;
        }

        // 연쇄: 근처 적대적 대상 2명
        Set<UUID> done = new HashSet<>();
        done.add(first.getUniqueId());
        LivingEntity from = first;
        double[] ratios = {CHAIN_SECOND.d(), CHAIN_THIRD.d()};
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
        for (LivingEntity e : from.getWorld().getNearbyLivingEntities(from.getLocation(), CHAIN_RANGE.d())) {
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
    // 성신 연격 (2026-12-07 사용자) : 표식으로 이동한 뒤 (버프 동안) 평타가 5연타로 바뀜, 우클릭 = 강공격
    // =========================================================================

    private static final double SPIN_FROM = 135;                           // 2 · 3타 : 오른쪽 뒤 (앞 = 0, 오른쪽 = +90) 에서
    private static final double[] SPIN_DEG = {0, 300, 400};                //   시계 방향으로 300 · 400도
    private static final double THRUST_WIDTH = 0.6;                        // 1타 찌르기 판정 폭 (반) — 임의로 정한 값
    private static final double HEIGHT_BAND = 1.8;                         // 회전 · X 베기 위아래 판정 (발 기준 ±) — 임의로 정한 값
    private static final double DASH_PAD = 0.8;                            // 5타 돌진 판정 여유 — 임의로 정한 값
    private static final double HEAVY_TILT = 0.9;                          // X 자 기울기 (블록) — 임의로 정한 값
    private static final Particle.DustOptions BLADE = new Particle.DustOptions(Color.fromRGB(0xF2EEFF), 0.9f);

    private static final class Combo {
        int step;               // 다음에 칠 타 (0 = 1타)
        long ready;             // 다음 좌클릭 가능 시각
        long resetAt;           // 이때까지 안 치면 1타부터
        long heavyReady;
        boolean busy;           // 시전 중
        BukkitRunnable task;
    }

    private final Map<UUID, Combo> combos = new HashMap<>();

    private Combo combo(Player p) {
        return combos.computeIfAbsent(p.getUniqueId(), k -> new Combo());
    }

    private static double reach(Player p) {
        var a = p.getAttribute(org.bukkit.attribute.Attribute.ENTITY_INTERACTION_RANGE);
        return a == null ? 3 : a.getValue();
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        if (!buffed(player)) return false;
        Combo c = combo(player);
        long now = System.currentTimeMillis();
        if (c.busy || now < c.ready) return true;                 // 시전 · 후딜 중 = 원래 공격도 막음
        if (now > c.resetAt) c.step = 0;
        int s = c.step;
        c.step = (s + 1) % 5;
        long cast = CAST_TICKS.i(s) * 50L;
        c.ready = now + Math.max(cast, AbilityUtil.attackInterval(player, SWORD_GAP_MS.l())) + EXTRA_DELAY_MS.l(s);
        c.resetAt = c.ready + COMBO_RESET_MS.l();
        swing(player, c, s);
        manager.showActionBar(player);
        return true;
    }

    /** 우클릭 강공격 : 0.1초 뒤 앞 180도 X 자 베기. 연타 숫자는 처음부터 */
    private boolean heavy(Player p, AbilityManager manager) {
        Combo c = combo(p);
        long now = System.currentTimeMillis();
        if (c.busy || now < c.ready) return true;                 // 평타 시전 · 후딜 중 X
        if (now < c.heavyReady) {
            manager.coolSound(p);
            return true;
        }
        c.step = 0;
        c.heavyReady = now + HEAVY_GAP_MS.l();
        c.ready = now + Math.max(HEAVY_DELAY_TICKS.i() * 50L, AbilityUtil.attackInterval(p, SWORD_GAP_MS.l()));
        c.resetAt = c.ready + COMBO_RESET_MS.l();
        c.busy = true;
        double atk = StatBridge.getAttackDamage(p);
        ItemStack weapon = AbilityUtil.mainHand(p).clone();
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.6f);
        c.task = new BukkitRunnable() {
            @Override
            public void run() {
                c.busy = false;
                if (!p.isOnline() || p.isDead()) return;
                double radius = reach(p) * HEAVY_REACH.d();
                Location base = p.getLocation();
                World w = p.getWorld();
                for (int k = 0; k <= 36; k++) {
                    double a = -90 + 5 * k;
                    Vector d = dir(f, r, a);
                    for (double fr : new double[]{0.6, 0.85, 1.0}) {
                        for (int sgn = -1; sgn <= 1; sgn += 2) {
                            Location at = base.clone().add(0, 1.1 + sgn * HEAVY_TILT * a / 90, 0).add(d.clone().multiply(radius * fr));
                            w.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, fr == 1.0 ? STAR : BLADE);
                        }
                    }
                }
                w.spawnParticle(Particle.SWEEP_ATTACK, base.clone().add(0, 1.1, 0).add(f.clone().multiply(radius * 0.6)), 2, 0.4, 0.2, 0.4, 0);
                w.playSound(base, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.7f);
                w.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1.4f);
                for (LivingEntity e : w.getNearbyLivingEntities(base, radius + 2)) {
                    if (!AbilityUtil.canHit(p, e) || !inBand(base, e)) continue;
                    if (AbilityUtil.distanceToBody(base.toVector().add(new Vector(0, 1, 0)), e) > radius) continue;
                    double ang = angleOf(base, e, f, r);
                    if (Math.abs(ang) > 90) continue;
                    hurt(p, e, atk * HEAVY_RATIO.d(), weapon);
                }
            }
        };
        c.task.runTaskLater(plugin, HEAVY_DELAY_TICKS.i());
        manager.showActionBar(p);
        return true;
    }

    private void swing(Player p, Combo c, int s) {
        c.busy = true;
        double atk = StatBridge.getAttackDamage(p);
        ItemStack weapon = AbilityUtil.mainHand(p).clone();
        double radius = reach(p) * HIT_REACH.d(s);
        double ratio = HIT_RATIO.d(s);
        int total = CAST_TICKS.i(s);
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
        Vector look = p.getEyeLocation().getDirection().normalize();
        Set<UUID> hit = new HashSet<>();
        World w = p.getWorld();
        p.swingMainHand();
        switch (s) {
            case 0 -> w.playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 0.8f, 1.6f);
            case 1, 2 -> w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, s == 1 ? 1.2f : 1.0f);
            case 3 -> w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.8f);
            default -> w.playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1f, 1.6f);
        }
        c.task = new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || !p.getWorld().equals(w)) {
                    c.busy = false;
                    cancel();
                    return;
                }
                tick++;
                switch (s) {
                    case 0 -> thrust(p, look, radius, tick, total, atk * ratio, weapon, hit);
                    case 1, 2 -> spin(p, f, r, radius, SPIN_DEG[s], tick, total, atk * ratio, weapon, hit);
                    case 3 -> cross(p, f, r, radius, tick, total, atk * ratio, weapon, hit);
                    default -> dashHit(p, f, radius, tick, total, atk * ratio, weapon, hit);
                }
                if (tick >= total) {
                    c.busy = false;
                    if (s == 4) {
                        p.setVelocity(p.getVelocity().multiply(0.2));
                        p.setFallDistance(0);
                    }
                    cancel();
                }
            }
        };
        c.task.runTaskTimer(plugin, 0L, 1L);
    }

    /** 1타 : 시선 방향 찌르기, 틱마다 앞으로 뻗음 */
    private void thrust(Player p, Vector look, double len, int tick, int total, double dmg, ItemStack weapon, Set<UUID> hit) {
        Vector eye = p.getEyeLocation().toVector();
        double from = len * (tick - 1) / total, to = len * tick / total;
        World w = p.getWorld();
        for (double d = Math.max(0.6, from); d <= to; d += 0.2) {
            w.spawnParticle(Particle.DUST, eye.clone().add(look.clone().multiply(d)).toLocation(w), 1, 0.02, 0.02, 0.02, 0, d > len - 0.5 ? STAR : BLADE);
        }
        if (tick == total) w.spawnParticle(Particle.END_ROD, eye.clone().add(look.clone().multiply(len)).toLocation(w), 3, 0.05, 0.05, 0.05, 0.02);
        Vector end = eye.clone().add(look.clone().multiply(to));
        for (LivingEntity e : w.getNearbyLivingEntities(p.getEyeLocation(), len + 2)) {
            if (!AbilityUtil.canHit(p, e) || hit.contains(e.getUniqueId())) continue;
            if (AbilityUtil.distanceToSegment(eye, end, e) > THRUST_WIDTH) continue;
            hit.add(e.getUniqueId());
            hurt(p, e, dmg, weapon);
        }
    }

    /** 2 · 3타 : 오른쪽 뒤에서부터 시계 방향으로 deg 도 회전 */
    private void spin(Player p, Vector f, Vector r, double radius, double deg, int tick, int total, double dmg, ItemStack weapon, Set<UUID> hit) {
        double a0 = SPIN_FROM + deg * (tick - 1) / total, a1 = SPIN_FROM + deg * tick / total;
        Location base = p.getLocation();
        World w = p.getWorld();
        for (double a = a0; a <= a1; a += 6) {
            Vector d = dir(f, r, a);
            for (double fr : new double[]{0.55, 0.8, 1.0}) {
                w.spawnParticle(Particle.DUST, base.clone().add(0, 1.1, 0).add(d.clone().multiply(radius * fr)), 1, 0, 0.05, 0, 0, fr == 1.0 ? STAR : BLADE);
            }
        }
        if (tick == total / 2) w.spawnParticle(Particle.SWEEP_ATTACK, base.clone().add(0, 1.1, 0).add(dir(f, r, a1).multiply(radius * 0.7)), 1, 0, 0, 0, 0);
        for (LivingEntity e : w.getNearbyLivingEntities(base, radius + 2)) {
            if (!AbilityUtil.canHit(p, e) || hit.contains(e.getUniqueId()) || !inBand(base, e)) continue;
            if (AbilityUtil.distanceToBody(base.toVector().add(new Vector(0, 1, 0)), e) > radius) continue;
            if (!inArc(angleOf(base, e, f, r), a0, a1)) continue;
            hit.add(e.getUniqueId());
            hurt(p, e, dmg, weapon);
        }
    }

    /** 4타 : 나를 감싸는 원 두 개가 X 자로 엇갈림. 다 그린 순간 원 안 모두 */
    private void cross(Player p, Vector f, Vector r, double radius, int tick, int total, double dmg, ItemStack weapon, Set<UUID> hit) {
        Location base = p.getLocation();
        World w = p.getWorld();
        double a0 = 360.0 * (tick - 1) / total, a1 = 360.0 * tick / total;
        for (double a = a0; a <= a1; a += 6) {
            Vector d = dir(f, r, a);
            double side = Math.sin(Math.toRadians(a));      // 오른쪽 = +1, 왼쪽 = −1
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                Location at = base.clone().add(0, 1.1 + sgn * side * HEAVY_TILT * 1.3, 0).add(d.clone().multiply(radius));
                w.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, STAR);
                w.spawnParticle(Particle.DUST, base.clone().add(0, 1.1 + sgn * side * HEAVY_TILT, 0).add(d.clone().multiply(radius * 0.7)), 1, 0, 0, 0, 0, BLADE);
            }
        }
        if (tick < total) return;
        w.spawnParticle(Particle.SWEEP_ATTACK, base.clone().add(0, 1.1, 0), 4, radius * 0.5, 0.3, radius * 0.5, 0);
        w.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        for (LivingEntity e : w.getNearbyLivingEntities(base, radius + 2)) {
            if (!AbilityUtil.canHit(p, e) || hit.contains(e.getUniqueId()) || !inBand(base, e)) continue;
            if (AbilityUtil.distanceToBody(base.toVector().add(new Vector(0, 1, 0)), e) > radius) continue;
            hit.add(e.getUniqueId());
            hurt(p, e, dmg, weapon);
        }
    }

    /** 5타 : 앞으로 일자 돌진 (내가 움직임), 지나간 대상마다 */
    private void dashHit(Player p, Vector f, double dist, int tick, int total, double dmg, ItemStack weapon, Set<UUID> hit) {
        World w = p.getWorld();
        double step = dist / total;
        Vector move = f.clone().multiply(step);
        org.bukkit.util.BoundingBox box = p.getBoundingBox();
        boolean free = AbilityUtil.canFit(w, box, f.clone().multiply(Math.min(step, 0.4)));
        org.bukkit.util.BoundingBox sweep = box.clone().union(box.clone().shift(move)).expand(DASH_PAD);
        for (Entity en : w.getNearbyEntities(sweep)) {
            if (!(en instanceof LivingEntity e) || !AbilityUtil.canHit(p, e) || !hit.add(e.getUniqueId())) continue;
            hurt(p, e, dmg, weapon);
        }
        Location at = p.getLocation().add(0, 1, 0);
        for (double d = 0; d <= step; d += 0.25) w.spawnParticle(Particle.DUST, at.clone().add(f.clone().multiply(d)), 1, 0.05, 0.05, 0.05, 0, d == 0 ? STAR : BLADE);
        w.spawnParticle(Particle.END_ROD, at, 2, 0.2, 0.2, 0.2, 0.01);
        if (free && !org.ratta.minecraftCookieAbility.ability.Root.isRooted(p)) {
            p.setVelocity(move.setY(Math.max(p.getVelocity().getY(), 0)));
            p.setFallDistance(0);
        }
    }

    /** 앞 = 0, 오른쪽 = +90 */
    private static Vector dir(Vector f, Vector r, double deg) {
        double a = Math.toRadians(deg);
        return f.clone().multiply(Math.cos(a)).add(r.clone().multiply(Math.sin(a)));
    }

    private static double angleOf(Location base, LivingEntity e, Vector f, Vector r) {
        Vector to = e.getLocation().toVector().subtract(base.toVector()).setY(0);
        if (to.lengthSquared() < 1e-6) return 0;
        return Math.toDegrees(Math.atan2(to.dot(r), to.dot(f)));
    }

    /** a 가 [a0, a1] (360 넘어도) 안인지 */
    private static boolean inArc(double a, double a0, double a1) {
        for (int k = -1; k <= 2; k++) {
            double v = a + 360 * k;
            if (v >= a0 - 1e-6 && v <= a1 + 1e-6) return true;
        }
        return false;
    }

    private static boolean inBand(Location base, LivingEntity e) {
        double y0 = e.getLocation().getY(), y1 = y0 + e.getHeight();
        return y1 >= base.getY() - HEIGHT_BAND + 1 && y0 <= base.getY() + HEIGHT_BAND + 1;
    }

    private static void hurt(Player p, LivingEntity e, double dmg, ItemStack weapon) {
        e.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(e, dmg, p, weapon);
        e.getWorld().spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() / 2, 0), 6, 0.3, 0.4, 0.3, 0.15);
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
        if (m != null) text.append("표식 ").append(Cool.format(Math.max(0, (MARK_MS.l() - (now - m.createdAt)) / 1000.0)))
                .append("s  F: 이동  우클릭: 폭발");
        else if (b != null && b.until > now) {
            text.append("성신 ").append(Cool.format((b.until - now) / 1000.0)).append("s");
            Combo c = combos.get(player.getUniqueId());
            int next = c == null || now > c.resetAt ? 1 : c.step + 1;
            text.append("  ").append(next).append("타");
            if (c != null && now < c.heavyReady) text.append("  강공격 ").append(Cool.format((c.heavyReady - now) / 1000.0)).append("s");
        }
        double ab = manager.get(player, Cool.AB);
        if (ab > 0) text.append(text.isEmpty() ? "" : "  |  ").append("쿨타임 ").append(Cool.format(ab)).append("s");
        if (text.isEmpty()) return null;
        return Component.text(text.toString(), NamedTextColor.LIGHT_PURPLE);
    }

    @Override
    public void clear(UUID uuid) {
        removeMark(uuid);
        buffs.remove(uuid);
        Combo c = combos.remove(uuid);
        if (c != null && c.task != null) c.task.cancel();
    }
}
