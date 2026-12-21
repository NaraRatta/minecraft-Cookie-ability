package org.ratta.minecraftCookieAbility.ability;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/**
 * 모든 능력의 공통 틀
 *
 * 새 능력 만드는 법:
 *  1) abilities 폴더에 이 인터페이스를 구현한 클래스를 하나 만든다. (BraveAbility 참고)
 *  2) 필요한 입력(onSwapHand 등)만 골라서 구현한다. 안 쓰는 건 구현하지 않아도 됨.
 *  3) AbilityManager 의 registerAll() 에 한 줄 추가한다.
 *
 * 쿨타임은 manager.get / manager.set 으로 cool_ab, cool_ac, cool_ut, cool_ps 4칸을 돌려 씁니다.
 * 반복 작업(타이머)은 AbilityManager 가 0.1초마다 한 번만 돌리므로 능력마다 타이머를 만들 필요가 없습니다.
 */
public interface Ability {

    /** 능력 번호 (/ck-ability 에서 쓰는 번호) */
    int id();

    /** 능력 이름 */
    String name();

    /**
     * F키(왼손 들기)를 눌렀을 때 호출됩니다. 앉아 있는지는 player.isSneaking() 으로 확인.
     * @return true 를 돌려주면 능력이 입력을 사용한 것으로 보고 손 바꾸기를 취소합니다.
     */
    default boolean onSwapHand(Player player, AbilityManager manager) {
        return false;
    }

    /**
     * 우클릭했을 때 호출됩니다. (허공 또는 블록, 주로 쓰는 손 기준)
     * 문·상자처럼 상호작용 가능한 블록을 우클릭한 경우에는 호출되지 않습니다. (원래 동작 유지)
     * @return true 면 원래 우클릭 동작을 취소합니다.
     */
    default boolean onRightClick(Player player, AbilityManager manager) {
        return false;
    }

    /**
     * 좌클릭(허공·블록 치기·엔티티 공격)했을 때 호출됩니다.
     * @return true 면 원래 좌클릭 동작(블록 부수기 시작·공격)을 취소합니다.
     */
    default boolean onLeftClick(Player player, AbilityManager manager) {
        return false;
    }

    /**
     * 이 능력이 manager.tagProjectile 로 표시해 둔 투사체가 무언가에 맞았을 때 호출됩니다.
     * (능력이 바뀐 뒤에 날아가던 투사체가 맞아도 원래 능력으로 처리됩니다)
     */
    default void onProjectileHit(Player shooter, org.bukkit.event.entity.ProjectileHitEvent event, AbilityManager manager) {
    }

    /**
     * 0.1초마다 호출되어 액션바에 띄울 내용을 정합니다.
     * @return null 이면 아무것도 띄우지 않습니다. (쿨타임이 다 돈 경우 등)
     */
    default Component actionBar(Player player, AbilityManager manager) {
        return null;
    }

    // =========================================================================
    // 패시브용 (상시 감시가 필요한 능력만 사용)
    // =========================================================================

    /**
     * true 면 이 능력을 가진 플레이어에 대해 0.1초마다 onTick 이 호출됩니다.
     * 상시 감시가 필요 없는 능력은 false 그대로 두세요. (불필요한 연산을 하지 않음)
     */
    default boolean ticksPassively() {
        return false;
    }

    /** ticksPassively() 가 true 일 때 0.1초마다 호출 */
    default void onTick(Player player, AbilityManager manager) {
    }

    /**
     * 능력을 새로 받거나 바뀔 때 호출 — 능력이 플레이어별로 들고 있던 상태를 모두 지우는 곳.
     * 💡 능력을 받을 때는 토큰·탄약·연료 등이 모두 꽉 찬 상태로 시작해야 함
     */
    default void clear(java.util.UUID uuid) {
    }

    /**
     * 플레이어가 나갈 때 호출. 기본은 clear 와 같음.
     * 💡 토큰·탄약·연료처럼 스스로 충전하는 값이 있는 능력은 이걸 따로 구현해서
     *    "진행 중인 기술만 끝내고 충전 값은 남겨" 둘 것 → 나갔다 들어와도 충전되지 않음 (쿨타임 칸과 같은 규칙)
     */
    default void onQuit(java.util.UUID uuid) {
        clear(uuid);
    }

    /**
     * 다른 캐릭터로 전환할 때 (2026-12-22). 기본 = onQuit (진행 중인 기술 끝, 충전 값은 남김).
     * 💡 플레이어 저장 데이터 (PDC) 를 메모리에 읽어 두는 능력은 여기서 저장하고 메모리를 비울 것 (안 그러면 다른 캐릭터에 섞임)
     */
    default void onCharacterLeave(Player player) {
        onQuit(player.getUniqueId());
    }

    /**
     * 경직 (Root.stagger) 으로 하던 기술을 강제로 끊을 때. 기본 = onQuit (진행 중인 기술 끝, 쿨타임 · 충전은 남김) — 2026-12-01
     */
    default void interrupt(Player player) {
        onQuit(player.getUniqueId());
    }

    /**
     * 나갔던 플레이어가 다시 들어왔을 때 호출. offlineMs = 나가 있던 시간.
     * 💡 System.currentTimeMillis() 시각으로 충전하는 값 (다음 충전 시각 등) 은 여기서 offlineMs 만큼 미뤄서
     *    나가 있는 동안 충전이 멈춰 있게 할 것
     */
    default void onRejoin(Player player, long offlineMs) {
    }

    /** 애드온 목록 (메뉴 › 캐릭터 › 레벨 칸, 최대 12개, 2026-12-22). 켜졌는지는 AddOns.on(player, id(), 순서) */
    default java.util.List<AddOn> addOns() {
        return java.util.List.of();
    }

    /** 쿨타임 칸으로는 알 수 없는 기술을 쓰는 중 (애드온을 못 바꿈) */
    default boolean inUse(Player player) {
        return false;
    }

    /**
     * 공용 대시가 지나간 길에 닿은 대상을 처리할 때. 대시를 시작할 때 한 번 불림, null = 확인하지 않음
     * 대상마다 불리고 true 를 돌려주면 그 대시에서는 더 찾지 않음
     */
    default java.util.function.Predicate<org.bukkit.entity.LivingEntity> dashPath(Player player) {
        return null;
    }

    // 💡 나중에 필요한 입력이 생기면 여기에 default 메서드를 추가하세요. (예: onAttack, onSneak, onRightClick ...)
    //    기존 능력들은 수정할 필요가 없습니다.
}
