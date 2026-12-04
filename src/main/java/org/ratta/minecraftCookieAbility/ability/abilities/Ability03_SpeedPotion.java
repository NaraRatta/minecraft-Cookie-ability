package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.ratta.minecraftCookieAbility.ability.Ability;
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
 *
 * 액션바: 포션이 5개가 아닐 때, 또는 모드 전환 후 1.5초 동안(cool_ac)
 *         "현재상태 : 가속 , 현재 포션갯수 3/5개"   (충전 시간은 표시하지 않음)
 */
public class Ability03_SpeedPotion implements Ability {

    // ===== 수치 설정 =====
    private static final int MAX_POTIONS = 5;                 // 최대 포션 개수
    private static final double RECHARGE = 8.0;               // 포션 1개 충전 시간 (cool_ab)
    private static final double SWITCH_DISPLAY = 1.5;         // 모드 전환 후 액션바 표시 시간 (cool_ac)
    private static final double BASE_THROW_SPEED = 0.5;      // 기본 던지는 속도 (바닐라 투척 포션과 같음)
    private static final double THROW_SPEED_PER_AP = 0.1;    // 마법 1당 던지는 속도 증가
    // 잔류형 포션 구름은 원래 효과 시간의 1/4 만 걸어 주므로, 실제로 걸릴 시간 × 4 로 넣습니다.
    private static final int SPEED_TICKS = 5 * 20 * 4;       // 신속 (구름 안에서 한 번 맞을 때 5초)
    private static final int SPEED_LEVEL = 1;                 // 신속 단계 (0 = I, 1 = II)
    private static final int SLOW_TICKS = 3 * 20 * 4;        // 구속 (구름 안에서 한 번 맞을 때 3초)
    private static final int SLOW_LEVEL = 1;                  // 구속 단계 (0 = I, 1 = II)
    private static final long STAND_GRACE_MS = 1000;          // 앉기를 풀고 이 시간 동안은 F 를 눌러도 아무 일 X (손 바꾸기 막음, 2026-12-04 메모)

    private static final class State {
        boolean slowMode = false;   // false = 가속, true = 저속
        int potions = MAX_POTIONS;  // 처음엔 가득 찬 상태로 시작
        long lastSneak;             // 마지막으로 앉아 있던 시각
    }

    private final Map<UUID, State> states = new HashMap<>();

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

        boolean wasFull = state.potions == MAX_POTIONS;
        state.potions--;
        if (wasFull) manager.setCooldown(player, Cool.AB, RECHARGE); // 가득 차 있었으면 지금부터 충전 시작

        throwPotion(player, state.slowMode);
        return true;
    }

    private void throwPotion(Player player, boolean slow) {
        ItemStack item = new ItemStack(Material.LINGERING_POTION); // 잔류형
        PotionMeta meta = (PotionMeta) item.getItemMeta();
        if (slow) {
            meta.addCustomEffect(new PotionEffect(PotionEffectType.SLOWNESS, SLOW_TICKS, SLOW_LEVEL), true);
            meta.setColor(Color.fromRGB(0x5A6C81)); // 구속 포션 색
        } else {
            meta.addCustomEffect(new PotionEffect(PotionEffectType.SPEED, SPEED_TICKS, SPEED_LEVEL), true);
            meta.setColor(Color.fromRGB(0x33EBFF)); // 신속 포션 색
        }
        item.setItemMeta(meta);

        double speed = BASE_THROW_SPEED + StatBridge.getMagic(player) * THROW_SPEED_PER_AP;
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
        if (state.potions >= MAX_POTIONS) return;
        if (!manager.isReady(player, Cool.AB)) return;

        state.potions++;
        if (state.potions < MAX_POTIONS) manager.setCooldown(player, Cool.AB, RECHARGE); // 아직 덜 찼으면 다음 충전
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State state = state(player);
        boolean notFull = state.potions < MAX_POTIONS;
        boolean justSwitched = !manager.isReady(player, Cool.AC);
        if (!notFull && !justSwitched) return null;

        return Component.text()
                .append(Component.text("현재상태 : ", NamedTextColor.GRAY))
                .append(state.slowMode
                        ? Component.text("저속", NamedTextColor.BLUE)
                        : Component.text("가속", NamedTextColor.AQUA))
                .append(Component.text(" , 현재 포션갯수 " + state.potions + "/" + MAX_POTIONS + "개", NamedTextColor.GRAY))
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
