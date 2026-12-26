package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Vector;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * 이동 잔상 공용 (2026-12-26, 107번부터) — 지나온 길에 거리마다 내 모습을 하나씩 남김 (시간이 아니라 거리 기준)
 *   AfterImage t = new AfterImage(plugin, p, 간격m, 유지 틱);   // 이동 시작
 *   t.step();                                                   // 매 틱
 * 지금 모습 = 불투명 마네킹 (스킨 · 장비 그대로). 반투명 (75% → 0%) 은 리소스팩 셰이더가 필요 → spawn() 만 바꾸면 됨 (HANDOFF 6번 "이동 잔상")
 * 겉모습뿐 : 능력 · 공격에 안 맞고 부딪히지 않음. 1인칭 시야를 가리지 않게 내가 CLEAR 만큼 벗어난 뒤에 나타남
 */
public final class AfterImage {

    private static final double CLEAR = 1.1;                 // 내 몸에서 이만큼 떨어진 자리부터 — 임의로 정한 값
    private static final double JUMP = 8;                    // 한 틱에 이보다 멀면 순간이동 (잔상 X)
    private static final Set<Mannequin> live = new HashSet<>();

    private final JavaPlugin plugin;
    private final Player p;
    private final double gap;
    private final int life;
    private final Deque<Location> waiting = new ArrayDeque<>();
    private Location last;
    private double since;                                    // 마지막 잔상 자리에서 지금까지 온 거리

    public AfterImage(JavaPlugin plugin, Player p, double gap, int life) {
        this.plugin = plugin;
        this.p = p;
        this.gap = Math.max(0.3, gap);
        this.life = Math.max(1, life);
        this.last = p.getLocation();
        waiting.add(last.clone());                           // 출발한 자리에도 하나
    }

    public void step() {
        Location now = p.getLocation();
        if (now.getWorld() != last.getWorld()) {
            waiting.clear();
            last = now;
            return;
        }
        Vector move = now.toVector().subtract(last.toVector());
        double len = move.length();
        if (len > JUMP) {
            waiting.clear();
            since = 0;
        } else if (len > 1e-4) {
            Vector unit = move.multiply(1 / len);
            double at = gap - since;
            while (at <= len) {
                Location l = last.clone().add(unit.clone().multiply(at));
                l.setYaw(now.getYaw());
                l.setPitch(now.getPitch());
                waiting.add(l);
                at += gap;
            }
            since = len - (at - gap);
        }
        last = now;
        while (!waiting.isEmpty() && waiting.peek().distanceSquared(now) >= CLEAR * CLEAR) spawn(waiting.poll());
    }

    private void spawn(Location at) {
        Mannequin m = AbilityUtil.spawnClone(p, at);
        m.addScoreboardTag(AbilityUtil.DECOY_TAG);
        m.setCollidable(false);
        m.setGravity(false);
        live.add(m);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            m.remove();
            live.remove(m);
        }, life);
    }

    /** 플러그인 종료 */
    public static void removeAll() {
        for (Mannequin m : live) m.remove();
        live.clear();
    }
}
