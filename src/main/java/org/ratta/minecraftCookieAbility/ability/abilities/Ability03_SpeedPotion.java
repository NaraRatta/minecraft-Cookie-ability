package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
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
 * 3번 - 고유능력 : 속도의 포션
 *
 * [검·막대기 + Ctrl(앉기) + F] 가속 ↔ 저속 모드 전환
 * [검·막대기 + 우클릭]          현재 모드의 잔류형 포션을 던짐 (포션 1개 소모)
 *                               떨어진 자리에 구름이 남아 그 안에 들어온 엔티티에게 효과 (나 포함)
 *                               가속 = 신속, 저속 = 구속
 *                               던지는 거리: 마법(ap) 1당 던지는 속도 +0.1
 * 포션은 최대 5개, 8초마다 1개씩 충전 (cool_ab = 다음 충전까지 남은 시간)
 * [패시브] 구속 (저속 포션) 에 걸리지 않음 (2026-12-07 사용자)
 * [패시브] 10초에 한 번, 내가 주는 피해 +30% (cool_ps). 포션을 던질 때마다 이 쿨타임 1초 감소 (2026-12-07 사용자)
 * 던지는 속도 : 기본 0.5 + 0.4 (초속 +8m, 2026-12-07 사용자) = 0.9 + 마법 1당 0.1
 *
 * 액션바: 포션이 5개가 아닐 때, 또는 모드 전환 후 1.5초 동안(cool_ac)
 *         "현재상태 : 가속 , 현재 포션갯수 3/5개"   (충전 시간은 표시하지 않음)
 */
