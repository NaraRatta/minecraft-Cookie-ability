package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Input;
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
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 63번 - 바이크   [앉기 + F 후 앉기를 떼면 탑승 / 탄 채 앉기 = 내리기]
 *   사용자 모델 (crimson_energy_motorcycle.bbmodel → resources/models/crimson_motorcycle.txt, 큐브 130개) 을 블록 디스플레이로 그림.
 *   내가 직접 안장에 탐 (F5 3인칭은 바닐라 카메라, 탄 동안 camera_distance +3)
 *   - W : 서서히 가속 (최대 초당 40m, 8초), 안 누르면 서서히 감속, S : 브레이크. 멈춘 뒤 S 를 다시 누르면 최대 초당 3m 후진
 *   - 바이크는 바라보는 방향으로 바로 돌지만, 실제로 움직이는 방향은 관성 때문에 천천히 따라감 (꺾을수록 감속)
 *     움직이는 방향과 바이크 방향 차이가 45도를 넘으면 기울어지며 더 감속
 *   - 1.5칸 + 마법 20당 1칸 턱은 타고 넘음, 더 높은 벽은 멈춤, 낭떠러지는 떨어짐 (타는 동안 낙하 피해 X)
 *   - 점프 : 땅(물·용암 위 포함)에서 6m, 2초마다 1번
 *   - 물·용암 위를 달릴 수 있음
 *   - 연료 100% : 초당 5m 넘게 앞으로 움직이는 동안 초당 1% × (1 + 속도/40) (최고 속도에서 200%), 물 위 ×1.5, 용암 위 ×0.6.
 *     0% 면 가속 불가. 안 탈 때 초당 0.25% 회복. 탄 채 용암 양동이를 들고 F = 양동이를 비우고 연료 25%
 *   - 좌클릭 (초당 4m 이상, 연료 30% 이상) : 연료 30% 소모, 즉시 내리고 바이크는 그대로 앞으로 달려감.
 *     바이크에 닿는 엔티티 (좌우 3m · 높이 3m) 에 공격력 250% (한 번씩)
 *   - 탄 뒤 받은 피해가 최대 체력의 25% 가 되면 내림. 내리면 바이크는 사라지고 쿨타임 5초 (cool_ab)
 */
public class Ability63_Bike implements Ability, Listener {

