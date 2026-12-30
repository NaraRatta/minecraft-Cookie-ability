package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Marker;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.ClientGlow;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 55번 - 심판
 *   [검·도끼 + 우클릭 + F] 빛기둥
 *     내 1m 앞 바닥에 위로 200m 이어진 아주 가는 하늘색 표시선 (블록 디스플레이, 모두에게 보임).
 *     0.65초 뒤부터 표시선이 "내가 보는 지점" (시선이 닿는 땅) 쪽으로 초당 17.6m 이동 (이동 최대 5초). 선딜 (0.65초) 동안은 좌클릭 X.
 *       시선 높이 (위아래) 에 따라 보는 지점이 멀어지거나 가까워짐. 단 표시선은 내 시선 방향 180도 안으로만 움직임 (뒤로 물러나지 않음) —
 *       보는 지점이 표시선보다 뒤 (나와 표시선 사이) 면 내가 바라보는 방향으로 가고 연결선은 잠깐 숨김. 멈추지 않음 (도착해도 그 방향으로 계속). 시전 중 나는 자유롭게 움직임.
 *       - 바닥을 따라감. 앞이 벽이면 벽 위로.
 *       - 벽 위로 가야 하는데 위가 천장이면 : 천장 두께 2블록 미만 → 넘어감 / 아니면 1초 멈춘 뒤
 *         "현재 시전하는 기술 백터가 올바르지 않습니다." 로 끝
 *       - 5초가 지나면 "최대시전시간을 초과하여 재사용 대기시간을 가지게 됩니다" 로 끝
 *     내가 보는 지점 ↔ 표시선 사이를 선으로 이음 (나에게만, 길이가 실시간으로 바뀜)
 *     [좌클릭] 확정 : 표시선이 빛기둥 색 (노랑 · 열의 상태면 파랑) 으로 바뀌고 0.3초 뒤 기둥으로 커지며 그 자리에서 빛기둥이 그 방향으로 초당 36.2m, 최대 120m 직진 (바닥을 따라감, 천장 무시).
 *       기둥 반지름 1.5m 원 (3×3) 안 (높이 전체) 에 닿은 대상에게 공격력 150% (대상당 한 번) + 발광 10초. 30초 안에 같은 대상을 다시 맞히면 피해 ×1.25 (30초 갱신).
 *       모양 = 블록 디스플레이 원통 (흰 심 + 노란 껍질, 높이 120m), 바닥 불꽃 · 범위 원은 파티클
 *     [패시브] 열의 상태 : 빛기둥으로 맞힌 뒤 15초 안에 다시 맞히면 (표시 X) 45초 동안 껍질이 파란색, 판정 반지름 +0.5 (2m), 공격력 계수 +30% (180%)
 *       시전 1초 안에 확정하면 처음 속도 1/3 → 1초에 걸쳐 원래 속도로. 대상을 맞히면 나에게만 "딩" 소리 (화살 명중 소리)
 *     쿨타임 8초 (확정 · 시간 초과 · 벡터 오류 모두, cool_ab)
 *   [앉기 + F] 강림 : 시선이 닿은 곳 (200m) 의 땅으로. 성공하면 나는 천천히 떠오르다가 그 자리에 빛기둥 (피해 X) 과 함께 나타남. 쿨타임 180초 (cool_ac)
 *   소리 (리소스팩 auric:judge.*) : 차징 = 나는 항상 · 다른 사람은 표시선에서 20m 안 (가까울수록 크게), 좌클릭 = 차징 멈추고 사용 소리 (같은 방식),
 *     빛기둥 쿨타임이 다 돌면 나에게만 "능력 찼음"
 *   (2026-11-22 : 빛의 파편 · 스카이필러 삭제)
 */