public class Ability03_SpeedPotion implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_POTIONS = Patch.ofInt(3, "right", "max_potions", 5, "최대 포션 개수");
    private static final Patch.Val RECHARGE = Patch.of(3, "right", "recharge", 8.0, "포션 1개 충전 시간 (cool_ab)");
    private static final Patch.Val BASE_THROW_SPEED = Patch.of(3, "right", "base_throw_speed", 0.9, "기본 던지는 속도 : 바닐라 투척 포션 0.5 + 0.4 (초속 +8m, 2026-12-07 사용자)");
    private static final Patch.Val THROW_SPEED_PER_AP = Patch.of(3, "right", "throw_speed_per_ap", 0.1, "마법 1당 던지는 속도 증가");
    private static final Patch.Val SPEED_TICKS = Patch.ofInt(3, "right", "speed_ticks", 5 * 20 * 4, "신속 (구름 안에서 한 번 맞을 때 5초)");
    private static final Patch.Val SPEED_LEVEL = Patch.ofInt(3, "right", "speed_level", 1, "신속 단계 (0 = I, 1 = II)");
    private static final Patch.Val SLOW_TICKS = Patch.ofInt(3, "right", "slow_ticks", 3 * 20 * 4, "구속 (구름 안에서 한 번 맞을 때 3초)");
    private static final Patch.Val SLOW_LEVEL = Patch.ofInt(3, "right", "slow_level", 1, "구속 단계 (0 = I, 1 = II)");
    private static final Patch.Val EMPOWER_MULT = Patch.of(3, "passive", "empower_mult", 1.3, "10초에 한 번 피해 +30% (사용자)");
    private static final Patch.Val EMPOWER_COOLDOWN = Patch.of(3, "passive", "empower_cooldown", 10, "cool_ps");
    private static final Patch.Val EMPOWER_REFUND = Patch.of(3, "passive", "empower_refund", 1, "포션 던질 때마다 −1초");
    // ===== 여기까지 =====
    private static final double SWITCH_DISPLAY = 1.5;         // 모드 전환 후 액션바 표시 시간 (cool_ac)
    // 잔류형 포션 구름은 원래 효과 시간의 1/4 만 걸어 주므로, 실제로 걸릴 시간 × 4 로 넣습니다.
    private static final long STAND_GRACE_MS = 1000;          // 앉기를 풀고 이 시간 동안은 F 를 눌러도 아무 일 X (손 바꾸기 막음, 2026-12-04 메모)

    private static final class State {
        boolean slowMode = false;   // false = 가속, true = 저속
        int potions = MAX_POTIONS.i();  // 처음엔 가득 찬 상태로 시작
        long lastSneak;             // 마지막으로 앉아 있던 시각
    }

    private final Map<UUID, State> states = new HashMap<>();
    private final MinecraftCookieAbility plugin;

    public Ability03_SpeedPotion(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    @Override
    public int id() {
        return 3;
    }

    @Override
    public String name() {
        return "속도의 포션";
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> new State());
    }

    private static boolean holdingTool(Player player) {
        var item = AbilityUtil.mainHand(player);
        return AbilityUtil.isSword(item) || AbilityUtil.isStick(item);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    /** Ctrl(앉기) + F : 모드 전환 */
    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!holdingTool(player)) return false;
        State state = state(player);
        if (!AbilityUtil.isCtrl(player)) return System.currentTimeMillis() - state.lastSneak < STAND_GRACE_MS; // 막 일어섰으면 F 무시, 아니면 원래대로

        state.slowMode = !state.slowMode;
        manager.set(player, Cool.AC, SWITCH_DISPLAY);
        player.playSound(player.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 0.6f, state.slowMode ? 0.7f : 1.4f);
        return true;
    }

    /** 우클릭 : 포션 던지기 (꾹 누르고 있어도 한 번만) */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!holdingTool(player)) return false;
        if (!manager.isFreshRightClick(player)) return true;

        State state = state(player);
        if (state.potions <= 0) {
            player.playSound(player.getLocation(), Sound.BLOCK_GLASS_HIT, 0.6f, 1.5f); // 포션 없음
            return true;
        }

        boolean wasFull = state.potions == MAX_POTIONS.i();
        state.potions--;
        if (wasFull) manager.setCooldown(player, Cool.AB, RECHARGE.d()); // 가득 차 있었으면 지금부터 충전 시작

        throwPotion(player, state.slowMode);
        double ps = manager.get(player, Cool.PS);
        if (ps > 0) manager.set(player, Cool.PS, Math.max(0, ps - EMPOWER_REFUND.d()));
        return true;
    }

    private void throwPotion(Player player, boolean slow) {
        ItemStack item = new ItemStack(Material.LINGERING_POTION); // 잔류형
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        if (slow) {
            meta.addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, SLOW_TICKS.i(), SLOW_LEVEL.i()), true);
            meta.setColor(Color.fromRGB(0x5A6C81)); // 구속 포션 색
        } else {
            meta.addCustomEffect(new PotionEffect(PotionEffectType.SPEED, SPEED_TICKS.i(), SPEED_LEVEL.i()), true);
            meta.setColor(Color.fromRGB(0x33EBFF)); // 신속 포션 색
        }
        item.setItemMeta(meta);

        double speed = BASE_THROW_SPEED.d() + StatBridge.getMagic(player) * THROW_SPEED_PER_AP.d();
        ThrownPotion potion = player.launchProjectile(ThrownPotion.class);
        potion.setItem(item);
        potion.setVelocity(player.getLocation().getDirection().multiply(speed));
        player.playSound(player.getLocation(), Sound.ENTITY_LINGERING_POTION_THROW, 1.0f, 1.0f);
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
        State state = state(player);
        if (player.isSneaking()) state.lastSneak = System.currentTimeMillis();
        if (player.hasPotionEffect(PotionEffectType.SLOWNESS)) player.removePotionEffect(PotionEffectType.SLOWNESS);   // 혹시 걸렸으면 바로 풂
        if (state.potions >= MAX_POTIONS.i()) return;
        if (!manager.isReady(player, Cool.AB)) return;

        state.potions++;
        if (state.potions < MAX_POTIONS.i()) manager.setCooldown(player, Cool.AB, RECHARGE.d()); // 아직 덜 찼으면 다음 충전
    }

    // =========================================================================
    // 패시브
    // =========================================================================

    /** 구속에 걸리지 않음 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player p) || !owns(p)) return;
        if (event.getNewEffect() != null && event.getNewEffect().getType().equals(PotionEffectType.SLOWNESS)) event.setCancelled(true);
    }

    /** 10초에 한 번 내가 주는 피해 +30% */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeal(EntityDamageEvent event) {
        if (!(event.getDamageSource().getCausingEntity() instanceof Player p) || p == event.getEntity() || !owns(p)) return;
        if (!(event.getEntity() instanceof org.bukkit.entity.LivingEntity) || event.getDamage() <= 0) return;
        AbilityManager m = plugin.getAbilityManager();
        if (!m.isReady(p, Cool.PS)) return;
        event.setDamage(event.getDamage() * EMPOWER_MULT.d());
        m.setCooldown(p, Cool.PS, EMPOWER_COOLDOWN.d());
        p.getWorld().playSound(event.getEntity().getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 0.8f, 1.3f);
        p.getWorld().spawnParticle(org.bukkit.Particle.ENCHANTED_HIT, event.getEntity().getLocation().add(0, event.getEntity().getHeight() / 2, 0), 10, 0.3, 0.4, 0.3, 0);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State state = state(player);
        boolean notFull = state.potions < MAX_POTIONS.i();
        boolean justSwitched = !manager.isReady(player, Cool.AC);
        double ps = manager.get(player, Cool.PS);
        Component empower = ps > 0 ? Component.text("  |  ", NamedTextColor.DARK_GRAY).append(Component.text("강화 " + Cool.format(ps) + "s", NamedTextColor.GRAY)) : Component.empty();
        if (!notFull && !justSwitched) return ps > 0 ? Component.text("강화 " + Cool.format(ps) + "s", NamedTextColor.GRAY) : null;

        return Component.text()
                .append(Component.text("현재상태 : ", NamedTextColor.GRAY))
                .append(state.slowMode
                        ? Component.text("저속", NamedTextColor.BLUE)
                        : Component.text("가속", NamedTextColor.AQUA))
                .append(Component.text(" , 현재 포션갯수 " + state.potions + "/" + MAX_POTIONS.i() + "개", NamedTextColor.GRAY))
                .append(empower)
                .build();
    }

    @Override
    public void clear(UUID uuid) {
        states.remove(uuid);
    }

    /** 나갈 때 : 포션 개수는 그대로 (충전은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(UUID uuid) {
    }
}
