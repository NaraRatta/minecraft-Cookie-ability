package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 12번 - 고유능력 : 나 어디있게?   [유틸: 앉기 + F]
 *   조준점으로 레이캐스트 → 벽·천장은 무시하고 지나가다가 처음 닿는 "바닥"을 지점으로 잡음.
 *   최대 사거리 = 6m + 마법 2당 0.3m. 사거리 안에 바닥이 없으면 액션바에 "바닥 지정 불가".
 *   그 지점으로 순간이동 → 2.5초 뒤 원래 자리로 돌아옴. 순간이동하면 힘 III 2.5초 (이미 힘이 있으면 2.5초 연장)
 *   출발·도착 지점에 매번 분홍색 원 이펙트.
 *   - 쿨타임 cool_ab 6초
 *
 * 보조능력 : 토끼굴   [우클릭 + F]
 *   조준점 2m 안의 벽·천장·바닥 블록을 감지하고, 그 면을 뚫고 반대편 빈 공간으로 이동.
 *   뚫을 수 있는 두께 = 2칸 + 마법 6당 1칸. 넘으면 "너무 길어 이동할 수 없습니다".
 *   (감지 거리는 마법과 관계없이 항상 2m)  지나간 블록에 네모난 테두리 이펙트.
 *   - 쿨타임 cool_ac 25초
 */
