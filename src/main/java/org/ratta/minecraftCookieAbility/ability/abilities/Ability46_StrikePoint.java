package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.bukkit.event.player.PlayerItemHeldEvent;
import com.destroystokyo.paper.profile.PlayerProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 46번 - 타격지점
 *   [우클릭 + F] 조준 모드 (우클릭 - 거리증가 | 좌클릭 - 설치 | F - 취소 | 앉기 - 줄이기), 최대 20m.
 *       좌클릭 = 하늘색 타격지점 설치 (1토큰). 토큰 8개, 16초마다 1개 충전 (기술가속 적용).
 *       첫 지점: 내 위치 기준, 설치유예 30초 시작. 다음 지점: 마지막 지점 기준 (내가 바라보는 방향 그대로), 흰 선으로 이어짐.
 *       조준은 지형을 따라감 (언덕·높이 차이에 막히지 않음, 거리 = 수평 거리). 지점은 바닥에서 최대 4m 높이까지. 한 묶음에 최대 4개.
 *       새로 시작해도 이전 묶음은 남아 있음.
 *   [앉기 + F] (설치유예 중) 1→2→3→4→1 로 하늘색 빛줄기 연결, 지점은 초록 원. 4개를 다 놓거나 설치유예가 끝나도 자동 연결.
 *       연결되면 각 지점에 45초 + 마법 3당 1초 카운트 (벽 너머 X, 10m 안에서만 보임).
 *       3개 이상이면 10초마다 삼각형·사각형 안(지점 최저~최고 높이)의 엔티티에게 발광 4초 (선을 따라 빛이 퍼지는 이펙트 + 소리). 1~2개는 선만.
 *   [Q] 굴러가유 (2토큰, 15초마다 1개 충전, 기술가속 적용) : 바라보는 방향 5m 안의 내 선(또는 지점 1개)에 머리를 올려 굴러감.
 *       3인칭 (43번과 같은 카메라). 속도 초당 3m → 1초에 걸쳐 12m, 달리기 중 이동속도의 200% 추가. 끝에서 멈추지 않음.
 *       굴러가는 중 Q = 다른 선으로 옮겨 타기. 설치유예 중에도 가능.
 *       [점프] 그 자리에서 나옴 (막혀 있으면 3m 안의 빈자리, 없으면 "유효한 지점이 아닙니다.")
 *           → 이동속도 +140%, 1블록 오르기 (5초 + 마법 10당 1초), 주변 4m + 마법 10당 1m 엔티티 발광 10초.
 *       타격지점이 사라지면 그 자리로 나옴. 굴러가는 중에도 우클릭+F 설치 · 앉기+F 연결 가능 (내 머리 위치 기준).
 *   패시브 : 평타가 다 찼을 때 허공 좌클릭 → 기본 사거리 + 4m + 마법 10당 1m 안의 발광 엔티티에게
 *       발광 3초 감소 + 지금 공격력·무기 효과 그대로 평타 (벽을 때려도 적용).
 */
public class Ability46_StrikePoint implements Ability, Listener {

    // ===== 수치 설정 : 타격지점 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_TOKENS = Patch.ofInt(46, "right F", "max_tokens", 8, "MAX_TOKENS");
    private static final Patch.Val TOKEN_SECONDS = Patch.of(46, "right F", "token_seconds", 16.0, "TOKEN_SECONDS");
    private static final Patch.Val MAX_POINTS = Patch.ofInt(46, "right F", "max_points", 4, "MAX_POINTS");
    private static final Patch.Val AIM_START = Patch.of(46, "right F", "aim_start", 3.0, "45번과 같음");
    private static final Patch.Val AIM_MIN = Patch.of(46, "right F", "aim_min", 1.0, "앉기로 줄일 수 있는 최소 거리 (임의)");
    private static final Patch.Val AIM_MAX = Patch.of(46, "right F", "aim_max", 20.0, "AIM_MAX");
    private static final Patch.Val AIM_STEP_PER_TICK = Patch.of(46, "right F", "aim_step_per_tick", 0.5, "초당 10m (45번과 같음)");
    private static final Patch.Val MAX_HEIGHT = Patch.of(46, "right F", "max_height", 4.0, "바닥에서 최대 4m");
    private static final Patch.Val SETUP_MS = Patch.ofInt(46, "right F", "setup_ms", 30_000, "설치유예 30초");
    private static final Patch.Val COUNT_BASE = Patch.of(46, "sit F", "count_base", 45.0, "COUNT_BASE");
    private static final Patch.Val COUNT_PER_AP = Patch.ofInt(46, "sit F", "count_per_ap", 3, "마법 3당 +1초");
    private static final Patch.Val COUNTER_VIEW = Patch.of(46, "sit F", "counter_view", 10.0, "카운트가 보이는 거리");
    private static final Patch.Val GLOW_INTERVAL_MS = Patch.ofInt(46, "sit F", "glow_interval_ms", 10_000, "GLOW_INTERVAL_MS");
    private static final Patch.Val AREA_GLOW_TICKS = Patch.ofInt(46, "sit F", "area_glow_ticks", 80, "4초");
    private static final Patch.Val ROLL_MAX_TOKENS = Patch.ofInt(46, "Q roll", "roll_max_tokens", 2, "ROLL_MAX_TOKENS");
    private static final Patch.Val ROLL_TOKEN_SECONDS = Patch.of(46, "Q roll", "roll_token_seconds", 15.0, "ROLL_TOKEN_SECONDS");
    private static final Patch.Val ROLL_FIND_RANGE = Patch.of(46, "Q roll", "roll_find_range", 5.0, "ROLL_FIND_RANGE");
    private static final Patch.Val ROLL_SPEED_START = Patch.of(46, "Q roll", "roll_speed_start", 3.0, "초당 m");
    private static final Patch.Val ROLL_SPEED_MAX = Patch.of(46, "Q roll", "roll_speed_max", 12.0, "ROLL_SPEED_MAX");
    private static final Patch.Val ROLL_ACCEL_SECONDS = Patch.of(46, "Q roll", "roll_accel_seconds", 1.0, "ROLL_ACCEL_SECONDS");
    private static final Patch.Val SPRINT_BONUS = Patch.of(46, "Q roll", "sprint_bonus", 2.0, "이동속도의 200%");
    private static final Patch.Val BUFF_BASE = Patch.of(46, "roll jump", "buff_base", 5.0, "BUFF_BASE");
    private static final Patch.Val BUFF_PER_AP = Patch.ofInt(46, "roll jump", "buff_per_ap", 10, "마법 10당 +1초");
    private static final Patch.Val BUFF_SPEED = Patch.of(46, "roll jump", "buff_speed", 1.4, "+140%");
    private static final Patch.Val BUFF_STEP = Patch.of(46, "roll jump", "buff_step", 0.4, "0.6 → 1.0 블록");
    private static final Patch.Val EXIT_GLOW_BASE = Patch.of(46, "roll jump", "exit_glow_base", 4.0, "EXIT_GLOW_BASE");
    private static final Patch.Val EXIT_GLOW_PER_AP = Patch.ofInt(46, "roll jump", "exit_glow_per_ap", 10, "마법 10당 +1m");
    private static final Patch.Val EXIT_GLOW_TICKS = Patch.ofInt(46, "roll jump", "exit_glow_ticks", 200, "10초");
    private static final Patch.Val PASSIVE_EXTRA_RANGE = Patch.of(46, "passive", "passive_extra_range", 4.0, "PASSIVE_EXTRA_RANGE");
    private static final Patch.Val PASSIVE_PER_AP = Patch.ofInt(46, "passive", "passive_per_ap", 10, "마법 10당 +1m");
    private static final Patch.Val PASSIVE_GLOW_CUT = Patch.ofInt(46, "passive", "passive_glow_cut", 60, "발광 3초 감소");
    private static final Patch.Val ATTACK_READY = Patch.of(46, "passive", "attack_ready", 0.9, "평타 게이지 90% 이상이면 \"다 찬 것\"");
    // ===== 여기까지 =====
    private static final double SCAN_UP = 6.0;              // 기대 높이 위로 바닥을 찾는 범위
    private static final double SCAN_DOWN = 24.0;           // 아래로 바닥을 찾는 범위
    // ===== 수치 설정 : 굴러가유 =====
    private static final double ROLL_FIND_TOLERANCE = 1.2;  // 조준선과 선 사이 허용 거리 (임의)
    private static final double SPEED_PER_ATTRIBUTE = 2.16 * 20;  // 이동속도 속성 0.1 ≈ 초당 4.32m
    private static final double HEAD_RADIUS = 0.25;
    private static final double EXIT_SEARCH = 3.0;
    // ===== 수치 설정 : 패시브 =====
    // ===== 카메라 (43번과 같음) =====
    private static final double CAM_DIST = 7.0;
    private static final double CAM_PIVOT_Y = 0.6;
    private static final long GUI_DROP_WINDOW_MS = 100;

