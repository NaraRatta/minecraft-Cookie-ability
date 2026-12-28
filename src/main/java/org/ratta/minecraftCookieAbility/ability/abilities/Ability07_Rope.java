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
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.FallGuard;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 7번 - 고유능력 : 줄연결
 *
 * [검·도끼·낫 + 우클릭 + F] (우클릭을 누른 채로 F, 또는 우클릭 직후 0.3초 안에 F)
 *   바라보는 방향으로 이펙트를 "팡!" 쏴서 최대 25m 지점(벽에 막히면 벽 앞)에 표식을 6초 동안 남김.
 *   → cool_ab = 10초 (설치 쿨타임), cool_ac = 6초 (표식 유지 시간)
 * [표식이 있는 동안 F] (설치 후 0.5초 동안은 F 를 눌러도 아무 동작 없음)
 *   표식과 내 발밑을 노란 줄로 연결하고, 그 순간 줄 위에 있던 엔티티를 모두 공격.
 *   피해 = 공격력의 20% + 마법의 80%.
 *   줄은 30초 동안 유지되며 "나만" 밟고 지나다닐 수 있음.
 *
 * 💡 밟을 수 있게 만드는 방법: 줄을 따라 "나에게만 보이는" 투명 블록(배리어)을 보냅니다.
 *    서버와 다른 사람에게는 그 자리가 그대로 공기라서, 다른 사람은 밟을 수 없습니다.
 *    줄 위에 오래 서 있으면 서버가 "날고 있다"고 오해해 튕길 수 있어서,
 *    줄이 있는 동안만 비행 허용을 켜 두고 실제로 날려고 하면 막습니다.
 */