public class Ability12_WhereAmI implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(12, "sit F", "cooldown", 6.0, "고유 쿨타임 (cool_ab)");
    private static final Patch.Val BASE_RANGE = Patch.of(12, "sit F", "base_range", 6.0, "바닥 지정 최대 사거리 (m)");
    private static final Patch.Val RANGE_PER_2AP = Patch.of(12, "sit F", "range_per_2ap", 0.3, "마법 2당 +0.3m");
    private static final Patch.Val RETURN_TICKS = Patch.ofInt(12, "sit F", "return_ticks", 50, "돌아오기까지 2.5초");
    private static final Patch.Val STRENGTH_TICKS = Patch.ofInt(12, "sit F", "strength_ticks", 50, "힘 2.5초");
    private static final Patch.Val STRENGTH_LEVEL = Patch.ofInt(12, "sit F", "strength_level", 2, "힘 III (0 = I)");
    private static final Patch.Val BURROW_COOLDOWN = Patch.of(12, "right F", "burrow_cooldown", 25.0, "보조 쿨타임 (cool_ac)");
    private static final Patch.Val BURROW_DETECT = Patch.of(12, "right F", "burrow_detect", 2.0, "토끼굴 블록 감지 거리 (항상 2m)");
    private static final Patch.Val BURROW_BASE = Patch.ofInt(12, "right F", "burrow_base", 2, "기본 뚫을 수 있는 두께 (칸)");
    private static final Patch.Val BURROW_PER_AP = Patch.ofInt(12, "right F", "burrow_per_ap", 6, "마법 6당 +1칸");
    // ===== 여기까지 =====
    private static final int EFFECT_TICKS = 50;            // 원·네모 이펙트가 남는 시간 (2.5초)
    private static final Particle.DustOptions PINK = new Particle.DustOptions(Color.fromRGB(0xFF69B4), 1.2f);
    private static final Particle.DustOptions BURROW = new Particle.DustOptions(Color.fromRGB(0xC77DFF), 0.9f);

    private final MinecraftCookieAbility plugin;
    /** 지금 다른 곳에 가 있는(돌아올 예정인) 플레이어 */
    private final Set<UUID> away = new HashSet<>();

    public Ability12_WhereAmI(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

    @Override
    public int id() {
        return 12;
    }

    @Override
    public String name() {
        return "나 어디있게?";
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (AbilityUtil.isUtilCombo(player)) {
            whereAmI(player, manager);
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player)) {
            burrow(player, manager);
            return true;
        }
        return false;
    }

    // =========================================================================
    // 고유: 나 어디있게?
    // =========================================================================

    private void whereAmI(Player player, AbilityManager manager) {
        if (away.contains(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return;

        double range = BASE_RANGE.d() + Math.floor(StatBridge.getMagic(player) / 2) * RANGE_PER_2AP.d();
        Location target = AbilityUtil.findFloor(player, range);
        if (target == null) {
            manager.flashError(player, "바닥 지정 불가");
            return;
        }

        Location origin = player.getLocation();
        pinkCircle(origin);
        pinkCircle(target);
        player.teleport(target);
        player.getWorld().playSound(target, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.6f);
        giveStrength(player);
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());

        UUID uuid = player.getUniqueId();
        away.add(uuid);
        new BukkitRunnable() {
            @Override
            public void run() {
                away.remove(uuid);
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || p.isDead() || !p.getWorld().equals(origin.getWorld())) return;
                Location back = origin.clone();
                back.setYaw(p.getLocation().getYaw());
                back.setPitch(p.getLocation().getPitch());
                pinkCircle(p.getLocation());
                pinkCircle(back);
                p.teleport(back);
                p.getWorld().playSound(back, Sound.ENTITY_ENDERMAN_TELEPORT, 0.8f, 1.2f);
            }
        }.runTaskLater(plugin, RETURN_TICKS.i());
    }

    /** 힘 III 2.5초. 이미 힘이 있으면 남은 시간에 2.5초를 더함 */
    private void giveStrength(Player player) {
        PotionEffect current = player.getPotionEffect(PotionEffectType.STRENGTH);
        int duration = STRENGTH_TICKS.i();
        int level = STRENGTH_LEVEL.i();
        if (current != null) {
            duration += current.getDuration();
            level = Math.max(level, current.getAmplifier());
        }
        player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, duration, level, false, true));
    }

    private void pinkCircle(Location at) {
        Location center = at.clone();
        new BukkitRunnable() {
            private int ticks = 0;

            @Override
            public void run() {
                if (ticks >= EFFECT_TICKS) {
                    cancel();
                    return;
                }
                AbilityUtil.ring(center, 0.9, PINK, 20);
                ticks += 5;
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    // =========================================================================
    // 보조: 토끼굴
    // =========================================================================

    private void burrow(Player player, AbilityManager manager) {
        if (!manager.isReady(player, Cool.AC)) return;

        World world = player.getWorld();
        RayTraceResult hit = world.rayTraceBlocks(player.getEyeLocation(), player.getEyeLocation().getDirection(),
                BURROW_DETECT.d(), FluidCollisionMode.NEVER, true);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() == null) {
            manager.flashError(player, "2m 안에 블록이 없습니다");
            return;
        }

        int maxThickness = BURROW_BASE.i() + (int) Math.floor(StatBridge.getMagic(player) / BURROW_PER_AP.i());
        BlockFace into = hit.getHitBlockFace().getOppositeFace(); // 맞은 면을 뚫고 들어가는 방향
        BoundingBox body = player.getBoundingBox();
        Vector feet = player.getLocation().toVector();

        List<Block> passed = new ArrayList<>();
        Block cell = hit.getHitBlock();
        for (int step = 0; step <= maxThickness + 2; step++) {
            if (!cell.isPassable()) {
                passed.add(cell);
                if (passed.size() > maxThickness) {
                    manager.flashError(player, "너무 길어 이동할 수 없습니다");
                    return;
                }
                cell = cell.getRelative(into);
                continue;
            }

            // 빈 칸: 그 칸 또는 한 칸 아래를 발 위치로 해서 몸이 들어가는지 확인
            for (int dy : new int[]{0, -1}) {
                Vector candidate = new Vector(cell.getX() + 0.5, cell.getY() + dy, cell.getZ() + 0.5);
                Block floor = world.getBlockAt(candidate.getBlockX(), candidate.getBlockY() - 1, candidate.getBlockZ());
                if (!floor.isPassable()) candidate.setY(Math.max(candidate.getY(), floor.getBoundingBox().getMaxY()));
                if (AbilityUtil.canFit(world, body, candidate.clone().subtract(feet))) {
                    Location to = candidate.toLocation(world);
                    to.setYaw(player.getLocation().getYaw());
                    to.setPitch(player.getLocation().getPitch());
                    outline(passed);
                    player.teleport(to);
                    world.playSound(to, Sound.BLOCK_GRAVEL_BREAK, 1.0f, 0.8f);
                    manager.setCooldown(player, Cool.AC, BURROW_COOLDOWN.d());
                    return;
                }
            }
            // 몸이 안 들어가는 좁은 틈은 두께로 침
            passed.add(cell);
            if (passed.size() > maxThickness) {
                manager.flashError(player, "너무 길어 이동할 수 없습니다");
                return;
            }
            cell = cell.getRelative(into);
        }
        manager.flashError(player, "너무 길어 이동할 수 없습니다");
    }

    private void outline(List<Block> blocks) {
        new BukkitRunnable() {
            private int ticks = 0;

            @Override
            public void run() {
                if (ticks >= EFFECT_TICKS) {
                    cancel();
                    return;
                }
                for (Block block : blocks) AbilityUtil.outlineBlock(block, BURROW);
                ticks += 5;
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("나 어디있게? ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(ab > 0 ? "  |  " : "").append("토끼굴 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        away.remove(uuid);
    }
}
