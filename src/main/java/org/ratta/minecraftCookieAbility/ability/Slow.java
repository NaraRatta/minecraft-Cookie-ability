package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 대상 이동 속도 감소 공용 관리 (2026-12-03, 91번부터)
 *   Slow.init(plugin)                          // 능력 생성자에서 한 번
 *   Slow.apply(대상, "출처", 0.25, 밀리초)      // 속도 25% (= 75% 감소). 같은 출처는 새 값으로
 *   Slow.clear(대상, "출처")
 *
 * 여러 능력이 겹치면 가장 강한 것 하나만 적용하고, 하나가 끝나도 나머지는 그대로.
 * 플레이어 = PlayerSpeed.slow (시야 변화 X, 공중에서도 느림), 몹 = MOVEMENT_SPEED 속성
 */
public final class Slow implements Listener {

    private record Entry(double mult, long until) {}

    private static final class Target {
        LivingEntity e;
        final Map<String, Entry> entries = new HashMap<>();
        double now = 1;
    }

    private static final String SOURCE = "slow";
    private static Slow instance;
    private static JavaPlugin plugin;
    private static NamespacedKey key;
    private static final Map<UUID, Target> targets = new HashMap<>();

    private Slow() {
    }

    public static void init(JavaPlugin p) {
        if (instance != null) return;
        plugin = p;
        key = new NamespacedKey(p, "slow");
        instance = new Slow();
        PlayerSpeed.init(p);
        p.getServer().getPluginManager().registerEvents(instance, p);
        Bukkit.getScheduler().runTaskTimer(p, Slow::tick, 1L, 1L);
    }

    public static void apply(LivingEntity e, String source, double mult, long ms) {
        if (e == null || e.isDead() || ms <= 0 || AbilityUtil.isCcImmune(e)) return;
        ms = Cc.ms(e, Cc.Type.SLOW, ms);                    // CC 중앙 관리
        if (ms <= 0) return;
        Target t = targets.computeIfAbsent(e.getUniqueId(), k -> new Target());
        t.e = e;
        t.entries.put(source, new Entry(mult, System.currentTimeMillis() + ms));
        update(t);
    }

    public static void clear(LivingEntity e, String source) {
        Target t = targets.get(e.getUniqueId());
        if (t == null || t.entries.remove(source) == null) return;
        update(t);
        if (t.entries.isEmpty()) targets.remove(e.getUniqueId());
    }

    /** 모든 출처 (정화). @return 걸려 있었으면 true */
    static boolean clearAll(LivingEntity e) {
        boolean had = targets.containsKey(e.getUniqueId());
        drop(e);
        return had;
    }

    private static void update(Target t) {
        double m = 1;
        for (Entry en : t.entries.values()) m = Math.min(m, en.mult());
        if (Unstoppable.is(t.e)) m = 1;                     // 저지불가 = 멈춰 둠 (시간은 흐름)
        if (m == t.now) return;
        t.now = m;
        if (t.e instanceof Player p) {
            if (m < 1) PlayerSpeed.slow(p, SOURCE, m);
            else PlayerSpeed.clear(p, SOURCE);
            return;
        }
        AttributeInstance a = t.e.getAttribute(Attribute.MOVEMENT_SPEED);
        if (a == null) return;
        a.removeModifier(key);
        if (m < 1) a.addTransientModifier(new AttributeModifier(key, m - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    static void refresh(LivingEntity e) {
        Target t = targets.get(e.getUniqueId());
        if (t != null) update(t);
    }

    private static void tick() {
        if (targets.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Target> en : new ArrayList<>(targets.entrySet())) {
            Target t = en.getValue();
            if (t.entries.values().removeIf(x -> now >= x.until())) update(t);
            if (t.entries.isEmpty() || !(t.e instanceof Player) && !t.e.isValid()) targets.remove(en.getKey());
        }
    }

    private static void drop(Entity e) {
        Target t = targets.remove(e.getUniqueId());
        if (t == null) return;
        t.entries.clear();
        update(t);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        drop(event.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        drop(event.getPlayer());
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Target t : new ArrayList<>(targets.values())) drop(t.e);
    }
}
