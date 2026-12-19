package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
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
import org.ratta.minecraftCookieAbility.ability.RopeLine;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Tokens;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 101번 - 하늘을 나는 그네 (Claude, 2026-12-06)   [유틸: 앉기 + F] [공격: 우클릭 + F]
 *   낙하 피해 : 그랩 · 도약 · 돌진 중에는 없음, 달리기로 도약 · 돌진을 쓴 뒤 3초 동안도 없음 (2026-12-06 사용자)
 *   [앉기 + F] 그랩 : 바라보는 쪽 9m + 마법 4당 1m 안의 블록에 줄을 검. 토큰 2개, 11초마다 1개 충전 (걸려 있는 동안은 충전 멈춤)
 *     걸었을 때의 거리 = 줄 길이. 그보다 멀어질 수 없음 → 공중이면 관성 그대로 그네처럼 아래로 부채꼴
 *     점프 꾹 = 줄 감기 (초당 4m), 앉기 꾹 = 줄 풀기 (초당 4m), 방향키 = 그 쪽으로 힘을 줌. 30초 뒤 자동으로 끊어짐
 *     걸려 있는 동안 다시 앉기 + F = 새로 걸기 (토큰 1)
 *   [걸린 동안 달리기] 줄을 끊고 바라보는 쪽으로 6m 도약
 *   [도약 뒤 땅에 닿기 전 달리기] 삼지창 회전 돌진 15m + 마법 8당 1m, 지나간 대상마다 공격력 135%
 *     땅에 닿기 전에 그랩을 다시 걸면 남은 돌진은 사라짐
 *   [우클릭 + F] 못 : 내 앞에 바라보는 방향으로 못을 만들고, 0.5초 뒤 초속 200m 로 날아가 지나간 대상마다 공격력 175% (투사체 · 관통). 쿨타임 12초
 */
public class Ability101_SkySwing implements Ability, Listener {

    private static final TextColor COLOR = TextColor.color(0x7EC8E3);

