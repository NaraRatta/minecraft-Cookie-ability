package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.entity.TeleportFlag;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.HealBan;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 5번 - 고유능력 : 점멸
 *
 * [F] 누르고 있는 이동 키 방향으로 7m 순간이동. 이전의 운동량(속도)을 그대로 유지.
 *   - W 를 누르고 있거나 아무 키도 안 누른 경우 : 바라보는 방향 (위·아래 포함)
 *   - A / S / D (W 없이)                      : 그 방향으로 수평 이동 (S = 뒤, A = 왼쪽, D = 오른쪽, 조합 가능)
 *   - 단단한 지형은 넘지 못하고 그 앞에서 멈춤. 풀·꽃·물처럼 통과 가능한 블록은 지나갈 수 있음.
 *
 *   - 점멸 뒤 2초 동안 받은 피해를 모아 두었다가, 2초가 끝나면 그만큼 다시 회복 (치유 금지면 X) — 2026-12-07 사용자
 *
 * 쿨타임: cool_ab
 */
public class Ability05_Blink implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(5, "F", "cooldown", 11.0, "쿨타임 (cool_ab)");
    private static final Patch.Val DISTANCE = Patch.of(5, "F", "distance", 7.0, "점멸 거리 (m)");
    private static final Patch.Val REWIND_MS = Patch.ofInt(5, "F", "rewind_ms", 2000, "점멸 뒤 받은 피해를 모으는 시간 (사용자)");
    private static final Patch.Val FAR_ADD = Patch.of(5, "addon", "far_add", 10.0, "주체할 수 없음 : 늘어나는 거리 (m)");
    private static final Patch.Val FAR_DEBUFF = Patch.of(5, "addon", "far_debuff", 1.25, "주체할 수 없음 : 실명 · 구속 II (초)");
    private static final Patch.Val PASS_COOL = Patch.of(5, "addon", "pass_cooldown", 3.0, "나만의 길 : 뚫고 갔을 때 늘어나는 쿨타임 (초)");
    private static final Patch.Val SHORT_CUT = Patch.of(5, "addon", "short_cut", 2.0, "짧은 스텝 : 줄어드는 거리 (m)");
    private static final Patch.Val STRIKE_RANGE = Patch.of(5, "addon", "strike_range", 1.5, "기습공격 : 도착한 곳의 범위 (m)");
    private static final Patch.Val STRIKE_RATIO = Patch.of(5, "addon", "strike_ratio", 0.5, "기습공격 : 피해 = 공격력 × 50% (임의)");
    private static final Patch.Val STRIKE_TOKENS = Patch.ofInt(5, "addon", "strike_tokens", 3, "기습공격 : 토큰");
    private static final Patch.Val STRIKE_REFILL = Patch.of(5, "addon", "strike_refill", 30.0, "기습공격 : 마지막 점멸 뒤 토큰이 가득 차기까지 (초)");
    private static final Patch.Val SAFE_CUT = Patch.of(5, "addon", "safe_cut", 1.0, "보정수치 : 줄어드는 거리 (m)");
    private static final Patch.Val TWICE_DELAY = Patch.of(5, "addon", "twice_delay", 0.75, "한번의 기회 : 두 번째 점멸까지 (초)");
    // ===== 여기까지 =====
    private static final int SAFE_DOWN = 10;        // 보정수치 : 발밑으로 확인하는 칸
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int FAR = 0, PASS = 1, SHORT = 2, STRIKE = 3, SAFE = 4, TWICE = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("주체할 수 없음", Material.CHORUS_FRUIT, "점멸 거리가 10m 늘어난다.", "쓰고 나면 1.25초 동안 실명과 구속 II 에 걸린다."),
            AddOn.of("나만의 길", Material.GLASS_PANE, "유리 · 판유리 · 철창 · 울타리 · 돌 담장을", "뚫고 점멸할 수 있다.", "뚫고 가면 쿨타임 3초 증가"),
            AddOn.of("짧은 스텝", Material.RABBIT_FOOT, "점멸 거리가 2m 줄어든다."),
            AddOn.of("기습공격", Material.GOLDEN_SWORD, "도착한 곳 1.5m 안의 적에게 피해를 주고", "점멸 쿨타임을 즉시 초기화한다.", "토큰 3개, 마지막 점멸 뒤 30초가 지나면 가득 참"),
            AddOn.of("보정수치", Material.COMPASS, "점멸 거리가 1m 줄어든다.", "용암이나 피해를 주는 블록 위로는", "점멸하지 않는다."),
            AddOn.of("한번의 기회", Material.CLOCK, "점멸하고 0.75초 뒤 한 번 더 점멸한다."));
    private static final double STEP = 0.25;        // 경로 검사 간격 (m) — 작을수록 얇은 벽도 정확히 막음

    private static final class Guard {
        long until;
        double taken;
    }

    /** 기습공격 토큰 */
    private static final class Strike {
        int tokens = STRIKE_TOKENS.i();
        long last;                  // 마지막 점멸 시각
    }

    private final Map<UUID, Strike> strikes = new HashMap<>();
    /** 한번의 기회 : 두 번째 점멸을 기다리는 중 */
    private final Map<UUID, Integer> echoes = new HashMap<>();
    private int nextEcho;
    private final MinecraftCookieAbility plugin;
    private final java.util.Map<java.util.UUID, Guard> guards = new java.util.HashMap<>();

    public Ability05_Blink(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 5;
    }

    @Override
    public String name() {
        return "점멸";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return plugin.getAbilityManager().getAbility(p) == this && AddOns.on(p, 5, addOn);
    }

    private static double distance(Player p) {
        double d = DISTANCE.d();
        if (AddOns.on(p, 5, FAR)) d += FAR_ADD.d();
        if (AddOns.on(p, 5, SHORT)) d -= SHORT_CUT.d();
        if (AddOns.on(p, 5, SAFE)) d -= SAFE_CUT.d();
        return Math.max(STEP, d);
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!manager.isReady(player, Cool.AB)) return true; // 쿨타임 중: 손 바꾸기만 막음
        if (!blink(player, manager, false)) {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.6f); // 바로 앞이 막혀 있음 → 쿨타임 소모 안 함
            return true;
        }
        if (on(player, TWICE)) {
            UUID id = player.getUniqueId();
            int token = ++nextEcho;
            echoes.put(id, token);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!echoes.remove(id, token)) return;
                Player p = Bukkit.getPlayer(id);
                if (p != null && !p.isDead() && on(p, TWICE) && !AbilityUtil.isSilenced(p)) blink(p, manager, true);
            }, Math.round(TWICE_DELAY.d() * 20));
        }
        return true;
    }

    /** 점멸 한 번. echo = 한번의 기회로 저절로 나간 두 번째 (쿨타임을 새로 돌리지 않음). @return 갈 곳이 없으면 false */
    private boolean blink(Player player, AbilityManager manager, boolean echo) {
        Vector direction = blinkDirection(player);
        Location from = player.getLocation();
        Path path = findDestination(player, from, direction);
        Location to = path.to;
        if (to.distanceSquared(from) < 0.01) return false;

        World world = from.getWorld();
        world.spawnParticle(Particle.PORTAL, from.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.1);

        // 위치만 옮기고 속도(운동량)는 그대로 유지 (시점은 findDestination 에서 현재 값으로 맞춤)
        player.teleport(to,
                TeleportFlag.Relative.VELOCITY_X,
                TeleportFlag.Relative.VELOCITY_Y,
                TeleportFlag.Relative.VELOCITY_Z,
                TeleportFlag.Relative.VELOCITY_ROTATION);

        world.spawnParticle(Particle.PORTAL, to.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.1);
        world.playSound(to, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.3f);

        if (!echo) manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        if (path.passed) manager.set(player, Cool.AB, manager.get(player, Cool.AB) + PASS_COOL.d());
        startGuard(player);

        if (on(player, FAR)) {
            int t = (int) Math.round(FAR_DEBUFF.d() * 20);
            player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, t, 0));
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, t, 1));
        }
        if (on(player, STRIKE)) strike(player, manager, to);
        return true;
    }

    // =========================================================================
    // 애드온
    // =========================================================================

    /** 기습공격 : 도착한 곳 1.5m 안의 모두에게 피해, 토큰이 있으면 쿨타임 초기화 */
    private void strike(Player player, AbilityManager manager, Location at) {
        long now = System.currentTimeMillis();
        Strike s = refill(player.getUniqueId());
        s.last = now;
        double r = STRIKE_RANGE.d();
        Vector feet = at.toVector(), head = feet.clone().add(new Vector(0, player.getHeight(), 0));
        boolean any = false;
        for (LivingEntity e : at.getWorld().getNearbyLivingEntities(at, r + 3)) {
            if (!AbilityUtil.canHit(player, e) || AbilityUtil.distanceToSegment(feet, head, e) > r) continue;
            any = true;
            AbilityUtil.abilityDamage(e, StatBridge.getAttackDamage(player) * STRIKE_RATIO.d(), player);
            e.getWorld().spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() / 2, 0), 12, 0.3, 0.4, 0.3, 0.1);
        }
        if (!any) return;
        at.getWorld().playSound(at, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 1.2f);
        if (s.tokens <= 0) return;
        s.tokens--;
        manager.set(player, Cool.AB, 0);
        player.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.6f);
    }

    /** 마지막 점멸 뒤 30초가 지났으면 토큰을 가득 */
    private Strike refill(UUID id) {
        Strike s = strikes.computeIfAbsent(id, k -> new Strike());
        if (System.currentTimeMillis() - s.last >= STRIKE_REFILL.d() * 1000) s.tokens = STRIKE_TOKENS.i();
        return s;
    }

    /** 나만의 길로 뚫을 수 있는 블록 : 유리 · 판유리 · 철창 · 울타리 · 돌 담장 */
    private static boolean passable(Material m) {
        String n = m.name();
        return n.endsWith("GLASS") || n.endsWith("GLASS_PANE") || n.endsWith("_BARS") || Tag.FENCES.isTagged(m) || Tag.WALLS.isTagged(m);
    }

    /** 몸이 겹치는 블록이 모두 뚫을 수 있는 것인지 */
    private static boolean onlyPassable(World w, BoundingBox body, Vector offset) {
        BoundingBox b = body.clone().shift(offset).expand(-0.01);
        boolean any = false;
        for (int x = floor(b.getMinX()); x <= floor(b.getMaxX()); x++) {
            for (int z = floor(b.getMinZ()); z <= floor(b.getMaxZ()); z++) {
                for (int y = floor(b.getMinY()) - 1; y <= floor(b.getMaxY()); y++) {          // 울타리는 1.5칸 높이라 아래 칸도
                    Block k = w.getBlockAt(x, y, z);
                    if (k.isPassable()) continue;
                    for (BoundingBox part : k.getCollisionShape().getBoundingBoxes()) {
                        if (!part.clone().shift(x, y, z).overlaps(b)) continue;
                        if (!passable(k.getType())) return false;
                        any = true;
                    }
                }
            }
        }
        return any;
    }

    /** 보정수치 : 몸이 닿거나 발밑으로 떨어질 자리 (10칸 안의 첫 바닥) 가 용암 · 피해를 주는 블록 */
    private static boolean dangerous(World w, BoundingBox body, Vector offset) {
        BoundingBox b = body.clone().shift(offset).expand(-0.01);
        for (int x = floor(b.getMinX()); x <= floor(b.getMaxX()); x++) {
            for (int z = floor(b.getMinZ()); z <= floor(b.getMaxZ()); z++) {
                int foot = floor(b.getMinY());
                for (int y = floor(b.getMaxY()); y >= foot; y--) if (harmful(w.getBlockAt(x, y, z))) return true;
                for (int y = foot; y >= foot - SAFE_DOWN; y--) {
                    Block k = w.getBlockAt(x, y, z);
                    if (harmful(k)) return true;
                    if (!k.isPassable() || k.isLiquid()) break;
                }
            }
        }
        return false;
    }

    private static boolean harmful(Block k) {
        return switch (k.getType()) {
            case LAVA, FIRE, SOUL_FIRE, MAGMA_BLOCK, CACTUS, SWEET_BERRY_BUSH, WITHER_ROSE, POWDER_SNOW, POINTED_DRIPSTONE, LAVA_CAULDRON -> true;
            case CAMPFIRE, SOUL_CAMPFIRE -> k.getBlockData() instanceof org.bukkit.block.data.Lightable l && l.isLit();
            default -> false;
        };
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }

    @Override
    public boolean inUse(Player player) {
        return echoes.containsKey(player.getUniqueId());
    }

    /** 점멸 뒤 2초 : 받은 피해를 모았다가 끝나면 회복 */
    private void startGuard(Player player) {
        Guard g = new Guard();
        g.until = System.currentTimeMillis() + REWIND_MS.l();
        java.util.UUID id = player.getUniqueId();
        Guard old = guards.put(id, g);
        if (old != null) g.taken = old.taken;                    // 2초 안에 또 점멸 (기습공격 · 한번의 기회) : 모은 피해를 이어 감
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (guards.get(id) != g) return;
            guards.remove(id);
            Player p = Bukkit.getPlayer(id);
            if (p == null || p.isDead() || g.taken <= 0 || HealBan.isBanned(p)) return;
            double max = p.getAttribute(Attribute.MAX_HEALTH).getValue();
            p.setHealth(Math.min(max, p.getHealth() + g.taken));
            p.getWorld().spawnParticle(Particle.REVERSE_PORTAL, p.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.05);
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.6f, 1.6f);
        }, REWIND_MS.l() / 50);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Guard g = guards.get(event.getEntity().getUniqueId());
        if (g == null || System.currentTimeMillis() > g.until) return;
        g.taken += event.getFinalDamage();
    }

    @Override
    public void clear(java.util.UUID uuid) {
        onQuit(uuid);
        strikes.remove(uuid);
    }

    /** 나갈 때 : 기습공격 토큰은 그대로 */
    @Override
    public void onQuit(UUID uuid) {
        guards.remove(uuid);
        echoes.remove(uuid);
    }

    @Override
    public void onRejoin(Player player, long offlineMs) {
        Strike s = strikes.get(player.getUniqueId());
        if (s != null && s.last > 0) s.last += offlineMs;
    }

    /** 누르고 있는 키에 따른 점멸 방향 (길이 1) */
    private Vector blinkDirection(Player player) {
        Input input = player.getCurrentInput();
        boolean sideOrBack = input.isLeft() || input.isRight() || input.isBackward();

        if (input.isForward() || !sideOrBack) {
            return player.getLocation().getDirection(); // W 또는 가만히: 바라보는 방향 (수평+수직)
        }

        Vector forward = AbilityUtil.horizontalForward(player);
        Vector right = AbilityUtil.horizontalRight(player);
        Vector dir = new Vector();
        if (input.isBackward()) dir.subtract(forward);
        if (input.isRight()) dir.add(right);
        if (input.isLeft()) dir.subtract(right);

        if (dir.lengthSquared() < 1e-6) return player.getLocation().getDirection(); // A+D 동시 → 바라보는 방향
        return dir.normalize();
    }

    /** passed = 나만의 길로 블록을 뚫고 지나감 */
    private record Path(Location to, boolean passed) {}

    /** 경로를 STEP 간격으로 따라가며, 막히기 직전의 위치를 돌려줌 */
    private Path findDestination(Player player, Location from, Vector direction) {
        World world = from.getWorld();
        BoundingBox body = player.getBoundingBox();
        boolean pass = on(player, PASS), safe = on(player, SAFE);
        boolean crossed = false, passed = false, anyPassed = false;
        double max = distance(player);
        Vector last = new Vector(), any = new Vector();                    // any = 위험한 자리까지 친 가장 먼 곳

        for (double d = STEP; d < max + STEP - 1e-6; d += STEP) {
            Vector offset = direction.clone().multiply(Math.min(d, max));
            if (!AbilityUtil.canFit(world, body, offset)) {
                if (!pass || !onlyPassable(world, body, offset)) break;
                crossed = true;                                            // 블록 안 = 도착할 수 없고 지나가기만
                continue;
            }
            any = offset;
            anyPassed = crossed;
            if (safe && dangerous(world, body, offset)) continue;
            last = offset;
            passed = crossed;
        }
        // 이미 위험한 곳에 있는데 안전한 자리가 없으면 벗어날 수는 있게 그냥 감
        if (safe && last.lengthSquared() < 1e-6 && dangerous(world, body, new Vector())) {
            last = any;
            passed = anyPassed;
        }
        return new Path(from.clone().add(last), passed);                   // from 의 시점(yaw·pitch)을 그대로 가지고 감
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Component base = blinkBar(player, manager);
        if (!on(player, STRIKE)) return base;
        Strike s = refill(player.getUniqueId());
        if (s.tokens >= STRIKE_TOKENS.i()) return base;
        double left = STRIKE_REFILL.d() - (System.currentTimeMillis() - s.last) / 1000.0;
        Component t = Component.text("기습 " + s.tokens + "/" + STRIKE_TOKENS.i() + " (" + Cool.format(Math.max(0, left)) + "s)", NamedTextColor.GOLD);
        return base == null ? t : base.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(t);
    }

    private Component blinkBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB);
        Guard g = guards.get(player.getUniqueId());
        if (g != null && System.currentTimeMillis() < g.until) {
            Component rewind = Component.text(String.format("되감기 %.1fs (%.1f)", (g.until - System.currentTimeMillis()) / 1000.0, g.taken), NamedTextColor.LIGHT_PURPLE);
            if (ab <= 0) return rewind;                       // 기습공격으로 쿨타임이 초기화됨
            return rewind.append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                    .append(Component.text("점멸 쿨타임 : " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        }
        if (ab > 0) return Component.text("점멸 쿨타임 : " + Cool.format(ab) + "s", NamedTextColor.GRAY);
        return null;
    }
}