    // 색 : 설치유예 중 지점 = 하늘색 원, 선 = 흰색 / 연결 후 지점 = 초록 원, 선 = 하늘색
    private static final Particle.DustOptions POINT_SKY = new Particle.DustOptions(Color.fromRGB(0x7FD4FF), 0.7f);
    private static final Particle.DustOptions POINT_GREEN = new Particle.DustOptions(Color.fromRGB(0x6CFF8A), 0.7f);
    private static final Particle.DustOptions LINE_WHITE = new Particle.DustOptions(Color.fromRGB(0xFFFFFF), 0.6f);
    private static final Particle.DustOptions LINE_SKY = new Particle.DustOptions(Color.fromRGB(0x7FD4FF), 0.75f);
    private static final Particle.DustOptions PULSE = new Particle.DustOptions(Color.fromRGB(0xE6F8FF), 1.5f);
    private static final Particle.DustOptions AIM_MARK = new Particle.DustOptions(Color.fromRGB(0x7FD4FF), 0.6f);
    private static final Particle.DustOptions AIM_PREVIEW = new Particle.DustOptions(Color.fromRGB(0xFFFFFF), 0.45f);
    private static final double RING_RADIUS = 0.45;
    private static final int RING_POINTS = 18;
    private static final double LINE_STEP = 0.3;
    private static final int PULSE_TICKS = 12;              // 빛이 선을 따라 퍼지는 시간 (0.6초)

    /** 타격지점 한 묶음 (최대 4개) */
    private static final class Pattern {
        UUID owner;
        World world;
        final List<Vector> points = new ArrayList<>();
        final List<TextDisplay> counters = new ArrayList<>();
        final List<Set<UUID>> counterViewers = new ArrayList<>();
        boolean linked;
        long setupUntil;
        long countUntil;
        long nextGlowAt;

        /** 선 목록 [시작 번호, 끝 번호] */
        List<int[]> segments() {
            List<int[]> list = new ArrayList<>();
            int n = points.size();
            for (int i = 0; i + 1 < n; i++) list.add(new int[]{i, i + 1});
            if (linked && n >= 3) list.add(new int[]{n - 1, 0});
            return list;
        }

        /** i 번 지점과 이어진 지점들 */
        List<Integer> neighbors(int i) {
            List<Integer> list = new ArrayList<>();
            for (int[] s : segments()) {
                if (s[0] == i) list.add(s[1]);
                else if (s[1] == i) list.add(s[0]);
            }
            return list;
        }
    }

    /** 굴러가는 중 */
    private static final class Roll {
        Pattern pattern;
        int from, to;           // 지금 지나는 선 (from → to). from == to 면 지점 1개에 머무는 중
        double along;           // from 에서부터 간 거리
        long startedAt;
        double spin;            // 머리 굴림 각도 (라디안)
        Vector pos;
        ItemDisplay head;
        ItemDisplay camera;
        double eyeOffset = 1.6;
        PotionEffect prevInvis;
        BukkitRunnable task;
        boolean exitRequested;
    }

    private static final class State {
        int tokens = MAX_TOKENS.i();
        long nextTokenAt;
        int rollTokens = ROLL_MAX_TOKENS.i();
        long nextRollAt;
        // 조준
        boolean aiming;
        double aimDist;
        boolean rcReleased;
        BukkitRunnable aimTask;
        Pattern building;       // 설치유예 중인 묶음
        // 굴러가유
        Roll roll;
        boolean jump;
        boolean sprint;
        long buffUntil;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey buffKey;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Pattern> patterns = new ArrayList<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability46_StrikePoint(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.buffKey = new NamespacedKey(plugin, "strike_point_exit");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                t++;
                if (!patterns.isEmpty()) tickPatterns(t);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 46;
    }

    @Override
    public String name() {
        return "타격지점";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static long hasteMs(Player p, double seconds) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        return (long) (seconds * (1 - haste / 100.0) * 1000);
    }

