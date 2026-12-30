package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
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
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 22번 - 고유능력 : 영적세계 점멸   [공격: 우클릭 + F 로 차징 시작]
 *   차징하는 동안 0.1초마다 거리가 0.6m 씩 늘어남 (최대 40m, 고정치). 액션바에 표시.
 *   (2026-11-28 : 차징 20% 빠르게 0.5 → 0.6m. 도착 지점은 파티클 대신 세로로 세운 브리즈 막대 (나만 보임) 로 표시)
 *   우클릭 또는 F 를 한 번 더 누르면 바라보는 방향으로 그 거리만큼 점멸.
 *   - 도착 지점에 몸이 들어가면 그곳으로
 *   - 도착 지점이 지형 안이면 앞으로 계속 나아가며 몸이 들어가는 곳을 찾고 (최대 16m 더),
 *     못 찾으면 나에게서 쏜 선과 되돌아오는 선이 만나는 곳(돌아오며 처음으로 몸이 들어가는 곳)으로
 *   - 이동하는 동안 잠깐 관전 모드로 그 방향으로 날아가고, 도착하면 원래 모드로 돌아옴
 *   - 최대 차징(40m)을 2초 동안 유지하면 취소
 *   - 쿨타임 cool_ab 8초
 *
 * 패시브 1 : 달려도 빨라지지 않음 (비행 중에도). 기본 이동속도 초당 3m 감소 (화면 확대 없음)
 * 패시브 2 : 항상 날아다님. 지면에서 3m 를 넘으면 비행 권한을 잠깐 회수했다가, 내려오면 다시 비행
 *            (물·용암·가루눈도 지면으로 침)
 */
