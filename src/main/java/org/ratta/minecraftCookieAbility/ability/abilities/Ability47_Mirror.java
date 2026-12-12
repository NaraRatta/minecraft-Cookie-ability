package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.bukkit.event.player.PlayerItemHeldEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.Tag;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.Switch;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerAnimationType;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MainHand;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 47번 - 거울
 *   [검 + 우클릭 + F] 조준 : 3m 앞에 나만 보이는 흰 거울 (우클릭 - 거리증가 | 좌클릭 - 설치 | F - 취소 | 앉기 - 줄이기), 최대 20m.
 *       설치하면 거울이 땅에서 솟아오름 (모두에게 보임, 모양만). 거울 면이 나를 바라보는 방향으로 섬.
 *   거울 면으로 맵을 반으로 나눈 반대편에 나를 대칭으로 따라 하는 마네킹 (위치·시선·앉기·장비·체력).
 *       오른손잡이인 나 → 마네킹은 왼손잡이 (거울처럼 반대 손에 무기).
 *       내가 휘두르면 마네킹도 휘두르고, 마네킹 시선 25도 안 · 내 평타 사거리 + 2m 안의 가장 가까운 대상에게
 *       지형을 무시하고 무기 피해 (평타 게이지만큼).
 *       마네킹은 어떤 피해도 받지 않음 (벽 끼임·공격·투사체 모두 무시, 화살은 통과, 밀리지 않음).
 *   [거울이 있는 동안 우클릭] 분신 시선 방향 (내 블록 사거리 + 2m) 의 나무 문·다락문·울타리 문을 열고 닫고, 레버를 켜고 끄고, 버튼을 누름.
 *       내가 직접 상호작용 블록을 우클릭한 경우는 내 쪽만. 거울이 있는 동안 나는 블록을 설치할 수 없음.
 *   [설치 후 F] (1회) 마네킹이 제자리에서 회전하다가 나와 자리를 바꿈. 이후에도 같은 방식으로 따라 함.
 *   지속시간 12초, 끝난 뒤 쿨타임 15초 (cool_ab, 기술가속 적용).
 */