    // 그랩 (사용자 : 6m + 마법 4당 1m, 감기 · 풀기 초당 4m, 토큰 2 · 11초, 30초 자동 끊김)
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val GRAB_BASE = Patch.of(101, "sit F grab", "grab_base", 9, "2026-12-06 : 6m → 9m (사용자)");
    private static final Patch.Val GRAB_AP_PER_M = Patch.of(101, "sit F grab", "grab_ap_per_m", 4, "2026-12-06 : 6m → 9m (사용자)");
    private static final Patch.Val REEL_PER_TICK = Patch.of(101, "sit F grab", "reel_per_tick", 4.0 / 20, "REEL_PER_TICK");
    private static final Patch.Val MIN_LEN = Patch.of(101, "sit F grab", "min_len", 1.5, "줄 최소 길이 — 임의로 정한 값");
    private static final Patch.Val HOOK_MS = Patch.ofInt(101, "sit F grab", "hook_ms", 30000, "HOOK_MS");
    private static final Patch.Val TOKEN_RECHARGE = Patch.of(101, "sit F grab", "token_recharge", 11, "TOKEN_RECHARGE");
    private static final Patch.Val LEAP = Patch.of(101, "run leap", "leap", 6, "틱당 1m × 6틱 (2026-12-06 : 4m → 6m 사용자) — 속도는 임의로 정한 값");
    private static final Patch.Val LEAP_SPEED = Patch.of(101, "run leap", "leap_speed", 1.0, "틱당 1m × 6틱 (2026-12-06 : 4m → 6m 사용자) — 속도는 임의로 정한 값");
    private static final Patch.Val DASH_BASE = Patch.of(101, "run dash", "dash_base", 15, "DASH_BASE");
    private static final Patch.Val DASH_AP_PER_M = Patch.of(101, "run dash", "dash_ap_per_m", 8, "DASH_AP_PER_M");
    private static final Patch.Val DASH_RATIO = Patch.of(101, "run dash", "dash_ratio", 1.35, "DASH_RATIO");
    private static final Patch.Val DASH_SPEED = Patch.of(101, "run dash", "dash_speed", 1.2, "89 간파 찌르기와 같은 빠르기 · 여유 — 임의로 정한 값");
    private static final Patch.Val FALL_SAFE_MS = Patch.ofInt(101, "run dash", "fall_safe_ms", 3000, "달리기로 쓴 뒤 낙하 피해 X (사용자)");
    private static final Patch.Val NAIL_DELAY_TICKS = Patch.ofInt(101, "right F nail", "nail_delay_ticks", 10, "NAIL_DELAY_TICKS");
    private static final Patch.Val NAIL_SPEED = Patch.of(101, "right F nail", "nail_speed", 10, "틱당 10m = 초속 200m");
    private static final Patch.Val NAIL_RANGE = Patch.of(101, "right F nail", "nail_range", 80, "최대 거리 — 임의로 정한 값");
    private static final Patch.Val NAIL_RATIO = Patch.of(101, "right F nail", "nail_ratio", 1.75, "NAIL_RATIO");
    private static final Patch.Val NAIL_COOLDOWN = Patch.of(101, "right F nail", "nail_cooldown", 12, "NAIL_COOLDOWN");
    private static final Patch.Val NAIL_HIT = Patch.of(101, "right F nail", "nail_hit", 0.35, "맞는 여유 — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final double ATTACH_Y = 1.0;                 // 줄이 몸에 이어지는 높이 (발에서) — 임의로 정한 값
    private static final double PUMP = 0.03;                    // 방향키 힘 (틱당) — 임의로 정한 값
    private static final double PULL_BACK = 0.6, PULL_MAX = 0.8; // 줄보다 멀어졌을 때 되돌리는 힘 — 임의로 정한 값
    private static final double SNAP_OVER = 8;                  // 순간이동 등으로 이만큼 넘게 멀어지면 끊어짐 — 임의로 정한 값
    // 도약 · 돌진 (사용자 : 4m, 8m + 마법 8당 1m, 135%)
    private static final double DASH_REACH = 0.6;   // 89 간파 찌르기와 같은 빠르기 · 여유 — 임의로 정한 값
    private static final long GROUND_GRACE_MS = 250;            // 도약 직후 땅 판정 무시 — 임의로 정한 값
    // 못 (사용자 : 0.5초 뒤 초속 200m, 175%, 쿨타임 12초)
    private static final double NAIL_SPAWN = 0.8;               // 눈 앞 거리 — 임의로 정한 값

    private final MinecraftCookieAbility plugin;
    private final Tokens grabs = new Tokens(2, TOKEN_RECHARGE, Cool.AB);
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Nail> nails = new ArrayList<>();
    private final Set<UUID> flightGranted = new HashSet<>();

    private static final class State {
        // 그랩
        World world;
        Vector anchor;
        Block anchorBlock;
        double len, maxLen;
        long hookUntil;
        double frozen;              // 걸린 동안 멈춰 둘 토큰 충전 남은 시간
        RopeLine rope;
        BlockDisplay hook;
        Vector lastPos;
        // 도약 · 돌진
        boolean leapt;              // 도약 뒤 아직 땅에 안 닿음 = 돌진 가능
        long leapAt;
        int leapTicks;
        Vector leapVel;
        Dash dash;
        boolean sprintKey;
        long fallSafeUntil;
    }

    private static final class Dash {
        Vector dir;
        double left, atk;
        ItemStack weapon;
        final Set<UUID> hit = new HashSet<>();
    }

    private static final class Nail {
        final WaterShot water = new WaterShot(NAIL_RANGE.d());
        UUID owner;
        World world;
        Vector pos, dir;
        double atk, travelled;
        ItemStack weapon;
        int wait = NAIL_DELAY_TICKS.i();
        final List<BlockDisplay> parts = new ArrayList<>();
        final Set<UUID> hit = new HashSet<>();
    }

    public Ability101_SkySwing(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickFast, 1L, 1L);
    }