public class Ability55_Judge implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(55, "right F", "cooldown", 8.0, "cool_ab");
    private static final Patch.Val MOVE_DELAY_TICKS = Patch.ofInt(55, "right F", "move_delay_ticks", 13, "0.65초 뒤 이동 시작");
    private static final Patch.Val MARK_SPEED = Patch.of(55, "right F", "mark_speed", 17.6 / 20.0, "블록/틱 (2026-11-22 : 16m → +10%)");
    private static final Patch.Val MOVE_MAX_TICKS = Patch.ofInt(55, "right F", "move_max_ticks", 100, "이동 최대 5초");
    private static final Patch.Val AIM_RANGE = Patch.of(55, "right F", "aim_range", 300.0, "보는 지점 찾는 거리 — 임의로 정한 값");
    private static final Patch.Val QUICK_TICKS = Patch.ofInt(55, "right F", "quick_ticks", 20, "시전 뒤 1초 안에 확정하면");
    private static final Patch.Val QUICK_SLOW = Patch.of(55, "right F", "quick_slow", 1.0 / 3, "처음 속도 1/3 (3배 느림) — \"300% 느려짐\" 해석, 임의로 정한 값");
    private static final Patch.Val QUICK_RAMP_TICKS = Patch.ofInt(55, "right F", "quick_ramp_ticks", 20, "1초에 걸쳐 원래 속도로");
    private static final Patch.Val BEAM_RATIO = Patch.of(55, "left beam", "beam_ratio", 1.3, "공격력 130% (2026-12-04 메모 : 150 → 130%) (2026-11-28 : 200% → 300%, 2026-11-29 : 300% → −50%)");
    private static final Patch.Val BEAM_RADIUS = Patch.of(55, "left beam", "beam_radius", 1.5, "피해 반지름 (수평) — 3×3 원");
    private static final Patch.Val BEAM_SPEED = Patch.of(55, "left beam", "beam_speed", 36.225 / 20.0, "블록/틱 (2026-11-22 : 35m → +15% → −10% = 초당 36.2m)");
    private static final Patch.Val BEAM_RANGE = Patch.of(55, "left beam", "beam_range", 120.0, "BEAM_RANGE");
    private static final Patch.Val GLOW_TICKS = Patch.ofInt(55, "left beam", "glow_ticks", 200, "맞은 대상 발광 10초");
    private static final Patch.Val REHIT_MS = Patch.ofInt(55, "left beam", "rehit_ms", 30_000, "30초 안에 다시 맞히면");
    private static final Patch.Val REHIT_MULT = Patch.of(55, "left beam", "rehit_mult", 1.25, "피해 +25% (곱)");
    private static final Patch.Val CONFIRM_DELAY = Patch.ofInt(55, "left beam", "confirm_delay", 6, "좌클릭 → 0.3초 뒤 기둥이 커짐");
    private static final Patch.Val HEAT_WINDOW_MS = Patch.ofInt(55, "passive heat", "heat_window_ms", 15_000, "HEAT_WINDOW_MS");
    private static final Patch.Val HEAT_MS = Patch.ofInt(55, "passive heat", "heat_ms", 45_000, "HEAT_MS");
    private static final Patch.Val HEAT_RADIUS_PLUS = Patch.of(55, "passive heat", "heat_radius_plus", 0.5, "HEAT_RADIUS_PLUS");
    private static final Patch.Val HEAT_RATIO_PLUS = Patch.of(55, "passive heat", "heat_ratio_plus", 0.30, "HEAT_RATIO_PLUS");
    private static final Patch.Val DESCEND_COOLDOWN = Patch.of(55, "sit F", "descend_cooldown", 180.0, "cool_ac");
    private static final Patch.Val DESCEND_RANGE = Patch.of(55, "sit F", "descend_range", 200.0, "DESCEND_RANGE");
    // ===== 여기까지 =====
    private static final int STUCK_TICKS = 20;              // 막히면 1초 멈춘 뒤 끝
    private static final int CEILING_LIMIT = 2;             // 천장 두께 2블록 미만이면 넘어감
    private static final double PREVIEW_HEIGHT = 200.0;
    private static final double BEAM_HEIGHT = 256.0;
    private static final double STEP = 0.25;                // 바닥 따라가기 세분 간격
    // 열의 상태 (패시브)
    // 디스플레이 기둥
    private static final double DISPLAY_HEIGHT = 120.0;      // — 임의로 정한 값
    private static final double CORE_RADIUS = 0.85;          // 흰 심 — 임의로 정한 값
    private static final int CORE_PANELS = 10, SHELL_PANELS = 16;
    private static final int GROW_TICKS = 5, FADE_TICKS = 6;
    private static final float LINE_THICK = 0.05f;           // 표시선 · 연결선 굵기 — 임의로 정한 값
    // 강림 (앉기 + F)
    private static final int RISE_TICKS = 20;                // 1초 동안 천천히 떠오름 — 임의로 정한 값
    private static final double RISE_SPEED = 0.18;           // — 임의로 정한 값
    private static final int ARRIVE_PILLAR_TICKS = 14;       // 도착 빛기둥 유지 — 임의로 정한 값
    // 애드온 (2026-12-29, 사용자)
    private static final Patch.Val MIRROR_WALL = Patch.of(55, "addon", "mirror_wall", 3, "회개의 거울 : 이만큼 (블록) 이상 솟은 곳 = 벽");
    private static final Patch.Val MIRROR_BOUNCES = Patch.ofInt(55, "addon", "mirror_bounces", 2, "회개의 거울 : 반사 횟수");
    private static final Patch.Val BLIND_TICKS = Patch.ofInt(55, "addon", "blind_ticks", 240, "헌신자의 눈가리개 : 어둠 12초");
    private static final Patch.Val HERESY_TICKS = Patch.ofInt(55, "addon", "heresy_ticks", 120, "이단 심판 : 발광 +6초");
    private static final Patch.Val EYE_RANGE = Patch.of(55, "addon", "eye_range", 8, "게르하르트의 눈 : 표시선 주변 (m)");
    private static final Patch.Val GUIDE_TICKS = Patch.ofInt(55, "addon", "guide_ticks", 14, "빛의 인도서 : 빛기둥이 나간 뒤 더 조종하는 0.7초");
    private static final Patch.Val THESIS_RADIUS = Patch.of(55, "addon", "thesis_radius", -0.5, "판론서 : 빛기둥 반지름 (m)");
    private static final Patch.Val THESIS_SPEED = Patch.of(55, "addon", "thesis_speed", 2.0, "판론서 : 빛기둥 속도 배율");
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int MIRROR = 0, BLIND = 1, HERESY = 2, EYE = 3, GUIDE = 4, THESIS = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("회개의 거울", Material.GLASS, "빛기둥이 3블록 이상 솟은 곳을 벽으로 보고", "넘어가지 않고 튕겨 나간다. (최대 2번)"),
            AddOn.of("헌신자의 눈가리개", Material.BLACK_WOOL, "빛기둥에 맞은 대상에게", "12초 동안 어둠 효과를 건다."),
            AddOn.of("이단 심판", Material.GLOWSTONE_DUST, "빛기둥에 맞은 대상의 발광이", "6초 더 이어진다."),
            AddOn.of("게르하르트의 눈", Material.ENDER_EYE, "표시선을 조종하는 동안", "그 주변 8m 안의 모든 엔티티가 보인다.", "나에게만 보이는 발광"),
            AddOn.of("빛의 인도서", Material.BOOK, "빛기둥이 나간 뒤에도 0.7초 동안", "내가 바라보는 쪽으로 방향이 바뀐다."),
            AddOn.of("판론서", Material.WRITABLE_BOOK, "빛기둥의 반지름이 0.5m 줄어든다.", "빛기둥의 속도가 100% 빨라진다."));
    // 소리
    private static final String SND_CHARGE = "auric:judge.charge";
    static final String SND_USE = "auric:judge.use";
    private static final String SND_READY = "auric:judge.ready";
    private static final double SOUND_RANGE = 20.0;

    private static final Particle.DustOptions BASE_HOT = new Particle.DustOptions(Color.fromRGB(0xFFFFE0), 2.2f);
    private static final Particle.DustOptions BASE_GOLD = new Particle.DustOptions(Color.fromRGB(0xFFC71F), 1.35f);
    private static final Particle.DustOptions BASE_BLUE = new Particle.DustOptions(Color.fromRGB(0x5AB4FF), 1.35f);

    private static final class Cast {
        World world;
        Vector pos;                 // 표시선 바닥 위치
        Vector dir;                 // 마지막 이동 방향 (수평)
        int ticks;
        int stuck = -1;             // 막힌 뒤 지난 틱 (-1 = 안 막힘)
        BukkitRunnable task;
        BlockDisplay marker;        // 200m 표시선 (모두)
        BlockDisplay dirLine;       // 보는 지점 ↔ 표시선 연결선 (나에게만)
        Vector aim;                 // 지금 보는 지점
        boolean behind;             // 보는 지점이 표시선 뒤쪽 (연결선 숨김)
        final Set<UUID> heard = new HashSet<>();     // 차징 소리를 들은 다른 사람
        Player viewer;              // 게르하르트의 눈 : 발광을 보는 사람
        Set<Entity> lit = Set.of();
    }

    private static final class State {
        Cast cast;
        long lastHitAt;             // 열의 상태 : 마지막으로 빛기둥이 맞힌 시각 (열의 상태가 아닐 때)
        long heatUntil;
        boolean heatFirst;          // 열의 상태에 들어간 뒤 아직 피해를 안 줌 (피해 숫자 모양만, DamageLook)
        int heatFirstTick = -1;     // 처음 피해를 준 틱 (같은 틱에 여럿을 맞히면 모두)
        final java.util.Map<UUID, Long> recent = new java.util.HashMap<>();   // 대상별 마지막으로 맞힌 시각
        boolean cdRunning;          // 빛기둥 쿨타임이 돌고 있었는지 (다 돌면 "찼음" 소리)
        int riseTick = -1;          // 강림 떠오르는 중
        Location descendTo;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Set<BeamFx> beams = new HashSet<>();

    public Ability55_Judge(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        DamageLook.window(p -> {                            // 열의 상태에 들어간 뒤 처음 준 피해 (평타 등 빛기둥이 아닌 것)
            State s = states.get(p.getUniqueId());
            if (s == null) return false;
            int tick = plugin.getServer().getCurrentTick();
            if (s.heatFirst && System.currentTimeMillis() < s.heatUntil) {
                s.heatFirst = false;
                s.heatFirstTick = tick;
            }
            return s.heatFirstTick == tick;
        });
        new BukkitRunnable() {
            @Override
            public void run() {
                tickAll();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 55;
    }

    @Override
    public String name() {
        return "심판";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return plugin.getAbilityManager().getAbility(p) == this && AddOns.on(p, 55, addOn);
    }

    @Override
    public boolean inUse(Player player) {
        State s = states.get(player.getUniqueId());
        return s != null && (s.cast != null || s.riseTick >= 0);
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (AbilityUtil.isUtilCombo(player)) {              // 앉기 + F : 강림
            descend(player, s, manager);
            return true;
        }
        if (s.cast != null) return true;                    // 시전 중 F 는 무시
        var hand = AbilityUtil.mainHand(player);
        if (!AbilityUtil.isAttackCombo(manager, player) || !(AbilityUtil.isSword(hand) || AbilityUtil.isAxe(hand))) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        startCast(player, s, manager);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.cast == null) return false;
        if (s.cast.ticks <= MOVE_DELAY_TICKS.i()) return true;      // 선딜 동안은 확정 X
        confirm(player, s);
        return true;
    }

    // =========================================================================
    // 표시선 (차징)
    // =========================================================================

    private void startCast(Player p, State s, AbilityManager manager) {
        World w = p.getWorld();
        Vector fwd = AbilityUtil.horizontalForward(p);
        Location front = p.getLocation().add(fwd.clone().multiply(1.0));
        Vector start = front.toVector();
        double floor = surfaceBelow(w, start.getX(), front.getY() + 0.5, start.getZ());
        start.setY(Double.isNaN(floor) ? front.getY() : floor);

        Cast c = new Cast();
        c.world = w;
        c.pos = start;
        c.dir = fwd;
        c.marker = spawnLine(w, start, Material.LIGHT_BLUE_CONCRETE, new Vector3f(LINE_THICK, (float) PREVIEW_HEIGHT, LINE_THICK),
                new Quaternionf(), new Vector3f(-LINE_THICK / 2, 0, -LINE_THICK / 2));
        c.dirLine = spawnLine(w, start, Material.WHITE_CONCRETE, new Vector3f(LINE_THICK, LINE_THICK, 0.01f),
                new Quaternionf(), new Vector3f());
        c.dirLine.setVisibleByDefault(false);
        p.showEntity(plugin, c.dirLine);
        s.cast = c;
        // 소리 : 나 = 항상, 다른 사람 = 표시선에서 20m 안
        p.playSound(p, SND_CHARGE, SoundCategory.PLAYERS, 1.0f, 1.0f);
        for (Player o : w.getPlayers()) {
            if (o == p) continue;
            float vol = falloff(o.getLocation().toVector().distance(start));
            if (vol <= 0) continue;
            o.playSound(start.toLocation(w), SND_CHARGE, SoundCategory.PLAYERS, vol, 1.0f);
            c.heard.add(o.getUniqueId());
        }
        UUID uuid = p.getUniqueId();
        c.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || s.cast != c) {
                    cancel();
                    if (s.cast == c) {
                        s.cast = null;
                        removeLines(c);
                    }
                    return;
                }
                if (q.isDead()) {
                    finish(q, s, null);
                    return;
                }
                tickCast(q, s, c);
            }
        };
        c.task.runTaskTimer(plugin, 0L, 1L);
        manager.showActionBar(p);
    }

    /** 20m 안이면 크기 1.25 (모노 소리 : 게임이 16 × 크기 = 20m 까지 거리에 따라 줄임), 밖이면 0 */
    private static float falloff(double d) {
        return d >= SOUND_RANGE ? 0f : (float) (SOUND_RANGE / 16.0);
    }

    private BlockDisplay spawnLine(World w, Vector at, Material mat, Vector3f scale, Quaternionf rot, Vector3f offset) {
        Location l = at.toLocation(w);
        return w.spawn(l, BlockDisplay.class, d -> {
            d.setBlock(mat.createBlockData());
            d.setPersistent(false);
            d.setBrightness(new Display.Brightness(15, 15));
            d.setViewRange(16f);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(offset, rot, scale, new Quaternionf()));
        });
    }

    /** +Z 를 v 쪽으로 (위아래 포함) */
    private static Quaternionf lookQuat(Vector v) {
        double h = Math.hypot(v.getX(), v.getZ());
        float yaw = (float) Math.atan2(v.getX(), v.getZ());
        float pitch = (float) -Math.atan2(v.getY(), h);
        return new Quaternionf().rotateY(yaw).rotateX(pitch);
    }

    /** 방향선 : +Z 를 dir 쪽으로 (수평) */
    private static Quaternionf dirQuat(Vector dir) {
        return new Quaternionf().rotateY((float) Math.atan2(dir.getX(), dir.getZ()));
    }

    /** 방향선의 폭 가운데가 표시선 자리에 오게 */
    private static Vector3f dirOffset(Vector dir) {
        return dirQuat(dir).transform(new Vector3f(-LINE_THICK, 0.03f, 0));
    }

    /** 게르하르트의 눈 : 표시선 둘레의 엔티티를 나에게만 발광으로 (2틱마다), 벗어나면 끔 */
    private void showNear(Player q, Cast c) {
        c.viewer = q;
        Set<Entity> now = new HashSet<>();
        double r = EYE_RANGE.d();
        if (q.getWorld().equals(c.world)) {
            for (Entity e : c.world.getNearbyEntities(c.pos.toLocation(c.world), r, r, r)) {
                if (e == q || e instanceof Display || e instanceof Interaction || e instanceof Marker || !q.canSee(e)) continue;
                if (nearest(c.pos, e) > r) continue;
                now.add(e);
                ClientGlow.show(q, e);
            }
        }
        for (Entity e : c.lit) if (!now.contains(e)) ClientGlow.hide(q, e);
        c.lit = now;
    }

    /** 점에서 몸통 상자까지의 거리 */
    private static double nearest(Vector v, Entity e) {
        BoundingBox b = e.getBoundingBox();
        return v.distance(new Vector(Math.clamp(v.getX(), b.getMinX(), b.getMaxX()), Math.clamp(v.getY(), b.getMinY(), b.getMaxY()),
                Math.clamp(v.getZ(), b.getMinZ(), b.getMaxZ())));
    }

    private static void endGlow(Cast c) {
        for (Entity e : c.lit) ClientGlow.hide(c.viewer, e);
        c.lit = Set.of();
    }

    private static void removeLines(Cast c) {
        endGlow(c);
        if (c.marker != null) c.marker.remove();
        if (c.dirLine != null) c.dirLine.remove();
    }

    /** 내가 보는 지점 (시선이 닿는 블록, 없으면 표시선 높이의 평면, 위를 보면 아주 먼 수평 지점) */
    private static Vector aimPoint(Player p, Vector pos) {
        Location eye = p.getEyeLocation();
        Vector d = eye.getDirection().normalize();
        RayTraceResult r = p.getWorld().rayTraceBlocks(eye, d, AIM_RANGE.d(), FluidCollisionMode.NEVER, true);
        if (r != null) return r.getHitPosition();
        if (d.getY() < -0.02) {
            double t = (eye.getY() - pos.getY()) / -d.getY();
            return eye.toVector().add(d.clone().multiply(Math.min(t, AIM_RANGE.d())));
        }
        Vector h = d.clone().setY(0);
        if (h.lengthSquared() < 1e-6) return pos.clone();
        return eye.toVector().add(h.normalize().multiply(AIM_RANGE.d()));
    }

    private void tickCast(Player q, State s, Cast c) {
        c.ticks++;
        if (c.stuck >= 0) {                                 // 막혀서 1초 멈춤
            if (++c.stuck >= STUCK_TICKS) finish(q, s, "현재 시전하는 기술 백터가 올바르지 않습니다.");
            return;
        }
        if (c.ticks % 2 == 0 && on(q, EYE)) showNear(q, c);
        if (c.ticks <= MOVE_DELAY_TICKS.i()) {
            plugin.getAbilityManager().showActionBar(q);
            return;
        }
        if (c.ticks > MOVE_DELAY_TICKS.i() + MOVE_MAX_TICKS.i()) {
            finish(q, s, "최대시전시간을 초과하여 재사용 대기시간을 가지게 됩니다");
            return;
        }
        if (q.getWorld().equals(c.world)) {
            Vector aim = aimPoint(q, c.pos);
            c.aim = aim;
            Vector look = AbilityUtil.horizontalForward(q);
            Vector to = aim.clone().subtract(c.pos).setY(0);
            Vector dir = to.lengthSquared() > 0.0025 ? to.normalize() : c.dir.clone();
            c.behind = dir.dot(look) < 0;
            if (c.behind) dir = look;                         // 시선 뒤쪽 (나와 표시선 사이) → 내가 바라보는 방향으로, 연결선은 잠깐 숨김
            c.dir = dir;
            Vector next = walk(c.world, c.pos, c.dir, MARK_SPEED.d(), false);   // 멈추지 않음 (도착해도 계속)
            if (next == null) {
                c.stuck = 0;
                c.world.spawnParticle(Particle.DUST, c.pos.getX(), c.pos.getY() + 0.5, c.pos.getZ(), 12, 0.3, 0.4, 0.3, 0,
                        new Particle.DustOptions(Color.fromRGB(0xFF4040), 1.2f), true);
            } else {
                c.pos = next;
            }
        }
        moveLines(c);
        plugin.getAbilityManager().showActionBar(q);
    }

    private static void moveLines(Cast c) {
        Location l = c.pos.toLocation(c.world);
        if (c.marker != null && c.marker.isValid()) c.marker.teleport(l);
        if (c.dirLine != null && c.dirLine.isValid()) {
            Vector from = c.pos.clone().add(new Vector(0, 0.05, 0));
            Vector seg = c.aim == null ? new Vector(0, 0, 0.01) : c.aim.clone().subtract(from);
            double len = c.behind ? 0 : Math.max(0.01, seg.length());
            Quaternionf q = lookQuat(seg);
            c.dirLine.teleport(from.toLocation(c.world));
            c.dirLine.setInterpolationDelay(0);
            c.dirLine.setInterpolationDuration(1);
            c.dirLine.setTransformation(new Transformation(q.transform(new Vector3f(-LINE_THICK / 2, -LINE_THICK / 2, 0)), q,
                    c.behind ? new Vector3f() : new Vector3f(LINE_THICK, LINE_THICK, (float) len), new Quaternionf()));
        }
    }

    private void stopChargeSound(Player p, Cast c) {
        if (p != null) p.stopSound(SND_CHARGE, SoundCategory.PLAYERS);
        for (UUID id : c.heard) {
            Player o = plugin.getServer().getPlayer(id);
            if (o != null) o.stopSound(SND_CHARGE, SoundCategory.PLAYERS);
        }
    }

    /** 확정 안 하고 끝 (시간 초과 · 벡터 오류 · 죽음) : 쿨타임 */
    private void finish(Player p, State s, String message) {
        Cast c = s.cast;
        if (c == null) return;
        s.cast = null;
        if (c.task != null) c.task.cancel();
        removeLines(c);
        stopChargeSound(p, c);
        AbilityManager m = plugin.getAbilityManager();
        if (message != null) m.flash(p, Component.text(message, NamedTextColor.RED), 2.0);
        m.setCooldown(p, Cool.AB, COOLDOWN.d());
        m.showActionBar(p);
    }

    // =========================================================================
    // 확정 : 빛기둥 직진
    // =========================================================================

    private void confirm(Player p, State s) {
        Cast c = s.cast;
        s.cast = null;
        if (c.task != null) c.task.cancel();
        if (c.dirLine != null) c.dirLine.remove();
        endGlow(c);
        boolean heatNow = System.currentTimeMillis() < s.heatUntil;
        if (c.marker != null && c.marker.isValid()) {             // 표시선이 빛기둥 색으로
            c.marker.setBlock((heatNow ? Material.BLUE_CONCRETE : Material.YELLOW_CONCRETE).createBlockData());
        }
        stopChargeSound(p, c);
        AbilityManager m = plugin.getAbilityManager();
        m.setCooldown(p, Cool.AB, COOLDOWN.d());
        m.showActionBar(p);

        World w = c.world;
        Vector dir = c.dir.clone().setY(0);
        if (dir.lengthSquared() < 1e-6) dir = AbilityUtil.horizontalForward(p);
        dir.normalize();
        boolean heat = System.currentTimeMillis() < s.heatUntil;
        boolean mirror = on(p, MIRROR), blind = on(p, BLIND), guide = on(p, GUIDE), thesis = on(p, THESIS);
        int glow = GLOW_TICKS.i() + (on(p, HERESY) ? HERESY_TICKS.i() : 0);
        double radius = BEAM_RADIUS.d() + (heat ? HEAT_RADIUS_PLUS.d() : 0) + (thesis ? THESIS_RADIUS.d() : 0);
        double topSpeed = BEAM_SPEED.d() * (thesis ? THESIS_SPEED.d() : 1);
        double damage = StatBridge.getAttackDamage(p) * (BEAM_RATIO.d() + (heat ? HEAT_RATIO_PLUS.d() : 0));
        UUID owner = p.getUniqueId();
        Vector start = c.pos.clone();
        Vector beamDir = dir;
        boolean quick = c.ticks < QUICK_TICKS.i();                // 시전 1초 안에 확정 → 처음엔 느리다가 1초에 걸쳐 빨라짐
        // 사용 소리 : 나 = 항상, 다른 사람 = 빛기둥에서 20m 안
        p.playSound(p, SND_USE, SoundCategory.PLAYERS, 1.0f, 1.0f);
        for (Player o : w.getPlayers()) {
            if (o == p) continue;
            float vol = falloff(o.getLocation().toVector().distance(start));
            if (vol > 0) o.playSound(start.toLocation(w), SND_USE, SoundCategory.PLAYERS, vol, 1.0f);
        }
        BlockDisplay marker = c.marker;
        new BukkitRunnable() {
            private BeamFx fx;
            private int wait = CONFIRM_DELAY.i();                   // 0.3초 동안 색만 바뀐 표시선
            private Vector pos = start.clone();
            private int moveTick, steerTick, bounces;
            private Vector heading = beamDir;
            private double travelled = 0;
            private final Set<UUID> hit = new HashSet<>();
            private boolean counted, first;
            private int fade = -1;
            private boolean grown;

            @Override
            public void run() {
                if (wait > 0) {
                    if (--wait > 0) return;
                    if (marker != null) marker.remove();
                    fx = new BeamFx(w, start, radius, heat);
                    beams.add(fx);
                    return;
                }
                if (!grown) {
                    grown = true;
                    fx.grow();
                }
                if (fade >= 0) {                                // 끝 : 가늘어지며 사라짐
                    if (fade == 0) fx.fade();
                    if (++fade > FADE_TICKS) {
                        fx.remove();
                        beams.remove(fx);
                        cancel();
                    }
                    return;
                }
                double speed = topSpeed;
                if (quick) {
                    double k = Math.min(1.0, moveTick++ / (double) QUICK_RAMP_TICKS.i());
                    speed = topSpeed * (QUICK_SLOW.d() + (1 - QUICK_SLOW.d()) * k);
                }
                Player src = plugin.getServer().getPlayer(owner);
                if (guide && steerTick++ < GUIDE_TICKS.i() && bounces == 0 && src != null && !src.isDead() && src.getWorld().equals(w)) {
                    heading = steer(src, pos, heading);         // 빛의 인도서 (튕긴 뒤에는 그대로 나아감)
                }
                int before = hit.size();
                boolean stop = false;
                double left = speed;
                while (left > 1e-6) {
                    Vector prev = pos.clone();
                    Vector next;
                    boolean flipX = false, flipZ = false;
                    if (mirror) {                               // 회개의 거울 : 벽을 만나면 거기까지 가고 튕김
                        next = pos.clone();
                        while (left > 1e-6) {
                            double d = Math.min(STEP, left);
                            double nx = next.getX() + heading.getX() * d, nz = next.getZ() + heading.getZ() * d;
                            if (wallAt(w, next, nx, nz)) {
                                flipX = wallAt(w, next, nx, next.getZ());
                                flipZ = wallAt(w, next, next.getX(), nz);
                                if (flipX == flipZ) flipX = flipZ = true;      // 모서리 = 온 길로
                                break;
                            }
                            Vector one = walk(w, next, heading, d, true);
                            if (one == null) {
                                stop = true;
                                break;
                            }
                            next = one;
                            left -= d;
                            travelled += d;
                        }
                    } else {
                        next = walk(w, pos, heading, speed, true);
                        left = 0;
                        if (next == null) {
                            stop = true;
                            next = pos;
                        } else travelled += speed;
                    }
                    pos = next;
                    if (src != null) {
                        int had = hit.size();
                        if (heat && s.heatFirst) first = true;              // 열의 상태에서 처음 맞힌 빛기둥 = 그 기둥이 맞힌 모두
                        try (var look = DamageLook.special(src, first)) {
                            damageAlong(w, prev, pos, src, damage, hit, radius, s, glow, blind);
                        }
                        if (hit.size() == had && s.heatFirst) first = false;  // 아직 아무도 안 맞음
                        else if (first) s.heatFirst = false;
                    }
                    if (stop) break;
                    if (flipX || flipZ) {
                        if (bounces++ >= MIRROR_BOUNCES.i()) {   // 다 튕긴 뒤의 벽 = 거기서 끝
                            stop = true;
                            break;
                        }
                        heading = new Vector(heading.getX() * (flipX ? -1 : 1), 0, heading.getZ() * (flipZ ? -1 : 1));
                        w.playSound(pos.toLocation(w), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.5f, 1.2f);
                        w.spawnParticle(Particle.END_ROD, pos.getX(), pos.getY() + 1.5, pos.getZ(), 20, 0.3, 1.2, 0.3, 0.12, null, true);
                    }
                }
                fx.moveTo(pos);
                drawBeam(w, pos, radius, heat);
                if (src != null && hit.size() > before) {          // 맞혔다는 소리 (나에게만)
                    src.playSound(src, Sound.ENTITY_ARROW_HIT_PLAYER, SoundCategory.PLAYERS, 1.0f, 1.0f);
                }
                if (!counted && !hit.isEmpty()) {
                    counted = true;
                    onBeamHit(src, s);
                }
                if (stop || travelled >= BEAM_RANGE.d()) fade = 0;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 열의 상태 : 빛기둥이 처음 대상을 맞힐 때마다 — 15초 안에 두 번째면 45초 열의 상태 (열의 상태 중에는 세지 않음) */
    private void onBeamHit(Player p, State s) {
        long now = System.currentTimeMillis();
        if (now < s.heatUntil) return;
        if (s.lastHitAt > 0 && now - s.lastHitAt <= HEAT_WINDOW_MS.l()) {
            s.heatUntil = now + HEAT_MS.l();
            s.heatFirst = true;
            s.lastHitAt = 0;
            if (p != null) {
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1.0f, 1.6f);
                plugin.getAbilityManager().flash(p, Component.text("열의 상태", NamedTextColor.AQUA, TextDecoration.BOLD), 1.5);
            }
        } else {
            s.lastHitAt = now;
        }
    }

    /** 이번 틱에 지나간 구간 (수평) 에서 반지름 안, 높이 전체 */
    private static void damageAlong(World w, Vector a, Vector b, Player src, double damage, Set<UUID> hit, double radius, State s,
                                    int glow, boolean blind) {
        long now = System.currentTimeMillis();
        Vector mid = a.clone().add(b).multiply(0.5);
        double half = a.distance(b) / 2 + radius + 2;
        Location center = new Location(w, mid.getX(), mid.getY() + BEAM_HEIGHT / 2 - 20, mid.getZ());
        for (LivingEntity e : w.getNearbyLivingEntities(center, half, BEAM_HEIGHT / 2 + 20, half)) {
            if (!AbilityUtil.canHit(src, e) || hit.contains(e.getUniqueId())) continue;
            BoundingBox box = e.getBoundingBox();
            if (box.getMaxY() < Math.min(a.getY(), b.getY()) - 1) continue;          // 기둥 바닥보다 아래
            if (horizontalDistance(a, b, box) > radius) continue;
            hit.add(e.getUniqueId());
            e.setNoDamageTicks(0);
            s.recent.values().removeIf(t -> now - t > REHIT_MS.l());
            boolean rehit = s.recent.containsKey(e.getUniqueId());     // 30초 안에 다시 맞힘 → +25%, 30초 갱신
            s.recent.put(e.getUniqueId(), now);
            AbilityUtil.abilityDamage(e, rehit ? damage * REHIT_MULT.d() : damage, src);
            e.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, glow, 0, false, false, true));
            if (blind) e.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, BLIND_TICKS.i(), 0, false, false, true));
            w.spawnParticle(Particle.END_ROD, e.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.05);
        }
    }

    /** 수평 선분 a→b 와 몸통 상자 사이의 수평 거리 */
    static double horizontalDistance(Vector a, Vector b, BoundingBox box) {
        double cx = box.getCenterX(), cz = box.getCenterZ();
        double abx = b.getX() - a.getX(), abz = b.getZ() - a.getZ();
        double len = abx * abx + abz * abz;
        double t = len < 1e-9 ? 0 : Math.max(0, Math.min(1, ((cx - a.getX()) * abx + (cz - a.getZ()) * abz) / len));
        double px = a.getX() + abx * t, pz = a.getZ() + abz * t;
        double dx = Math.max(box.getMinX() - px, Math.max(0, px - box.getMaxX()));
        double dz = Math.max(box.getMinZ() - pz, Math.max(0, pz - box.getMaxZ()));
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** 빛기둥 바닥 효과 (기둥 줄기는 BeamFx 디스플레이) : 바닥 분출 · 반짝임 · 피해 범위 원 */
    static void drawBeam(World w, Vector base, double radius, boolean heat) {
        double x = base.getX(), y = base.getY(), z = base.getZ();
        Particle.DustOptions ring = heat ? BASE_BLUE : BASE_GOLD;
        int n = (int) Math.round(16 * radius);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            w.spawnParticle(Particle.DUST, x + Math.cos(a) * radius, y + 0.15, z + Math.sin(a) * radius, 1, 0, 0, 0, 0, ring, true);
        }
        w.spawnParticle(Particle.END_ROD, x, y + 1.0, z, 6, 0.45, 0.8, 0.45, 0.025, null, true);
        w.spawnParticle(Particle.DUST, x, y + 0.18, z, 25, 0.65, 0.08, 0.65, 0, BASE_HOT, true);
        w.spawnParticle(Particle.DUST, x, y + 0.25, z, 18, radius * 0.6, 0.10, radius * 0.6, 0, ring, true);
    }

    /**
     * 빛기둥 디스플레이 : 뿌리 ItemDisplay 하나에 세로 판 (블록 디스플레이) 을 둥글게 세워 태움 → 뿌리만 옮기면 같이 움직임.
     * 안 = 흰 콘크리트 원통 (반지름 0.85), 밖 = 노란 색유리 원통 (판정 반지름과 같음) — 열의 상태면 하늘색 색유리.
     * 모두 밝기 15 (밤에도 빛남). 나타날 때 아래에서 위로 솟고, 끝날 때 가늘어지며 사라짐
     */
    static final class BeamFx {
        final ItemDisplay root;
        final List<BlockDisplay> core = new ArrayList<>();
        final List<BlockDisplay> shell = new ArrayList<>();
        final double shellR;

        BeamFx(World w, Vector base, double shellRadius, boolean heat) {
            shellR = shellRadius;
            Location at = base.toLocation(w);
            root = w.spawn(at, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setTeleportDuration(1);
            });
            BlockData white = Material.WHITE_CONCRETE.createBlockData();
            BlockData glass = (heat ? Material.LIGHT_BLUE_STAINED_GLASS : Material.YELLOW_STAINED_GLASS).createBlockData();
            for (int i = 0; i < CORE_PANELS; i++) core.add(panel(w, at, white, CORE_RADIUS, i, CORE_PANELS));
            for (int i = 0; i < SHELL_PANELS; i++) shell.add(panel(w, at, glass, shellRadius, i, SHELL_PANELS));
        }

        private BlockDisplay panel(World w, Location at, BlockData data, double r, int i, int n) {
            BlockDisplay d = w.spawn(at, BlockDisplay.class, e -> {
                e.setBlock(data);
                e.setPersistent(false);
                e.setBrightness(new Display.Brightness(15, 15));
                e.setViewRange(8f);
                e.setTransformation(panelTransform(r, i, n, 0.5));
            });
            root.addPassenger(d);
            return d;
        }

        /** 반지름 r 원의 i 번째 세로 판 (폭 = 둘레 / n, 두께 0.06, 높이 h). 판의 폭 방향이 원의 접선 */
        private static Transformation panelTransform(double r, int i, int n, double h) {
            double a = Math.PI * 2 * i / n;
            float width = (float) (2 * Math.PI * r / n * 1.08);
            float thick = 0.06f;
            Quaternionf q = new Quaternionf().rotateY((float) (-a - Math.PI / 2));
            Vector3f half = q.transform(new Vector3f(width / 2, 0, thick / 2));
            Vector3f center = new Vector3f((float) (Math.cos(a) * r), 0, (float) (Math.sin(a) * r));
            return new Transformation(center.sub(half), q, new Vector3f(width, (float) h, thick), new Quaternionf());
        }

        /** 다음 틱에 불러야 솟아오르는 보간이 보임 (생긴 틱에 바꾸면 처음부터 다 자란 모습) */
        void grow() {
            for (int k = 0; k < 2; k++) {
                List<BlockDisplay> list = k == 0 ? core : shell;
                double r = k == 0 ? CORE_RADIUS : shellR;
                for (int i = 0; i < list.size(); i++) {
                    BlockDisplay d = list.get(i);
                    if (!d.isValid()) continue;
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(GROW_TICKS);
                    d.setTransformation(panelTransform(r, i, list.size(), DISPLAY_HEIGHT));
                }
            }
        }

        void moveTo(Vector base) {
            if (!root.isValid()) return;
            Location l = base.toLocation(root.getWorld());
            l.setYaw(0);
            l.setPitch(0);
            root.teleport(l);
        }

        /** 가늘어지며 사라짐 */
        void fade() {
            for (List<BlockDisplay> list : List.of(core, shell)) {
                int n = list.size();
                for (int i = 0; i < n; i++) {
                    BlockDisplay d = list.get(i);
                    if (!d.isValid()) continue;
                    d.setInterpolationDelay(0);
                    d.setInterpolationDuration(FADE_TICKS);
                    d.setTransformation(panelTransform(0.02, i, n, DISPLAY_HEIGHT));
                }
            }
        }

        void remove() {
            for (BlockDisplay d : core) d.remove();
            for (BlockDisplay d : shell) d.remove();
            root.remove();
        }
    }

    // =========================================================================
    // 앉기 + F : 강림
    // =========================================================================

    private void descend(Player p, State s, AbilityManager manager) {
        if (s.riseTick >= 0) return;
        if (!manager.isReady(p, Cool.AC)) {
            manager.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), DESCEND_RANGE.d(), FluidCollisionMode.NEVER, true);
        if (r == null) {
            manager.flashError(p, "200m 안에 닿는 곳이 없습니다");
            return;
        }
        Vector hit = r.getHitPosition();
        double floor = surfaceBelow(p.getWorld(), hit.getX(), hit.getY() + 0.05, hit.getZ());
        if (Double.isNaN(floor)) {
            manager.flashError(p, "내려설 땅이 없습니다");
            return;
        }
        Location to = fitSpot(p, new Location(p.getWorld(), hit.getX(), floor, hit.getZ()));
        if (to == null) {
            manager.flashError(p, "그 자리에 설 곳이 없습니다");
            return;
        }
        s.descendTo = to;
        s.riseTick = 0;
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.8f);
        manager.setCooldown(p, Cool.AC, DESCEND_COOLDOWN.d());
        manager.showActionBar(p);
    }

    private void tickRise(Player p, State s) {
        s.riseTick++;
        p.setVelocity(new Vector(0, RISE_SPEED, 0));
        p.setFallDistance(0);
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 0.2, 0), 2, 0.25, 0.1, 0.25, 0.01);
        if (s.riseTick < RISE_TICKS) return;
        s.riseTick = -1;
        Location to = s.descendTo;
        s.descendTo = null;
        if (to == null || to.getWorld() != p.getWorld()) return;
        Location from = p.getLocation();
        to.setYaw(from.getYaw());
        to.setPitch(from.getPitch());
        World w = to.getWorld();
        // 도착 자리 빛기둥 (피해 X) — 솟았다가 가늘어지며 사라짐
        BeamFx fx = new BeamFx(w, to.toVector(), BEAM_RADIUS.d(), System.currentTimeMillis() < s.heatUntil);
        beams.add(fx);
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                t++;
                if (t == 1) fx.grow();
                if (t == ARRIVE_PILLAR_TICKS) fx.fade();
                if (t >= ARRIVE_PILLAR_TICKS + FADE_TICKS) {
                    fx.remove();
                    beams.remove(fx);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
        p.teleport(to);
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        w.spawnParticle(Particle.END_ROD, to.clone().add(0, 1, 0), 25, 0.4, 0.9, 0.4, 0.06);
        w.playSound(to, Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.3f);
    }

    private static Location fitSpot(Player p, Location at) {
        World w = at.getWorld();
        Vector feet = p.getLocation().toVector();
        BoundingBox body = p.getBoundingBox();
        double[] ups = {0, 0.5, 1.0, 1.5, -0.5};
        for (double up : ups) {
            Vector c = at.toVector().add(new Vector(0, up, 0));
            if (AbilityUtil.canFit(w, body, c.clone().subtract(feet))) return c.toLocation(w);
        }
        for (double dx = -1; dx <= 1; dx += 0.5) {
            for (double dz = -1; dz <= 1; dz += 0.5) {
                for (double up : ups) {
                    Vector c = at.toVector().add(new Vector(dx, up, dz));
                    if (AbilityUtil.canFit(w, body, c.clone().subtract(feet))) return c.toLocation(w);
                }
            }
        }
        return null;
    }

    // =========================================================================
    // 바닥 따라가기
    // =========================================================================

    /**
     * pos(바닥 위) 에서 수평 dir 로 dist 만큼 바닥을 따라 이동.
     * 앞이 벽이면 그 벽 위로. ignoreCeiling = false 면, 벽 위로 올라갈 때 지금 자리 위의 천장 두께가 2블록 이상이면 막힘(null).
     */
    private static Vector walk(World w, Vector pos, Vector dir, double dist, boolean ignoreCeiling) {
        Vector cur = pos.clone();
        int n = Math.max(1, (int) Math.ceil(dist / STEP));
        double step = dist / n;
        for (int i = 0; i < n; i++) {
            double nx = cur.getX() + dir.getX() * step, nz = cur.getZ() + dir.getZ() * step;
            int bx = (int) Math.floor(nx), bz = (int) Math.floor(nz);
            int by = (int) Math.floor(cur.getY() + 0.01);
            if (by >= w.getMaxHeight() || by < w.getMinHeight()) return null;
            Block ahead = w.getBlockAt(bx, by, bz);
            if (ahead.isPassable()) {
                double floor = surfaceBelow(w, nx, cur.getY() + 0.01, nz);   // 내려가기
                cur = new Vector(nx, Double.isNaN(floor) ? cur.getY() : floor, nz);
                continue;
            }
            int top = -1;
            for (int yy = by + 1; yy < w.getMaxHeight(); yy++) {
                if (w.getBlockAt(bx, yy, bz).isPassable()) {
                    top = yy - 1;
                    break;
                }
            }
            if (top < 0) return null;
            if (!ignoreCeiling && ceilingTooThick(w, (int) Math.floor(cur.getX()), by, (int) Math.floor(cur.getZ()), top)) return null;
            cur = new Vector(nx, blockTop(w.getBlockAt(bx, top, bz)), nz);
        }
        return cur;
    }

    /** 회개의 거울 : cur 에서 (x, z) 로 가는 앞이 3블록 이상 솟은 벽인지 */
    private static boolean wallAt(World w, Vector cur, double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z), by = (int) Math.floor(cur.getY() + 0.01);
        if (by < w.getMinHeight() || by >= w.getMaxHeight()) return false;
        double need = MIRROR_WALL.d() - 0.01;
        for (int y = by; y < w.getMaxHeight(); y++) {
            Block b = w.getBlockAt(bx, y, bz);
            if (b.isPassable()) return false;
            if (blockTop(b) - cur.getY() >= need) return true;
        }
        return true;
    }

    /** 빛의 인도서 : 지금 보는 지점 쪽 (시선 뒤쪽이면 바라보는 방향) — 표시선 조종과 같은 규칙 */
    private static Vector steer(Player q, Vector pos, Vector now) {
        Vector to = aimPoint(q, pos).subtract(pos).setY(0), look = AbilityUtil.horizontalForward(q);
        Vector dir = to.lengthSquared() > 0.0025 ? to.normalize() : now;
        return dir.dot(look) < 0 ? look : dir;
    }

    /** 지금 칸 위 (by ~ top) 에 처음 만나는 천장의 두께가 2블록 이상인지 */
    private static boolean ceilingTooThick(World w, int x, int by, int z, int top) {
        for (int yy = by; yy <= top; yy++) {
            if (w.getBlockAt(x, yy, z).isPassable()) continue;
            int t = 0;
            while (yy + t < w.getMaxHeight() && !w.getBlockAt(x, yy + t, z).isPassable()) t++;
            return t >= CEILING_LIMIT;
        }
        return false;
    }

    /** (x, z) 에서 fromY 아래로 첫 바닥 윗면 (없으면 NaN) */
    static double surfaceBelow(World w, double x, double fromY, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int start = (int) Math.floor(fromY);
        int bottom = Math.max(w.getMinHeight(), start - 96);
        for (int yy = Math.min(start, w.getMaxHeight() - 1); yy >= bottom; yy--) {
            Block b = w.getBlockAt(bx, yy, bz);
            if (!b.isPassable()) return blockTop(b);
        }
        return Double.NaN;
    }

    private static double blockTop(Block b) {
        BoundingBox box = b.getBoundingBox();
        return box.getVolume() > 0 ? box.getMaxY() : b.getY() + 1;
    }

    // =========================================================================
    // 매 틱 : 강림 떠오르기 · 쿨타임이 다 돌면 "찼음" 소리
    // =========================================================================

    private void tickAll() {
        AbilityManager m = plugin.getAbilityManager();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null) continue;
            if (s.riseTick >= 0) {
                if (p.isDead() || m.getAbility(p) != this) {
                    s.riseTick = -1;
                    s.descendTo = null;
                } else {
                    tickRise(p, s);
                }
            }
            boolean running = m.get(p, Cool.AB) > 0;
            if (s.cdRunning && !running && s.cast == null && m.getAbility(p) == this) {
                p.playSound(p, SND_READY, SoundCategory.PLAYERS, 1.0f, 1.0f);
            }
            s.cdRunning = running;
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        long heatLeft = s == null ? 0 : s.heatUntil - System.currentTimeMillis();
        Component heat = heatLeft > 0 ? Component.text("열의 상태 " + Cool.format(heatLeft / 1000.0) + "s", NamedTextColor.AQUA) : null;
        if (s != null && s.cast != null) {
            Cast c = s.cast;
            String time;
            if (c.stuck >= 0) time = "막힘";
            else if (c.ticks <= MOVE_DELAY_TICKS.i()) time = "준비";
            else time = String.format("%.1f", Math.max(0, (MOVE_DELAY_TICKS.i() + MOVE_MAX_TICKS.i() - c.ticks) / 20.0)) + "s";
            Component bar = Component.text("빛기둥 " + time, NamedTextColor.WHITE)
                    .append(sep).append(Component.text("좌클릭 - 확정", NamedTextColor.WHITE, TextDecoration.BOLD));
            return heat == null ? bar : bar.append(sep).append(heat);
        }
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        List<Component> parts = new ArrayList<>();
        if (heat != null) parts.add(heat);
        if (ab > 0) parts.add(Component.text("빛기둥 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        if (ac > 0) parts.add(Component.text("강림 " + Cool.format(ac) + "s", NamedTextColor.GRAY));
        if (parts.isEmpty()) return null;
        Component bar = parts.get(0);
        for (int i = 1; i < parts.size(); i++) bar = bar.append(sep).append(parts.get(i));
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        if (s.cast != null) {
            if (s.cast.task != null) s.cast.task.cancel();
            removeLines(s.cast);
            stopChargeSound(plugin.getServer().getPlayer(uuid), s.cast);
        }
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (BeamFx fx : beams) fx.remove();
        beams.clear();
        for (State s : states.values()) if (s.cast != null) removeLines(s.cast);
    }
}