    // ===== 수치 설정 =====
    private static final double SCALE = 1.0;                 // 모델 크기 (16px = 1블록)
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(63, "sit F ride", "cooldown", 5.0, "COOLDOWN");
    private static final Patch.Val MOUNT_WINDOW_MS = Patch.ofInt(63, "sit F ride", "mount_window_ms", 5000, "앉기+F 뒤 이 시간 안에 앉기를 떼야 탑승 — 임의로 정한 값");
    private static final Patch.Val DAMAGE_LIMIT_RATIO = Patch.of(63, "sit F ride", "damage_limit_ratio", 0.25, "DAMAGE_LIMIT_RATIO");
    private static final Patch.Val MAX_SPEED = Patch.of(63, "sit F ride", "max_speed", 40.0, "m/s");
    private static final Patch.Val ACCEL = Patch.of(63, "sit F ride", "accel", 5.0, "m/s² (0 → 40 : 8초) — 임의로 정한 값");
    private static final Patch.Val COAST_DECEL = Patch.of(63, "sit F ride", "coast_decel", 40.0 / 6.0, "자연 감속 (40 → 0 : 6초) — 임의로 정한 값");
    private static final Patch.Val BRAKE = Patch.of(63, "sit F ride", "brake", 40.0 / 1.5, "브레이크 (40 → 0 : 1.5초) — 임의로 정한 값");
    private static final Patch.Val REVERSE_MAX = Patch.of(63, "sit F ride", "reverse_max", 3.0, "REVERSE_MAX");
    private static final Patch.Val REVERSE_ACCEL = Patch.of(63, "sit F ride", "reverse_accel", 3.0, "0 → -3 : 1초 — 임의로 정한 값");
    private static final Patch.Val GRIP_SLOW = Patch.of(63, "sit F ride", "grip_slow", 12.0, "움직이는 방향이 따라가는 속도 (틱당 도, 느릴 때) — 임의로 정한 값");
    private static final Patch.Val GRIP_FAST = Patch.of(63, "sit F ride", "grip_fast", 3.0, "(최고 속도일 때) — 임의로 정한 값");
    private static final Patch.Val CURVE_LOSS = Patch.of(63, "sit F ride", "curve_loss", 0.05, "움직이는 방향이 1도 꺾일 때마다 잃는 속도 (m/s) — 임의로 정한 값");
    private static final Patch.Val LEAN_SLOWDOWN = Patch.of(63, "sit F ride", "lean_slowdown", 25.0, "차이 180도일 때 추가 감속 (m/s²), 45도에서 0 — 임의로 정한 값");
    private static final Patch.Val STEP_BASE = Patch.of(63, "sit F ride", "step_base", 1.5, "올라갈 수 있는 높이");
    private static final Patch.Val STEP_PER_AP = Patch.of(63, "sit F ride", "step_per_ap", 1.0 / 20.0, "마법 20당 1칸");
    private static final Patch.Val FUEL_PER_SEC = Patch.of(63, "fuel", "fuel_per_sec", 1.0, "FUEL_PER_SEC");
    private static final Patch.Val FUEL_FREE_SPEED = Patch.of(63, "fuel", "fuel_free_speed", 5.0, "초당 5m 이하에서는 연료 소모 X");
    private static final Patch.Val FUEL_WATER_MULT = Patch.of(63, "fuel", "fuel_water_mult", 1.5, "FUEL_WATER_MULT");
    private static final Patch.Val FUEL_LAVA_MULT = Patch.of(63, "fuel", "fuel_lava_mult", 0.6, "\"0.4 감소\" → 0.6 배");
    private static final Patch.Val FUEL_REGEN_PER_SEC = Patch.of(63, "fuel", "fuel_regen_per_sec", 0.25, "FUEL_REGEN_PER_SEC");
    private static final Patch.Val LAVA_REFUEL = Patch.of(63, "fuel", "lava_refuel", 25.0, "탄 채 용암 양동이 + F");
    private static final Patch.Val JUMP_HEIGHT = Patch.of(63, "jump", "jump_height", 6.0, "JUMP_HEIGHT");
    private static final Patch.Val JUMP_INTERVAL_MS = Patch.ofInt(63, "jump", "jump_interval_ms", 2000, "JUMP_INTERVAL_MS");
    private static final Patch.Val LAUNCH_DAMAGE = Patch.of(63, "left launch", "launch_damage", 2.5, "LAUNCH_DAMAGE");
    private static final Patch.Val LAUNCH_FUEL = Patch.of(63, "left launch", "launch_fuel", 30.0, "LAUNCH_FUEL");
    private static final Patch.Val LAUNCH_MIN_SPEED = Patch.of(63, "left launch", "launch_min_speed", 4.0, "LAUNCH_MIN_SPEED");
    private static final Patch.Val LAUNCH_HALF_WIDTH = Patch.of(63, "left launch", "launch_half_width", 1.5, "3 × 3 판정");
    private static final Patch.Val LAUNCH_HEIGHT = Patch.of(63, "left launch", "launch_height", 3.0, "LAUNCH_HEIGHT");
    private static final Patch.Val LAUNCH_MAX_TICKS = Patch.ofInt(63, "left launch", "launch_max_ticks", 20 * 6, "달려가는 최대 시간 — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final double LEAN_START = 45.0;           // 움직이는 방향과 바이크 방향 차이가 이보다 크면 기울어짐
    private static final double LEAN_MAX = 35.0;             // 최대 기울기 (도) — 임의로 정한 값
    private static final double LEAN_RATE = 3.0;             // 틱당 기울기 변화 (도) — 임의로 정한 값
    private static final double JUMP_PITCH = 25.0;           // 점프 때 앞이 들리는 각도 — 임의로 정한 값
    private static final double PITCH_UP_RATE = 3.0;         // 틱당 (들릴 때) — 임의로 정한 값
    private static final double PITCH_DOWN_RATE = 5.0;       // 틱당 (땅에 닿은 뒤 돌아올 때) — 임의로 정한 값
    // 타고 달리며 부딪히기 (2026-12-01) : 10m/s 이상, 공격력 50% → 최대 속도 40m/s 에서 150% (속도 비례), 넉백 = 속도의 50%, 같은 대상 1초에 한 번
    private static final double RAM_SPEED = 10, RAM_MIN = 0.5, RAM_MAX = 1.5, RAM_KNOCK = 0.5;   // 시작 속도 — 임의로 정한 값
    private static final long RAM_GAP_MS = 1000;
    private static final double CAMERA_EXTRA = 3.0;          // 탑승 중 F5 카메라 거리 +3
    private static final double GRAVITY = 0.08;              // 블록/틱²
    private static final double CLIMB_MIN = 0.25;            // 턱 오를 때 틱당 최소 상승 (블록) — 임의로 정한 값
    private static final double GROUND_SNAP = 0.35;          // 이 정도 낮은 바닥은 떨어지지 않고 바로 붙음 (흙 길 등) — 임의로 정한 값
    private static final double MODEL_GROUND = 0.6;          // 모델 바닥이 z = -0.6px 이라 그만큼 올림
    private static final double NOSE = 42.84 / 16.0, TAIL = 33.75 / 16.0;   // 가운데에서 코 끝·꼬리 끝 (블록)
    private static final double FRONT_WHEEL = 20.0 / 16.0, REAR_WHEEL = 22.0 / 16.0;   // 가운데에서 앞·뒤 바퀴 축 (블록)
    private static final double SEAT_X = 13, SEAT_Z = 19.7;  // 안장 (모델 px)
    private static final double SEAT_DROP = 0.0;             // 앉는 높이 보정 (블록) — 게임에서 맞출 것

    /** 텍스처 4×4 칸 → 블록 (색이 가장 비슷한 것) */
    private static final Material[] CELL_BLOCKS = {
            Material.BLACK_CONCRETE, Material.NETHER_WART_BLOCK, Material.RED_CONCRETE, Material.REDSTONE_BLOCK,
            Material.ORANGE_CONCRETE, Material.GOLD_BLOCK, Material.BROWN_CONCRETE, Material.GRAY_CONCRETE,
            Material.BLACK_CONCRETE, Material.SMOOTH_SANDSTONE, Material.YELLOW_CONCRETE_POWDER, Material.NETHER_WART_BLOCK,
            Material.POLISHED_BLACKSTONE, Material.ORANGE_TERRACOTTA, Material.ORANGE_CONCRETE_POWDER, Material.RED_NETHER_BRICKS};
    /** 빛나는 칸 (주황·노랑·밝은 빨강) */
    private static final boolean[] CELL_GLOW = {
            false, false, false, true,
            true, true, false, false,
            false, false, true, false,
            false, true, true, false};

    private record Cube(Vector3f from, Vector3f to, Vector3f origin, Vector3f rot, int cell) {}

    private enum Surface { GROUND, WATER, LAVA, AIR }

    private static final class Ride {
        UUID owner;
        World world;
        ItemDisplay root;
        final List<BlockDisplay> parts = new ArrayList<>();
        ItemDisplay seat;
        Vector pos;
        double yaw;          // 바이크가 보는 방향 (마인크래프트 yaw, 도)
        double moveYaw;      // 실제로 움직이는 방향 (관성)
        double renderedYaw = Double.NaN;
        double lean;         // 기울기 (도, + = 오른쪽으로)
        double renderedLean;
        double pitch;        // 점프 때 앞이 들리는 각도 (도, + = 앞이 위로)
        double renderedPitch;
        boolean jumping;     // 점프해서 아직 땅에 안 닿음
        double speed;        // m/s (- = 후진)
        double vy;
        Surface surface = Surface.GROUND;
        double stepHeight = STEP_BASE.d();
        boolean prevBack;
        boolean reverseArmed;
        long lastJump;
        double damageTaken;
        boolean ending;
        final java.util.Map<UUID, Long> rammed = new java.util.HashMap<>();
        // 좌클릭으로 보낸 빈 바이크
        boolean launched;
        int launchTicks;
        double launchDamage;
        final Set<UUID> hit = new HashSet<>();
        BukkitRunnable task;
    }

    private static final class State {
        double fuel = 100.0;
        long mountArmedAt;
        Ride ride;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey cameraKey;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Cube> cubes = new ArrayList<>();
    private static final Quaternionf MODEL_TO_MC;

    static {
        // 모델 (X 길이·앞 -X, Y 좌우, Z 위) → 마인크래프트 (앞 +Z, 위 +Y) : mc = (-mY, mZ, -mX)
        Matrix3f m = new Matrix3f();
        m.setColumn(0, 0, 0, -1);
        m.setColumn(1, -1, 0, 0);
        m.setColumn(2, 0, 1, 0);
        MODEL_TO_MC = m.getNormalizedRotation(new Quaternionf());
    }

    public Ability63_Bike(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.cameraKey = new NamespacedKey(plugin, "bike_camera");
        loadModel();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 63;
    }

    @Override
    public String name() {
        return "바이크";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private void loadModel() {
        try (InputStream in = plugin.getResource("models/crimson_motorcycle.txt")) {
            if (in == null) {
                plugin.getLogger().warning("63번 바이크 모델 파일이 없습니다 (models/crimson_motorcycle.txt)");
                return;
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] t = line.split("\\s+");
                float[] f = new float[12];
                for (int i = 0; i < 12; i++) f[i] = Float.parseFloat(t[i]);
                cubes.add(new Cube(new Vector3f(f[0], f[1], f[2]), new Vector3f(f[3], f[4], f[5]),
                        new Vector3f(f[6], f[7], f[8]), new Vector3f(f[9], f[10], f[11]), Integer.parseInt(t[12])));
            }
        } catch (Exception e) {
            plugin.getLogger().warning("63번 바이크 모델을 읽지 못했습니다: " + e.getMessage());
        }
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.ride != null) {
            // 탄 채 용암 양동이를 들고 F = 비우고 연료 25%
            var inv = player.getInventory();
            if (inv.getItemInMainHand().getType() == Material.LAVA_BUCKET) {
                if (s.fuel >= 100) {
                    manager.flashError(player, "연료가 가득 차 있습니다");
                    return true;
                }
                inv.setItemInMainHand(new org.bukkit.inventory.ItemStack(Material.BUCKET));
                s.fuel = Math.min(100, s.fuel + LAVA_REFUEL.d());
                player.playSound(player.getLocation(), Sound.ITEM_BUCKET_EMPTY_LAVA, 1.0f, 1.0f);
                manager.showActionBar(player);
            }
            return true;
        }
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (!manager.isReady(player, Cool.AB)) {
            manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
            return true;
        }
        if (cubes.isEmpty()) {
            manager.flashError(player, "바이크 모델을 불러오지 못했습니다");
            return true;
        }
        s.mountArmedAt = System.currentTimeMillis();
        player.playSound(player.getLocation(), Sound.BLOCK_PISTON_EXTEND, 0.5f, 1.4f);
        return true;
    }

    /** 탄 채 좌클릭 = 바이크 날려 보내기 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.ride == null) return false;
        Ride r = s.ride;
        if (r.speed < LAUNCH_MIN_SPEED.d()) {
            manager.flashError(player, "초당 " + (int) LAUNCH_MIN_SPEED.d() + "m 이상 달릴 때만 쓸 수 있습니다");
            return true;
        }
        if (s.fuel < LAUNCH_FUEL.d()) {
            manager.flashError(player, "연료가 " + (int) LAUNCH_FUEL.d() + "% 이상 있어야 합니다");
            return true;
        }
        s.fuel -= LAUNCH_FUEL.d();
        r.launchDamage = StatBridge.getAttackDamage(player) * LAUNCH_DAMAGE.d();
        r.launched = true;
        r.lean = 0;
        // 나만 내림 (바이크는 계속 감)
        s.ride = null;
        r.ending = true;
        if (r.seat != null) r.seat.eject();
        r.ending = false;
        afterLeave(player, false, null);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.5f);
        return true;
    }

    /** 앉기+F 뒤 앉기를 떼면 탑승 */
    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (event.isSneaking()) return;
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.ride != null || s.mountArmedAt == 0) return;
        boolean ok = System.currentTimeMillis() - s.mountArmedAt <= MOUNT_WINDOW_MS.l();
        s.mountArmedAt = 0;
        if (ok && plugin.getAbilityManager().getAbility(p) == this) mount(p, s);
    }

    // =========================================================================
    // 패시브 : 연료 회복 · 액션바
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.ride == null && s.fuel < 100) {
            // 기술가속 : 같은 양을 채우는 시간이 줄어듦 (20% → 회복 속도 1/0.8 배), 최대 90%
            double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(player)));
            s.fuel = Math.min(100, s.fuel + FUEL_REGEN_PER_SEC.d() / 10.0 / (1 - haste / 100.0));
        }
        if (s.ride != null || s.fuel < 100) manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        Component bar = null;
        if (s.ride != null) {
            bar = Component.text("속도 " + Math.round(Math.abs(s.ride.speed)) + " m/s" + (s.ride.speed < -0.05 ? " (후진)" : ""), NamedTextColor.WHITE);
        }
        if (s.fuel < 100) {
            Component fuel = Component.text("연료 " + (int) Math.floor(s.fuel) + "%", s.fuel > 30 ? NamedTextColor.GOLD : NamedTextColor.RED);
            bar = bar == null ? fuel : bar.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(fuel);
        }
        double cd = manager.get(player, Cool.AB);
        if (s.ride == null && cd > 0) {
            Component c = Component.text("쿨타임 " + Cool.format(cd) + "s", NamedTextColor.GRAY);
            bar = bar == null ? c : bar.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(c);
        }
        return bar;
    }

    // =========================================================================
    // 탑승 · 내리기
    // =========================================================================

    private void mount(Player p, State s) {
        World w = p.getWorld();
        Location at = p.getLocation();
        Ride r = new Ride();
        r.owner = p.getUniqueId();
        r.world = w;
        r.pos = at.toVector();
        r.yaw = at.getYaw();
        r.moveYaw = r.yaw;
        r.stepHeight = STEP_BASE.d() + Math.floor(StatBridge.getMagic(p) * STEP_PER_AP.d());

        Location rootAt = at.clone();
        rootAt.setYaw(0);
        rootAt.setPitch(0);
        r.root = w.spawn(rootAt, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        for (Cube c : cubes) {
            int cell = Math.max(0, Math.min(15, c.cell()));
            BlockDisplay part = w.spawn(r.root.getLocation(), BlockDisplay.class, d -> {
                d.setBlock(CELL_BLOCKS[cell].createBlockData());
                d.setPersistent(false);
                if (CELL_GLOW[cell]) d.setBrightness(new Display.Brightness(15, 15));
                d.setInterpolationDuration(1);
            });
            r.root.addPassenger(part);
            r.parts.add(part);
        }
        applyYaw(r, true);

        // 내가 안장에 직접 탐
        r.seat = w.spawn(seatLocation(r), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        r.seat.addPassenger(p);
        addCameraDistance(p);

        s.ride = r;
        s.mountArmedAt = 0;
        w.playSound(at, Sound.ENTITY_BLAZE_SHOOT, 0.6f, 0.6f);
        plugin.getAbilityManager().showActionBar(p);

        r.task = new BukkitRunnable() {
            @Override
            public void run() {
                if (r.launched) {
                    if (!tickLaunched(r)) {
                        cancel();
                        destroy(r, true);
                    }
                    return;
                }
                Player q = Bukkit.getPlayer(r.owner);
                if (q == null || q.isDead() || s.ride != r || !r.root.isValid() || !r.seat.isValid()) {
                    cancel();
                    if (s.ride == r) dismount(q, s, null);
                    return;
                }
                tickRide(q, s, r);
            }
        };
        r.task.runTaskTimer(plugin, 1L, 1L);
    }

    /** 탄 채 내리기 (바이크도 사라짐) */
    private void dismount(Player p, State s, String reason) {
        Ride r = s.ride;
        if (r == null) return;
        s.ride = null;
        r.ending = true;
        if (r.task != null) r.task.cancel();
        Vector right = new Vector(-Math.cos(Math.toRadians(r.yaw)), 0, -Math.sin(Math.toRadians(r.yaw)));
        Location drop = r.pos.clone().add(right.multiply(1.5)).add(new Vector(0, 0.2, 0)).toLocation(r.world);
        if (r.seat != null) r.seat.eject();
        destroy(r, false);
        if (p == null) return;
        if (!p.isDead()) {
            drop.setYaw(p.getLocation().getYaw());
            drop.setPitch(p.getLocation().getPitch());
            Location ground = AbilityUtil.groundBelow(drop.clone().add(0, 1, 0), 4);
            p.teleport(ground != null ? ground : drop);
        }
        afterLeave(p, true, reason);
    }

    /** 내린 뒤 공통 정리 */
    private void afterLeave(Player p, boolean sound, String reason) {
        removeCameraDistance(p);
        p.setFallDistance(0);
        if (sound) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_PISTON_CONTRACT, 0.6f, 1.2f);
        if (reason != null) plugin.getAbilityManager().flashError(p, reason);
        plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
    }

    private void destroy(Ride r, boolean effect) {
        if (effect && r.root != null && r.root.isValid()) {
            Location at = r.pos.toLocation(r.world).add(0, 1, 0);
            r.world.spawnParticle(Particle.EXPLOSION, at, 2, 0.8, 0.4, 0.8, 0);
            r.world.spawnParticle(Particle.LARGE_SMOKE, at, 20, 1.0, 0.5, 1.0, 0.02);
            r.world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.2f);
        }
        for (BlockDisplay d : r.parts) d.remove();
        if (r.root != null) r.root.remove();
        if (r.seat != null) r.seat.remove();
    }

    private void addCameraDistance(Player p) {
        AttributeInstance inst = p.getAttribute(Attribute.CAMERA_DISTANCE);
        if (inst == null) return;
        inst.removeModifier(cameraKey);
        inst.addModifier(new AttributeModifier(cameraKey, CAMERA_EXTRA, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void removeCameraDistance(Player p) {
        AttributeInstance inst = p.getAttribute(Attribute.CAMERA_DISTANCE);
        if (inst != null) inst.removeModifier(cameraKey);
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        states.remove(uuid);   // 능력을 새로 받으면 연료 100%
    }

    /** 나갈 때 : 바이크에서 내리고 연료는 남김 (나가 있는 동안 회복 X) */
    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        if (s.ride != null) dismount(Bukkit.getPlayer(uuid), s, null);
        s.mountArmedAt = 0;
    }

    // =========================================================================
    // 매 틱 : 입력 · 이동 · 그리기
    // =========================================================================

    private void tickRide(Player p, State s, Ride r) {
        if (p.getVehicle() != r.seat) r.seat.addPassenger(p);
        Input in = p.getCurrentInput();
        boolean fwd = in.isForward(), back = in.isBackward();
        double dt = 1.0 / 20.0;

        // ----- 속도 -----
        if (fwd && !back) {
            if (r.speed < 0) r.speed = Math.min(0, r.speed + BRAKE.d() * dt);
            else if (s.fuel > 0) r.speed = Math.min(MAX_SPEED.d(), r.speed + ACCEL.d() * dt);
            else r.speed = Math.max(0, r.speed - COAST_DECEL.d() * dt);
            r.reverseArmed = false;
        } else if (back) {
            if (r.speed > 0) {
                r.speed = Math.max(0, r.speed - BRAKE.d() * dt);
                r.reverseArmed = false;
            } else {
                if (!r.prevBack && r.speed == 0) r.reverseArmed = true;   // 멈춘 뒤 S 를 다시 누름
                if (r.reverseArmed) r.speed = Math.max(-REVERSE_MAX.d(), r.speed - REVERSE_ACCEL.d() * dt);
            }
        } else {
            coast(r, dt);
        }
        r.prevBack = back;

        // ----- 방향 : 바이크는 바로 내 시선 방향, 움직이는 방향은 관성으로 따라감 -----
        r.yaw = wrap(p.getLocation().getYaw());
        if (Math.abs(r.speed) < 0.5 || r.speed < 0) {
            r.moveYaw = r.yaw;
        } else {
            double k = Math.min(1, Math.abs(r.speed) / MAX_SPEED.d());
            double grip = GRIP_SLOW.d() + (GRIP_FAST.d() - GRIP_SLOW.d()) * k;
            double diff = wrap(r.yaw - r.moveYaw);
            double turn = Math.max(-grip, Math.min(grip, diff));
            r.moveYaw = wrap(r.moveYaw + turn);
            r.speed = Math.max(0, r.speed - Math.abs(turn) * CURVE_LOSS.d());          // 꺾일 때 감속
        }

        // ----- 45도 넘게 미끄러지는 중 : 기울어짐 + 추가 감속 -----
        double slip = wrap(r.yaw - r.moveYaw);
        double leanTarget = 0;
        if (Math.abs(slip) > LEAN_START && r.speed > 0.5) {
            double over = (Math.abs(slip) - LEAN_START) / (180.0 - LEAN_START);
            leanTarget = Math.signum(slip) * LEAN_MAX * Math.min(1, 0.4 + over);
            r.speed = Math.max(0, r.speed - LEAN_SLOWDOWN.d() * over * dt);
        }
        if (r.jumping || r.pitch > 0.01) leanTarget = 0;   // 점프 모션 중에는 커브 기울기 X (감속은 그대로)
        if (r.lean < leanTarget) r.lean = Math.min(leanTarget, r.lean + LEAN_RATE);
        else if (r.lean > leanTarget) r.lean = Math.max(leanTarget, r.lean - LEAN_RATE);

        // ----- 점프 (땅에서만, 2초마다) -----
        long now = System.currentTimeMillis();
        if (in.isJump() && r.surface != Surface.AIR && r.vy == 0 && now - r.lastJump >= JUMP_INTERVAL_MS.l()) {
            r.lastJump = now;
            r.vy = Math.sqrt(2 * GRAVITY * JUMP_HEIGHT.d());
            r.surface = Surface.AIR;
            r.jumping = true;
            r.world.playSound(r.pos.toLocation(r.world), Sound.ENTITY_BLAZE_SHOOT, 0.6f, 1.6f);
        }

        // ----- 이동 -----
        move(r);
        if (r.speed >= RAM_SPEED) ram(p, r);

        // ----- 점프 모션 : 공중에서는 앞이 들리고, 땅에 닿으면 원래대로 -----
        if (r.jumping && r.surface != Surface.AIR) r.jumping = false;
        double pitchTarget = r.jumping ? JUMP_PITCH : 0;
        if (r.pitch < pitchTarget) r.pitch = Math.min(pitchTarget, r.pitch + PITCH_UP_RATE);
        else if (r.pitch > pitchTarget) r.pitch = Math.max(pitchTarget, r.pitch - PITCH_DOWN_RATE);

        // ----- 연료 (빠를수록 많이, 물 ×1.5, 용암 ×0.6) -----
        if (r.speed > FUEL_FREE_SPEED.d()) {
            double mult = 1 + Math.min(1, r.speed / MAX_SPEED.d());
            if (r.surface == Surface.WATER) mult *= FUEL_WATER_MULT.d();
            else if (r.surface == Surface.LAVA) mult *= FUEL_LAVA_MULT.d();
            s.fuel = Math.max(0, s.fuel - FUEL_PER_SEC.d() * mult * dt);
        }

        render(r);
        p.setFallDistance(0);
    }

    /** 좌클릭으로 보낸 빈 바이크 : 그대로 앞으로 달리며 닿는 엔티티에 피해. false 면 끝 */
    private boolean tickLaunched(Ride r) {
        if (!r.root.isValid()) return false;
        if (++r.launchTicks > LAUNCH_MAX_TICKS.i()) return false;
        coast(r, 1.0 / 20.0);
        if (r.lean > 0) r.lean = Math.max(0, r.lean - LEAN_RATE);
        else if (r.lean < 0) r.lean = Math.min(0, r.lean + LEAN_RATE);
        r.moveYaw = r.yaw;
        r.jumping = false;
        if (r.pitch > 0) r.pitch = Math.max(0, r.pitch - PITCH_DOWN_RATE);
        double before = r.speed;
        move(r);
        hitAlongBike(r);
        render(r);
        if (r.launchTicks % 2 == 0) {
            r.world.spawnParticle(Particle.FLAME, r.pos.toLocation(r.world).add(0, 0.8, 0), 3, 0.5, 0.3, 0.5, 0.01);
        }
        return r.speed > 0.3 && !(before > 0.3 && r.speed == 0);
    }

    private static void coast(Ride r, double dt) {
        if (r.speed > 0) r.speed = Math.max(0, r.speed - COAST_DECEL.d() * dt);
        else if (r.speed < 0) r.speed = Math.min(0, r.speed + COAST_DECEL.d() * dt);
    }

    private void hitAlongBike(Ride r) {
        Player owner = Bukkit.getPlayer(r.owner);
        Vector h = heading(r.yaw);
        Vector right = new Vector(-h.getZ(), 0, h.getX());
        Location mid = r.pos.toLocation(r.world).add(0, LAUNCH_HEIGHT.d() / 2, 0);
        double reach = Math.max(NOSE, TAIL) * SCALE + 2;
        for (LivingEntity le : r.world.getNearbyLivingEntities(mid, reach, LAUNCH_HEIGHT.d(), reach)) {
            if (!AbilityUtil.canHit(r.owner, le)) continue;
            if (r.hit.contains(le.getUniqueId())) continue;
            BoundingBox box = le.getBoundingBox();
            Vector rel = box.getCenter().subtract(r.pos);
            double along = rel.dot(h), side = Math.abs(rel.dot(right));
            double half = box.getWidthX() / 2;
            if (along < -TAIL * SCALE - half || along > NOSE * SCALE + half) continue;
            if (side > LAUNCH_HALF_WIDTH.d() + half) continue;
            if (box.getMaxY() < r.pos.getY() || box.getMinY() > r.pos.getY() + LAUNCH_HEIGHT.d()) continue;
            r.hit.add(le.getUniqueId());
            if (owner != null) AbilityUtil.abilityDamage(le, r.launchDamage, owner);
            else le.damage(r.launchDamage);
            r.world.playSound(le.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.8f);
        }
    }

    /** 타고 달리며 부딪힌 생물 : 속도 비례 피해 + 넉백 (같은 대상 1초에 한 번) */
    private void ram(Player p, Ride r) {
        long now = System.currentTimeMillis();
        Vector h = heading(r.yaw);
        Vector right = new Vector(-h.getZ(), 0, h.getX());
        Location mid = r.pos.toLocation(r.world).add(0, LAUNCH_HEIGHT.d() / 2, 0);
        double reach = Math.max(NOSE, TAIL) * SCALE + 2;
        double sp = Math.abs(r.speed);
        double k = Math.max(0, Math.min(1, (sp - RAM_SPEED) / (MAX_SPEED.d() - RAM_SPEED)));
        double dmg = StatBridge.getAttackDamage(p) * (RAM_MIN + (RAM_MAX - RAM_MIN) * k);
        for (LivingEntity le : r.world.getNearbyLivingEntities(mid, reach, LAUNCH_HEIGHT.d(), reach)) {
            if (!AbilityUtil.canHit(p, le) || le.getVehicle() == r.seat) continue;
            Long last = r.rammed.get(le.getUniqueId());
            if (last != null && now - last < RAM_GAP_MS) continue;
            BoundingBox box = le.getBoundingBox();
            Vector rel = box.getCenter().subtract(r.pos);
            double along = rel.dot(h), side = Math.abs(rel.dot(right)), half = box.getWidthX() / 2;
            if (along < 0 || along > NOSE * SCALE + half) continue;          // 앞쪽만
            if (side > 0.8 + half) continue;
            if (box.getMaxY() < r.pos.getY() || box.getMinY() > r.pos.getY() + 2.2) continue;
            r.rammed.put(le.getUniqueId(), now);
            le.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(le, dmg, p);
            Cc.push(le, Cc.Type.KNOCKBACK, le.getVelocity().add(h.clone().multiply(sp * RAM_KNOCK / 20.0).setY(0.35)));
            r.world.playSound(le.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.8f);
        }
        if (r.rammed.size() > 64) r.rammed.values().removeIf(v -> now - v >= RAM_GAP_MS);
    }

    private void render(Ride r) {
        Location rootLoc = r.pos.toLocation(r.world);
        rootLoc.setYaw(0);
        rootLoc.setPitch(0);
        r.root.teleport(rootLoc);
        applyYaw(r, false);
        if (r.seat != null && r.seat.isValid()) r.seat.teleport(seatLocation(r));
    }

    private static double wrap(double deg) {
        deg %= 360;
        if (deg >= 180) deg -= 360;
        if (deg < -180) deg += 360;
        return deg;
    }

    private static Vector heading(double yaw) {
        double rad = Math.toRadians(yaw);
        return new Vector(-Math.sin(rad), 0, Math.cos(rad));
    }

    /** 수평 이동 (턱 오르기·벽에 막힘) + 중력 + 물·용암 위 달리기 */
    private void move(Ride r) {
        World w = r.world;
        Vector dir = heading(r.moveYaw);
        if (r.speed < 0) dir.multiply(-1);
        double front = (r.speed >= 0 ? NOSE : TAIL) * SCALE;
        double wheel = (r.speed >= 0 ? FRONT_WHEEL : REAR_WHEEL) * SCALE;
        double step = r.stepHeight;
        double left = Math.abs(r.speed / 20.0);
        double y = r.pos.getY();
        while (left > 1e-6) {
            double s = Math.min(0.25, left);
            Vector next = r.pos.clone().add(dir.clone().multiply(s));
            // 벽 : 코끝·앞바퀴·가운데 중 하나라도 "올라갈 수 있는 높이 위" 까지 막혀 있으면 멈춤
            // (그보다 낮은 턱은 막지 않음 → 높이는 아래에서 바퀴 기준으로 따라감)
            if (tooHigh(w, next.clone().add(dir.clone().multiply(front)), y, step)
                    || tooHigh(w, next.clone().add(dir.clone().multiply(wheel)), y, step)
                    || tooHigh(w, next, y, step)) {
                r.speed = 0;
                break;
            }
            r.pos = next;
            left -= s;
        }

        // 높이 : 앞바퀴·뒷바퀴·가운데가 실제로 딛는 바닥 중 가장 높은 곳 (물·용암 표면 포함)
        double fall = Math.max(0, -r.vy);
        Vector h = heading(r.yaw);
        RayTraceResult hit = null;
        for (double off : new double[]{0, FRONT_WHEEL * SCALE, -REAR_WHEEL * SCALE}) {
            Vector at = r.pos.clone().add(h.clone().multiply(off));
            double fromY = y + step + 0.05;
            if (collides(w, at, fromY - 0.02, fromY + 0.02)) continue;   // 이 자리는 너무 높게 막힘 (벽 판정에서 처리)
            RayTraceResult one = w.rayTraceBlocks(new Location(w, at.getX(), fromY, at.getZ()), new Vector(0, -1, 0),
                    step + 2.0 + fall, FluidCollisionMode.ALWAYS, true);
            if (one != null && (hit == null || one.getHitPosition().getY() > hit.getHitPosition().getY())) hit = one;
        }
        double gy = hit == null ? Double.NEGATIVE_INFINITY : hit.getHitPosition().getY();
        Surface under = Surface.GROUND;
        if (hit != null && hit.getHitBlock() != null) {
            Material m = hit.getHitBlock().getType();
            if (m == Material.WATER || m == Material.BUBBLE_COLUMN) under = Surface.WATER;
            else if (m == Material.LAVA) under = Surface.LAVA;
        }
        if (r.vy <= 0 && hit != null && gy >= r.pos.getY() - GROUND_SNAP - fall) {
            // 땅 위 : 올라갈 때는 서서히 (빠를수록 빨리), 살짝 내려갈 때는 바로 붙음
            if (gy > r.pos.getY()) {
                double climb = Math.max(CLIMB_MIN, Math.abs(r.speed) / 20.0 * 0.8);
                r.pos.setY(Math.min(gy, r.pos.getY() + climb));
            } else {
                r.pos.setY(gy);
            }
            r.vy = 0;
            r.surface = under;
        } else {
            r.vy = Math.max(-3.0, r.vy - GRAVITY);
            double ny = r.pos.getY() + r.vy;
            if (r.vy < 0 && hit != null && ny <= gy) {
                ny = gy;
                r.vy = 0;
                r.surface = under;
            } else {
                r.surface = Surface.AIR;
            }
            // 위로 뜰 때 천장에 막힘
            if (r.vy > 0 && solidAt(w, new Vector(r.pos.getX(), ny, r.pos.getZ()), 2.0)) {
                r.vy = 0;
                ny = r.pos.getY();
            }
            r.pos.setY(ny);
        }
    }

    /** 이 자리 (가로 0.3 × 0.3) 의 y0 ~ y1 높이에 실제 충돌 상자가 있는지 (반블록·계단도 실제 모양으로) */
    private static boolean collides(World w, Vector at, double y0, double y1) {
        return w.hasCollisionsIn(new BoundingBox(at.getX() - 0.15, y0, at.getZ() - 0.15, at.getX() + 0.15, y1, at.getZ() + 0.15));
    }

    /** 이 자리에 올라갈 수 있는 높이 (y + step) 바로 위까지 막혀 있으면 = 넘을 수 없는 벽 */
    private static boolean tooHigh(World w, Vector at, double y, double step) {
        return collides(w, at, y + step + 0.02, y + step + 0.3);
    }

    private static boolean solidAt(World w, Vector at, double up) {
        Block b = w.getBlockAt(at.getBlockX(), (int) Math.floor(at.getY() + up), at.getBlockZ());
        return !b.isPassable();
    }

    private Location seatLocation(Ride r) {
        Vector local = modelPoint(SEAT_X, 0, SEAT_Z);
        Vector3f f = bodyQuat(r).transform(new Vector3f((float) local.getX(), (float) local.getY(), (float) local.getZ()));
        Vector world = new Vector(f.x, f.y + bodyLift(r), f.z).add(r.pos).add(new Vector(0, -SEAT_DROP, 0));
        Location loc = world.toLocation(r.world);
        loc.setYaw((float) r.yaw);
        return loc;
    }

    /** 모델 좌표 (px) → 바이크 기준 마인크래프트 좌표 (블록, yaw 0) */
    private static Vector modelPoint(double mx, double my, double mz) {
        double s = SCALE / 16.0;
        return new Vector(-my * s, (mz + MODEL_GROUND) * s, -mx * s);
    }

    /** yaw 0 (앞 +Z) 기준 벡터를 바이크 방향으로 돌림 */
    private static Vector rotateYaw(Vector v, double yaw) {
        Vector3f f = yawQuat(yaw).transform(new Vector3f((float) v.getX(), (float) v.getY(), (float) v.getZ()));
        return new Vector(f.x, f.y, f.z);
    }

    /**
     * 차체 회전 = 방향 (yaw) → 앞 들림 (pitch, 오른쪽 축 기준) → 좌우 기울기 (lean, 앞 축 기준, + = 오른쪽이 아래로).
     * 로컬 앞 = +Z 라서 rotateX(-각도) 가 앞이 위로
     */
    private static Quaternionf bodyQuat(Ride r) {
        return yawQuat(r.yaw)
                .rotateX((float) Math.toRadians(-r.pitch))
                .rotateZ((float) Math.toRadians(r.lean));
    }

    /** 가운데 기준으로 앞이 들리면 뒷바퀴가 땅에 박히므로 그만큼 차체를 올림 (뒷바퀴 축 기준으로 들리는 모양) */
    private static double bodyLift(Ride r) {
        return REAR_WHEEL * SCALE * Math.sin(Math.toRadians(r.pitch));
    }

    /** 마인크래프트 yaw → 회전 (yaw 0 = +Z 를 바라봄, yaw 90 = -X) */
    private static Quaternionf yawQuat(double yaw) {
        return new Quaternionf().rotateY((float) Math.toRadians(-yaw));
    }

    /** 큐브 130개의 변환을 바이크 방향·기울기에 맞춤 (바뀌었을 때만) */
    private void applyYaw(Ride r, boolean force) {
        if (!force && !Double.isNaN(r.renderedYaw) && Math.abs(wrap(r.yaw - r.renderedYaw)) < 0.2
                && Math.abs(r.lean - r.renderedLean) < 0.2 && Math.abs(r.pitch - r.renderedPitch) < 0.2) return;
        r.renderedYaw = r.yaw;
        r.renderedLean = r.lean;
        r.renderedPitch = r.pitch;
        Quaternionf qYaw = bodyQuat(r);
        float lift = (float) bodyLift(r);
        float s = (float) (SCALE / 16.0);
        for (int i = 0; i < cubes.size() && i < r.parts.size(); i++) {
            Cube c = cubes.get(i);
            BlockDisplay d = r.parts.get(i);
            if (!d.isValid()) continue;
            // 블록벤치 회전 순서 : Z → Y → X (three.js 'ZYX')
            Quaternionf qe = new Quaternionf()
                    .rotateZ((float) Math.toRadians(c.rot().z))
                    .rotateY((float) Math.toRadians(c.rot().y))
                    .rotateX((float) Math.toRadians(c.rot().x));
            Quaternionf left = new Quaternionf(qYaw).mul(MODEL_TO_MC).mul(qe);
            Vector3f size = new Vector3f(c.to()).sub(c.from()).mul(s);
            // 모서리 위치 = 원점 기준 회전 (from - origin) + origin
            Vector3f corner = qe.transform(new Vector3f(c.from()).sub(c.origin())).add(c.origin());
            corner.z += (float) MODEL_GROUND;
            Vector3f trans = new Quaternionf(qYaw).mul(MODEL_TO_MC).transform(corner).mul(s);
            trans.y += lift;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(force ? 0 : 1);
            d.setTransformation(new Transformation(trans, left, size, new Quaternionf()));
        }
    }

    // =========================================================================
    // 이벤트
    // =========================================================================

    private State riding(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.ride != null ? s : null;
    }

    /** 앉기로 내리면 바이크 종료 */
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = riding(p);
        if (s == null || s.ride.ending) return;
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (s.ride != null) dismount(p, s, null);
        });
    }

    /** 타는 중 낙하 피해 X */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFallCancel(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && event.getCause() == EntityDamageEvent.DamageCause.FALL && riding(p) != null) {
            event.setCancelled(true);
        }
    }

    /** 받은 피해 합이 최대 체력 25% 면 내림 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = riding(p);
        if (s == null) return;
        Ride r = s.ride;
        r.damageTaken += event.getFinalDamage();
        var maxHp = p.getAttribute(Attribute.MAX_HEALTH);
        double limit = (maxHp == null ? 20 : maxHp.getValue()) * DAMAGE_LIMIT_RATIO.d();
        if (r.damageTaken >= limit) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (s.ride == r) dismount(p, s, "바이크가 부서졌습니다");
            });
        }
    }

    /** 탄 채로 나갔다 들어온 경우 카메라 거리 원래대로 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        removeCameraDistance(event.getPlayer());
    }
}
