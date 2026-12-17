package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 성유물 이동속도 (2026-12-18, 메뉴 플러그인 cookie-menu 의 성유물) — 스코어보드 stat_move_speed (% × 100)
 *   작업 규칙 13 : 이속 속성이 아니라 PlayerSpeed (setWalkSpeed) 로 → 시야가 안 변함. 출처 "relic", 1초마다 확인
 */
public final class RelicSpeed {

    private static final String SOURCE = "relic";
    private static final Map<UUID, Integer> last = new HashMap<>();

    private RelicSpeed() {
    }

    public static void init(JavaPlugin plugin) {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                int v = (int) Math.round(StatBridge.rawStat(p, "stat_move_speed") * 10);   // 0.1% 단위
                Integer before = last.get(p.getUniqueId());
                boolean has = PlayerSpeed.has(p, SOURCE);
                if (v == 0) {
                    if (has) PlayerSpeed.clear(p, SOURCE);
                    last.remove(p.getUniqueId());
                } else if (!has || before == null || before != v) {
                    PlayerSpeed.set(p, SOURCE, Math.max(0.1, 1 + v / 1000.0), 1, false);
                    last.put(p.getUniqueId(), v);
                }
            }
            last.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
        }, 40L, 20L);
    }
}