    private void tickTokens(Player p, State s) {
        long now = System.currentTimeMillis();
        while (s.tokens < MAX_TOKENS.i() && s.nextTokenAt > 0 && now >= s.nextTokenAt) {
            s.tokens++;
            s.nextTokenAt = s.tokens < MAX_TOKENS.i() ? s.nextTokenAt + hasteMs(p, TOKEN_SECONDS.d()) : 0;
        }
        while (s.rollTokens < ROLL_MAX_TOKENS.i() && s.nextRollAt > 0 && now >= s.nextRollAt) {
            s.rollTokens++;
            s.nextRollAt = s.rollTokens < ROLL_MAX_TOKENS.i() ? s.nextRollAt + hasteMs(p, ROLL_TOKEN_SECONDS.d()) : 0;
        }
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.aiming) {                                     // 조준 중 F = 취소
            cancelAim(player, s);
            return true;
        }
        // 굴러가는 중에도 설치·연결 가능
        if (AbilityUtil.isUtilCombo(player)) {              // 앉기 + F = 연결
            if (s.building != null && !s.building.linked) link(s.building);
            else manager.flashError(player, "연결할 타격지점이 없습니다");
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player)) {   // 우클릭 + F = 조준
            tickTokens(player, s);
            if (s.tokens <= 0) {
                manager.flashError(player, "타격지점 토큰이 없습니다");
                return true;
            }
            startAim(player, s, manager);
            return true;
        }
        return s.roll != null;                              // 굴러가는 중 F 는 손 바꾸기 X
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.aiming) {
            confirmAim(player, s, manager);
            return true;
        }
        return s.roll != null;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        return s != null && (s.aiming || s.roll != null);
    }

    // =========================================================================
    // 조준
    // =========================================================================

    private void startAim(Player p, State s, AbilityManager manager) {
        s.aiming = true;
        s.aimDist = AIM_START.d();
        s.rcReleased = false;
        UUID uuid = p.getUniqueId();
        s.aimTask = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !s.aiming) {
                    s.aiming = false;
                    if (q != null) HotbarWheel.restore(q);
                    cancel();
                    return;
                }
                AbilityManager m = plugin.getAbilityManager();
                boolean holding = m.isHoldingRightClick(q);
                if (!holding) s.rcReleased = true;
                else if (s.rcReleased) s.aimDist = Math.min(AIM_MAX.d(), s.aimDist + AIM_STEP_PER_TICK.d());
                if (q.isSneaking()) s.aimDist = Math.max(AIM_MIN.d(), s.aimDist - AIM_STEP_PER_TICK.d());
                Vector origin = aimOrigin(q, s);
                Vector target = aimTarget(q, aimBase(q, s), s.aimDist);
                drawAim(q, origin, target, nextBase(s) != null);
                m.showActionBar(q);
                HotbarWheel.restoreIfIdle(q);
            }
        };
        s.aimTask.runTaskTimer(plugin, 0L, 1L);
        manager.showActionBar(p);
    }

    /** 다음 지점이 이어질 묶음 (설치유예 중이고 4개 미만) */
    private static Pattern nextBase(State s) {
        Pattern b = s.building;
        return b != null && !b.linked && b.points.size() < MAX_POINTS.i() ? b : null;
    }

    /** 조준 시작점 : 첫 지점이면 내 눈, 아니면 마지막 지점 */
    private static Vector aimOrigin(Player p, State s) {
        Pattern b = nextBase(s);
        if (b != null && b.world.equals(p.getWorld())) return b.points.get(b.points.size() - 1).clone().add(new Vector(0, 0.2, 0));
        if (s.roll != null) return s.roll.pos.clone().add(new Vector(0, HEAD_RADIUS, 0));   // 굴러가는 중엔 내 머리 기준
        return p.getEyeLocation().toVector();
    }

    /** 조준 기준 높이 : 첫 지점이면 내 발, 아니면 마지막 지점 */
    private static Vector aimBase(Player p, State s) {
        Pattern b = nextBase(s);
        if (b != null && b.world.equals(p.getWorld())) return b.points.get(b.points.size() - 1).clone();
        if (s.roll != null) return s.roll.pos.clone();
        return p.getLocation().toVector();
    }

    /**
     * 지형을 따라가는 조준 : 바라보는 수평 방향으로 dist m 간 자리의 "서 있을 수 있는 바닥" 을 찾음.
     *   - 언덕·계단처럼 높이가 달라도 막히지 않음 (예전에는 경사면에 부딪혀 멈췄음)
     *   - 위·아래를 보면 기대 높이가 바뀌어서 그 높이에 가장 가까운 바닥을 고름 (실내·동굴·2층도 구분)
     *   - 기대 높이가 바닥보다 높으면 그만큼 띄움 (최대 바닥 + 4m)
     * 바닥이 없으면 null
     */
    private static Vector aimTarget(Player p, Vector base, double dist) {
        World w = p.getWorld();
        Vector look = p.getEyeLocation().getDirection();
        Vector flat = look.clone().setY(0);
        double flatLen = flat.length();
        if (flatLen < 1e-3) flat = AbilityUtil.horizontalForward(p);     // 바로 위·아래를 보면 몸 방향
        else flat.multiply(1 / flatLen);
        double slope = flatLen < 1e-3 ? 0 : look.getY() / flatLen;        // 수평 1m 당 오르내림
        double x = base.getX() + flat.getX() * dist, z = base.getZ() + flat.getZ() * dist;
        double expect = base.getY() + Math.max(-dist - 4, Math.min(dist + 4, slope * dist));

        // 기대 높이 주변 기둥에서 "위가 비어 있는 바닥 윗면" 중 가장 가까운 것
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int top = (int) Math.floor(Math.max(expect, base.getY()) + SCAN_UP);
        int bottom = (int) Math.floor(Math.min(expect, base.getY()) - SCAN_DOWN);
        top = Math.min(top, w.getMaxHeight() - 2);
        bottom = Math.max(bottom, w.getMinHeight());
        Double best = null;
        double bestGap = Double.MAX_VALUE;
        for (int y = top; y >= bottom; y--) {
            Block block = w.getBlockAt(bx, y, bz);
            if (block.isPassable()) continue;
            if (!w.getBlockAt(bx, y + 1, bz).isPassable()) continue;
            double surface = y + Math.max(0.0, block.getBoundingBox().getMaxY() - y);
            if (block.getBoundingBox().getVolume() <= 0) surface = y + 1;
            double gap = Math.abs(surface - expect);
            if (expect >= surface) gap *= 0.5;                             // 위에서 내려다보는 바닥을 조금 더 우선
            if (gap < bestGap) {
                bestGap = gap;
                best = surface;
            }
        }
        if (best == null) return null;
        double y = Math.max(best, Math.min(expect, best + MAX_HEIGHT.d()));
        // 띄운 높이가 천장에 박히면 천장 아래로
        while (y > best && !w.getBlockAt(bx, (int) Math.floor(y), bz).isPassable()) y = Math.max(best, Math.floor(y) - 0.2);
        return new Vector(x, y, z);
    }

    /** 나에게만 보이는 조준 표시 + 이전 지점에서 이어질 회색 미리보기 선 */
    private static void drawAim(Player p, Vector origin, Vector target, boolean preview) {
        if (target == null) return;
        for (int i = 0; i < RING_POINTS; i++) {
            double a = Math.PI * 2 * i / RING_POINTS;
            p.spawnParticle(Particle.DUST, target.getX() + Math.cos(a) * RING_RADIUS, target.getY() + 0.05,
                    target.getZ() + Math.sin(a) * RING_RADIUS, 1, 0, 0, 0, 0, AIM_MARK);
        }
        if (!preview) return;
        Vector d = target.clone().subtract(origin);
        double len = d.length();
        if (len < 0.01) return;
        d.multiply(1 / len);
        for (double t = 0; t <= len; t += 0.5) {
            Vector q = origin.clone().add(d.clone().multiply(t));
            p.spawnParticle(Particle.DUST, q.getX(), q.getY() - 0.05, q.getZ(), 1, 0, 0, 0, 0, AIM_PREVIEW);
        }
    }

    /** 조준 중 마우스 휠 : 움직인 칸 수 × 2m (앞으로 = 연장, 뒤로 = 감소), 멈추면 처음 슬롯으로 되돌림 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWheel(PlayerItemHeldEvent event) {
        Player q = event.getPlayer();
        State s = states.get(q.getUniqueId());
        if (s == null || !s.aiming) return;
        int steps = HotbarWheel.steps(event);
        if (steps == 0) return;
        s.aimDist = Math.max(AIM_MIN.d(), Math.min(AIM_MAX.d(), s.aimDist + steps * HotbarWheel.METERS_PER_STEP));
        plugin.getAbilityManager().showActionBar(q);
    }

    private void cancelAim(Player p, State s) {
        s.aiming = false;
        HotbarWheel.restore(p);
        if (s.aimTask != null) s.aimTask.cancel();
        s.aimTask = null;
        plugin.getAbilityManager().showActionBar(p);
    }

    private void confirmAim(Player p, State s, AbilityManager manager) {
        Vector target = aimTarget(p, aimBase(p, s), s.aimDist);
        if (target == null) {
            manager.flashError(p, "바닥이 없는 곳에는 설치할 수 없습니다");
            return;
        }
        cancelAim(p, s);
        tickTokens(p, s);
        if (s.tokens <= 0) return;
        if (s.tokens >= MAX_TOKENS.i()) s.nextTokenAt = System.currentTimeMillis() + hasteMs(p, TOKEN_SECONDS.d());
        s.tokens--;
        place(p, s, target);
    }

    private void place(Player p, State s, Vector point) {
        Pattern b = nextBase(s);
        if (b == null || !b.world.equals(p.getWorld())) {
            b = new Pattern();
            b.owner = p.getUniqueId();
            b.world = p.getWorld();
            b.setupUntil = System.currentTimeMillis() + SETUP_MS.l();
            patterns.add(b);
            s.building = b;
        }
        b.points.add(point.clone());
        Location at = point.toLocation(b.world);
        ring(b.world, point, RING_RADIUS * 1.6, POINT_SKY, RING_POINTS);
        b.world.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
        if (b.points.size() >= MAX_POINTS.i()) link(b);
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // 연결 · 카운트 · 발광
    // =========================================================================

    private void link(Pattern b) {
        if (b.linked) return;
        b.linked = true;
        Player owner = plugin.getServer().getPlayer(b.owner);
        double magic = owner == null ? 0 : StatBridge.getMagic(owner);
        long now = System.currentTimeMillis();
        b.countUntil = now + (long) ((COUNT_BASE.d() + Math.floor(magic / COUNT_PER_AP.i())) * 1000);
        b.nextGlowAt = now;                         // 연결되자마자 한 번, 이후 10초마다
        for (Vector v : b.points) {
            Location at = v.toLocation(b.world).add(0, 1.0, 0);
            TextDisplay d = b.world.spawn(at, TextDisplay.class, t -> {
                t.setPersistent(false);
                t.setVisibleByDefault(false);
                t.setBillboard(Display.Billboard.CENTER);
                t.setSeeThrough(false);             // 벽 너머로는 안 보임
                t.setShadowed(true);
                t.setDefaultBackground(false);
                t.setBackgroundColor(Color.fromARGB(0x55, 0, 0, 0));
            });
            b.counters.add(d);
            b.counterViewers.add(new HashSet<>());
            b.world.playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.6f);
        }
        if (owner != null) {
            State s = states.get(owner.getUniqueId());
            if (s != null && s.building == b) s.building = null;
        }
    }

    private void removePattern(Pattern b) {
        for (TextDisplay d : b.counters) d.remove();
        patterns.remove(b);
        State s = states.get(b.owner);
        if (s != null) {
            if (s.building == b) s.building = null;
            if (s.roll != null && s.roll.pattern == b) {
                Player p = plugin.getServer().getPlayer(b.owner);
                if (p != null) exitRoll(p, s, true);
            }
        }
    }

    /** 매 틱 : 그리기 · 시간 처리 */
    private void tickPatterns(int t) {
        long now = System.currentTimeMillis();
        for (Pattern b : new ArrayList<>(patterns)) {
            if (!b.linked && now >= b.setupUntil) link(b);
            if (b.linked && now >= b.countUntil) {
                removePattern(b);
                continue;
            }
            if (t % 2 == 0) drawPattern(b, t);
            if (b.linked && t % 2 == 0) updateCounters(b, now);
            if (b.linked && b.points.size() >= 3 && now >= b.nextGlowAt) {
                b.nextGlowAt = now + GLOW_INTERVAL_MS.l();
                glowInside(b);
                playPulse(b);
            }
        }
    }

    /** 지점 = 바닥의 원 / 선 = 일정한 간격의 점선 (흔들림 없이 고정) */
    private void drawPattern(Pattern b, int t) {
        World w = b.world;
        if (t % 4 == 0) {
            for (Vector v : b.points) ring(w, v, RING_RADIUS, b.linked ? POINT_GREEN : POINT_SKY, RING_POINTS);
        }
        if (t % 4 != 2) return;
        for (int[] seg : b.segments()) {
            Vector a = b.points.get(seg[0]), c = b.points.get(seg[1]);
            Vector d = c.clone().subtract(a);
            double len = d.length();
            if (len < 0.01) continue;
            d.multiply(1 / len);
            Particle.DustOptions dust = b.linked ? LINE_SKY : LINE_WHITE;
            // 원 안쪽은 비워서 지점과 선이 겹치지 않게
            for (double s = RING_RADIUS; s <= len - RING_RADIUS + 1e-6; s += LINE_STEP) {
                Vector q = a.clone().add(d.clone().multiply(s));
                w.spawnParticle(Particle.DUST, q.getX(), q.getY() + 0.1, q.getZ(), 1, 0, 0, 0, 0, dust);
            }
        }
    }

    /** 바닥에 평평한 원 */
    private static void ring(World w, Vector center, double radius, Particle.DustOptions dust, int points) {
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            w.spawnParticle(Particle.DUST, center.getX() + Math.cos(a) * radius, center.getY() + 0.08,
                    center.getZ() + Math.sin(a) * radius, 1, 0, 0, 0, 0, dust);
        }
    }

    /** 10초마다 발광을 줄 때 : 각 지점에서 빛이 선을 따라 퍼져 나가 다음 지점에서 만남 + 지점 원이 커졌다 사라짐 */
    private void playPulse(Pattern b) {
        List<int[]> segs = b.segments();
        World w = b.world;
        for (Vector v : b.points) {
            Location at = v.toLocation(w);
            w.playSound(at, Sound.BLOCK_BEACON_POWER_SELECT, 0.7f, 1.6f);
            w.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.6f, 1.3f);
        }
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (!patterns.contains(b) || t++ >= PULSE_TICKS) {
                    cancel();
                    return;
                }
                double f = (double) t / PULSE_TICKS;
                for (int[] seg : segs) {
                    Vector a = b.points.get(seg[0]), c = b.points.get(seg[1]);
                    Vector d = c.clone().subtract(a);
                    double len = d.length();
                    if (len < 0.01) continue;
                    // 양 끝에서 가운데로 모이는 빛 2개
                    for (double pos : new double[]{f * 0.5, 1 - f * 0.5}) {
                        Vector q = a.clone().add(d.clone().multiply(pos));
                        w.spawnParticle(Particle.DUST, q.getX(), q.getY() + 0.12, q.getZ(), 2, 0.03, 0.03, 0.03, 0, PULSE);
                    }
                }
                for (Vector v : b.points) ring(w, v, RING_RADIUS + f * 0.9, PULSE, RING_POINTS);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 카운트 숫자 갱신 + 10m 안의 플레이어에게만 보이게 */
    private void updateCounters(Pattern b, long now) {
        int left = (int) Math.ceil((b.countUntil - now) / 1000.0);
        Component text = Component.text(String.valueOf(Math.max(0, left)), NamedTextColor.WHITE, TextDecoration.BOLD);
        for (int i = 0; i < b.counters.size(); i++) {
            TextDisplay d = b.counters.get(i);
            if (!d.isValid()) continue;
            d.text(text);
            Set<UUID> viewers = b.counterViewers.get(i);
            for (Player viewer : b.world.getPlayers()) {
                boolean near = viewer.getLocation().distanceSquared(d.getLocation()) <= COUNTER_VIEW.d() * COUNTER_VIEW.d();
                boolean shown = viewers.contains(viewer.getUniqueId());
                if (near && !shown) {
                    viewer.showEntity(plugin, d);
                    viewers.add(viewer.getUniqueId());
                } else if (!near && shown) {
                    viewer.hideEntity(plugin, d);
                    viewers.remove(viewer.getUniqueId());
                }
            }
        }
    }

    /** 삼각형·사각형 안 (지점들의 최저~최고 높이 사이) 엔티티에게 발광 4초 */
    private void glowInside(Pattern b) {
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        double minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (Vector v : b.points) {
            minX = Math.min(minX, v.getX()); maxX = Math.max(maxX, v.getX());
            minY = Math.min(minY, v.getY()); maxY = Math.max(maxY, v.getY());
            minZ = Math.min(minZ, v.getZ()); maxZ = Math.max(maxZ, v.getZ());
        }
        Location center = new Location(b.world, (minX + maxX) / 2, (minY + maxY) / 2, (minZ + maxZ) / 2);
        double rx = (maxX - minX) / 2 + 1, ry = (maxY - minY) / 2 + 3, rz = (maxZ - minZ) / 2 + 1;
        for (LivingEntity e : b.world.getNearbyLivingEntities(center, rx, ry, rz)) {
            if (e.isDead() || e.getUniqueId().equals(b.owner)) continue;
            var box = e.getBoundingBox();
            if (box.getMaxY() < minY - 0.1 || box.getMinY() > maxY + 0.1) continue;
            Location l = e.getLocation();
            if (!insidePolygon(b.points, l.getX(), l.getZ())) continue;
            glow(e, AREA_GLOW_TICKS.i());
        }
    }

    /** 수평(XZ) 다각형 안인지 — 1→2→3→4 순서 */
    private static boolean insidePolygon(List<Vector> pts, double x, double z) {
        boolean in = false;
        for (int i = 0, j = pts.size() - 1; i < pts.size(); j = i++) {
            double xi = pts.get(i).getX(), zi = pts.get(i).getZ();
            double xj = pts.get(j).getX(), zj = pts.get(j).getZ();
            if ((zi > z) != (zj > z) && x < (xj - xi) * (z - zi) / (zj - zi) + xi) in = !in;
        }
        return in;
    }

    private static void glow(LivingEntity e, int ticks) {
        PotionEffect cur = e.getPotionEffect(PotionEffectType.GLOWING);
        if (cur != null && cur.getDuration() >= ticks) return;
        e.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, ticks, 0, false, false, true));
    }

    // =========================================================================
    // Q : 굴러가유
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvDrag(InventoryDragEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreative(InventoryCreativeEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);               // Q 로는 버릴 수 없음
        State s = state(p);
        AbilityManager manager = plugin.getAbilityManager();
        if (s.aiming) return;

        Roll r = s.roll;
        Hit hit = findLine(p, r);
        if (r != null) {                        // 굴러가는 중 Q = 다른 선으로 옮겨 타기 (토큰 X)
            if (hit == null) {
                manager.flashError(p, "옮겨 탈 선이 없습니다");
                return;
            }
            setOnLine(r, hit, p);
            return;
        }
        tickTokens(p, s);
        if (hit == null) {
            manager.flashError(p, "바라보는 방향 5m 안에 선이 없습니다");
            return;
        }
        if (s.rollTokens <= 0) {
            manager.flashError(p, "굴러가유 토큰이 없습니다");
            return;
        }
        if (s.rollTokens >= ROLL_MAX_TOKENS.i()) s.nextRollAt = System.currentTimeMillis() + hasteMs(p, ROLL_TOKEN_SECONDS.d());
        s.rollTokens--;
        startRoll(p, s, hit);
        manager.showActionBar(p);
    }

    /** 찾은 선 위의 한 점 */
    private record Hit(Pattern pattern, int from, int to, double along) {}

    /** 바라보는 방향 5m 안의 내 선 (또는 지점 1개). 굴러가는 중이면 지금 타는 선은 제외 */
    private Hit findLine(Player p, Roll current) {
        Vector eye = current != null ? current.pos.clone() : p.getEyeLocation().toVector();
        Vector look = p.getEyeLocation().getDirection();
        Vector rayEnd = eye.clone().add(look.clone().multiply(ROLL_FIND_RANGE.d()));
        Hit best = null;
        double bestDist = ROLL_FIND_TOLERANCE;
        for (Pattern b : patterns) {
            if (!b.owner.equals(p.getUniqueId()) || !b.world.equals(p.getWorld())) continue;
            if (b.points.size() == 1) {
                if (current != null && current.pattern == b) continue;
                double d = distPointToSegment(b.points.get(0), eye, rayEnd);
                if (d < bestDist) {
                    bestDist = d;
                    best = new Hit(b, 0, 0, 0);
                }
                continue;
            }
            for (int[] seg : b.segments()) {
                if (current != null && current.pattern == b
                        && ((current.from == seg[0] && current.to == seg[1]) || (current.from == seg[1] && current.to == seg[0]))) continue;
                Vector a = b.points.get(seg[0]), c = b.points.get(seg[1]);
                double[] st = closestSegSeg(eye, rayEnd, a, c);
                Vector onRay = eye.clone().add(rayEnd.clone().subtract(eye).multiply(st[0]));
                Vector onLine = a.clone().add(c.clone().subtract(a).multiply(st[1]));
                double d = onRay.distance(onLine);
                if (d < bestDist) {
                    bestDist = d;
                    // 바라보는 방향에 더 가까운 쪽으로 굴러감
                    Vector segDir = c.clone().subtract(a);
                    Vector flatLook = look.clone().setY(0);
                    boolean forward = segDir.clone().setY(0).dot(flatLook) >= 0;
                    double len = segDir.length();
                    best = forward ? new Hit(b, seg[0], seg[1], st[1] * len) : new Hit(b, seg[1], seg[0], (1 - st[1]) * len);
                }
            }
        }
        return best;
    }

    private static double distPointToSegment(Vector p, Vector a, Vector b) {
        Vector ab = b.clone().subtract(a);
        double lenSq = ab.lengthSquared();
        double t = lenSq < 1e-9 ? 0 : Math.max(0, Math.min(1, p.clone().subtract(a).dot(ab) / lenSq));
        return a.clone().add(ab.multiply(t)).distance(p);
    }

    /** 두 선분 p1-q1, p2-q2 의 가장 가까운 지점 비율 [s, t] */
    private static double[] closestSegSeg(Vector p1, Vector q1, Vector p2, Vector q2) {
        Vector d1 = q1.clone().subtract(p1), d2 = q2.clone().subtract(p2), r = p1.clone().subtract(p2);
        double a = d1.dot(d1), e = d2.dot(d2), f = d2.dot(r);
        double s, t;
        if (a <= 1e-9 && e <= 1e-9) return new double[]{0, 0};
        if (a <= 1e-9) {
            s = 0;
            t = clamp01(f / e);
        } else {
            double c = d1.dot(r);
            if (e <= 1e-9) {
                t = 0;
                s = clamp01(-c / a);
            } else {
                double b = d1.dot(d2), denom = a * e - b * b;
                s = denom > 1e-9 ? clamp01((b * f - c * e) / denom) : 0;
                t = (b * s + f) / e;
                if (t < 0) {
                    t = 0;
                    s = clamp01(-c / a);
                } else if (t > 1) {
                    t = 1;
                    s = clamp01((b - c) / a);
                }
            }
        }
        return new double[]{s, t};
    }

    private static double clamp01(double v) {
        return Math.max(0, Math.min(1, v));
    }

    private static void setOnLine(Roll r, Hit hit, Player p) {
        r.pattern = hit.pattern();
        r.from = hit.from();
        r.to = hit.to();
        r.along = hit.along();
        r.startedAt = System.currentTimeMillis();      // 옮겨 타면 다시 2m 부터 가속
        r.pos = positionOf(r);
        p.getWorld().playSound(r.pos.toLocation(p.getWorld()), Sound.ENTITY_ITEM_PICKUP, 0.6f, 0.8f);
    }

    private static Vector positionOf(Roll r) {
        List<Vector> pts = r.pattern.points;
        if (r.from >= pts.size() || r.to >= pts.size()) return r.pos;
        Vector a = pts.get(r.from), c = pts.get(r.to);
        if (r.from == r.to) return a.clone();
        Vector d = c.clone().subtract(a);
        double len = d.length();
        if (len < 1e-6) return a.clone();
        return a.clone().add(d.multiply(Math.min(r.along, len) / len));
    }

    private void startRoll(Player p, State s, Hit hit) {
        World world = p.getWorld();
        Roll r = new Roll();
        setOnLine(r, hit, p);
        UUID uuid = p.getUniqueId();

        ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
        skull.editMeta(SkullMeta.class, m -> {
            PlayerProfile profile = p.getPlayerProfile();
            m.setPlayerProfile(profile);
        });
        Location headAt = r.pos.toLocation(world).add(0, HEAD_RADIUS, 0);
        r.head = world.spawn(headAt, ItemDisplay.class, d -> {
            d.setItemStack(skull);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
        });
        r.camera = world.spawn(p.getEyeLocation().subtract(0, r.eyeOffset, 0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        r.camera.addPassenger(p);
        r.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        hideEquipment(p);
        s.roll = r;
        world.playSound(headAt, Sound.ENTITY_ARMADILLO_ROLL, 0.8f, 1.0f);

        r.task = new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !r.head.isValid() || !r.camera.isValid()) {
                    if (q != null) exitRoll(q, s, true);
                    else cleanupRoll(r);
                    cancel();
                    return;
                }
                t++;
                if (q.getVehicle() != r.camera) r.camera.addPassenger(q);
                if (r.exitRequested) {
                    r.exitRequested = false;
                    if (tryExit(q, s)) {
                        cancel();
                        return;
                    }
                }
                double moved = move(q, s, r);
                // 머리 : 진행 방향을 보고 앞으로 구름
                Vector dir = currentDir(r);
                Location at = r.pos.toLocation(q.getWorld()).add(0, HEAD_RADIUS, 0);
                if (dir != null) at.setDirection(dir.clone().setY(0).lengthSquared() > 1e-6 ? dir.clone().setY(0) : new Vector(0, 0, 1));
                at.setPitch(0);
                r.spin += moved / HEAD_RADIUS;
                r.head.teleport(at);
                r.head.setInterpolationDelay(0);
                r.head.setTransformation(new Transformation(new Vector3f(), new Quaternionf().rotateX((float) r.spin),
                        new Vector3f(1f, 1f, 1f), new Quaternionf()));
                if (moved > 0 && t % 3 == 0) {
                    q.getWorld().spawnParticle(Particle.DUST, at, 2, 0.1, 0.05, 0.1, 0, LINE_SKY);
                }
                updateCamera(q, r);
                if (t % 5 == 0) hideEquipment(q);
                q.setFallDistance(0);
            }
        };
        r.task.runTaskTimer(plugin, 1L, 1L);
    }

    private static Vector currentDir(Roll r) {
        List<Vector> pts = r.pattern.points;
        if (r.from == r.to || r.from >= pts.size() || r.to >= pts.size()) return null;
        return pts.get(r.to).clone().subtract(pts.get(r.from));
    }

    /** 한 틱 이동. 지점에 닿으면 다음 선으로 (없으면 되돌아감). 움직인 거리 반환 */
    private double move(Player q, State s, Roll r) {
        List<Vector> pts = r.pattern.points;
        if (r.from == r.to) {                               // 지점 1개 : 그 자리에 머묾 (지점이 늘어나면 선을 따라감)
            List<Integer> nb = r.pattern.neighbors(r.from);
            if (nb.isEmpty()) {
                r.pos = pts.get(r.from).clone();
                return 0;
            }
            r.to = nb.get(0);
            r.along = 0;
        }
        double elapsed = (System.currentTimeMillis() - r.startedAt) / 1000.0;
        double speed = ROLL_SPEED_START.d() + (ROLL_SPEED_MAX.d() - ROLL_SPEED_START.d()) * Math.min(1, elapsed / ROLL_ACCEL_SECONDS.d());
        if (s.sprint) {
            AttributeInstance move = q.getAttribute(Attribute.MOVEMENT_SPEED);
            speed += (move == null ? 0.1 : move.getValue()) * SPEED_PER_ATTRIBUTE * SPRINT_BONUS.d();
        }
        double step = speed / 20.0, total = step;
        for (int guard = 0; guard < 8 && step > 1e-6; guard++) {
            Vector a = pts.get(r.from), c = pts.get(r.to);
            double len = a.distance(c);
            double remain = len - r.along;
            if (step < remain) {
                r.along += step;
                step = 0;
            } else {
                step -= Math.max(0, remain);
                int prev = r.from, at = r.to;
                List<Integer> nb = r.pattern.neighbors(at);
                nb.remove(Integer.valueOf(prev));
                int next = nb.isEmpty() ? prev : nb.get(0);     // 끝이면 되돌아감
                r.from = at;
                r.to = next;
                r.along = 0;
            }
        }
        r.pos = positionOf(r);
        return total;
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        boolean jump = event.getInput().isJump();
        boolean pressed = jump && !s.jump;
        s.jump = jump;
        s.sprint = event.getInput().isSprint();
        if (pressed && s.roll != null) s.roll.exitRequested = true;
    }

    /** 점프 : 나오기. 막혀 있으면 3m 안의 빈자리, 없으면 거부 */
    private boolean tryExit(Player p, State s) {
        Roll r = s.roll;
        Location spot = exitSpot(p, r.pos.toLocation(p.getWorld()));
        if (spot == null) {
            p.showTitle(Title.title(Component.empty(), Component.text("유효한 지점이 아닙니다.", NamedTextColor.RED),
                    Title.Times.times(Duration.ZERO, Duration.ofMillis(500), Duration.ZERO)));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.7f);
            return false;
        }
        finishRoll(p, s, spot, true);
        return true;
    }

    /** 타격지점이 사라지는 등 강제로 나올 때 : 그 자리 (끼면 가까운 빈자리) */
    private void exitRoll(Player p, State s, boolean forced) {
        Roll r = s.roll;
        if (r == null) return;
        if (r.task != null) r.task.cancel();
        Location here = r.pos.toLocation(p.getWorld());
        Location spot = exitSpot(p, here);
        finishRoll(p, s, spot != null ? spot : here, !forced);
    }

    private void finishRoll(Player p, State s, Location spot, boolean buff) {
        Roll r = s.roll;
        s.roll = null;
        if (r.task != null) r.task.cancel();
        p.leaveVehicle();
        spot.setYaw(p.getLocation().getYaw());
        spot.setPitch(p.getLocation().getPitch());
        p.teleport(spot);
        p.setFallDistance(0);
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        if (r.prevInvis != null) p.addPotionEffect(r.prevInvis);
        showEquipment(p);
        cleanupRoll(r);
        p.getWorld().playSound(spot, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 1.4f);
        if (!buff) return;
        // 나온 뒤 : 이동속도 +300%, 1블록 오르기, 주변 발광
        double magic = StatBridge.getMagic(p);
        s.buffUntil = System.currentTimeMillis() + (long) ((BUFF_BASE.d() + Math.floor(magic / BUFF_PER_AP.i())) * 1000);
        addMod(p, Attribute.MOVEMENT_SPEED, BUFF_SPEED.d(), AttributeModifier.Operation.ADD_SCALAR);
        addMod(p, Attribute.STEP_HEIGHT, BUFF_STEP.d(), AttributeModifier.Operation.ADD_NUMBER);
        double radius = EXIT_GLOW_BASE.d() + Math.floor(magic / EXIT_GLOW_PER_AP.i());
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(p.getLocation(), radius)) {
            if (e == p || e.isDead()) continue;
            if (e.getLocation().distanceSquared(p.getLocation()) > radius * radius) continue;
            glow(e, EXIT_GLOW_TICKS.i());
        }
        AbilityUtil.ring(p.getLocation(), radius, LINE_SKY, 64);
        plugin.getAbilityManager().showActionBar(p);
    }

    private static void cleanupRoll(Roll r) {
        if (r.task != null) r.task.cancel();
        if (r.head != null) r.head.remove();
        if (r.camera != null) r.camera.remove();
    }

    /** 몸이 들어갈 수 있는 자리 (제자리 → 위로 조금 → 3m 안에서 가까운 순) */
    private static Location exitSpot(Player p, Location at) {
        World w = at.getWorld();
        Vector feet = p.getLocation().toVector();
        double[] ups = {0, 0.5, 1.0, -0.5, -1.0};
        for (double up : ups) {
            Vector c = at.toVector().add(new Vector(0, up, 0));
            if (AbilityUtil.canFit(w, p.getBoundingBox(), c.clone().subtract(feet))) return c.toLocation(w);
        }
        Vector best = null;
        double bestD = Double.MAX_VALUE;
        for (double dx = -EXIT_SEARCH; dx <= EXIT_SEARCH; dx += 0.5) {
            for (double dz = -EXIT_SEARCH; dz <= EXIT_SEARCH; dz += 0.5) {
                for (double up : ups) {
                    double d = dx * dx + dz * dz + up * up;
                    if (d > EXIT_SEARCH * EXIT_SEARCH || d >= bestD) continue;
                    Vector c = at.toVector().add(new Vector(dx, up, dz));
                    if (AbilityUtil.canFit(w, p.getBoundingBox(), c.clone().subtract(feet))) {
                        best = c;
                        bestD = d;
                    }
                }
            }
        }
        return best == null ? null : best.toLocation(w);
    }

    /** 굴러가는 동안 카메라에 탄 본체는 맞지 않음, 내릴 수 없음 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p) {
            State s = states.get(p.getUniqueId());
            if (s != null && s.roll != null) event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (event.getEntity() instanceof Player p) {
            State s = states.get(p.getUniqueId());
            if (s != null && s.roll != null && event.getDismounted() == s.roll.camera) event.setCancelled(true);
        }
    }

    // =========================================================================
    // 패시브 : 허공 좌클릭 → 멀리 있는 발광 대상 평타
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK) return;
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && (s.aiming || s.roll != null)) return;
        if (p.getAttackCooldown() < ATTACK_READY.d()) return;           // 평타가 다 찼을 때만

        AttributeInstance reachAttr = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double reach = (reachAttr == null ? 3.0 : reachAttr.getValue()) + PASSIVE_EXTRA_RANGE.d()
                + Math.floor(StatBridge.getMagic(p) / PASSIVE_PER_AP.i());
        Location eye = p.getEyeLocation();
        // 벽(블록)을 때려도 적용 : 블록은 무시하고 엔티티만 찾음
        RayTraceResult hit = p.getWorld().rayTraceEntities(eye, eye.getDirection(), reach, 0.3,
                e -> e instanceof LivingEntity le && AbilityUtil.canHit(p, e) && isGlowing(le));
        if (hit == null || !(hit.getHitEntity() instanceof LivingEntity target)) return;

        // 발광 3초 감소
        PotionEffect g = target.getPotionEffect(PotionEffectType.GLOWING);
        if (g != null) {
            target.removePotionEffect(PotionEffectType.GLOWING);
            int left = g.isInfinite() ? g.getDuration() : g.getDuration() - PASSIVE_GLOW_CUT.i();
            if (left > 0) target.addPotionEffect(g.withDuration(left));
        }
        // 지금 공격력 + 무기 효과 그대로 평타
        p.attack(target);
        Vector from = eye.toVector(), to = hit.getHitPosition();
        Vector d = to.clone().subtract(from);
        double len = d.length();
        if (len > 0.01) {
            d.multiply(1 / len);
            for (double t = 1.0; t < len; t += 0.5) {
                Vector q = from.clone().add(d.clone().multiply(t));
                p.getWorld().spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, LINE_SKY);
            }
        }
        p.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, target.getHeight() / 2, 0), 10, 0.2, 0.3, 0.2, 0.1);
    }

    private static boolean isGlowing(LivingEntity e) {
        return e.isGlowing() || e.hasPotionEffect(PotionEffectType.GLOWING);
    }

    // =========================================================================
    // 3인칭 카메라 · 장비 숨기기 (43번과 같은 방식)
    // =========================================================================

    private static void updateCamera(Player q, Roll r) {
        World world = r.head.getWorld();
        Location pivot = r.pos.toLocation(world).add(0, CAM_PIVOT_Y, 0);
        Vector back = q.getEyeLocation().getDirection().multiply(-1);
        double dist = CAM_DIST;
        RayTraceResult hit = world.rayTraceBlocks(pivot, back, CAM_DIST, FluidCollisionMode.NEVER, true);
        if (hit != null) dist = Math.max(0.6, hit.getHitPosition().distance(pivot.toVector()) - 0.3);
        Vector eye = pivot.toVector().add(back.multiply(dist));
        double off = q.getEyeLocation().getY() - r.camera.getLocation().getY();
        if (off > 0.1 && off < 3) r.eyeOffset = off;
        Location camLoc = eye.toLocation(world).subtract(0, r.eyeOffset, 0);
        camLoc.setYaw(0);
        camLoc.setPitch(0);
        r.camera.teleport(camLoc);
    }

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private static void hideEquipment(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) air.put(slot, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
        // 💡 내 손은 숨기지 않음 : 내 화면에서 손이 비어 보이면 우클릭·Q 신호가 서버로 오지 않아서
        //    굴러가는 중 우클릭+F(설치)·Q(옮겨 타기)가 안 됨. 3인칭 카메라라 내 손은 어차피 안 보임
    }

    private static void showEquipment(Player p) {
        Map<EquipmentSlot, ItemStack> real = new EnumMap<>(EquipmentSlot.class);
        EntityEquipment eq = p.getEquipment();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack it = eq.getItem(slot);
            real.put(slot, it == null ? new ItemStack(Material.AIR) : it);
        }
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, real);
        }
        p.updateInventory();
    }

    // =========================================================================
    // 나온 뒤 버프
    // =========================================================================

    private void addMod(Player player, Attribute attribute, double amount, AttributeModifier.Operation op) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        removeMod(player, attribute);
        instance.addModifier(new AttributeModifier(buffKey, amount, op));
    }

    private void removeMod(Player player, Attribute attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        for (AttributeModifier mod : new ArrayList<>(instance.getModifiers())) {
            if (mod.getKey().equals(buffKey)) instance.removeModifier(mod);
        }
    }

    private void endBuff(Player p, State s) {
        s.buffUntil = 0;
        removeMod(p, Attribute.MOVEMENT_SPEED);
        removeMod(p, Attribute.STEP_HEIGHT);
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);
        tickTokens(player, s);
        if (s.buffUntil > 0 && System.currentTimeMillis() >= s.buffUntil) endBuff(player, s);
        boolean busy = s.aiming || s.roll != null || s.building != null || s.buffUntil > 0
                || s.tokens < MAX_TOKENS.i() || s.rollTokens < ROLL_MAX_TOKENS.i();
        if (busy) manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        if (s.aiming) {
            // 항목마다 흰색·회색을 번갈아 써서 구분 (구분선은 진한 회색)
            Component bar = Component.text("타격지점 " + s.tokens + "/" + MAX_TOKENS.i() + "  " + String.format("%.1f", s.aimDist) + "m", NamedTextColor.WHITE)
                    .append(SEP)
                    .append(Component.text("우클릭 - 거리증가", NamedTextColor.GRAY))
                    .append(SEP)
                    .append(Component.text("좌클릭 - 설치", NamedTextColor.WHITE, TextDecoration.BOLD))
                    .append(SEP)
                    .append(Component.text("F - 취소", NamedTextColor.GRAY))
                    .append(SEP)
                    .append(Component.text("앉기 - 줄이기", NamedTextColor.WHITE));
            return bar;
        }
        long now = System.currentTimeMillis();
        StringBuilder text = new StringBuilder();
        if (s.roll != null) text.append("굴러가는 중  |  Q: 옮겨 타기  |  점프: 나오기");
        if (s.building != null && !s.building.linked) {
            sep(text).append("설치유예 ").append(String.format("%.1f", Math.max(0, (s.building.setupUntil - now) / 1000.0)))
                    .append("s (앉기+F: 연결)");
        }
        if (s.tokens < MAX_TOKENS.i()) {
            sep(text).append("타격지점 ").append(s.tokens).append("/").append(MAX_TOKENS.i())
                    .append(" (").append(String.format("%.1f", Math.max(0, (s.nextTokenAt - now) / 1000.0))).append("s)");
        }
        if (s.rollTokens < ROLL_MAX_TOKENS.i()) {
            sep(text).append("굴러가유 ").append(s.rollTokens).append("/").append(ROLL_MAX_TOKENS.i())
                    .append(" (").append(String.format("%.1f", Math.max(0, (s.nextRollAt - now) / 1000.0))).append("s)");
        }
        if (s.buffUntil > now) {
            sep(text).append("가속 ").append(String.format("%.1f", (s.buffUntil - now) / 1000.0)).append("s");
        }
        if (text.isEmpty()) return null;
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    private static final Component SEP = Component.text("  |  ", NamedTextColor.DARK_GRAY);

    private static StringBuilder sep(StringBuilder b) {
        if (!b.isEmpty()) b.append("  |  ");
        return b;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (s != null) {
            if (s.aimTask != null) s.aimTask.cancel();
            if (s.roll != null) {
                if (p != null) exitRoll(p, s, true);
                else cleanupRoll(s.roll);
            }
            if (p != null) endBuff(p, s);
        }
        for (Pattern b : new ArrayList<>(patterns)) if (b.owner.equals(uuid)) removePattern(b);
        lastInventoryClick.remove(uuid);
    }

    /** 나갈 때 : 진행 중인 것만 정리하고 설치·굴러가유 토큰은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State old = states.get(uuid);
        clear(uuid);
        if (old != null) {
            State keep = new State();
            keep.tokens = old.tokens;
            keep.nextTokenAt = old.nextTokenAt;
            keep.rollTokens = old.rollTokens;
            keep.nextRollAt = old.nextRollAt;
            states.put(uuid, keep);
        }
    }

    /** 다시 들어오면 나가 있던 시간만큼 다음 충전을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        if (s.nextTokenAt > 0) s.nextTokenAt += offlineMs;
        if (s.nextRollAt > 0) s.nextRollAt += offlineMs;
    }
}
