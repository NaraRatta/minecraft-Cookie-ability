package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.GameMode;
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
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 66번 - 암주 (2026-12-03 이름 변경, 예전 = 불씨 기둥)
 *   사용자 모델 4개를 블록 디스플레이로 그림 (resources/models/*.txt, tools/bbmodel_to_cubes.py 로 변환)
 *     ember_pillar (기둥 336) · golden_sky_vortex (소용돌이 974) · golden_meteor (운석 69) · golden_player_shield (보호막 106)
 *
 *   [앉기 + F] 내 앞 2.5m 바닥에 기둥 (높이 6.5 · 폭 1.7). 35초, 쿨타임 8초 (cool_ab)
 *     - 지형 판정 : 2 × 2 칸 · 높이 7칸에 방벽(barrier) → 끝나면 복구. 그 칸이 모두 비어 있어야 세울 수 있음 (다른 암주 안 X)
 *     - 받치던 바닥 블록이 모두 사라지면 부서짐
 *     - 사다리처럼 오를 수 있음 : 기둥에 붙어서 앞으로 가거나 점프 = 올라감, 앉기 = 멈춤, 그 외 = 천천히 내려감 (낙하 피해 X)
 *     - 2초마다 네모 충격파 (5m) → 공격력 70% (내가 때린 피해)
 *     - 쉴드 (모델 2배, 바라보는 좌우 방향을 따라 돎) : 쉴드 쿨타임 (cool_ps 35초) 이 돌지 않았을 때 기둥을 세우면 15초 동안 최대 체력 500% 만큼 피해를 막음
 *   [우클릭 + F] 운석 : 지점 선택 (설치 모드 공통 규칙, 25m + 마법 2당 0.5m) → 좌클릭 = 하늘이 열리고 0.3초 뒤 운석이 떨어짐
 *     - 범위 8m + 마법 10당 0.5m, 공격력 300% + 6초 이동 불가. 쿨타임 (cool_ac)
 */
public class Ability66_RockPillar implements Ability, Listener {

    // ===== 기둥 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val PILLAR_COOLDOWN = Patch.of(66, "sit F pillar", "pillar_cooldown", 8.0, "PILLAR_COOLDOWN");
    private static final Patch.Val LIFE_TICKS = Patch.ofInt(66, "sit F pillar", "life_ticks", 20 * 35, "LIFE_TICKS");
    private static final Patch.Val MAX_PILLARS = Patch.ofInt(66, "sit F pillar", "max_pillars", 3, "동시에 있을 수 있는 기둥 (넘으면 오래된 것부터) — 임의로 정한 값");
    private static final Patch.Val FRONT = Patch.of(66, "sit F pillar", "front", 2.5, "내 앞 거리 — 임의로 정한 값");
    private static final Patch.Val PULSE_INTERVAL = Patch.ofInt(66, "sit F pillar", "pulse_interval", 40, "2초");
    private static final Patch.Val DAMAGE_RATIO = Patch.of(66, "sit F pillar", "damage_ratio", 0.70, "DAMAGE_RATIO");
    private static final Patch.Val PULSE_RANGE = Patch.of(66, "sit F pillar", "pulse_range", 5.0, "네모 충격파 거리 — 임의로 정한 값");
    private static final Patch.Val PULSE_HEIGHT = Patch.of(66, "sit F pillar", "pulse_height", 3.0, "바닥에서 이 높이까지 맞음 — 임의로 정한 값");
    private static final Patch.Val CLIMB_UP = Patch.of(66, "sit F pillar", "climb_up", 0.15, "오르는 속도 (블록/틱, 초당 3m) — 임의로 정한 값");
    private static final Patch.Val SHIELD_COOLDOWN = Patch.of(66, "shield", "shield_cooldown", 35.0, "SHIELD_COOLDOWN");
    private static final Patch.Val SHIELD_RATIO = Patch.of(66, "shield", "shield_ratio", 5.0, "최대 체력 500%");
    private static final Patch.Val SHIELD_TICKS = Patch.ofInt(66, "shield", "shield_ticks", 20 * 15, "SHIELD_TICKS");
    private static final Patch.Val METEOR_COOLDOWN = Patch.of(66, "right F meteor", "meteor_cooldown", 15.0, "임의로 정한 값 (기획에 없음)");
    private static final Patch.Val METEOR_DAMAGE = Patch.of(66, "right F meteor", "meteor_damage", 3.0, "METEOR_DAMAGE");
    private static final Patch.Val METEOR_RANGE_BASE = Patch.of(66, "right F meteor", "meteor_range_base", 25.0, "METEOR_RANGE_BASE");
    private static final Patch.Val METEOR_RANGE_PER_2AP = Patch.of(66, "right F meteor", "meteor_range_per_2ap", 0.5, "METEOR_RANGE_PER_2AP");
    private static final Patch.Val METEOR_RADIUS_BASE = Patch.of(66, "right F meteor", "meteor_radius_base", 8.0, "METEOR_RADIUS_BASE");
    private static final Patch.Val METEOR_RADIUS_PER_10AP = Patch.of(66, "right F meteor", "meteor_radius_per_10ap", 0.5, "METEOR_RADIUS_PER_10AP");
    private static final Patch.Val METEOR_ROOT_MS = Patch.ofInt(66, "right F meteor", "meteor_root_ms", 6000, "METEOR_ROOT_MS");
    private static final Patch.Val FALL_TICKS = Patch.ofInt(66, "right F meteor", "fall_ticks", 16, "떨어지는 시간 0.8초 — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final int PULSE_TICKS = 10;               // 퍼지는 시간 0.5초 — 임의로 정한 값
    private static final double PULSE_START = 1.0;
    private static final int RISE_TICKS = 10;                // 솟아오르는 시간 — 임의로 정한 값
    private static final double MODEL_HEIGHT = 104.0 / 16.0;
    private static final int COLLIDE_HEIGHT = 7;
    private static final double CLIMB_DOWN = -0.15;          // 미끄러져 내려가는 최대 속도 — 임의로 정한 값
    private static final double CLIMB_REACH = 0.2;           // 기둥에서 이만큼 떨어져 있어도 붙은 것으로 — 임의로 정한 값

    // ===== 쉴드 =====
    private static final float SHIELD_SCALE = 2.0f;          // 모델 크기 배율 (원본 폭 1.4 · 높이 2 → 2.8 · 4)
    private static final boolean SHIELD_VISIBLE_TO_OWNER = true;    // false = 본인에게는 숨김 (1인칭에서 화면을 가리면 false 로)

    // ===== 운석 =====
    private static final double AIM_MIN = 3.0;
    private static final double AIM_STEP_PER_TICK = 0.5;
    private static final double SKY_HEIGHT = 25.0;           // 소용돌이 높이 — 임의로 정한 값
    private static final int OPEN_TICKS = 6;                 // 하늘이 열리는 시간 = 운석 등장까지 0.3초
    private static final int VORTEX_LINGER = 30;             // 떨어진 뒤 소용돌이가 남아 있는 시간 — 임의로 정한 값
    private static final int VORTEX_CLOSE = 10;
    private static final float METEOR_SCALE = 1.0f;          // 운석 지름 약 8m
    private static final double METEOR_CENTER_UP = 3.6;      // 땅에 닿을 때 운석 가운데 높이



    private final class Pillar {
        UUID owner;
        World world;
        Location base;
        BoundingBox box;
        final List<BlockDisplay> parts = new ArrayList<>();
        final Map<Block, BlockData> barriers = new HashMap<>();
        final List<Block> floor = new ArrayList<>();     // 받치는 바닥 블록
        int age;
        int pulseTick = -1;
        final Set<UUID> pulseHit = new HashSet<>();
        BukkitRunnable task;
    }

    private static final class Shield {
        ItemDisplay root;
        final List<BlockDisplay> parts = new ArrayList<>();
        double pool;
        double max;
        int ticks;
        float yaw = Float.NaN;       // 지금 그려진 방향 (마인크래프트 yaw)
        BukkitRunnable task;
    }

    private static final class State {
        boolean aiming;
        double aimDist;
        boolean rcReleased;
        BukkitRunnable aimTask;
        Shield shield;
    }

    
    private final MinecraftCookieAbility plugin;
    private final List<CubeModel.Cube> pillarModel, vortexModel, meteorModel, shieldModel;
    private final Map<UUID, List<Pillar>> pillars = new HashMap<>();
    private final Map<Block, Pillar> reserved = new HashMap<>();
    private final Map<UUID, State> states = new HashMap<>();
    private final Set<BukkitRunnable> meteors = new HashSet<>();
    private final List<List<? extends Entity>> meteorEntities = new ArrayList<>();

    public Ability66_RockPillar(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        pillarModel = loadModel("models/ember_pillar.txt");
        vortexModel = loadModel("models/golden_sky_vortex.txt");
        meteorModel = loadModel("models/golden_meteor.txt");
        shieldModel = loadModel("models/golden_player_shield.txt");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 66;
    }

    @Override
    public String name() {
        return "암주";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    // =========================================================================
    // 모델 (공통)
    // =========================================================================

    /** 모델 읽기 — 공용 CubeModel */
    private List<CubeModel.Cube> loadModel(String path) {
        return CubeModel.load(plugin, path).cubes;
    }

    /** 큐브 변환 — 공용 CubeModel.transform */
    private static Transformation cubeTf(CubeModel.Cube c, Quaternionf base, float scale, Vector3f offset) {
        return CubeModel.transform(c, base, scale, new Vector3f(), offset);
    }

    private static List<BlockDisplay> spawnModel(Location at, List<CubeModel.Cube> model, Quaternionf base, float scale, Vector3f offset, float viewRange) {
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        List<BlockDisplay> parts = new ArrayList<>();
        for (CubeModel.Cube c : model) {
            parts.add(l.getWorld().spawn(l, BlockDisplay.class, d -> {
                d.setBlock(c.mat().createBlockData());
                d.setPersistent(false);
                if (c.glow()) d.setBrightness(new Display.Brightness(15, 15));
                d.setViewRange(viewRange);
                d.setTransformation(cubeTf(c, base, scale, offset));
            }));
        }
        return parts;
    }

    private static void setModel(List<BlockDisplay> parts, List<CubeModel.Cube> model, Quaternionf base, float scale, Vector3f offset, int interp) {
        for (int i = 0; i < parts.size() && i < model.size(); i++) {
            BlockDisplay d = parts.get(i);
            if (!d.isValid()) continue;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(interp);
            d.setTransformation(cubeTf(model.get(i), base, scale, offset));
        }
    }

    private static void removeAll(List<? extends Entity> list) {
        for (Entity e : list) e.remove();
        list.clear();
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.aiming) {                                     // 조준 중 F = 취소
            endAim(player, s);
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player)) {   // 우클릭 + F = 운석
            if (!manager.isReady(player, Cool.AC)) {
                manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            if (meteorModel.isEmpty() || vortexModel.isEmpty()) {
                manager.flashError(player, "운석 모델을 불러오지 못했습니다");
                return true;
            }
            startAim(player, s);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (!manager.isReady(player, Cool.AB)) {           // 앉기 + F = 기둥
            manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
            return true;
        }
        if (pillarModel.isEmpty()) {
            manager.flashError(player, "기둥 모델을 불러오지 못했습니다");
            return true;
        }
        Location base = pillarSpot(player);
        if (base == null) {
            manager.flashError(player, "기둥을 세울 바닥이 없습니다");
            return true;
        }
        if (!hasRoom(base)) {
            manager.flashError(player, "암주를 세울 공간이 없습니다");
            return true;
        }
        manager.setCooldown(player, Cool.AB, PILLAR_COOLDOWN.d());
        buildPillar(player, base);
        // 쉴드 : 쿨타임이 돌고 있지 않을 때만
        if (manager.isReady(player, Cool.PS) && !shieldModel.isEmpty()) {
            manager.setCooldown(player, Cool.PS, SHIELD_COOLDOWN.d());
            startShield(player, s);
        }
        manager.showActionBar(player);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.aiming) return false;
        Location spot = aimSpot(player, s.aimDist);
        if (spot == null) {
            manager.flashError(player, "운석을 떨어뜨릴 바닥이 없습니다");
            return true;
        }
        endAim(player, s);
        manager.setCooldown(player, Cool.AC, METEOR_COOLDOWN.d());
        castMeteor(player, spot);
        manager.showActionBar(player);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        return s != null && s.aiming;
    }

    // =========================================================================
    // 기둥
    // =========================================================================

    /** 내 앞 FRONT.d() m, 가장 가까운 블록 모서리 (2 × 2 칸 가운데) 의 바닥. 없으면 null */
    private static Location pillarSpot(Player p) {
        Vector fwd = AbilityUtil.horizontalForward(p);
        Location feet = p.getLocation();
        double x = Math.round(feet.getX() + fwd.getX() * FRONT.d());
        double z = Math.round(feet.getZ() + fwd.getZ() * FRONT.d());
        Location from = new Location(p.getWorld(), x, feet.getY() + 2.0, z);
        if (!from.getBlock().isPassable()) from.setY(feet.getY() + 0.5);
        Location ground = AbilityUtil.groundBelow(from, 8.0);
        if (ground == null) return null;
        ground.setYaw(0);
        ground.setPitch(0);
        return ground;
    }

    /** 방벽이 시작하는 칸 (반블록 · 카펫 위면 그 윗칸) */
    private static int bottomY(Location base) {
        return (int) Math.ceil(base.getY() - 1e-3);
    }

    /** 2 × 2 × 7 칸이 모두 비어 있는지 (다른 암주의 방벽 · 지형 · 용암 X) */
    private boolean hasRoom(Location base) {
        World w = base.getWorld();
        int bx = (int) Math.round(base.getX()), bz = (int) Math.round(base.getZ()), by = bottomY(base);
        if (by < w.getMinHeight() || by + COLLIDE_HEIGHT > w.getMaxHeight()) return false;
        boolean floor = false;
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                floor |= !w.getBlockAt(bx + dx, by - 1, bz + dz).isPassable();
                for (int dy = 0; dy < COLLIDE_HEIGHT; dy++) {
                    Block b = w.getBlockAt(bx + dx, by + dy, bz + dz);
                    Material m = b.getType();
                    if (reserved.containsKey(b) || m == Material.LAVA || (!m.isAir() && !b.isReplaceable())) return false;
                }
            }
        }
        return floor;
    }

    private void buildPillar(Player p, Location base) {
        List<Pillar> mine = pillars.computeIfAbsent(p.getUniqueId(), k -> new ArrayList<>());
        while (mine.size() >= MAX_PILLARS.i()) removePillar(mine.remove(0), true);

        Pillar pl = new Pillar();
        pl.owner = p.getUniqueId();
        pl.world = base.getWorld();
        pl.base = base.clone();
        World w = pl.world;

        // 땅 속에서 시작 → 솟아오름
        Quaternionf none = new Quaternionf();
        pl.parts.addAll(spawnModel(base, pillarModel, none, 1f, new Vector3f(0, (float) -MODEL_HEIGHT, 0), 2.0f));
        plugin.getServer().getScheduler().runTaskLater(plugin,
                () -> setModel(pl.parts, pillarModel, none, 1f, new Vector3f(), RISE_TICKS), 2L);

        // 지형 판정
        int bx = (int) Math.round(base.getX()), bz = (int) Math.round(base.getZ());
        int by = bottomY(base);
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                Block f = w.getBlockAt(bx + dx, by - 1, bz + dz);
                if (!f.isPassable()) pl.floor.add(f);
            }
        }
        pl.box = new BoundingBox(bx - 1, by, bz - 1, bx + 1, by + COLLIDE_HEIGHT, bz + 1);
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                for (int dy = 0; dy < COLLIDE_HEIGHT; dy++) {
                    int y = by + dy;
                    if (y < w.getMinHeight() || y >= w.getMaxHeight()) continue;
                    Block b = w.getBlockAt(bx + dx, y, bz + dz);
                    if (reserved.containsKey(b)) continue;
                    Material m = b.getType();
                    if (m == Material.LAVA || (!m.isAir() && !b.isReplaceable())) continue;
                    pl.barriers.put(b, b.getBlockData());
                    reserved.put(b, pl);
                    b.setType(Material.BARRIER, false);
                }
            }
        }
        for (Entity e : w.getNearbyEntities(base.clone().add(0, MODEL_HEIGHT / 2, 0), 1.2, MODEL_HEIGHT / 2 + 0.5, 1.2)) {
            if (!(e instanceof LivingEntity)) continue;
            Vector out = e.getLocation().toVector().subtract(base.toVector()).setY(0);
            if (out.lengthSquared() < 1e-4) out = AbilityUtil.horizontalForward(p);
            out.normalize();
            Location to = e.getLocation().clone();
            to.setX(base.getX() + out.getX() * 1.6);
            to.setZ(base.getZ() + out.getZ() * 1.6);
            e.teleport(to);
        }

        w.playSound(base, Sound.BLOCK_DEEPSLATE_BREAK, 1.5f, 0.6f);
        w.playSound(base, Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.5f);
        w.spawnParticle(Particle.BLOCK, base.clone().add(0, 0.2, 0), 40, 0.8, 0.1, 0.8, 0,
                base.clone().add(0, -0.5, 0).getBlock().getBlockData());

        pl.task = new BukkitRunnable() {
            @Override
            public void run() {
                tickPillar(pl);
            }
        };
        pl.task.runTaskTimer(plugin, 1L, 1L);
        mine.add(pl);
    }

    private void tickPillar(Pillar pl) {
        pl.age++;
        Player owner = plugin.getServer().getPlayer(pl.owner);
        if (owner == null || plugin.getAbilityManager().getAbility(owner) != this || pl.age > LIFE_TICKS.i()) {
            List<Pillar> mine = pillars.get(pl.owner);
            if (mine != null) mine.remove(pl);
            removePillar(pl, true);
            return;
        }
        if (pl.age % 2 == 0 && pl.floor.stream().allMatch(Block::isPassable)) {      // 바닥이 사라짐 → 부서짐
            List<Pillar> mine = pillars.get(pl.owner);
            if (mine != null) mine.remove(pl);
            removePillar(pl, true);
            return;
        }
        if (pl.age > RISE_TICKS && (pl.age - RISE_TICKS) % PULSE_INTERVAL.i() == 0) {
            pl.pulseTick = 0;
            pl.pulseHit.clear();
            pl.world.playSound(pl.base, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 1.0f, 1.4f);
            pl.world.playSound(pl.base, Sound.ENTITY_BLAZE_SHOOT, 0.6f, 1.2f);
        }
        if (pl.pulseTick >= 0) {
            pulse(owner, pl);
            pl.pulseTick++;
            if (pl.pulseTick > PULSE_TICKS) pl.pulseTick = -1;
        }
        if (pl.age > RISE_TICKS) climb(pl);
        if (pl.age % 5 == 0) {
            pl.world.spawnParticle(Particle.SMALL_FLAME, pl.base.clone().add(0, 0.3, 0), 2, 0.6, 0.1, 0.6, 0.005);
        }
    }

    /** 사다리처럼 오르기 : 기둥에 붙은 플레이어 (누구든) */
    private void climb(Pillar pl) {
        BoundingBox reach = pl.box.clone().expand(CLIMB_REACH, 0, CLIMB_REACH);
        for (Entity e : pl.world.getNearbyEntities(reach)) {
            if (!(e instanceof Player p) || p.isFlying() || p.getGameMode() == GameMode.SPECTATOR || p.isInsideVehicle()) continue;
            BoundingBox body = p.getBoundingBox();
            if (!body.overlaps(reach)) continue;
            if (body.getMinY() >= pl.box.getMaxY() - 0.05) continue;      // 꼭대기 위에 서 있음
            Input in = p.getCurrentInput();
            Vector v = p.getVelocity();
            if (in.isForward() || in.isJump()) {
                v.setY(CLIMB_UP.d());
            } else if (p.isSneaking()) {
                v.setY(0);
            } else if (!p.isOnGround()) {
                v.setY(Math.max(v.getY(), CLIMB_DOWN));
            } else {
                continue;
            }
            p.setVelocity(v);
            p.setFallDistance(0);
        }
    }

    /** 네모 충격파 한 틱 */
    private void pulse(Player owner, Pillar pl) {
        double prev = pl.pulseTick == 0 ? 0 : half(pl.pulseTick - 1);
        double cur = half(pl.pulseTick);
        double cx = pl.base.getX(), cy = pl.base.getY(), cz = pl.base.getZ();

        Particle.DustOptions orange = new Particle.DustOptions(Color.fromRGB(255, 150, 30), 1.3f);
        Particle.DustOptions yellow = new Particle.DustOptions(Color.fromRGB(255, 225, 100), 0.9f);
        int n = Math.max(4, (int) (cur * 2 / 0.45));
        for (int side = 0; side < 4; side++) {
            for (int i = 0; i <= n; i++) {
                double t = -cur + cur * 2 * i / n;
                double x, z;
                switch (side) {
                    case 0 -> { x = t; z = -cur; }
                    case 1 -> { x = cur; z = t; }
                    case 2 -> { x = -t; z = cur; }
                    default -> { x = -cur; z = -t; }
                }
                pl.world.spawnParticle(Particle.DUST, cx + x, cy + 0.15, cz + z, 1, 0, 0, 0, 0, orange);
                if (i % 2 == 0) pl.world.spawnParticle(Particle.DUST, cx + x, cy + 0.9, cz + z, 1, 0, 0, 0, 0, yellow);
            }
        }

        double damage = StatBridge.getAttackDamage(owner) * DAMAGE_RATIO.d();
        for (Entity e : pl.world.getNearbyEntities(new Location(pl.world, cx, cy + PULSE_HEIGHT.d() / 2, cz), cur + 1, PULSE_HEIGHT.d() / 2 + 1, cur + 1)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(owner, e)) continue;
            if (pl.pulseHit.contains(e.getUniqueId())) continue;
            BoundingBox box = le.getBoundingBox();
            if (box.getMaxY() < cy - 0.5 || box.getMinY() > cy + PULSE_HEIGHT.d()) continue;
            double dx = Math.max(0, Math.max(box.getMinX() - cx, cx - box.getMaxX()));
            double dz = Math.max(0, Math.max(box.getMinZ() - cz, cz - box.getMaxZ()));
            double near = Math.max(dx, dz);
            if (near > cur || near < prev - 0.6) continue;
            pl.pulseHit.add(e.getUniqueId());
            AbilityUtil.abilityDamage(le, damage, owner, AbilityUtil.Kind.EXTRA);
            pl.world.spawnParticle(Particle.FLAME, le.getLocation().add(0, le.getHeight() / 2, 0), 8, 0.2, 0.3, 0.2, 0.03);
        }
    }

    private static double half(int tick) {
        return PULSE_START + (PULSE_RANGE.d() - PULSE_START) * (tick + 1) / (double) (PULSE_TICKS + 1);
    }

    private void removePillar(Pillar pl, boolean effect) {
        if (pl.task != null) pl.task.cancel();
        pl.task = null;
        removeAll(pl.parts);
        for (Map.Entry<Block, BlockData> en : pl.barriers.entrySet()) {
            if (reserved.get(en.getKey()) == pl) {
                reserved.remove(en.getKey());
                en.getKey().setBlockData(en.getValue(), false);
            }
        }
        pl.barriers.clear();
        if (effect && pl.world != null) {
            pl.world.spawnParticle(Particle.LARGE_SMOKE, pl.base.clone().add(0, MODEL_HEIGHT / 2, 0), 40, 0.6, MODEL_HEIGHT / 3, 0.6, 0.02);
            pl.world.playSound(pl.base, Sound.BLOCK_STONE_BREAK, 1.2f, 0.6f);
        }
    }

    // =========================================================================
    // 쉴드
    // =========================================================================

    private void startShield(Player p, State s) {
        endShield(p, s, false);
        Shield sh = new Shield();
        AttributeInstance maxHp = p.getAttribute(Attribute.MAX_HEALTH);
        sh.max = (maxHp != null ? maxHp.getValue() : 20.0) * SHIELD_RATIO.d();
        sh.pool = sh.max;
        World w = p.getWorld();
        Location at = p.getLocation();
        at.setYaw(0);
        at.setPitch(0);
        sh.root = w.spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        sh.yaw = p.getLocation().getYaw();
        sh.parts.addAll(spawnModel(at, shieldModel, shieldRot(sh.yaw), SHIELD_SCALE, new Vector3f(), 1.5f));
        for (BlockDisplay d : sh.parts) sh.root.addPassenger(d);
        if (!SHIELD_VISIBLE_TO_OWNER) {
            p.hideEntity(plugin, sh.root);
            for (BlockDisplay d : sh.parts) p.hideEntity(plugin, d);
        }
        s.shield = sh;
        w.playSound(at, Sound.ITEM_TOTEM_USE, 0.6f, 1.6f);
        w.playSound(at, Sound.BLOCK_BEACON_POWER_SELECT, 1.0f, 1.5f);
        UUID uuid = p.getUniqueId();
        sh.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || s.shield != sh) {
                    cancel();
                    return;
                }
                sh.ticks++;
                if (sh.ticks > SHIELD_TICKS.i()) {
                    endShield(q, s, true);
                    return;
                }
                Location l = q.getLocation();
                l.setYaw(0);
                l.setPitch(0);
                if (sh.root.isValid()) {
                    if (sh.root.getWorld() != l.getWorld()) {
                        endShield(q, s, false);
                        return;
                    }
                    sh.root.teleport(l);
                }
                // 바라보는 방향 (좌우만) 을 따라 돎
                float yaw = q.getLocation().getYaw();
                if (Float.isNaN(sh.yaw) || Math.abs(wrapDeg(yaw - sh.yaw)) > 1.0f) {
                    sh.yaw = yaw;
                    setModel(sh.parts, shieldModel, shieldRot(yaw), SHIELD_SCALE, new Vector3f(), 1);
                }
                if (sh.ticks % 10 == 0) {
                    // 본인에게만 보이는 발밑 금빛 (쉴드가 켜져 있다는 표시)
                    q.spawnParticle(Particle.DUST, l.getX(), l.getY() + 0.1, l.getZ(), 6, 0.5, 0, 0.5, 0,
                            new Particle.DustOptions(Color.fromRGB(255, 210, 80), 1.0f));
                }
            }
        };
        sh.task.runTaskTimer(plugin, 1L, 1L);
    }

    /** 모델 정면 (-Z) 이 플레이어가 보는 수평 방향을 보게 */
    private static Quaternionf shieldRot(float yaw) {
        return new Quaternionf().rotateY((float) (Math.PI - Math.toRadians(yaw)));
    }

    private static float wrapDeg(float d) {
        d %= 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    private void endShield(Player p, State s, boolean effect) {
        Shield sh = s.shield;
        if (sh == null) return;
        s.shield = null;
        if (sh.task != null) sh.task.cancel();
        removeAll(sh.parts);
        if (sh.root != null) sh.root.remove();
        if (effect && p != null) {
            p.getWorld().spawnParticle(Particle.WAX_OFF, p.getLocation().add(0, 1, 0), 25, 0.5, 0.8, 0.5, 0.5);
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, 1.0f, 0.8f);
        }
        if (p != null) plugin.getAbilityManager().showActionBar(p);
    }

    /** 쉴드가 받은 피해를 남은 양만큼 막음 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.shield == null) return;
        Shield sh = s.shield;
        double fin = event.getFinalDamage();
        if (fin <= 0) return;
        double absorb = Math.min(sh.pool, fin);
        sh.pool -= absorb;
        if (absorb >= fin) event.setDamage(0);
        else event.setDamage(event.getDamage() * (fin - absorb) / fin);
        p.getWorld().spawnParticle(Particle.WAX_OFF, p.getLocation().add(0, 1, 0), 6, 0.4, 0.6, 0.4, 0.3);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.8f, 1.4f);
        if (sh.pool <= 0.001) endShield(p, s, true);
        else plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // 운석 : 조준
    // =========================================================================

    private static double aimMax(Player p) {
        return METEOR_RANGE_BASE.d() + Math.floor(StatBridge.getMagic(p) / 2) * METEOR_RANGE_PER_2AP.d();
    }

    private static double meteorRadius(Player p) {
        return METEOR_RADIUS_BASE.d() + Math.floor(StatBridge.getMagic(p) / 10) * METEOR_RADIUS_PER_10AP.d();
    }

    private void startAim(Player p, State s) {
        s.aiming = true;
        s.aimDist = Math.min(15.0, aimMax(p));
        s.rcReleased = false;
        UUID uuid = p.getUniqueId();
        s.aimTask = new BukkitRunnable() {
            int t;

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
                double max = aimMax(q);
                boolean holding = m.isHoldingRightClick(q);
                if (!holding) s.rcReleased = true;
                else if (s.rcReleased) s.aimDist = Math.min(max, s.aimDist + AIM_STEP_PER_TICK);
                if (q.isSneaking()) s.aimDist = Math.max(AIM_MIN, s.aimDist - AIM_STEP_PER_TICK);
                s.aimDist = Math.min(max, s.aimDist);
                Location spot = aimSpot(q, s.aimDist);
                if (spot != null && t++ % 2 == 0) {
                    selfRing(q, spot, meteorRadius(q), Color.fromRGB(255, 190, 40));
                    selfRing(q, spot, 0.5, Color.fromRGB(255, 240, 160));
                }
                m.showActionBar(q);
                HotbarWheel.restoreIfIdle(q);
            }
        };
        s.aimTask.runTaskTimer(plugin, 0L, 1L);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void endAim(Player p, State s) {
        s.aiming = false;
        HotbarWheel.restore(p);
        if (s.aimTask != null) s.aimTask.cancel();
        s.aimTask = null;
        plugin.getAbilityManager().showActionBar(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWheel(PlayerItemHeldEvent event) {
        Player q = event.getPlayer();
        State s = states.get(q.getUniqueId());
        if (s == null || !s.aiming) return;
        int steps = HotbarWheel.steps(event);
        if (steps == 0) return;
        s.aimDist = Math.max(AIM_MIN, Math.min(aimMax(q), s.aimDist + steps * HotbarWheel.METERS_PER_STEP));
        plugin.getAbilityManager().showActionBar(q);
    }

    /** 바라보는 수평 방향으로 dist m 의 바닥 (내 발 높이에 가장 가까운) — 공용 AbilityUtil.floorAhead */
    private static Location aimSpot(Player p, double dist) {
        return AbilityUtil.floorAhead(p, dist, 12, 24, 1);
    }

    private static void selfRing(Player p, Location c, double r, Color color) {
        AbilityUtil.selfRing(p, c, r, color, 1.2f, 8);
    }

    // =========================================================================
    // 운석 : 하늘이 열림 → 낙하 → 충돌
    // =========================================================================

    private void castMeteor(Player p, Location target) {
        World w = target.getWorld();
        UUID owner = p.getUniqueId();
        double radius = meteorRadius(p);
        double damage = StatBridge.getAttackDamage(p) * METEOR_DAMAGE.d();
        Location sky = target.clone().add(0, SKY_HEIGHT, 0);
        sky.setYaw(0);
        sky.setPitch(0);

        // 소용돌이 : 정면 (-Z) 이 아래를 보게 눕힘, 작게 시작해서 OPEN_TICKS 동안 펼쳐짐
        final float[] spin = {0f};
        List<BlockDisplay> vortex = spawnModel(sky, vortexModel, vortexRot(0f), 0.05f, new Vector3f(), 4.0f);
        plugin.getServer().getScheduler().runTaskLater(plugin,
                () -> setModel(vortex, vortexModel, vortexRot(0f), 1f, new Vector3f(), OPEN_TICKS), 2L);
        w.playSound(sky, Sound.BLOCK_END_PORTAL_SPAWN, 3.0f, 1.3f);
        w.playSound(target, Sound.BLOCK_BEACON_ACTIVATE, 2.0f, 0.6f);

        List<BlockDisplay> meteor = new ArrayList<>();
        List<ItemDisplay> meteorRoot = new ArrayList<>();
        meteorEntities.add(vortex);
        meteorEntities.add(meteor);
        meteorEntities.add(meteorRoot);

        Location start = sky.clone().add(0, -1.5, 0);
        Location end = target.clone().add(0, METEOR_CENTER_UP * METEOR_SCALE, 0);
        int impactTick = OPEN_TICKS + 2 + FALL_TICKS.i();

        BukkitRunnable task = new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                t++;
                // 소용돌이 천천히 회전 (10틱마다 보간)
                if (t > OPEN_TICKS + 2 && t % 10 == 0 && t < impactTick + VORTEX_LINGER) {
                    spin[0] += 0.35f;
                    setModel(vortex, vortexModel, vortexRot(spin[0]), 1f, new Vector3f(), 10);
                }
                if (t == OPEN_TICKS + 2) {
                    // 운석 등장
                    Location at = start.clone();
                    ItemDisplay root = w.spawn(at, ItemDisplay.class, d -> {
                        d.setPersistent(false);
                        d.setTeleportDuration(1);
                    });
                    meteorRoot.add(root);
                    meteor.addAll(spawnModel(at, meteorModel, new Quaternionf(), METEOR_SCALE, new Vector3f(), 4.0f));
                    for (BlockDisplay d : meteor) root.addPassenger(d);
                    w.playSound(start, Sound.ENTITY_WITHER_SHOOT, 2.0f, 0.5f);
                }
                if (t > OPEN_TICKS + 2 && t <= impactTick && !meteorRoot.isEmpty()) {
                    double k = (t - (OPEN_TICKS + 2)) / (double) FALL_TICKS.i();
                    double e = k * k;                                   // 가속
                    Location at = start.clone().add(end.clone().subtract(start).toVector().multiply(e));
                    meteorRoot.get(0).teleport(at);
                    if (t % 2 == 0) {
                        float a = t * 0.25f;
                        setModel(meteor, meteorModel, new Quaternionf().rotateY(a).rotateX(a * 0.6f), METEOR_SCALE, new Vector3f(), 2);
                    }
                    w.spawnParticle(Particle.FLAME, at, 25, 2.0, 2.0, 2.0, 0.05);
                    w.spawnParticle(Particle.LARGE_SMOKE, at.clone().add(0, 3, 0), 10, 1.5, 1.5, 1.5, 0.02);
                }
                if (t == impactTick) impact(owner, target, radius, damage);
                if (t == impactTick + 20) {
                    for (Entity e : meteor) if (e.isValid())
                        w.spawnParticle(Particle.LARGE_SMOKE, e.getLocation(), 1, 0.2, 0.2, 0.2, 0.02);
                    removeAll(meteor);
                    removeAll(meteorRoot);
                    w.spawnParticle(Particle.LARGE_SMOKE, end, 60, 2.5, 2.0, 2.5, 0.03);
                }
                if (t == impactTick + VORTEX_LINGER) {
                    setModel(vortex, vortexModel, vortexRot(spin[0] + 0.5f), 0.02f, new Vector3f(), VORTEX_CLOSE);
                    w.playSound(sky, Sound.BLOCK_BEACON_DEACTIVATE, 3.0f, 0.8f);
                }
                if (t >= impactTick + VORTEX_LINGER + VORTEX_CLOSE + 1) {
                    removeAll(vortex);
                    removeAll(meteor);
                    removeAll(meteorRoot);
                    meteorEntities.remove(vortex);
                    meteorEntities.remove(meteor);
                    meteorEntities.remove(meteorRoot);
                    meteors.remove(this);
                    cancel();
                }
            }
        };
        meteors.add(task);
        task.runTaskTimer(plugin, 1L, 1L);
    }

    /** 소용돌이 회전 : 세로축으로 spin 만큼 돌린 뒤, 정면 (-Z) 이 아래를 보게 */
    private static Quaternionf vortexRot(float spin) {
        return new Quaternionf().rotateY(spin).rotateX((float) Math.toRadians(-90));
    }

    private void impact(UUID ownerId, Location target, double radius, double damage) {
        World w = target.getWorld();
        w.playSound(target, Sound.ENTITY_GENERIC_EXPLODE, 3.0f, 0.6f);
        w.playSound(target, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 2.0f, 0.7f);
        w.spawnParticle(Particle.EXPLOSION_EMITTER, target.clone().add(0, 1, 0), 3, 1.5, 0.5, 1.5, 0);
        w.spawnParticle(Particle.FLAME, target.clone().add(0, 0.5, 0), 200, radius / 2, 0.6, radius / 2, 0.15);
        AbilityUtil.ring(target, radius, new Particle.DustOptions(Color.fromRGB(255, 200, 60), 2.0f), (int) (radius * 10));
        AbilityUtil.ring(target, radius * 0.6, new Particle.DustOptions(Color.fromRGB(255, 150, 30), 1.6f), (int) (radius * 6));

        Player owner = plugin.getServer().getPlayer(ownerId);
        for (Entity e : w.getNearbyEntities(target, radius + 1, radius + 2, radius + 1)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(ownerId, e)) continue;
            if (AbilityUtil.distanceToBody(target.toVector(), le) > radius) continue;
            try (var look = DamageLook.special(owner)) {
                if (owner != null) AbilityUtil.abilityDamage(le, damage, owner);
            }
            if (!le.isDead()) Root.apply(le, METEOR_ROOT_MS.l(), Particle.FLAME, false);
        }
    }

    // =========================================================================
    // 방벽 보호 · 정리
    // =========================================================================

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (reserved.containsKey(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(reserved::containsKey);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(reserved::containsKey);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.aiming) endAim(p, s);
        endShield(p, s, false);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (List<Pillar> mine : pillars.values()) for (Pillar pl : mine) removePillar(pl, false);
        pillars.clear();
        for (Map.Entry<UUID, State> en : states.entrySet()) endShield(plugin.getServer().getPlayer(en.getKey()), en.getValue(), false);
        for (BukkitRunnable r : meteors) r.cancel();
        meteors.clear();
        for (List<? extends Entity> l : meteorEntities) removeAll(l);
        meteorEntities.clear();
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (s != null && s.aiming) {
            return Component.text("운석 " + String.format("%.1f", s.aimDist) + "m", NamedTextColor.WHITE)
                    .append(sep).append(Component.text("우클릭 - 거리증가", NamedTextColor.GRAY))
                    .append(sep).append(Component.text("좌클릭 - 시전", NamedTextColor.WHITE, TextDecoration.BOLD))
                    .append(sep).append(Component.text("F - 취소", NamedTextColor.GRAY))
                    .append(sep).append(Component.text("앉기 - 줄이기", NamedTextColor.WHITE));
        }
        List<Component> parts = new ArrayList<>();
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC), ps = manager.get(player, Cool.PS);
        if (ab > 0) parts.add(Component.text("기둥 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        if (ac > 0) parts.add(Component.text("운석 " + Cool.format(ac) + "s", NamedTextColor.GRAY));
        if (s != null && s.shield != null) {
            Shield sh = s.shield;
            parts.add(Component.text("쉴드 " + (int) Math.ceil(sh.pool) + " (" + Cool.format(Math.max(0, SHIELD_TICKS.i() - sh.ticks) / 20.0) + "s)",
                    NamedTextColor.GOLD));
        } else if (ps > 0) {
            parts.add(Component.text("쉴드 " + Cool.format(ps) + "s", NamedTextColor.DARK_GRAY));
        }
        if (parts.isEmpty()) return null;
        Component bar = parts.get(0);
        for (int i = 1; i < parts.size(); i++) bar = bar.append(sep).append(parts.get(i));
        return bar;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        if (actionBar(player, manager) != null) manager.showActionBar(player);
    }

    @Override
    public void clear(UUID uuid) {
        List<Pillar> mine = pillars.remove(uuid);
        if (mine != null) for (Pillar pl : mine) removePillar(pl, true);
        State s = states.remove(uuid);
        if (s != null) {
            Player p = plugin.getServer().getPlayer(uuid);
            if (s.aimTask != null) s.aimTask.cancel();
            s.aiming = false;
            if (p != null) HotbarWheel.restore(p);
            endShield(p, s, false);
        }
    }
}
