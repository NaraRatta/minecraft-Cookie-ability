package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.entity.TeleportFlag;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.HealBan;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;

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
    // ===== 여기까지 =====
    private static final double STEP = 0.25;        // 경로 검사 간격 (m) — 작을수록 얇은 벽도 정확히 막음

    private static final class Guard {
        long until;
        double taken;
    }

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
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!manager.isReady(player, Cool.AB)) return true; // 쿨타임 중: 손 바꾸기만 막음

        Vector direction = blinkDirection(player);
        Location from = player.getLocation();
        Location to = findDestination(player, from, direction);

        if (to.distanceSquared(from) < 0.01) {
            player.playSound(from, Sound.BLOCK_NOTE_BLOCK_BASS, 0.6f, 0.6f); // 바로 앞이 막혀 있음 → 쿨타임 소모 안 함
            return true;
        }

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

        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        startGuard(player);
        return true;
    }

    /** 점멸 뒤 2초 : 받은 피해를 모았다가 끝나면 회복 */
    private void startGuard(Player player) {
        Guard g = new Guard();
        g.until = System.currentTimeMillis() + REWIND_MS.l();
        java.util.UUID id = player.getUniqueId();
        guards.put(id, g);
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
        guards.remove(uuid);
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

    /** 경로를 STEP 간격으로 따라가며, 막히기 직전의 위치를 돌려줌 */
    private Location findDestination(Player player, Location from, Vector direction) {
        World world = from.getWorld();
        BoundingBox body = player.getBoundingBox();
        Vector last = new Vector();

        for (double d = STEP; d <= DISTANCE.d() + 1e-6; d += STEP) {
            Vector offset = direction.clone().multiply(Math.min(d, DISTANCE.d()));
            if (!AbilityUtil.canFit(world, body, offset)) break;
            last = offset;
        }

        Location to = from.clone().add(last); // from 의 시점(yaw·pitch)을 그대로 가지고 감
        return to;
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB);
        Guard g = guards.get(player.getUniqueId());
        if (g != null && System.currentTimeMillis() < g.until) {
            return Component.text(String.format("되감기 %.1fs (%.1f)", (g.until - System.currentTimeMillis()) / 1000.0, g.taken), NamedTextColor.LIGHT_PURPLE)
                    .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                    .append(Component.text("점멸 쿨타임 : " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        }
        if (ab > 0) return Component.text("점멸 쿨타임 : " + Cool.format(ab) + "s", NamedTextColor.GRAY);
        return null;
    }
}
