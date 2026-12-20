package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 4번 - 고유능력 : 돌맹이 깍기
 *
 * [Ctrl(앉기) + F]                  10초 동안 던질 준비 (cool_ac). 이 자체에는 쿨타임 없음 (다시 누르면 10초로 갱신)
 * [준비 중 검·도끼·막대기·낫 + 우클릭] 돌맹이(조약돌 모양 눈덩이)를 바라보는 방향으로 던짐 (1개 소모)
 *                                    맞은 엔티티에게 던질 때 공격력 (무기 포함 전체) 의 40% 피해. 던지는 간격 = 공격속도 1회 (기본 0.25초, 느린 무기는 더 김)
 * 돌맹이는 최대 4개 + 마법 10당 1개, 10초마다 1개씩 충전 (cool_ab = 다음 충전까지 남은 시간)
 *
 * 액션바: 10개가 다 차 있지 않거나 준비 중일 때
 *         "돌맹이 7/10개   [돌맹이를 7.3초동안 던질수 있습니다!]"   (뒤쪽은 준비 중일 때만, 충전 시간은 표시하지 않음)
 */
public class Ability04_StoneCarving implements Ability {

    private final Map<Entity, Object[]> thrown = new java.util.WeakHashMap<>();   // 돌 → {던질 때 공격력, 그 무기}

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val READY_TIME = Patch.of(4, "sit F", "ready_time", 10.0, "Ctrl + F 후 던질 수 있는 시간 (cool_ac)");
    private static final Patch.Val BASE_STONES = Patch.ofInt(4, "sit F", "base_stones", 4, "최대 돌맹이 개수 (기본)");
    private static final Patch.Val STONES_PER_MAGIC = Patch.of(4, "sit F", "stones_per_magic", 10.0, "마법 10당 +1개");
    private static final Patch.Val RECHARGE = Patch.of(4, "sit F", "recharge", 10.0, "돌맹이 1개 충전 시간 (cool_ab)");
    private static final Patch.Val DAMAGE_RATIO = Patch.of(4, "right", "damage_ratio", 0.40, "피해 = 공격력 × 40% (2026-12-04 메모 : 25% → 40%)");
    private static final Patch.Val THROW_SPEED = Patch.of(4, "right", "throw_speed", 1.6, "던지는 속도 (눈덩이 기본 ≈ 1.5)");
    // ===== 여기까지 =====

    /** 플레이어별 남은 돌맹이 수 (처음엔 가득 찬 상태) */
    private final Map<UUID, Integer> stones = new HashMap<>();
    /** 마지막으로 던진 시각 (간격 계산용) */
    private final Map<UUID, Long> lastThrow = new HashMap<>();

    @Override
    public int id() {
        return 4;
    }

    @Override
    public String name() {
        return "돌맹이 깍기";
    }

    private static int maxStones(Player player) {
        return BASE_STONES.i() + (int) Math.floor(StatBridge.getMagic(player) / STONES_PER_MAGIC.d());
    }

    private int count(Player player) {
        int max = maxStones(player);
        return Math.min(max, stones.getOrDefault(player.getUniqueId(), max));
    }

    /** 던지는 간격(ms) = 공격속도 1회 (기본 공격속도 4 → 0.25초, 무기가 느리면 더 김) */
    private static long throwIntervalMs(Player player) {
        // 2026-12-01 공통 기준 : 검 (1.6) = 0.625초 × (1.6 ÷ 내 공격속도), 빨라지는 쪽은 2배까지
        return Math.round(1000.0 / AbilityUtil.weaponAttackSpeed(player));
    }

    private static boolean holdingTool(Player player) {
        var item = AbilityUtil.mainHand(player);
        return AbilityUtil.isMeleeWeapon(item) || AbilityUtil.isStick(item); // 검·도끼·낫·막대기
    }

    // =========================================================================
    // 입력
    // =========================================================================

