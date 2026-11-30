package org.ratta.minecraftCookieAbility.auric;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 스코어보드 textbarcolor (2026-11-17) — 손에 든 Auric 무기 · 도구의 시리즈 번호.
 * hptextbar 플러그인이 이 번호를 읽어 피해 숫자 색을 정함 (0 이면 /tookdamage-color 로 정한 색).
 *
 * 번호 (hptextbar 의 DamageDisplayListener.SERIES_COLORS 와 같아야 함)
 *  0 없음 (바닐라 · 갑옷 · 주괴)   1 별      2 수지     3 눈물바랜   4 프로스트   5 프리즈머린
 *  6 비취                         7 마그마   8 체리     9 열매      10 자수정    11 메아리
 * 12 달                          13 슬라임  14 꿀     15 밀       16 당근      17 석영     18 청금석
 */
final class TextbarScore {

    static final String OBJECTIVE = "textbarcolor";

    private static final Map<String, Integer> NO = new HashMap<>();

    static {
        String[] order = {"star", "resin", "tear", "frost", "prismarine", "jade", "magma", "cherry", "berry",
                "amethyst", "echo", "moon", "slime", "honey", "wheat", "carrot", "quartz", "lapis"};
        for (int i = 0; i < order.length; i++) NO.put(order[i], i + 1);
    }

    private final Map<UUID, Integer> last = new HashMap<>();
    private Objective obj;

    void start() {
        Scoreboard sb = Bukkit.getScoreboardManager().getMainScoreboard();
        obj = sb.getObjective(OBJECTIVE);
        if (obj == null) obj = sb.registerNewObjective(OBJECTIVE, Criteria.DUMMY, net.kyori.adventure.text.Component.text("피해 숫자 색 번호"));
        last.clear();
    }

    /** heldSeries : 손에 든 무기 · 도구의 시리즈 (갑옷 · 주괴 · 바닐라면 null) */
    void update(Player p, String heldSeries) {
        if (obj == null) return;
        int n = heldSeries == null ? 0 : NO.getOrDefault(heldSeries, 0);
        Integer prev = last.put(p.getUniqueId(), n);
        if (prev == null || prev != n) obj.getScore(p.getName()).setScore(n);
    }

    void forget(Player p) {
        last.remove(p.getUniqueId());
    }
}
