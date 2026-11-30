package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerItemHeldEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 설치(조준) 모드에서 마우스 휠로 거리 조절 — 45·46·47번 공통 (액션바에는 따로 표시하지 않음)
 *
 * 규칙
 *  - 휠로 슬롯이 바뀌면 움직인 칸 수만큼 거리 조절, 휠을 멈추면 슬롯을 처음 슬롯으로 되돌림
 *  - 1칸 = 2m. 휠 앞으로(슬롯 번호 감소, 왼쪽) = 연장, 뒤로(번호 증가, 오른쪽) = 감소
 *    예) 시작 4번 → 3번 = +2m, 2번 = +4m, 1번 = +6m
 *  - 0 ↔ 8 넘어가는 것도 한 칸 (0 에서 왼쪽 = 8, 8 에서 오른쪽 = 0). 칸 수는 짧은 쪽으로 계산 (한 번에 최대 4칸)
 *  - 휠을 빨리 굴려 한 번에 3~4칸 넘어온 것도 그대로 계산
 *
 * 💡 예전 방식(신호마다 취소 → 서버가 슬롯을 되돌려 보냄)은 되돌림 신호가 도착하기 전에 다음 휠이 오면
 *    어느 슬롯 기준인지 헷갈려서 칸이 "씹혔음". 지금은 휠을 굴리는 동안에는 슬롯을 그대로 따라가며
 *    서버가 정확히 아는 "직전 슬롯 → 새 슬롯" 차이만 세고, 휠을 멈춘 뒤(0.15초) 한 번만 처음 슬롯으로 되돌림.
 */
public final class HotbarWheel {

    public static final double METERS_PER_STEP = 2.0;
    private static final long IDLE_MS = 150;                  // 휠을 멈춘 뒤 이만큼 지나면 슬롯 되돌림

    private record Session(int origin, long lastAt) {}

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private HotbarWheel() {}

    /** 이번 휠 신호의 칸 수 (+ = 연장, - = 감소). 슬롯은 막지 않음 (멈추면 restoreIfIdle 이 되돌림) */
    public static int steps(PlayerItemHeldEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        Session s = SESSIONS.get(id);
        int origin = s == null ? event.getPreviousSlot() : s.origin();
        SESSIONS.put(id, new Session(origin, System.currentTimeMillis()));
        int diff = Math.floorMod(event.getNewSlot() - event.getPreviousSlot(), 9);
        if (diff > 4) diff -= 9;                              // -4 ~ +4 (0 ↔ 8 넘어가기 포함)
        return -diff;                                         // 번호가 줄면(휠 앞으로) 연장
    }

    /** 조준 중 매 틱 호출 : 휠을 멈춘 지 0.15초가 지났으면 처음 슬롯으로 되돌림 */
    public static void restoreIfIdle(Player p) {
        Session s = SESSIONS.get(p.getUniqueId());
        if (s == null || System.currentTimeMillis() - s.lastAt() < IDLE_MS) return;
        restore(p);
    }

    /** 조준이 끝날 때 호출 : 바로 처음 슬롯으로 되돌림 */
    public static void restore(Player p) {
        Session s = SESSIONS.remove(p.getUniqueId());
        if (s != null && p.getInventory().getHeldItemSlot() != s.origin()) p.getInventory().setHeldItemSlot(s.origin());
    }

    /** 나갈 때 정리 */
    public static void forget(UUID uuid) {
        SESSIONS.remove(uuid);
    }
}
