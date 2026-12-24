package org.ratta.minecraftCookieAbility.stat;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import org.ratta.minecraftCookieAbility.ability.Unstoppable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * 시간제 스탯 효과 (2026-11-17) — 여러 효과 (Auric 시리즈 · 능력) 가 같은 스탯을 건드려도 서로 지우지 않도록 한곳에서 관리.
 *
 * apply(대상, 스탯, 출처, 값, 연산, 시간) : 출처 (source) 마다 속성 수정자 하나 (키 = 플러그인:stat_<출처>).
 *   같은 대상 · 스탯 · 출처로 다시 걸면 "더 센 값" 과 "더 늦게 끝나는 시각" 을 남김 (합치지 않음).
 *   다른 출처끼리는 따로 더해짐 (마크 속성 규칙).
 * 끝나는 시각이 지나거나, 대상이 죽거나 나가면 (플레이어) 수정자를 지움 → 저장 파일에 남지 않음.
 * 플러그인이 꺼질 때 clearAll().
 *
 * 쓰는 곳 : 꿀 시리즈 (때린 플레이어 공격속도 −0.1 × 스택, 1.5초)
 */
public final class StatEffects implements Listener {

    private record Key(UUID id, Attribute attr, String source) {}

    private static final class Eff {
        LivingEntity e;
        NamespacedKey key;
        double amount;
        AttributeModifier.Operation op;
        long until;
    }

    private static JavaPlugin plugin;
    private static BukkitTask task;
    private static final Map<Key, Eff> ACTIVE = new HashMap<>();

    private StatEffects() {}

    public static void init(JavaPlugin p) {
        if (plugin != null) return;
        plugin = p;
        Bukkit.getPluginManager().registerEvents(new StatEffects(), p);
        task = Bukkit.getScheduler().runTaskTimer(p, StatEffects::tick, 2, 2);
    }

    public static void shutdown() {
        clearAll();
        if (task != null) task.cancel();
        task = null;
        plugin = null;
    }

    /** source : 영문 소문자 · 숫자 · _ (예 "auric_honey") */
    public static void apply(LivingEntity e, Attribute attr, String source, double amount,
                             AttributeModifier.Operation op, long durationMs) {
        if (plugin == null || e == null || !e.isValid()) return;
        if (amount < 0 && Unstoppable.is(e)) return;         // 저지불가
        AttributeInstance inst = e.getAttribute(attr);
        if (inst == null) return;
        Key k = new Key(e.getUniqueId(), attr, source);
        long until = System.currentTimeMillis() + durationMs;
        Eff f = ACTIVE.get(k);
        if (f == null) {
            f = new Eff();
            f.e = e;
            f.key = new NamespacedKey(plugin, "stat_" + source);
            f.amount = amount;
            f.op = op;
            f.until = until;
            ACTIVE.put(k, f);
        } else {
            if (Math.abs(amount) > Math.abs(f.amount)) f.amount = amount;
            f.until = Math.max(f.until, until);
            f.op = op;
            f.e = e;
        }
        inst.removeModifier(f.key);
        inst.addModifier(new AttributeModifier(f.key, f.amount, f.op));
    }

    /** 남은 시간 (ms), 없으면 0 */
    public static long remaining(LivingEntity e, Attribute attr, String source) {
        Eff f = ACTIVE.get(new Key(e.getUniqueId(), attr, source));
        return f == null ? 0 : Math.max(0, f.until - System.currentTimeMillis());
    }

    public static void clear(LivingEntity e, Attribute attr, String source) {
        Eff f = ACTIVE.remove(new Key(e.getUniqueId(), attr, source));
        if (f != null) remove(f, attr);
    }

    /** 깎는 효과만 지우기 (정화). @return 있었으면 true */
    public static boolean clearHarmful(LivingEntity e) {
        return ACTIVE.entrySet().removeIf(en -> {
            if (!en.getKey().id().equals(e.getUniqueId()) || en.getValue().amount >= 0) return false;
            remove(en.getValue(), en.getKey().attr());
            return true;
        });
    }

    public static void clearAll() {
        for (Map.Entry<Key, Eff> en : ACTIVE.entrySet()) remove(en.getValue(), en.getKey().attr());
        ACTIVE.clear();
    }

    private static void clearEntity(UUID id) {
        Iterator<Map.Entry<Key, Eff>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Key, Eff> en = it.next();
            if (Objects.equals(en.getKey().id(), id)) {
                remove(en.getValue(), en.getKey().attr());
                it.remove();
            }
        }
    }

    private static void remove(Eff f, Attribute attr) {
        AttributeInstance inst = f.e.getAttribute(attr);
        if (inst != null) inst.removeModifier(f.key);
    }

    /** 저지불가 시작 = 깎는 효과를 잠깐 떼기, 끝 = 아직 남은 것을 다시 */
    public static void refresh(LivingEntity e) {
        long ms = System.currentTimeMillis();
        for (Map.Entry<Key, Eff> en : ACTIVE.entrySet()) {
            Eff f = en.getValue();
            if (!en.getKey().id().equals(e.getUniqueId()) || f.amount >= 0) continue;
            remove(f, en.getKey().attr());
            AttributeInstance inst = f.e.getAttribute(en.getKey().attr());
            if (inst != null && f.until > ms && !Unstoppable.is(e)) inst.addModifier(new AttributeModifier(f.key, f.amount, f.op));
        }
    }

    private static void tick() {
        long ms = System.currentTimeMillis();
        Iterator<Map.Entry<Key, Eff>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Key, Eff> en = it.next();
            Eff f = en.getValue();
            if (f.until <= ms || !f.e.isValid()) {
                remove(f, en.getKey().attr());
                it.remove();
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        clearEntity(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        clearEntity(e.getEntity().getUniqueId());
    }
}