public class Ability07_Rope implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val PLACE_COOLDOWN = Patch.of(7, "right F", "place_cooldown", 10.0, "설치 쿨타임 (cool_ab)");
    private static final Patch.Val MAX_RANGE = Patch.of(7, "right F", "max_range", 25.0, "표식 최대 거리 (m)");
    private static final Patch.Val MARKER_TIME = Patch.of(7, "right F", "marker_time", 6.0, "표식 유지 시간 (cool_ac)");
    private static final Patch.Val DAMAGE_ATTACK_RATIO = Patch.of(7, "F connect", "damage_attack_ratio", 0.20, "공격력의 20%");
    private static final Patch.Val DAMAGE_AP_RATIO = Patch.of(7, "F connect", "damage_ap_ratio", 0.80, "마법의 80%");
    private static final Patch.Val HIT_RADIUS = Patch.of(7, "F connect", "hit_radius", 0.8, "줄 판정 두께 (m)");
    private static final Patch.Val ROPE_TICKS = Patch.ofInt(7, "F connect", "rope_ticks", 30 * 20, "줄 유지 시간 (30초)");
    // ===== 여기까지 =====
    // 애드온 (구상안에서 사용자가 고름, 2026-12-29)
    private static final Patch.Val STICKY_SLOW = Patch.ofInt(7, "addon", "sticky_slow", 40, "끈적한 실 : 구속 II 2초");
    private static final Patch.Val WALK_SPEED = Patch.of(7, "addon", "walk_speed", 1.25, "외줄타기 : 줄 위 이동 속도 배율");
    private static final Patch.Val WALK_SAFE = Patch.of(7, "addon", "walk_safe", 3.0, "외줄타기 : 줄에서 떨어진 뒤 낙하 피해를 받지 않는 시간 (초)");
    private static final Patch.Val KNOT_TIME = Patch.of(7, "addon", "knot_time", 12.0, "이중 매듭 : 표식 유지 시간 (초)");
    private static final Patch.Val REEL_REFUND = Patch.of(7, "addon", "reel_refund", 3.0, "빨리 걷어! : 표식 쿨타임 감소 (초)");
    private static final Patch.Val PULLEY_SPEED = Patch.of(7, "addon", "pulley_speed", 0.7, "도르래 : 미끄러지는 속도 (블록/틱)");
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int CLOTHES = 0, STICKY = 1, TIGHTROPE = 2, KNOT = 3, REEL = 4, PULLEY = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("빨랫줄", Material.WHITE_WOOL, "다른 사람도 내 줄을 밟고 다닐 수 있다."),
            AddOn.of("끈적한 실", Material.COBWEB, "줄이 생기는 순간 닿은 대상에게", "구속 II 를 2초 건다."),
            AddOn.of("외줄타기", Material.FEATHER, "줄 위에서 이동 속도가 25% 증가한다.", "줄에서 떨어진 뒤 3초 동안", "낙하 피해를 받지 않는다."),
            AddOn.of("이중 매듭", Material.LEAD, "표식이 6초 대신 12초 동안 남는다."),
            AddOn.of("빨리 걷어!", Material.SHEARS, "줄 위에서 F 를 누르면 줄을 바로 걷고", "표식 쿨타임이 3초 줄어든다."),
            AddOn.of("도르래", Material.IRON_CHAIN, "줄 위에서 앉으면 바라보는 쪽 끝까지", "미끄러져 간다."));
    private static final String SPEED_SOURCE = "rope_walk";
    private static final double GUEST_VIEW = 48, GUEST_NEAR = 2.5;       // 빨랫줄 : 발판을 보내는 거리 · 비행 허용을 켜 두는 거리 (m)
    private static final double CONNECT_LOCK = 0.5;         // 설치 직후 연결이 안 되는 시간
    private static final long COMBO_WINDOW_MS = 300;        // 우클릭 후 이 시간 안에 F 를 누르면 "우클릭 + F"
    private static final int RESEND_TICKS = 20;             // 투명 블록 다시 보내는 간격 (화면에서 사라지는 것 방지)
    /** 줄 색: 남은 시간에 따라 초록 → 노랑 → 주황 → 빨강 으로 서서히 변함 */
    private static final Color[] ROPE_COLORS = {
            Color.fromRGB(0x3CDC3C), // 초록 (막 연결됨)
            Color.fromRGB(0xFFE14D), // 노랑
            Color.fromRGB(0xFF8C00), // 주황
            Color.fromRGB(0xFF3030)  // 빨강 (곧 사라짐)
    };
    private static final Particle.DustOptions MARKER = new Particle.DustOptions(Color.fromRGB(0xFFD000), 1.6f);
    private static final BlockData ROPE_BLOCK = Material.BARRIER.createBlockData(); // 보이지 않는 발판

    /** 연결된 줄 1개 */
    private static final class Rope {
        World world;
        List<Location> cells;   // 나에게만 보내는 발판 위치
        Vector a, b;            // 줄 양 끝
        BukkitRunnable task;
        final Set<UUID> guests = new HashSet<>();   // 빨랫줄 : 발판을 보낸 다른 사람
    }

    private final MinecraftCookieAbility plugin;
    /** 플레이어별 현재 표식 위치 */
    private final Map<UUID, Location> markers = new HashMap<>();
    /** 플레이어별 살아 있는 줄 */
    private final Map<UUID, List<Rope>> ropes = new HashMap<>();
    /** 줄 때문에 비행 허용을 켜 준 플레이어 (원래 꺼져 있던 사람만) */
    private final Set<UUID> flightGranted = new HashSet<>();

    /** 도르래로 미끄러지는 중 (앉기를 풀 때까지 다시 시작 X) */
    private final Set<UUID> sliding = new HashSet<>();
    /** 빨랫줄 때문에 비행 허용을 켜 준 다른 사람 */
    private final Set<UUID> guestFlight = new HashSet<>();

    public Ability07_Rope(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        PlayerSpeed.init(plugin);
    }

    @Override
    public int id() {
        return 7;
    }

    @Override
    public String name() {
        return "줄연결";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return plugin.getAbilityManager().getAbility(p) == this && AddOns.on(p, 7, addOn);
    }

    @Override
    public boolean inUse(Player player) {
        return ropes.containsKey(player.getUniqueId());
    }

    private double markerTime(Player p) {
        return on(p, KNOT) ? KNOT_TIME.d() : MARKER_TIME.d();
    }

    /** 줄에서 발밑과 가장 가까운 자리 (0 = a, 1 = b) */
    private static double along(Rope r, Vector pos) {
        Vector d = r.b.clone().subtract(r.a);
        return Math.max(0, Math.min(1, pos.clone().subtract(r.a).dot(d) / d.lengthSquared()));
    }

    private static Vector pointAt(Rope r, double t) {
        return r.a.clone().add(r.b.clone().subtract(r.a).multiply(t));
    }

    /** p 가 밟고 있는 owner 의 줄 (없으면 null) */
    private Rope ropeUnder(Player p, UUID owner, double side) {
        List<Rope> list = ropes.get(owner);
        if (list == null) return null;
        Vector pos = p.getLocation().toVector();
        for (Rope r : list) {
            if (!p.getWorld().equals(r.world)) continue;
            Vector c = pointAt(r, along(r, pos));
            double dy = pos.getY() - c.getY();
            if (Math.hypot(pos.getX() - c.getX(), pos.getZ() - c.getZ()) <= side && dy > -0.8 && dy < side + 0.3) return r;
        }
        return null;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    /** 외줄타기 · 도르래 (0.1초마다) */
    @Override
    public void onTick(Player p, AbilityManager manager) {
        UUID id = p.getUniqueId();
        if (!p.isSneaking()) sliding.remove(id);
        Rope under = ropes.containsKey(id) ? ropeUnder(p, id, 1.0) : null;
        boolean fast = PlayerSpeed.has(p, SPEED_SOURCE);
        if (under != null && on(p, TIGHTROPE)) {
            if (!fast) PlayerSpeed.set(p, SPEED_SOURCE, WALK_SPEED.d(), 1, false);
            FallGuard.give(p, WALK_SAFE.d());
        } else if (fast) PlayerSpeed.clear(p, SPEED_SOURCE);
        if (under != null && p.isSneaking() && on(p, PULLEY) && sliding.add(id)) slide(p, under);
    }

    /** 도르래 : 앉아 있는 동안 바라보는 쪽 끝까지 */
    private void slide(Player p, Rope rope) {
        UUID id = p.getUniqueId();
        Vector dir = rope.b.clone().subtract(rope.a);
        double length = dir.length();
        int sign = dir.dot(p.getLocation().getDirection()) >= 0 ? 1 : -1;
        rope.world.playSound(p.getLocation(), Sound.BLOCK_CHAIN_STEP, 1.0f, 1.4f);
        new BukkitRunnable() {
            private double t = along(rope, p.getLocation().toVector());
            private int ticks;

            @Override
            public void run() {
                boolean end = sign > 0 ? t >= 1 : t <= 0;
                if (end || !p.isOnline() || p.isDead() || !p.isSneaking() || !sliding.contains(id) || rope.task.isCancelled()
                        || !p.getWorld().equals(rope.world) || ropeUnder(p, id, 2.5) != rope) {
                    if (p.isOnline() && ticks > 0) p.setVelocity(p.getVelocity().multiply(0.3));
                    cancel();
                    return;
                }
                t = Math.max(0, Math.min(1, t + sign * PULLEY_SPEED.d() / length));
                Vector v = pointAt(rope, t).add(new Vector(0, 0.55, 0)).subtract(p.getLocation().toVector());   // 발판 위로 살짝 떠서
                if (v.length() > PULLEY_SPEED.d() * 1.6) v.normalize().multiply(PULLEY_SPEED.d() * 1.6);
                p.setVelocity(v);
                p.setFallDistance(0);
                if (++ticks % 4 == 0) rope.world.playSound(p.getLocation(), Sound.BLOCK_CHAIN_STEP, 0.5f, 1.7f);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        double markerLeft = manager.get(player, Cool.AC);
        Location marker = markers.get(player.getUniqueId());

        // 표식이 있는 동안: F = 연결
        if (markerLeft > 0 && marker != null) {
            if (markerLeft > markerTime(player) - CONNECT_LOCK) return true; // 설치 직후 0.5초는 무시
            connect(player, marker);
            markers.remove(player.getUniqueId());
            manager.set(player, Cool.AC, 0);
            return true;
        }

        // 빨리 걷어! : 줄 위에서 F (우클릭 + F 는 표식 설치)
        if (on(player, REEL) && !manager.rightClickedWithin(player, COMBO_WINDOW_MS)) {
            Rope under = ropeUnder(player, player.getUniqueId(), 1.0);
            if (under != null) {
                removeRope(player.getUniqueId(), under, true);
                manager.set(player, Cool.AB, Math.max(0, manager.get(player, Cool.AB) - REEL_REFUND.d()));
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1.0f, 1.0f);
                return true;
            }
        }

        // 표식 설치: 근접 무기 + 우클릭 + F
        if (!AbilityUtil.isMeleeWeapon(AbilityUtil.mainHand(player))) return false;
        if (!manager.rightClickedWithin(player, COMBO_WINDOW_MS)) return false; // 그냥 F 는 원래대로
        if (!manager.isReady(player, Cool.AB)) return true;                      // 쿨타임 중: 손 바꾸기만 막음

        placeMarker(player, manager);
        return true;
    }

    // =========================================================================
    // 표식 설치
    // =========================================================================

    private void placeMarker(Player player, AbilityManager manager) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        World world = eye.getWorld();

        RayTraceResult hit = world.rayTraceBlocks(eye, dir, MAX_RANGE.d(), FluidCollisionMode.NEVER, true);
        Vector point = hit != null
                ? hit.getHitPosition().subtract(dir.clone().multiply(0.3)) // 벽에 막히면 벽 바로 앞
                : eye.toVector().add(dir.clone().multiply(MAX_RANGE.d()));
        Location marker = point.toLocation(world);

        // "팡!" — 쏘는 경로 이펙트
        double length = point.distance(eye.toVector());
        for (double d = 0; d <= length; d += 0.5) {
            world.spawnParticle(Particle.END_ROD, eye.clone().add(dir.clone().multiply(d)), 1, 0, 0, 0, 0);
        }
        world.spawnParticle(Particle.FIREWORK, marker, 20, 0.2, 0.2, 0.2, 0.08);
        world.playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.0f, 1.2f);

        markers.put(player.getUniqueId(), marker);
        manager.setCooldown(player, Cool.AB, PLACE_COOLDOWN.d());
        manager.set(player, Cool.AC, markerTime(player));

        // 표식이 남아 있는 동안 반짝이게 표시
        UUID uuid = player.getUniqueId();
        new BukkitRunnable() {
            @Override
            public void run() {
                Location current = markers.get(uuid);
                Player owner = plugin.getServer().getPlayer(uuid);
                if (current != marker || owner == null || manager.isReady(owner, Cool.AC)) {
                    if (current == marker) markers.remove(uuid); // 6초가 지나 사라짐
                    cancel();
                    return;
                }
                world.spawnParticle(Particle.DUST, marker, 6, 0.15, 0.15, 0.15, 0, MARKER);
            }
        }.runTaskTimer(plugin, 0L, 4L);
    }

    // =========================================================================
    // 연결
    // =========================================================================

    private void connect(Player player, Location marker) {
        World world = player.getWorld();
        if (!world.equals(marker.getWorld())) return;

        Vector a = marker.toVector();
        Vector b = player.getLocation().toVector().add(new Vector(0, 0.1, 0)); // 내 발밑 높이
        double damage = StatBridge.getAttackDamage(player) * DAMAGE_ATTACK_RATIO.d()
                + StatBridge.getMagic(player) * DAMAGE_AP_RATIO.d();

        // 생성 순간 1회: 줄 위에 있던 엔티티 모두 공격
        BoundingBox area = BoundingBox.of(a, b).expand(HIT_RADIUS.d() + 1.0);
        for (var entity : world.getNearbyEntities(area)) {
            if (!(entity instanceof LivingEntity target) || !AbilityUtil.canHit(player, entity)) continue;
            if (AbilityUtil.distanceToSegment(a, b, target) > HIT_RADIUS.d()) continue;
            AbilityUtil.abilityDamage(target, damage, player);
            if (on(player, STICKY) && !AbilityUtil.isCcImmune(target)) target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, STICKY_SLOW.i(), 1));
            world.spawnParticle(Particle.CRIT, target.getLocation().add(0, 1, 0), 10, 0.3, 0.4, 0.3, 0.1);
        }
        world.playSound(b.toLocation(world), Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.7f, 1.6f);

        if (a.distanceSquared(b) < 0.01) return;

        Rope rope = new Rope();
        rope.world = world;
        rope.a = a;
        rope.b = b;
        rope.cells = ropeCells(world, a, b);
        ropes.computeIfAbsent(player.getUniqueId(), id -> new ArrayList<>()).add(rope);

        grantFlight(player);
        sendCells(player, rope, true);
        startRopeTask(player.getUniqueId(), rope);
    }

    /** progress 0(시작) ~ 1(끝) 에 맞는 줄 색 — 색과 색 사이는 부드럽게 섞음 */
    private static Color ropeColor(double progress) {
        double pos = Math.max(0, Math.min(1, progress)) * (ROPE_COLORS.length - 1);
        int i = Math.min((int) pos, ROPE_COLORS.length - 2);
        double t = pos - i;
        Color from = ROPE_COLORS[i], to = ROPE_COLORS[i + 1];
        return Color.fromRGB(
                (int) Math.round(from.getRed() + (to.getRed() - from.getRed()) * t),
                (int) Math.round(from.getGreen() + (to.getGreen() - from.getGreen()) * t),
                (int) Math.round(from.getBlue() + (to.getBlue() - from.getBlue()) * t));
    }

    /** 줄을 따라 밟을 발판 칸 (서버에서 공기인 칸만 — 진짜 블록은 건드리지 않음) */
    private List<Location> ropeCells(World world, Vector a, Vector b) {
        Set<Location> cells = new LinkedHashSet<>();
        Vector step = b.clone().subtract(a);
        double length = step.length();
        step.normalize().multiply(0.25);
        Vector p = a.clone();
        for (double d = 0; d <= length; d += 0.25) {
            Block block = world.getBlockAt(p.toLocation(world).subtract(0, 0.5, 0)); // 줄 바로 아래 칸 = 발판
            if (block.getType().isAir()) cells.add(block.getLocation());
            p.add(step);
        }
        return new ArrayList<>(cells);
    }

    /** 발판을 나에게만 보내기 (show=false 면 원래 블록으로 되돌리기) */
    private void sendCells(Player player, Rope rope, boolean show) {
        for (Location cell : rope.cells) {
            player.sendBlockChange(cell, show ? ROPE_BLOCK : cell.getBlock().getBlockData());
        }
    }

    /** 빨랫줄 : 가까운 다른 사람에게도 발판을 보내고, 줄 바로 옆이면 비행 허용 (튕김 방지) */
    private void tickGuests(Player owner, Rope rope, boolean resend) {
        for (Player o : rope.world.getPlayers()) {
            if (o == owner) continue;
            Vector pos = o.getLocation().toVector();
            boolean see = pos.distance(pointAt(rope, along(rope, pos))) < GUEST_VIEW;
            UUID id = o.getUniqueId();
            if (see && (rope.guests.add(id) || resend)) sendCells(o, rope, true);
            else if (!see && rope.guests.remove(id)) sendCells(o, rope, false);
            if (see && ropeUnder(o, owner.getUniqueId(), GUEST_NEAR) != null) {
                if (!o.getAllowFlight()) {
                    o.setAllowFlight(true);
                    guestFlight.add(id);
                }
            } else if (guestFlight.contains(id) && !nearAnyRope(o)) endGuest(o);
        }
    }

    private boolean nearAnyRope(Player p) {
        for (UUID owner : ropes.keySet()) if (ropeUnder(p, owner, GUEST_NEAR) != null) return true;
        return false;
    }

    private void endGuest(Player o) {
        if (!guestFlight.remove(o.getUniqueId()) || flightGranted.contains(o.getUniqueId())) return;
        if (o.getGameMode() == org.bukkit.GameMode.CREATIVE || o.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        o.setFlying(false);
        o.setAllowFlight(false);
    }

    /** 나가면 비행 허용이 저장되지 않게 되돌림 */
    @EventHandler
    public void onGuestQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        endGuest(event.getPlayer());
    }

    private void startRopeTask(UUID owner, Rope rope) {
        Vector step = rope.b.clone().subtract(rope.a);
        int points = (int) (step.length() / 0.4);
        step.normalize().multiply(0.4);

        rope.task = new BukkitRunnable() {
            private int ticks = 0;

            @Override
            public void run() {
                Player player = plugin.getServer().getPlayer(owner);
                if (ticks >= ROPE_TICKS.i() || player == null) {
                    removeRope(owner, rope, true);
                    return;
                }

                // 줄 (모두에게 보임) — 지난 시간에 따라 초록 → 노랑 → 주황 → 빨강
                Particle.DustOptions color = new Particle.DustOptions(ropeColor((double) ticks / ROPE_TICKS.i()), 1.0f);
                Vector p = rope.a.clone();
                for (int i = 0; i <= points; i++) {
                    rope.world.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, color);
                    p.add(step);
                }
                // 발판이 화면에서 지워지지 않게 주기적으로 다시 보냄
                if (ticks % RESEND_TICKS == 0 && player.getWorld().equals(rope.world)) sendCells(player, rope, true);
                if (on(player, CLOTHES)) tickGuests(player, rope, ticks % RESEND_TICKS == 0);

                ticks += 4;
            }
        };
        rope.task.runTaskTimer(plugin, 4L, 4L);
    }

    private void removeRope(UUID owner, Rope rope, boolean restoreBlocks) {
        if (rope.task != null && !rope.task.isCancelled()) rope.task.cancel();
        Player player = plugin.getServer().getPlayer(owner);
        if (player != null && restoreBlocks && player.getWorld().equals(rope.world)) sendCells(player, rope, false);

        List<Rope> list = ropes.get(owner);
        if (list != null) {
            list.remove(rope);
            if (list.isEmpty()) {
                ropes.remove(owner);
                if (player != null) revokeFlight(player);
            }
        }
        for (UUID id : rope.guests) {
            Player o = plugin.getServer().getPlayer(id);
            if (o == null) continue;
            if (o.getWorld().equals(rope.world)) sendCells(o, rope, false);
            if (guestFlight.contains(id) && !nearAnyRope(o)) endGuest(o);
        }
    }

    // =========================================================================
    // 비행 판정 대비 (줄 위에 서 있어도 튕기지 않게)
    // =========================================================================

    private void grantFlight(Player player) {
        if (!player.getAllowFlight()) {
            player.setAllowFlight(true);
            flightGranted.add(player.getUniqueId());
        }
    }

    private void revokeFlight(Player player) {
        if (flightGranted.remove(player.getUniqueId())) {
            player.setFlying(false);
            player.setAllowFlight(false);
        }
    }

    /** 비행 허용은 켜 두되, 실제로 날려고 하면(스페이스 두 번) 막음 */
    @EventHandler
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        if (event.isFlying() && (flightGranted.contains(event.getPlayer().getUniqueId()) || guestFlight.contains(event.getPlayer().getUniqueId()))) {
            event.setCancelled(true);
        }
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double marker = manager.get(player, Cool.AC);
        if (marker > 0) return Component.text("줄 연결 가능 : " + Cool.format(marker) + "s", NamedTextColor.GOLD);
        double ab = manager.get(player, Cool.AB);
        if (ab > 0) return Component.text("줄연결 쿨타임 : " + Cool.format(ab) + "s", NamedTextColor.GRAY);
        return null;
    }

    /** 퇴장·능력 변경 시: 표식·줄 제거, 비행 허용 원래대로 */
    @Override
    public void clear(UUID uuid) {
        markers.remove(uuid);
        List<Rope> list = ropes.get(uuid);
        if (list != null) {
            for (Rope rope : new ArrayList<>(list)) removeRope(uuid, rope, true);
        }
        Player player = plugin.getServer().getPlayer(uuid);
        if (player != null) {
            revokeFlight(player);
            PlayerSpeed.clear(player, SPEED_SOURCE);
        }
        flightGranted.remove(uuid);
        sliding.remove(uuid);
    }
}
