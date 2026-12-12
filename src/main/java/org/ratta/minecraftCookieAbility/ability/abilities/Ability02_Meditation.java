package org.ratta.minecraftCookieAbility.ability.abilities;

import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.Cool;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 2번 - 고유능력 : 명상
 *
 * 제자리에서 움직이지 않고 2초간 가만히 있으면 체력 1, 배고픔 1 회복.
 * 회복 후 3초는 내부 쿨타임(cool_ps)이고, 쿨타임이 끝난 뒤 다시 2초를 가만히 있어야 다음 회복
 * → 계속 가만히 있으면 처음 2초 후, 그 다음부터 5초마다 회복
 *
 * 움직이면 가만히 있던 시간이 0 으로 초기화됩니다. (고개만 돌리는 건 움직임으로 치지 않음)
 */
public class Ability02_Meditation implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val STILL_TENTHS = Patch.ofInt(2, "passive", "still_tenths", 20, "가만히 있어야 하는 시간 (0.1초 단위, 20 = 2초)");
    private static final Patch.Val INNER_COOLDOWN = Patch.of(2, "passive", "inner_cooldown", 3.0, "회복 후 내부 쿨타임 (cool_ps)");
    private static final Patch.Val HEAL_AMOUNT = Patch.of(2, "passive", "heal_amount", 1.0, "회복할 체력 (1 = 하트 반 칸)");
    private static final Patch.Val FOOD_AMOUNT = Patch.ofInt(2, "passive", "food_amount", 1, "회복할 배고픔 (1 = 고기 반 칸)");
    // ===== 여기까지 =====
    private static final double MOVE_EPSILON = 0.01;     // 이만큼 이하로 움직인 건 가만히 있는 것으로 봄

    /** 플레이어별 상태: 마지막 위치 + 가만히 있던 시간 */
    private final Map<UUID, State> states = new HashMap<>();

    private static final class State {
        double x, y, z;
        int stillTenths;
    }

    @Override
    public int id() {
        return 2;
    }

    @Override
    public String name() {
        return "명상";
    }

    @Override
    public boolean ticksPassively() {
        return true; // 가만히 있는지 0.1초마다 확인해야 함
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        Location loc = player.getLocation();
        State state = states.get(player.getUniqueId());
        if (state == null) {
            state = new State();
            state.x = loc.getX();
            state.y = loc.getY();
            state.z = loc.getZ();
            states.put(player.getUniqueId(), state);
            return;
        }

        boolean moved = Math.abs(loc.getX() - state.x) > MOVE_EPSILON
                || Math.abs(loc.getY() - state.y) > MOVE_EPSILON
                || Math.abs(loc.getZ() - state.z) > MOVE_EPSILON;
        state.x = loc.getX();
        state.y = loc.getY();
        state.z = loc.getZ();

        if (moved || player.isDead()) {
            state.stillTenths = 0;
            return;
        }

        // 내부 쿨타임 중에는 가만히 있던 시간을 세지 않음
        if (!manager.isReady(player, Cool.PS)) return;

        state.stillTenths++;
        if (state.stillTenths < STILL_TENTHS.i()) return;

        restore(player);
        state.stillTenths = 0;
        manager.set(player, Cool.PS, INNER_COOLDOWN.d());
    }

    private void restore(Player player) {
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            player.setHealth(Math.min(maxHealth.getValue(), player.getHealth() + HEAL_AMOUNT.d()));
        }
        player.setFoodLevel(Math.min(20, player.getFoodLevel() + FOOD_AMOUNT.i()));
    }

    @Override
    public void clear(UUID uuid) {
        states.remove(uuid);
    }
}