    /** Ctrl(앉기) + F : 10초 동안 던질 준비 */
    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isCtrl(player)) return false; // 그냥 F 는 원래대로

        manager.set(player, Cool.AC, READY_TIME.d());
        player.playSound(player.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.6f, 1.4f);
        return true;
    }

    /** 준비 중 우클릭 : 돌맹이 던지기 (꾹 누르고 있어도 한 번만) */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (manager.isReady(player, Cool.AC) || !holdingTool(player)) return false; // 준비 중이 아니면 원래대로
        long now = System.currentTimeMillis();
        Long last = lastThrow.get(player.getUniqueId());
        if (last != null && now - last < throwIntervalMs(player)) return true;   // 꾹 누르면 간격마다 연속으로

        int count = count(player);
        if (count <= 0) {
            player.playSound(player.getLocation(), Sound.BLOCK_STONE_HIT, 0.6f, 1.6f); // 돌맹이 없음
            return true;
        }

        if (count >= maxStones(player)) manager.setCooldown(player, Cool.AB, RECHARGE.d() * AbilityUtil.quickCharge(player)); // 가득 차 있었으면 지금부터 충전 시작
        stones.put(player.getUniqueId(), count - 1);
        lastThrow.put(player.getUniqueId(), now);
        AbilityUtil.useWear(player, null);

        Vector dir = player.getLocation().getDirection();
        throwStone(player, manager, dir);
        if (AbilityUtil.multishot(player)) for (Vector d : AbilityUtil.multiDirs(dir)) throwStone(player, manager, d); // 다중 발사 : 돌 1개로 3개

        player.playSound(player.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 1.0f, 0.6f);
        return true;
    }

    private void throwStone(Player player, AbilityManager manager, Vector dir) {
        Snowball stone = player.launchProjectile(Snowball.class);
        stone.setItem(new ItemStack(Material.COBBLESTONE)); // 조약돌 모양
        stone.setVelocity(dir.clone().multiply(THROW_SPEED.d()));
        manager.tagProjectile(stone, this);
        thrown.put(stone, new Object[]{StatBridge.getAttackDamage(player), AbilityUtil.mainHand(player).clone()});
    }

    /** 돌맹이가 맞았을 때 */
    @Override
    public void onProjectileHit(Player shooter, ProjectileHitEvent event, AbilityManager manager) {
        Location at = event.getEntity().getLocation();
        at.getWorld().spawnParticle(Particle.BLOCK, at, 12, 0.15, 0.15, 0.15, Material.COBBLESTONE.createBlockData());

        Entity hit = event.getHitEntity();
        if (!(hit instanceof LivingEntity target) || hit == shooter) return;

        Object[] t = thrown.get(event.getEntity());           // get : 관통으로 다음 대상을 맞혀도 던질 때 값 그대로 (WeakHashMap 이라 알아서 비워짐, (188))
        double atk = t != null ? (Double) t[0] : StatBridge.getAttackDamage(shooter);   // 던질 때의 전체 공격력 (무기 포함)
        if (t != null) AbilityUtil.abilityDamage(target, atk * DAMAGE_RATIO.d(), shooter, (ItemStack) t[1], AbilityUtil.Kind.PROJECTILE, at.toVector().subtract(event.getEntity().getVelocity()));
        else AbilityUtil.abilityDamage(target, atk * DAMAGE_RATIO.d(), shooter, AbilityUtil.Kind.PROJECTILE, at.toVector().subtract(event.getEntity().getVelocity()));
        at.getWorld().playSound(at, Sound.BLOCK_STONE_BREAK, 0.8f, 1.2f);
    }

    // =========================================================================
    // 충전 (0.1초마다)
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        int count = count(player);
        int max = maxStones(player);
        if (count >= max) return;
        if (!manager.isReady(player, Cool.AB)) return;

        count++;
        stones.put(player.getUniqueId(), count);
        if (count < max) manager.setCooldown(player, Cool.AB, RECHARGE.d() * AbilityUtil.quickCharge(player)); // 아직 덜 찼으면 다음 충전
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        int count = count(player);
        int max = maxStones(player);
        double ready = manager.get(player, Cool.AC);
        if (count >= max && ready <= 0) return null; // 다 차 있고 준비 중도 아니면 띄우지 않음

        Component bar = Component.text("돌맹이 " + count + "/" + max + "개", NamedTextColor.GRAY);
        if (ready > 0) {
            bar = bar.append(Component.text("   [돌맹이를 " + Cool.format(ready) + "초동안 던질수 있습니다!]", NamedTextColor.YELLOW));
        }
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        stones.remove(uuid);
        lastThrow.remove(uuid);
    }

    /** 나갈 때 : 돌맹이 개수는 그대로 (충전은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(UUID uuid) {
        lastThrow.remove(uuid);
    }
}