public class Ability22_SpiritBlink implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(22, "right F", "cooldown", 8.0, "쿨타임 (cool_ab)");
    private static final Patch.Val CHARGE_PER_TENTH = Patch.of(22, "right F", "charge_per_tenth", 0.6, "0.1초당 +0.6m (20% 빠르게)");
    private static final Patch.Val MAX_CHARGE = Patch.of(22, "right F", "max_charge", 40.0, "최대 40m (고정)");
    private static final Patch.Val MAX_HOLD_MS = Patch.ofInt(22, "right F", "max_hold_ms", 2000, "최대 차징을 2초 유지하면 취소");
    private static final Patch.Val FORWARD_SEARCH = Patch.of(22, "right F", "forward_search", 16.0, "지형 안이면 앞으로 더 찾아보는 거리");
    private static final Patch.Val EMPOWER_MS = Patch.ofInt(22, "right F", "empower_ms", 3000, "점멸 뒤 3초 동안 다음 피해 1번 +100% (2026-12-04 메모)");
    private static final Patch.Val EMPOWER_MULT = Patch.of(22, "right F", "empower_mult", 2.0, "EMPOWER_MULT");
    private static final Patch.Val WALK_SPEED = Patch.of(22, "passive", "walk_speed", 0.061, "걷기 속도 (기본 0.2 = 초당 약 4.3m → 약 1.3m, 즉 -3m/s)");
    private static final Patch.Val FLY_SPEED = Patch.of(22, "passive", "fly_speed", 0.0725, "비행 속도 (기본 0.1 = 초당 약 10.9m → 약 7.9m, 즉 -3m/s)");
    private static final Patch.Val MAX_HOVER = Patch.of(22, "passive", "max_hover", 3.0, "지면으로부터 최대 높이");
    // ===== 여기까지 =====
    private static final float MARKER_SCALE = 1.4f;         // 도착 표시 막대 크기 (세우면 약 2블록 높이) — 임의로 정한 값
    private static final double TRAVEL_SPEED = 2.5;         // 관전 모드 이동 속도 (블록/틱)
    private static final float DEFAULT_WALK = 0.2f;         // 능력을 잃으면 되돌릴 기본값
    private static final float DEFAULT_FLY = 0.1f;
    private final Map<UUID, Long> empowered = new HashMap<>();
    /** 점멸 뒤 3초 (피해 숫자 모양만, DamageLook — ×2 를 쓴 뒤에도 남음) */
    private final Map<UUID, Long> lookUntil = new HashMap<>();

    private static final class Charge {
        double distance = 0;
        long maxSince = 0;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey speedKey;
    private final Map<UUID, Charge> charges = new HashMap<>();
    /** 도착 지점 표시 막대 (나만 보임) */
    private final Map<UUID, ItemDisplay> markers = new HashMap<>();
    /** 관전 모드로 이동 중인 플레이어 → 원래 게임 모드 */
    private final Map<UUID, GameMode> travelling = new HashMap<>();
    /** 이 능력이 비행을 허락해 준 플레이어 */
    private final Set<UUID> flightGranted = new HashSet<>();
    /** 3m 를 넘어서 비행 권한을 잠깐 회수한 플레이어 */
    private final Set<UUID> tooHigh = new HashSet<>();
    /** 걷기·비행 속도를 바꿔 둔 플레이어 (능력을 잃으면 기본값으로 되돌림) */
    private final Set<UUID> slowed = new HashSet<>();

    public Ability22_SpiritBlink(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.speedKey = new NamespacedKey(plugin, "ability22_slow");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        DamageLook.window(p -> lookUntil.getOrDefault(p.getUniqueId(), 0L) >= System.currentTimeMillis());
    }

    @Override
    public int id() {
        return 22;
    }

    @Override
    public String name() {
        return "영적세계 점멸";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        if (travelling.containsKey(uuid)) return true;
        Charge charge = charges.get(uuid);
        if (charge != null) {           // 차징 중 F → 점멸
            release(player, charge, manager);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player)) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        charges.put(uuid, new Charge());
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_AMBIENT, 1.0f, 1.6f);
        manager.showActionBar(player);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Charge charge = charges.get(player.getUniqueId());
        if (charge == null || charge.distance <= 0 || !manager.isFreshRightClick(player)) return charge != null;
        release(player, charge, manager);
        return true;
    }

    // =========================================================================
    // 매 0.1초: 차징 + 패시브
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        passives(player);

        Charge charge = charges.get(uuid);
        if (charge == null) {
            removeMarker(uuid);
            return;
        }
        long now = System.currentTimeMillis();
        if (charge.distance < MAX_CHARGE.d()) {
            charge.distance = Math.min(MAX_CHARGE.d(), charge.distance + CHARGE_PER_TENTH.d());
            if (charge.distance >= MAX_CHARGE.d()) charge.maxSince = now;
        } else if (now - charge.maxSince >= MAX_HOLD_MS.l()) {
            charges.remove(uuid);
            removeMarker(uuid);
            manager.flash(player, Component.text("점멸 취소", NamedTextColor.GRAY), 1.0);
            player.playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.6f);
            return;
        }
        // 실제 도착 지점에 세운 막대 (나만 보임)
        Location dest = findDestination(player, charge.distance);
        if (dest == null) removeMarker(uuid);
        else showMarker(player, dest.clone().add(0, player.getHeight() / 2, 0));
        manager.showActionBar(player);
    }

    private void passives(Player player) {
        UUID uuid = player.getUniqueId();
        if (travelling.containsKey(uuid)) return;

        // 예전 버전의 이동속도 속성 감소(화면이 확대되던 원인)가 남아 있으면 제거
        AttributeInstance attr = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attr != null) removeSpeed(attr);

        // 패시브 1: 기본 이동속도 감소 + 달리기 무효
        //  - 속성 대신 걷기/비행 속도 자체를 낮춰서 화면 확대(구속 걸린 것 같은 효과)가 생기지 않음
        //  - 달리기를 눌러도 빨라지지 않도록 달리는 동안은 그만큼 속도를 나눠 줌 (비행 중 달리기 = 2배, 걷기 = 1.3배)
        slowed.add(uuid);
        boolean sprinting = player.isSprinting();
        float walk = sprinting ? (float) ((float) WALK_SPEED.d() / 1.3) : (float) WALK_SPEED.d();
        float fly = sprinting ? (float) FLY_SPEED.d() / 2f : (float) FLY_SPEED.d();
        if (Math.abs(player.getWalkSpeed() - walk) > 1e-4) player.setWalkSpeed(walk);
        if (Math.abs(player.getFlySpeed() - fly) > 1e-4) player.setFlySpeed(fly);

        // 패시브 2: 항상 비행, 단 지면에서 3m 를 넘으면 비행 권한을 잠깐 회수 → 내려오면 다시 비행
        if (player.getGameMode() == GameMode.SPECTATOR) return;
        double height = heightAboveGround(player);
        if (height > MAX_HOVER.d()) {
            if (player.getAllowFlight() && !tooHigh.contains(uuid)) {
                tooHigh.add(uuid);
                player.setFlying(false);
                player.setAllowFlight(false);
            }
            return;
        }
        if (tooHigh.remove(uuid) || !player.getAllowFlight()) {
            player.setAllowFlight(true);
            flightGranted.add(uuid);
            player.setFallDistance(0);
        }
        if (!player.isFlying()) player.setFlying(true);
    }


    /** 발밑에서 지면(단단한 블록·물·용암·가루눈)까지의 높이 */
    private static double heightAboveGround(Player player) {
        Location feet = player.getLocation();
        World world = feet.getWorld();
        int x = feet.getBlockX(), z = feet.getBlockZ();
        for (int y = feet.getBlockY(); y >= Math.max(world.getMinHeight(), feet.getBlockY() - 40); y--) {
            Block b = world.getBlockAt(x, y, z);
            Material m = b.getType();
            if (b.isLiquid() || m == Material.POWDER_SNOW) return feet.getY() - (y + 1);
            if (!b.isPassable()) return feet.getY() - b.getBoundingBox().getMaxY();
        }
        return 99;
    }

    private void removeSpeed(AttributeInstance speed) {
        for (AttributeModifier mod : new ArrayList<>(speed.getModifiers())) {
            if (mod.getKey().equals(speedKey)) speed.removeModifier(mod);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        if (!event.isFlying() && owns(event.getPlayer())) event.setCancelled(true);
    }

    // =========================================================================
    // 점멸
    // =========================================================================

    /** 도착 지점 막대 : 브리즈 막대를 45° 돌려 세로로 세움, 플레이어 쪽을 보게 (수직 빌보드) */
    private void showMarker(Player player, Location at) {
        UUID uuid = player.getUniqueId();
        ItemDisplay d = markers.get(uuid);
        if (d != null && d.isValid() && d.getWorld().equals(at.getWorld())) {
            d.teleport(at);
            return;
        }
        removeMarker(uuid);
        d = at.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setItemStack(new ItemStack(Material.BREEZE_ROD));
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            e.setBillboard(Display.Billboard.VERTICAL);
            e.setTransformation(new Transformation(new Vector3f(),
                    new Quaternionf().rotateZ((float) Math.toRadians(45)),
                    new Vector3f(MARKER_SCALE, MARKER_SCALE, MARKER_SCALE), new Quaternionf()));
            e.setBrightness(new Display.Brightness(15, 15));
            e.setTeleportDuration(2);
            e.setPersistent(false);
            e.setVisibleByDefault(false);
        });
        player.showEntity(plugin, d);
        markers.put(uuid, d);
    }

    private void removeMarker(UUID uuid) {
        ItemDisplay d = markers.remove(uuid);
        if (d != null) d.remove();
    }

    private void release(Player player, Charge charge, AbilityManager manager) {
        charges.remove(player.getUniqueId());
        removeMarker(player.getUniqueId());
        if (charge.distance <= 0) return;
        Location dest = findDestination(player, charge.distance);
        if (dest == null) {
            manager.flashError(player, "이동할 수 있는 곳이 없습니다");
            return;
        }
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        travel(player, dest);
    }

    private Location findDestination(Player player, double distance) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        World world = player.getWorld();
        BoundingBox body = player.getBoundingBox();
        Vector feet = player.getLocation().toVector();
        Vector eyeOffset = new Vector(0, player.getEyeHeight(), 0);

        // 몸(발 위치 기준)이 eye + dir*d 에 머리가 오도록 들어가는지
        java.util.function.DoubleFunction<Vector> feetAt = d -> eye.toVector().add(dir.clone().multiply(d)).subtract(eyeOffset);
        java.util.function.Predicate<Vector> fits = f -> AbilityUtil.canFit(world, body, f.clone().subtract(feet));

        Vector target = feetAt.apply(distance);
        if (fits.test(target)) return toLoc(world, target, eye);

        // 지형 안: 앞으로 계속 나아가며 찾기
        for (double d = distance; d <= distance + FORWARD_SEARCH.d(); d += 0.25) {
            Vector f = feetAt.apply(d);
            if (fits.test(f)) return toLoc(world, f, eye);
        }
        // 못 찾으면 되돌아오며 처음으로 들어가는 곳 (나에게서 쏜 선과 만나는 곳)
        for (double d = distance; d > 0.5; d -= 0.25) {
            Vector f = feetAt.apply(d);
            if (fits.test(f)) return toLoc(world, f, eye);
        }
        return null;
    }

    private static Location toLoc(World world, Vector feet, Location look) {
        Location l = feet.toLocation(world);
        l.setYaw(look.getYaw());
        l.setPitch(look.getPitch());
        return l;
    }

    /** 잠시 관전 모드로 바꿔서 그 지점까지 날아간 뒤 원래 모드로 */
    private void travel(Player player, Location dest) {
        UUID uuid = player.getUniqueId();
        travelling.put(uuid, player.getGameMode());
        player.setGameMode(GameMode.SPECTATOR);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ALLAY_ITEM_THROWN, 1.0f, 0.6f);

        new BukkitRunnable() {
            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null) {
                    cancel();
                    return;
                }
                Location now = p.getLocation();
                Vector to = dest.toVector().subtract(now.toVector());
                if (!now.getWorld().equals(dest.getWorld()) || to.length() <= TRAVEL_SPEED) {
                    arrive(p, dest);
                    cancel();
                    return;
                }
                Location next = now.clone().add(to.normalize().multiply(TRAVEL_SPEED));
                next.setYaw(now.getYaw());
                next.setPitch(now.getPitch());
                p.teleport(next);
                p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, next.clone().add(0, 1, 0), 8, 0.2, 0.4, 0.2, 0.02);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void arrive(Player p, Location dest) {
        GameMode original = travelling.remove(p.getUniqueId());
        Location at = dest.clone();
        at.setYaw(p.getLocation().getYaw());
        at.setPitch(p.getLocation().getPitch());
        p.teleport(at);
        p.setGameMode(original != null ? original : GameMode.SURVIVAL);
        p.setFallDistance(0);
        p.getWorld().playSound(at, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 0.7f);
        empowered.put(p.getUniqueId(), System.currentTimeMillis() + EMPOWER_MS.l());
        lookUntil.put(p.getUniqueId(), System.currentTimeMillis() + EMPOWER_MS.l());
        p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, at.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.05);
    }

    /** 점멸 뒤 3초 안에 처음 주는 피해 1번 ×2 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEmpoweredHit(org.bukkit.event.entity.EntityDamageByEntityEvent event) {
        org.bukkit.entity.Entity d = event.getDamager();
        if (d instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof org.bukkit.entity.Entity sh) d = sh;
        if (!(d instanceof Player p) || event.getEntity() == p) return;
        Long until = empowered.get(p.getUniqueId());
        if (until == null) return;
        empowered.remove(p.getUniqueId());
        if (until < System.currentTimeMillis() || !owns(p)) return;
        event.setDamage(event.getDamage() * EMPOWER_MULT.d());
        p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, event.getEntity().getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.05);
    }

    /** 이동 중 다른 플러그인 등이 모드를 바꾸려 하면 막음 (도착할 때 원래 모드로 돌아감) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onModeChange(PlayerGameModeChangeEvent event) {
        if (travelling.containsKey(event.getPlayer().getUniqueId()) && event.getNewGameMode() != GameMode.SPECTATOR
                && event.getCause() != PlayerGameModeChangeEvent.Cause.PLUGIN) {
            event.setCancelled(true);
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Charge charge = charges.get(player.getUniqueId());
        Long emp = empowered.get(player.getUniqueId());
        if (charge == null && emp != null && emp > System.currentTimeMillis()) {
            double left = (emp - System.currentTimeMillis()) / 1000.0;
            return Component.text("다음 공격 +100% " + Cool.format(left) + "s", NamedTextColor.LIGHT_PURPLE);
        }
        if (charge != null) {
            String extra = charge.distance >= MAX_CHARGE.d() ? "  (최대! 유지하면 취소)" : "";
            return Component.text("점멸 거리 " + String.format("%.1f", charge.distance) + "m" + extra, NamedTextColor.LIGHT_PURPLE);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("영적세계 점멸 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        charges.remove(uuid);
        empowered.remove(uuid);
        lookUntil.remove(uuid);
        removeMarker(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        GameMode original = travelling.remove(uuid);
        if (p == null) {
            flightGranted.remove(uuid);
            slowed.remove(uuid);
            tooHigh.remove(uuid);
            return;
        }
        if (original != null) p.setGameMode(original);
        tooHigh.remove(uuid);
        if (slowed.remove(uuid)) {
            p.setWalkSpeed(DEFAULT_WALK);
            p.setFlySpeed(DEFAULT_FLY);
        }
        AttributeInstance speed = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (speed != null) removeSpeed(speed);
        if (flightGranted.remove(uuid)) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
    }
}