    @Override
    public int id() {
        return 101;
    }

    @Override
    public String name() {
        return "하늘을 나는 그네";
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (AbilityUtil.isUtilCombo(p)) {
            grab(p, m);
            return true;
        }
        if (AbilityUtil.isAttackCombo(m, p)) {
            nail(p, m);
            return true;
        }
        return false;
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = state(p);
        boolean sprint = event.getInput().isSprint();
        boolean pressed = sprint && !s.sprintKey;
        s.sprintKey = sprint;
        if (!pressed || AbilityUtil.isSilenced(p) || Root.isRooted(p) || p.isInsideVehicle()) return;
        if (s.anchor != null) {
            leap(p, s);
        } else if (s.leapt && s.dash == null && !p.isOnGround()) {
            startDash(p, s);
        }
    }

    /** 줄에 걸린 동안 비행 허용을 켜 두지만 (오래 떠 있으면 튕기는 것 방지) 실제로 날지는 못하게 */
    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        if (event.isFlying() && flightGranted.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    /** 그랩 · 도약 · 돌진 중, 그리고 달리기로 쓴 뒤 3초 동안 낙하 피해 X */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || !owns(p)) return;
        if (s.anchor != null || s.leapTicks > 0 || s.dash != null || System.currentTimeMillis() < s.fallSafeUntil) event.setCancelled(true);
    }

    // =========================================================================
    // 그랩
    // =========================================================================

    private void grab(Player p, AbilityManager m) {
        if (Root.isRooted(p) || p.isInsideVehicle()) return;
        double range = GRAB_BASE.d() + Math.floor(StatBridge.getMagic(p) / GRAB_AP_PER_M.d());
        Location eye = p.getEyeLocation();
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlock() == null) {
            m.flashError(p, "닿는 블록이 없습니다");
            return;
        }
        if (!grabs.use(p, m)) {
            m.coolSound(p);
            return;
        }
        State s = state(p);
        unhook(p, s);
        // 땅에 닿기 전에 다시 걸면 남은 돌진은 사라짐 (사용자)
        s.leapt = false;
        s.leapTicks = 0;
        if (s.dash != null) {
            s.dash = null;
            stopSpin(p);
        }
        s.world = p.getWorld();
        s.anchor = hit.getHitPosition();
        s.anchorBlock = hit.getHitBlock();
        Vector pos = attach(p);
        s.len = Math.max(MIN_LEN.d(), pos.distance(s.anchor));
        s.maxLen = range;
        s.hookUntil = System.currentTimeMillis() + HOOK_MS.l();
        s.frozen = m.get(p, Cool.AB);
        s.lastPos = pos;
        s.rope = new RopeLine(pos.toLocation(s.world), Material.LIGHT_GRAY_CONCRETE, 0.05f);
        s.hook = spawnHook(s.anchor.toLocation(s.world));
        grantFlight(p);
        s.world.playSound(s.anchor.toLocation(s.world), Sound.BLOCK_CHAIN_PLACE, 1f, 1.2f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_THROW, 1f, 0.7f);
        s.world.spawnParticle(Particle.CRIT, s.anchor.toLocation(s.world), 8, 0.1, 0.1, 0.1, 0.1);
        m.showActionBar(p);
    }

    private static BlockDisplay spawnHook(Location at) {
        float sz = 0.18f;
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        return at.getWorld().spawn(l, BlockDisplay.class, e -> {
            e.setBlock(Material.IRON_BLOCK.createBlockData());
            e.setPersistent(false);
            e.setTransformation(new Transformation(new Vector3f(-sz / 2, -sz / 2, -sz / 2), new Quaternionf(), new Vector3f(sz), new Quaternionf()));
        });
    }

    private static Vector attach(Player p) {
        return p.getLocation().toVector().add(new Vector(0, ATTACH_Y, 0));
    }

    private void unhook(Player p, State s) {
        if (s.rope != null) s.rope.remove();
        if (s.hook != null) s.hook.remove();
        s.rope = null;
        s.hook = null;
        s.anchor = null;
        s.anchorBlock = null;
        s.lastPos = null;
        if (p != null) revokeFlight(p);
    }

    /** 매 틱 : 줄 길이 제한 (그네) */
    private void tickHook(Player p, State s, long now) {
        if (p.getWorld() != s.world || now >= s.hookUntil || p.isDead() || p.isInsideVehicle() || s.anchorBlock.getType().isAir()) {
            unhook(p, s);
            return;
        }
        Vector pos = attach(p);
        Vector vel = s.lastPos == null ? p.getVelocity() : pos.clone().subtract(s.lastPos);
        s.lastPos = pos;
        Input in = p.getCurrentInput();
        if (in.isJump()) s.len = Math.max(MIN_LEN.d(), s.len - REEL_PER_TICK.d());
        if (in.isSneak()) s.len = Math.min(s.maxLen, s.len + REEL_PER_TICK.d());

        Vector r = pos.clone().subtract(s.anchor);
        double d = r.length();
        if (d > s.len + SNAP_OVER) {
            unhook(p, s);
            return;
        }
        boolean changed = false;
        if (!p.isOnGround() && !Root.isRooted(p)) {
            Vector f = AbilityUtil.horizontalForward(p), right = AbilityUtil.horizontalRight(p);
            Vector push = new Vector();
            if (in.isForward()) push.add(f);
            if (in.isBackward()) push.subtract(f);
            if (in.isRight()) push.add(right);
            if (in.isLeft()) push.subtract(right);
            if (push.lengthSquared() > 1e-6) {
                vel.add(push.normalize().multiply(PUMP));
                changed = true;
            }
        }
        if (d > 1e-4 && d >= s.len - 0.02) {
            Vector n = r.clone().multiply(1 / d);
            double out = vel.dot(n);
            if (out > 0) vel.subtract(n.clone().multiply(out));        // 바깥으로 가는 속도만 지움 → 옆으로 가는 속도 (관성) 는 남음
            double over = d - s.len;
            if (over > 0.03) vel.subtract(n.clone().multiply(Math.min(PULL_MAX, over * PULL_BACK)));
            changed = true;
            p.setFallDistance(0);
        }
        if (changed && !Root.isRooted(p)) p.setVelocity(vel);
        if (s.rope != null) s.rope.draw(pos.toLocation(s.world), s.anchor.toLocation(s.world));
    }

    private void grantFlight(Player p) {
        if (!p.getAllowFlight()) {
            p.setAllowFlight(true);
            flightGranted.add(p.getUniqueId());
        }
    }

    private void revokeFlight(Player p) {
        if (flightGranted.remove(p.getUniqueId())) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
    }

    // =========================================================================
    // 도약 · 돌진
    // =========================================================================

    private void leap(Player p, State s) {
        unhook(p, s);
        s.leapVel = p.getEyeLocation().getDirection().normalize().multiply(LEAP_SPEED.d());
        s.leapTicks = (int) Math.round(LEAP.d() / LEAP_SPEED.d());
        s.leapt = true;
        s.leapAt = System.currentTimeMillis();
        s.fallSafeUntil = Math.max(s.fallSafeUntil, s.leapAt + FALL_SAFE_MS.l());
        p.setVelocity(s.leapVel);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1f, 1.2f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.3, 0.1, 0.3, 0.04);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void startDash(Player p, State s) {
        s.leapt = false;
        s.leapTicks = 0;
        Dash d = new Dash();
        d.dir = p.getEyeLocation().getDirection().normalize();
        d.left = DASH_BASE.d() + Math.floor(StatBridge.getMagic(p) / DASH_AP_PER_M.d());
        d.atk = StatBridge.getAttackDamage(p);
        d.weapon = AbilityUtil.mainHand(p).clone();
        s.dash = d;
        s.fallSafeUntil = Math.max(s.fallSafeUntil, System.currentTimeMillis() + FALL_SAFE_MS.l());
        p.startRiptideAttack((int) Math.ceil(d.left / DASH_SPEED.d()) + 1, 0f, new ItemStack(Material.TRIDENT));      // 회전 모습만 (피해 0)
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 0.9f, 1.2f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void tickDash(Player p, State s) {
        Dash d = s.dash;
        World w = p.getWorld();
        double step = Math.min(DASH_SPEED.d(), d.left);
        if (d.left <= 0.01 || Root.isRooted(p) || p.isInsideVehicle() || !AbilityUtil.canFit(w, p.getBoundingBox(), d.dir.clone().multiply(Math.min(step, 0.4)))) {
            hitDash(p, d, 0);
            s.dash = null;
            stopSpin(p);
            if (!Root.isRooted(p)) p.setVelocity(d.dir.clone().multiply(0.3));
            return;
        }
        hitDash(p, d, step);
        if (!p.isRiptiding()) p.startRiptideAttack((int) Math.ceil(d.left / DASH_SPEED.d()) + 1, 0f, new ItemStack(Material.TRIDENT));      // 엔티티에 닿으면 회전이 풀림
        d.left -= step;
        p.setVelocity(d.dir.clone().multiply(step));
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.5, 0), 3, 0.3, 0.3, 0.3, 0.01);
        w.spawnParticle(Particle.DUST, p.getLocation().add(0, 0.5, 0), 6, 0.4, 0.4, 0.4, 0, new Particle.DustOptions(org.bukkit.Color.fromRGB(0x7EC8E3), 1.2f));
    }

    private static void hitDash(Player p, Dash d, double step) {
        BoundingBox box = p.getBoundingBox();
        box = box.clone().union(box.clone().shift(d.dir.clone().multiply(step))).expand(DASH_REACH);
        for (Entity e : p.getWorld().getNearbyEntities(box)) {
            if (e instanceof LivingEntity le && AbilityUtil.canHit(p, le) && d.hit.add(le.getUniqueId())) {
                le.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(le, d.atk * DASH_RATIO.d(), p, d.weapon);
                le.getWorld().spawnParticle(Particle.CRIT, le.getLocation().add(0, le.getHeight() / 2, 0), 8, 0.3, 0.4, 0.3, 0.15);
            }
        }
    }

    private static void stopSpin(Player p) {
        if (p.isRiptiding()) p.startRiptideAttack(1, 0f, new ItemStack(Material.TRIDENT));      // 회전을 바로 끝냄
    }

    // =========================================================================
    // 못
    // =========================================================================

    private void nail(Player p, AbilityManager m) {
        if (!m.isReady(p, Cool.AC)) {
            m.coolSound(p);
            return;
        }
        m.setCooldown(p, Cool.AC, NAIL_COOLDOWN.d());
        ItemStack weapon = AbilityUtil.mainHand(p).clone();
        AbilityUtil.useWear(p, weapon);
        Vector aim = p.getEyeLocation().getDirection().normalize();
        nail(p, aim, weapon);
        if (AbilityUtil.multishot(p)) for (Vector d : AbilityUtil.multiDirs(aim)) nail(p, d, weapon);   // 다중 발사 : 못 3개
        p.swingMainHand();
    }

    private void nail(Player p, Vector aim, ItemStack weapon) {
        Nail n = new Nail();
        n.owner = p.getUniqueId();
        n.world = p.getWorld();
        n.dir = aim.clone();
        n.pos = p.getEyeLocation().toVector().add(n.dir.clone().multiply(NAIL_SPAWN));
        n.atk = StatBridge.getAttackDamage(p);
        n.weapon = weapon;
        Quaternionf q = CubeModel.lookAlong(n.dir);
        n.parts.add(nailPart(n, q, Material.IRON_BLOCK, 0.06f, 0.75f, 0f));            // 몸통 (뒤 → 앞)
        n.parts.add(nailPart(n, q, Material.IRON_BLOCK, 0.2f, 0.05f, -0.03f));         // 머리 (뒤 끝)
        n.parts.add(nailPart(n, q, Material.LIGHT_GRAY_CONCRETE, 0.03f, 0.12f, 0.75f)); // 뾰족한 끝
        nails.add(n);
        n.world.playSound(n.pos.toLocation(n.world), Sound.BLOCK_ANVIL_PLACE, 0.5f, 1.8f);
        n.world.spawnParticle(Particle.END_ROD, n.pos.toLocation(n.world), 6, 0.1, 0.1, 0.1, 0.02);
    }

    private static BlockDisplay nailPart(Nail n, Quaternionf q, Material mat, float w, float len, float z) {
        Location at = n.pos.clone().subtract(n.dir.clone().multiply(0.4)).toLocation(n.world);
        Vector3f t = q.transform(new Vector3f(-w / 2, -w / 2, z));
        return n.world.spawn(at, BlockDisplay.class, e -> {
            e.setBlock(mat.createBlockData());
            e.setPersistent(false);
            e.setTeleportDuration(1);
            e.setTransformation(new Transformation(t, new Quaternionf(q), new Vector3f(w, w, len), new Quaternionf()));
        });
    }

    /** 매 틱 : 못 날리기. 다 날았으면 true */
    private boolean tickNail(Nail n) {
        Player p = Bukkit.getPlayer(n.owner);
        if (p == null) return true;
        if (n.wait > 0) {
            if (--n.wait == 0) n.world.playSound(n.pos.toLocation(n.world), Sound.ENTITY_ARROW_SHOOT, 1f, 1.6f);
            return false;
        }
        double step = Math.min(NAIL_SPEED.d() * n.water.speed(), NAIL_RANGE.d() - n.travelled);
        boolean done = step <= 0.05;                        // 소수점 오차로 남은 거리가 아주 작으면 끝 (2026-12-13, 102 시계와 같은 문제)
        RayTraceResult wall = n.world.rayTraceBlocks(n.pos.toLocation(n.world), n.dir, Math.max(0.01, step), FluidCollisionMode.NEVER, true);
        if (wall != null) {
            step = wall.getHitPosition().distance(n.pos);
            done = true;
        }
        Vector a = n.pos.clone(), b = n.pos.clone().add(n.dir.clone().multiply(step));
        if (!n.water.advance(n.world, a, b) && (n.water.range() < NAIL_RANGE.d() || n.water.speed() < WaterShot.MIN_SPEED)) return true;
        BoundingBox box = BoundingBox.of(a, b).expand(NAIL_HIT.d() + 1);
        List<LivingEntity> hits = new ArrayList<>();
        for (Entity e : n.world.getNearbyEntities(box)) {
            if (e instanceof LivingEntity le && AbilityUtil.canHit(p, le) && !n.hit.contains(le.getUniqueId())
                    && AbilityUtil.distanceToSegment(a, b, le) <= NAIL_HIT.d()) hits.add(le);
        }
        hits.sort((x, y) -> Double.compare(x.getLocation().toVector().distanceSquared(a), y.getLocation().toVector().distanceSquared(a)));
        for (LivingEntity le : hits) {
            n.hit.add(le.getUniqueId());
            AbilityUtil.ProjectileResult res = AbilityUtil.projectileHit(le, a, p);
            if (res == AbilityUtil.ProjectileResult.DODGED) continue;
            if (res == AbilityUtil.ProjectileResult.BLOCKED) {
                b = le.getLocation().toVector().add(new Vector(0, le.getHeight() / 2, 0));
                done = true;
                break;
            }
            le.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(le, n.atk * NAIL_RATIO.d() * n.water.damage() * AbilityUtil.pierceStack(p, n.hit.size() - 1), p, n.weapon, AbilityUtil.Kind.PROJECTILE, a);   // 관통 인챈트 = 뚫을 때마다 +10%
            le.getWorld().spawnParticle(Particle.CRIT, le.getLocation().add(0, le.getHeight() / 2, 0), 10, 0.3, 0.4, 0.3, 0.2);
            le.getWorld().playSound(le.getLocation(), Sound.ENTITY_ARROW_HIT, 1f, 1.4f);
        }
        double seg = b.distance(a);
        for (double t = 0; t < seg; t += 0.6) n.world.spawnParticle(Particle.CRIT, a.clone().add(n.dir.clone().multiply(t)).toLocation(n.world), 1, 0, 0, 0, 0);
        n.pos = b;
        n.travelled += seg;
        Location at = n.pos.clone().subtract(n.dir.clone().multiply(0.4)).toLocation(n.world);
        for (BlockDisplay d : n.parts) if (d.isValid()) d.teleport(at);
        if (done && wall != null) {
            n.world.playSound(n.pos.toLocation(n.world), Sound.BLOCK_CHAIN_HIT, 1f, 1.4f);
            n.world.spawnParticle(Particle.BLOCK, n.pos.toLocation(n.world), 8, 0.1, 0.1, 0.1, 0, wall.getHitBlock().getBlockData());
        }
        return done || n.travelled >= NAIL_RANGE.d() - 0.05;
    }

    private static void removeNail(Nail n) {
        for (BlockDisplay d : n.parts) d.remove();
    }

    // =========================================================================
    // 시간
    // =========================================================================

    private void tickFast() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            if (!owns(p)) {
                unhook(p, s);
                continue;
            }
            if (s.anchor != null) tickHook(p, s, now);
            if (s.leapTicks > 0) {
                s.leapTicks--;
                if (!Root.isRooted(p)) p.setVelocity(s.leapVel);
            }
            if (s.dash != null) tickDash(p, s);
            if (s.leapt && s.leapTicks == 0 && s.dash == null && now - s.leapAt > GROUND_GRACE_MS && (p.isOnGround() || p.isInWater())) s.leapt = false;
        }
        for (Iterator<Nail> it = nails.iterator(); it.hasNext(); ) {
            Nail n = it.next();
            if (tickNail(n)) {
                removeNail(n);
                it.remove();
            }
        }
    }

    @Override
    public void onTick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s != null && s.anchor != null) {
            if (s.frozen > 0 && !grabs.full(p)) m.set(p, Cool.AB, s.frozen);    // 걸려 있는 동안 충전 멈춤 (사용자)
            return;
        }
        grabs.tick(p, m);
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        if (s != null && s.anchor != null) {
            parts.add(Component.text(String.format("그네 %.1fs · 줄 %.1fm", Math.max(0, s.hookUntil - now) / 1000.0, s.len), COLOR));
            parts.add(Component.text("달리기 - 도약", NamedTextColor.WHITE));
        } else if (s != null && s.leapt && s.dash == null) {
            parts.add(Component.text("달리기 - 돌진", COLOR));
        }
        String g = grabs.bar(p, m, "그랩");
        if (g != null) parts.add(Component.text(g, NamedTextColor.GRAY));
        double nc = m.get(p, Cool.AC);
        if (nc > 0) parts.add(Component.text("못 " + Cool.format(nc) + "s", NamedTextColor.GRAY));
        if (parts.isEmpty()) return null;
        Component bar = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) bar = bar.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            bar = bar.append(parts.get(i));
        }
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        states.remove(uuid);
        grabs.clear(uuid);
    }

    /** 진행 중인 것만 끝냄 (토큰 · 쿨타임은 남김) */
    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        unhook(p, s);
        if (p != null && s.dash != null) stopSpin(p);
        s.dash = null;
        s.leapt = false;
        s.leapTicks = 0;
        if (p == null) flightGranted.remove(uuid);
    }
}