public class Ability47_Mirror implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(47, "right F", "cooldown", 15.0, "끝난 뒤 (cool_ab)");
    private static final Patch.Val DURATION_TICKS = Patch.ofInt(47, "right F", "duration_ticks", 240, "12초");
    private static final Patch.Val AIM_START = Patch.of(47, "right F", "aim_start", 3.0, "AIM_START");
    private static final Patch.Val AIM_MIN = Patch.of(47, "right F", "aim_min", 1.0, "(임의)");
    private static final Patch.Val AIM_MAX = Patch.of(47, "right F", "aim_max", 20.0, "(임의)");
    private static final Patch.Val AIM_STEP_PER_TICK = Patch.of(47, "right F", "aim_step_per_tick", 0.5, "초당 10m (45·46번과 같음)");
    private static final Patch.Val HIT_ANGLE = Patch.of(47, "mannequin", "hit_angle", 25.0, "마네킹 시선 25도 안");
    private static final Patch.Val EXTRA_REACH = Patch.of(47, "mannequin", "extra_reach", 2.0, "내 평타 사거리 + 2m");
    private static final Patch.Val EXTRA_USE_REACH = Patch.of(47, "mannequin", "extra_use_reach", 2.0, "EXTRA_USE_REACH");
    private static final Patch.Val SPIN_TICKS = Patch.ofInt(47, "F swap", "spin_ticks", 12, "위치 바꾸기 전 회전 0.6초");
    private static final Patch.Val SWAP_SEARCH = Patch.of(47, "F swap", "swap_search", 3.0, "바꿀 자리가 막혔을 때 찾는 범위");
    // ===== 여기까지 =====
    private static final float SPIN_DEG_PER_TICK = 60f;
    private static final int RISE_TICKS = 12;               // 거울이 솟아오르는 시간
    // 거울 모양 (m)
    private static final float MIRROR_W = 2.0f;
    private static final float MIRROR_H = 3.0f;
    private static final float GLASS_T = 0.06f;
    private static final float FRAME = 0.12f;
    private static final Particle.DustOptions SHINE = new Particle.DustOptions(Color.fromRGB(0xF4FAFF), 1.0f);

    private static final class Mirror {
        World world;
        Vector center;          // 거울 아래 가운데 (바닥)
        Vector normal;          // 거울 면이 바라보는 방향 (나 → 거울, 수평, 길이 1)
        float yaw;
        final List<BlockDisplay> parts = new ArrayList<>();
    }

    private static final class Active {
        Mirror mirror;
        Mannequin clone;
        BukkitRunnable task;
        int ticks;
        boolean swapUsed;
        int spinLeft;           // > 0 이면 회전 중
        float spinYaw;
    }

    private static final class State {
        boolean aiming;
        double aimDist;
        boolean rcReleased;
        BukkitRunnable aimTask;
        Mirror preview;
        Active active;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability47_Mirror(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 47;
    }

    @Override
    public String name() {
        return "거울";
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
        if (s.aiming) {                                     // 조준 중 F = 취소
            cancelAim(player, s);
            return true;
        }
        if (s.active != null) {                             // 설치 후 F = 위치 바꾸기 (1회)
            startSwap(player, s.active, manager);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player) || !AbilityUtil.isSword(AbilityUtil.mainHand(player))) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        startAim(player, s, manager);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.aiming) return false;
        confirm(player, s, manager);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        return s != null && s.aiming;
    }

    // =========================================================================
    // 조준 (나만 보이는 거울)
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
                    removeMirror(s.preview);
                    s.preview = null;
                    cancel();
                    return;
                }
                AbilityManager m = plugin.getAbilityManager();
                boolean holding = m.isHoldingRightClick(q);
                if (!holding) s.rcReleased = true;
                else if (s.rcReleased) s.aimDist = Math.min(AIM_MAX.d(), s.aimDist + AIM_STEP_PER_TICK.d());
                if (q.isSneaking()) s.aimDist = Math.max(AIM_MIN.d(), s.aimDist - AIM_STEP_PER_TICK.d());
                Location spot = aimSpot(q, s.aimDist);
                if (spot == null) {
                    removeMirror(s.preview);
                    s.preview = null;
                } else {
                    Vector normal = AbilityUtil.horizontalForward(q);
                    if (s.preview == null || !s.preview.world.equals(q.getWorld())) {
                        removeMirror(s.preview);
                        s.preview = buildMirror(q, spot.toVector(), normal, true, 0f);
                    } else {
                        moveMirror(s.preview, spot.toVector(), normal);
                    }
                }
                m.showActionBar(q);
                HotbarWheel.restoreIfIdle(q);
            }
        };
        s.aimTask.runTaskTimer(plugin, 0L, 1L);
        manager.showActionBar(p);
    }

    /** 바라보는 수평 방향으로 dist m 의 바닥 (내 발 높이에 가장 가까운 바닥). 없으면 null — 공용 AbilityUtil.floorAhead */
    private static Location aimSpot(Player p, double dist) {
        return AbilityUtil.floorAhead(p, dist, 6, 16, 1);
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
        removeMirror(s.preview);
        s.preview = null;
        plugin.getAbilityManager().showActionBar(p);
    }

    private void confirm(Player p, State s, AbilityManager manager) {
        Location spot = aimSpot(p, s.aimDist);
        if (spot == null) {
            manager.flashError(p, "거울을 세울 바닥이 없습니다");
            return;
        }
        Vector normal = AbilityUtil.horizontalForward(p);
        cancelAim(p, s);
        start(p, s, spot.toVector(), normal);
    }

    // =========================================================================
    // 거울 모양 (BlockDisplay 조각 : 유리 + 흰 테두리)
    // =========================================================================

    private static final BlockData GLASS = Material.WHITE_STAINED_GLASS.createBlockData();
    private static final BlockData FRAME_BLOCK = Material.QUARTZ_BLOCK.createBlockData();

    /** private = 나만 보임 (조준용). sinkY = 땅속에서 시작하는 깊이 (솟아오르기용) */
    private Mirror buildMirror(Player owner, Vector center, Vector normal, boolean privateView, float sinkY) {
        Mirror m = new Mirror();
        m.world = owner.getWorld();
        m.center = center.clone();
        m.normal = normal.clone().setY(0).normalize();
        m.yaw = yawOf(m.normal);
        Location at = center.toLocation(m.world);
        at.setYaw(m.yaw);
        at.setPitch(0);
        float hw = MIRROR_W / 2;
        // [블록, 위치(x,y,z), 크기(x,y,z)] — 거울 면은 로컬 X·Y, 두께는 로컬 Z
        Object[][] pieces = {
                {GLASS, new Vector3f(-hw, 0, -GLASS_T / 2), new Vector3f(MIRROR_W, MIRROR_H, GLASS_T)},
                {FRAME_BLOCK, new Vector3f(-hw - FRAME, 0, -FRAME / 2), new Vector3f(FRAME, MIRROR_H + FRAME, FRAME)},
                {FRAME_BLOCK, new Vector3f(hw, 0, -FRAME / 2), new Vector3f(FRAME, MIRROR_H + FRAME, FRAME)},
                {FRAME_BLOCK, new Vector3f(-hw - FRAME, MIRROR_H, -FRAME / 2), new Vector3f(MIRROR_W + FRAME * 2, FRAME, FRAME)},
        };
        for (Object[] piece : pieces) {
            BlockData data = (BlockData) piece[0];
            Vector3f pos = new Vector3f((Vector3f) piece[1]).add(0, -sinkY, 0);
            Vector3f size = (Vector3f) piece[2];
            BlockDisplay d = m.world.spawn(at, BlockDisplay.class, e -> {
                e.setBlock(data);
                e.setPersistent(false);
                e.setBrightness(new Display.Brightness(15, 15));
                e.setTeleportDuration(1);
                e.setTransformation(new Transformation(pos, new Quaternionf(), size, new Quaternionf()));
                if (privateView) e.setVisibleByDefault(false);
            });
            if (privateView) owner.showEntity(plugin, d);
            m.parts.add(d);
        }
        return m;
    }

    private static void moveMirror(Mirror m, Vector center, Vector normal) {
        m.center = center.clone();
        m.normal = normal.clone().setY(0).normalize();
        m.yaw = yawOf(m.normal);
        Location at = center.toLocation(m.world);
        at.setYaw(m.yaw);
        at.setPitch(0);
        for (BlockDisplay d : m.parts) if (d.isValid()) d.teleport(at);
    }

    /** 땅속에서 솟아오르기 : 모든 조각을 sinkY 만큼 위로 보간 이동 */
    private static void raise(Mirror m, float sinkY) {
        for (BlockDisplay d : m.parts) {
            if (!d.isValid()) continue;
            Transformation t = d.getTransformation();
            Vector3f pos = new Vector3f(t.getTranslation()).add(0, sinkY, 0);
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(RISE_TICKS);
            d.setTransformation(new Transformation(pos, t.getLeftRotation(), t.getScale(), t.getRightRotation()));
        }
    }

    private static void removeMirror(Mirror m) {
        if (m == null) return;
        for (BlockDisplay d : m.parts) d.remove();
        m.parts.clear();
    }

    private static float yawOf(Vector dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
    }

    // =========================================================================
    // 대칭 계산
    // =========================================================================

    /** 거울 면에 대칭인 점 */
    private static Vector reflect(Mirror m, Vector p) {
        double d = p.clone().subtract(m.center).dot(m.normal);
        return p.clone().subtract(m.normal.clone().multiply(2 * d));
    }

    /** 거울 면에 대칭인 방향 */
    private static Vector reflectDir(Mirror m, Vector dir) {
        double d = dir.dot(m.normal);
        return dir.clone().subtract(m.normal.clone().multiply(2 * d));
    }

    /** 내 위치·시선을 거울에 비친 위치·시선 */
    private static Location mirrored(Mirror m, Location me) {
        Vector pos = reflect(m, me.toVector());
        Vector look = reflectDir(m, me.getDirection());
        Location at = pos.toLocation(m.world);
        at.setDirection(look);
        return at;
    }

    // =========================================================================
    // 설치 · 따라 하기
    // =========================================================================

    private void start(Player p, State s, Vector center, Vector normal) {
        World w = p.getWorld();
        Active a = new Active();
        a.mirror = buildMirror(p, center, normal, false, MIRROR_H + 0.3f);
        // 다음 틱에 솟아오르기 시작 (보간이 적용되려면 한 틱 뒤에)
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> raise(a.mirror, MIRROR_H + 0.3f), 2L);
        Location base = center.toLocation(w);
        w.playSound(base, Sound.BLOCK_GRINDSTONE_USE, 0.8f, 0.6f);
        w.playSound(base, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 0.8f);
        Block ground = base.clone().subtract(0, 0.5, 0).getBlock();
        if (!ground.getType().isAir()) {
            w.spawnParticle(Particle.BLOCK, base.clone().add(0, 0.2, 0), 40, MIRROR_W / 2, 0.1, 0.3, 0.1, ground.getBlockData());
        }

        // 마네킹 : 내 모습·장비·체력, 거울처럼 반대 손잡이
        a.clone = AbilityUtil.spawnClone(p);
        a.clone.setImmovable(true);                         // 밀리지 않음 (위치는 매 틱 직접 옮김)
        a.clone.setInvulnerable(true);                      // 어떤 피해도 받지 않음
        a.clone.setCollidable(false);
        a.clone.setGravity(false);
        a.clone.setMainHand(p.getMainHand() == MainHand.RIGHT ? MainHand.LEFT : MainHand.RIGHT);
        EntityEquipment eq = a.clone.getEquipment();
        if (eq != null) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                try {
                    eq.setDropChance(slot, 0f);
                } catch (RuntimeException ignored) {
                    // 마네킹에 없는 칸은 건너뜀
                }
            }
        }
        AttributeInstance pMax = p.getAttribute(Attribute.MAX_HEALTH);
        AttributeInstance mMax = a.clone.getAttribute(Attribute.MAX_HEALTH);
        if (pMax != null && mMax != null) {
            mMax.setBaseValue(pMax.getValue());
            a.clone.setHealth(Math.min(pMax.getValue(), p.getHealth()));
        }
        a.clone.teleport(mirrored(a.mirror, p.getLocation()));
        s.active = a;

        UUID uuid = p.getUniqueId();
        a.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !a.clone.isValid() || a.clone.isDead() || !q.getWorld().equals(a.mirror.world)) {
                    end(uuid, s);
                    return;
                }
                a.ticks++;
                if (a.ticks >= DURATION_TICKS.i()) {
                    end(uuid, s);
                    return;
                }
                if (a.spinLeft > 0) {
                    spinTick(q, a);
                } else {
                    follow(q, a);
                }
                if (a.ticks % 5 == 0) copyEquipment(q, a.clone);
                if (a.ticks % 4 == 0) shine(a.mirror);
                plugin.getAbilityManager().showActionBar(q);
            }
        };
        a.task.runTaskTimer(plugin, 1L, 1L);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 마네킹이 나를 대칭으로 따라 함 */
    private static void follow(Player q, Active a) {
        Location at = mirrored(a.mirror, q.getLocation());
        a.clone.teleport(at);
        a.clone.setBodyYaw(at.getYaw());
        boolean sneak = q.isSneaking();
        if (sneak && a.clone.getPose() != Pose.SNEAKING) a.clone.setPose(Pose.SNEAKING, true);
        else if (!sneak && a.clone.getPose() == Pose.SNEAKING) a.clone.setPose(Pose.STANDING, true);
    }

    /** 장비 맞추기 (바뀐 칸만) */
    private static void copyEquipment(Player p, Mannequin m) {
        EntityEquipment from = p.getEquipment();
        EntityEquipment to = m.getEquipment();
        if (to == null) return;
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
                EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};
        for (EquipmentSlot slot : slots) {
            ItemStack want = from.getItem(slot);
            ItemStack have = to.getItem(slot);
            if (!Objects.equals(want, have)) to.setItem(slot, want == null ? null : want.clone());
        }
    }

    /** 거울 면에 반짝이는 빛 */
    private static void shine(Mirror m) {
        Vector right = new Vector(m.normal.getZ(), 0, -m.normal.getX());
        double u = (Math.random() - 0.5) * MIRROR_W, v = Math.random() * MIRROR_H;
        Vector at = m.center.clone().add(right.multiply(u)).add(new Vector(0, v, 0));
        m.world.spawnParticle(Particle.DUST, at.getX(), at.getY(), at.getZ(), 1, 0, 0, 0, 0, SHINE);
    }

    // =========================================================================
    // 내가 휘두르면 마네킹도 휘두름 : 시선 25도 안, 사거리 +2m, 지형 무시
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(PlayerAnimationEvent event) {
        if (event.getAnimationType() != PlayerAnimationType.ARM_SWING) return;      // 주로 쓰는 손 휘두르기만 (왼손은 OFF_ARM_SWING)
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.active == null || s.aiming || s.active.spinLeft > 0) return;
        Active a = s.active;
        if (a.ticks < 3) return;                            // 설치할 때 누른 좌클릭은 공격으로 치지 않음
        float charge = p.getAttackCooldown();               // 평타 게이지 (0~1)
        a.clone.swingMainHand();

        AttributeInstance reachAttr = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double reach = (reachAttr == null ? 3.0 : reachAttr.getValue()) + EXTRA_REACH.d();
        Location eye = a.clone.getEyeLocation();
        Vector look = eye.getDirection();
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : a.clone.getWorld().getNearbyLivingEntities(eye, reach + 2)) {
            if (!AbilityUtil.canHit(p, e) || e == a.clone) continue;
            Vector center = e.getBoundingBox().getCenter();
            Vector to = center.clone().subtract(eye.toVector());
            double dist = AbilityUtil.distanceToBody(eye.toVector(), e);
            if (dist > reach) continue;
            if (to.lengthSquared() > 1e-6 && Math.toDegrees(to.angle(look)) > HIT_ANGLE.d()) continue;
            if (dist < bestDist) {
                bestDist = dist;
                best = e;
            }
        }
        if (best == null) return;
        // 무기 피해 × 평타 게이지 (마인크래프트 평타와 같은 공식)
        double damage = StatBridge.getAttackDamage(p) * (0.2 + 0.8 * charge * charge);
        best.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(best, damage, p);
        best.getWorld().spawnParticle(Particle.SWEEP_ATTACK, best.getLocation().add(0, best.getHeight() * 0.6, 0), 1);
    }

    // =========================================================================
    // 설치 후 F : 회전하다가 자리 바꾸기 (1회)
    // =========================================================================

    private void startSwap(Player p, Active a, AbilityManager manager) {
        if (a.swapUsed) {
            manager.flashError(p, "이미 자리를 바꿨습니다");
            return;
        }
        if (a.spinLeft > 0) return;
        a.spinLeft = SPIN_TICKS.i();
        a.spinYaw = a.clone.getLocation().getYaw();
        p.getWorld().playSound(a.clone.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.4f);
    }

    private void spinTick(Player q, Active a) {
        a.spinLeft--;
        a.spinYaw += SPIN_DEG_PER_TICK;
        Location at = a.clone.getLocation();
        at.setYaw(a.spinYaw);
        a.clone.teleport(at);
        a.clone.setBodyYaw(a.spinYaw);
        a.clone.getWorld().spawnParticle(Particle.DUST, at.clone().add(0, 1, 0), 3, 0.3, 0.5, 0.3, 0, SHINE);
        if (a.spinLeft > 0) return;

        // 자리 바꾸기 : 나 → 마네킹 자리 (시선도 거울에 비친 방향), 마네킹 → 대칭이므로 내 원래 자리
        Location target = mirrored(a.mirror, q.getLocation());
        Location spot = fitSpot(q, target);
        if (spot == null) {
            plugin.getAbilityManager().flashError(q, "바꿀 자리가 막혀 있습니다");
            return;                                         // 실패 시 사용 횟수는 그대로 (다시 시도 가능)
        }
        a.swapUsed = true;
        Location from = q.getLocation();
        spot.setYaw(target.getYaw());
        spot.setPitch(target.getPitch());
        q.teleport(spot);
        q.setFallDistance(0);
        follow(q, a);
        World w = q.getWorld();
        w.playSound(from, Sound.ENTITY_ENDERMAN_TELEPORT, 0.7f, 1.6f);
        w.playSound(spot, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.9f, 1.4f);
        w.spawnParticle(Particle.DUST, from.clone().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0, SHINE);
        w.spawnParticle(Particle.DUST, spot.clone().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0, SHINE);
    }

    /** 몸이 들어갈 수 있는 자리 (그 자리 → 위아래 조금 → 3m 안 가까운 순). 없으면 null */
    private static Location fitSpot(Player p, Location at) {
        World w = at.getWorld();
        Vector feet = p.getLocation().toVector();
        double[] ups = {0, 0.5, 1.0, -0.5, -1.0};
        for (double up : ups) {
            Vector c = at.toVector().add(new Vector(0, up, 0));
            if (AbilityUtil.canFit(w, p.getBoundingBox(), c.clone().subtract(feet))) return c.toLocation(w);
        }
        Vector best = null;
        double bestD = Double.MAX_VALUE;
        for (double dx = -SWAP_SEARCH.d(); dx <= SWAP_SEARCH.d(); dx += 0.5) {
            for (double dz = -SWAP_SEARCH.d(); dz <= SWAP_SEARCH.d(); dz += 0.5) {
                for (double up : ups) {
                    double d = dx * dx + dz * dz + up * up;
                    if (d > SWAP_SEARCH.d() * SWAP_SEARCH.d() || d >= bestD) continue;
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

    // =========================================================================
    // 끝
    // =========================================================================

    private void end(UUID uuid, State s) {
        Active a = s.active;
        if (a == null) return;
        s.active = null;
        if (a.task != null) a.task.cancel();
        if (a.clone != null && a.clone.isValid()) {
            a.clone.getWorld().spawnParticle(Particle.DUST, a.clone.getLocation().add(0, 1, 0), 25, 0.3, 0.7, 0.3, 0, SHINE);
            a.clone.remove();
        }
        if (a.mirror != null) {
            Location base = a.mirror.center.toLocation(a.mirror.world);
            a.mirror.world.playSound(base, Sound.BLOCK_GLASS_BREAK, 1.0f, 1.2f);
            a.mirror.world.spawnParticle(Particle.BLOCK, base.clone().add(0, MIRROR_H / 2, 0), 60, MIRROR_W / 2, MIRROR_H / 2, 0.1, 0,
                    GLASS);
            removeMirror(a.mirror);
        }
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null) {
            plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    private boolean isOurClone(Entity e) {
        if (!(e instanceof Mannequin m)) return false;
        for (State s : states.values()) if (s.active != null && s.active.clone == m) return true;
        return false;
    }

    /** 거울 분신은 타격 판정이 없음 : 벽 끼임·공격·폭발 등 모든 피해 취소 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCloneDamage(EntityDamageEvent event) {
        if (isOurClone(event.getEntity())) event.setCancelled(true);
    }

    // =========================================================================
    // 우클릭 : 분신이 바라보는 문·레버·버튼 사용
    // =========================================================================


    private Active activeOf(Player p) {
        State s = states.get(p.getUniqueId());
        return s == null || s.aiming ? null : s.active;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        Player p = event.getPlayer();
        Active a = activeOf(p);
        if (a == null || a.spinLeft > 0 || a.ticks < 3 || !a.clone.isValid()) return;
        // 내가 직접 문·버튼 등을 우클릭했으면 내 쪽만
        if (action == Action.RIGHT_CLICK_BLOCK && event.getClickedBlock() != null
                && event.getClickedBlock().getType().isInteractable() && !p.isSneaking()) return;

        AttributeInstance reachAttr = p.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double reach = (reachAttr == null ? 4.5 : reachAttr.getValue()) + EXTRA_USE_REACH.d();
        Location eye = a.clone.getEyeLocation();
        var hit = a.clone.getWorld().rayTraceBlocks(eye, eye.getDirection(), reach, org.bukkit.FluidCollisionMode.NEVER, false);
        if (hit == null || hit.getHitBlock() == null) return;
        if (useBlock(hit.getHitBlock())) a.clone.swingMainHand();
    }

    /** 문·다락문·울타리 문 열기/닫기, 레버 켜기/끄기, 버튼 누르기. 쓴 게 있으면 true */
    private boolean useBlock(Block b) {
        Material type = b.getType();
        BlockData data = b.getBlockData();
        World w = b.getWorld();
        Location at = b.getLocation().add(0.5, 0.5, 0.5);

        // 철문·철 다락문은 바닐라처럼 손으로 안 열림
        if (type == Material.IRON_DOOR || type == Material.IRON_TRAPDOOR) return false;

        if (Tag.BUTTONS.isTagged(type) && data instanceof Switch sw) {
            if (sw.isPowered()) return false;
            sw.setPowered(true);
            b.setBlockData(sw, true);
            boolean wood = Tag.WOODEN_BUTTONS.isTagged(type);
            w.playSound(at, wood ? Sound.BLOCK_WOODEN_BUTTON_CLICK_ON : Sound.BLOCK_STONE_BUTTON_CLICK_ON, 0.6f, 1.0f);
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (b.getType() != type || !(b.getBlockData() instanceof Switch now) || !now.isPowered()) return;
                now.setPowered(false);
                b.setBlockData(now, true);
                w.playSound(at, wood ? Sound.BLOCK_WOODEN_BUTTON_CLICK_OFF : Sound.BLOCK_STONE_BUTTON_CLICK_OFF, 0.6f, 1.0f);
            }, wood ? 30L : 20L);
            return true;
        }
        if (type == Material.LEVER && data instanceof Switch sw) {
            sw.setPowered(!sw.isPowered());
            b.setBlockData(sw, true);
            w.playSound(at, Sound.BLOCK_LEVER_CLICK, 0.6f, sw.isPowered() ? 0.6f : 0.5f);
            return true;
        }
        if (data instanceof Openable op && (Tag.DOORS.isTagged(type) || Tag.TRAPDOORS.isTagged(type) || Tag.FENCE_GATES.isTagged(type))) {
            boolean open = !op.isOpen();
            op.setOpen(open);
            b.setBlockData(op, true);
            // 문은 위·아래 두 칸을 같이
            if (data instanceof Door door) {
                Block other = door.getHalf() == Bisected.Half.BOTTOM ? b.getRelative(0, 1, 0) : b.getRelative(0, -1, 0);
                if (other.getType() == type && other.getBlockData() instanceof Door od && od.isOpen() != open) {
                    od.setOpen(open);
                    other.setBlockData(od, true);
                }
            }
            Sound sound;
            if (Tag.DOORS.isTagged(type)) sound = open ? Sound.BLOCK_WOODEN_DOOR_OPEN : Sound.BLOCK_WOODEN_DOOR_CLOSE;
            else if (Tag.TRAPDOORS.isTagged(type)) sound = open ? Sound.BLOCK_WOODEN_TRAPDOOR_OPEN : Sound.BLOCK_WOODEN_TRAPDOOR_CLOSE;
            else sound = open ? Sound.BLOCK_FENCE_GATE_OPEN : Sound.BLOCK_FENCE_GATE_CLOSE;
            w.playSound(at, sound, 0.8f, 1.0f);
            return true;
        }
        return false;
    }

    /** 거울이 있는 동안 나는 블록을 설치할 수 없음 (우클릭이 분신 조작 키) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (activeOf(event.getPlayer()) != null) event.setCancelled(true);
    }

    /** 투사체는 분신을 그냥 통과 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCloneProjectile(ProjectileHitEvent event) {
        if (event.getHitEntity() != null && isOurClone(event.getHitEntity())) event.setCancelled(true);
    }

    /** (혹시라도) 분신이 쓰러지면 아이템을 떨어뜨리지 않음 */
    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Mannequin m)) return;
        for (State s : states.values()) {
            if (s.active != null && s.active.clone == m) {
                event.getDrops().clear();
                event.setDroppedExp(0);
                return;
            }
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.aiming) {
            Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
            return Component.text("거울 " + String.format("%.1f", s.aimDist) + "m", NamedTextColor.WHITE)
                    .append(sep).append(Component.text("우클릭 - 거리증가", NamedTextColor.GRAY))
                    .append(sep).append(Component.text("좌클릭 - 설치", NamedTextColor.WHITE, TextDecoration.BOLD))
                    .append(sep).append(Component.text("F - 취소", NamedTextColor.GRAY))
                    .append(sep).append(Component.text("앉기 - 줄이기", NamedTextColor.WHITE));
        }
        if (s != null && s.active != null) {
            double left = Math.max(0, (DURATION_TICKS.i() - s.active.ticks) / 20.0);
            String swap = s.active.swapUsed ? "자리 바꾸기 사용함" : "F: 자리 바꾸기";
            return Component.text("거울 " + String.format("%.1f", left) + "s  |  " + swap, NamedTextColor.WHITE);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("거울 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) {
            if (s.aimTask != null) s.aimTask.cancel();
            s.aiming = false;
            removeMirror(s.preview);
            s.preview = null;
            if (s.active != null) {
                Active a = s.active;
                s.active = null;
                if (a.task != null) a.task.cancel();
                if (a.clone != null) a.clone.remove();
                removeMirror(a.mirror);
            }
        }
        states.remove(uuid);
    }
}
