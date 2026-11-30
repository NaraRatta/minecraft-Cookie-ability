package org.ratta.minecraftCookieAbility.ability;

/**
 * 모든 능력이 돌려 쓰는 쿨타임 칸 4개
 *
 * 내부에서는 0.1초 단위 정수로 저장합니다. (예: 15초 = 150)
 * → 소수 오차 없이 정확히 0.1초씩 줄어들고, 표시도 항상 소수 한 자리로 딱 떨어집니다.
 *
 * autoTick = true 인 칸은 0이 아닐 때 0.1초마다 자동으로 0.1초씩 줄어듭니다.
 */
public enum Cool {
    AB("cool_ab", true),   // 주 기술 쿨타임         (예: 1번 능력 - 도발 쿨타임)
    AC("cool_ac", true),   // 보조/연계 기술 쿨타임  (예: 1번 능력 - 돌진 재시전 가능 시간)
    UT("cool_ut", false),  // 궁극기용 (자동 감소 여부는 궁극기 방식이 정해지면 true 로 바꾸면 됨)
    PS("cool_ps", true);   // 패시브 내부 쿨타임     (예: 2번 능력 - 명상 회복 간격)

    public final String id;
    public final boolean autoTick;

    Cool(String id, boolean autoTick) {
        this.id = id;
        this.autoTick = autoTick;
    }

    /** 초 → 액션바 표시 형식 (소수 한 자리, 예: 7.3) */
    public static String format(double seconds) {
        return String.format("%.1f", seconds);
    }
}
