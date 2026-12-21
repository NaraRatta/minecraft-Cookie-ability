package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 애드온 (돌파 비슷한 것, 2026-12-22 사용자) — 능력마다 최대 12개, 켜는 건 2개까지. 3개째를 켜면 먼저 켠 것이 꺼짐
 *   켠 것 = 플레이어 저장 데이터 addon_on_<능력 번호> (켠 순서) → 캐릭터별 · 능력별로 따로 기억
 *   바꿀 수 있는 때 = 최근에 때리거나 맞지 않음 · 능력을 쓰는 중이 아님 · 쿨타임 4칸이 모두 0
 *   지금은 시험용이라 만들어 둔 애드온이 모두 열려 있음 (opened)
 */
public final class AddOns implements Listener {

    public static final int SLOTS = 12, MAX_ON = 2;
    private static final Patch.Val COMBAT = Patch.of(0, "addon", "addon_combat", 5.0, "때리거나 맞은 뒤 애드온을 못 바꾸는 시간 (초)");

    private static MinecraftCookieAbility plugin;
    private static final Map<UUID, Long> combat = new HashMap<>();

    private AddOns() {
    }

    static void init(JavaPlugin p) {
        if (plugin != null) return;
        plugin = (MinecraftCookieAbility) p;
        p.getServer().getPluginManager().registerEvents(new AddOns(), p);
    }

    private static NamespacedKey key(int ability) {
        return new NamespacedKey(plugin, "addon_on_" + ability);
    }

    /** 켠 순서대로 */
    private static int[] active(Player p, int ability) {
        int[] a = p.getPersistentDataContainer().get(key(ability), PersistentDataType.INTEGER_ARRAY);
        return a == null ? new int[0] : a;
    }

    /** 이 능력의 index 번째 (0부터) 애드온이 켜져 있는지 */
    public static boolean on(Player p, int ability, int index) {
        for (int i : active(p, ability)) if (i == index) return true;
        return false;
    }

    /** 열린 개수. 시험용 = 만들어 둔 것 전부 (여는 방법이 정해지면 여기만 바꿈) */
    public static int opened(Player p, Ability ability) {
        return ability.addOns().size();
    }

    /** 지금 바꿀 수 없는 까닭 (바꿀 수 있으면 null) */
    public static String blocked(Player p) {
        Long at = combat.get(p.getUniqueId());
        if (at != null && System.currentTimeMillis() - at < COMBAT.d() * 1000) return "전투 중";
        AbilityManager m = plugin.getAbilityManager();
        Ability a = m.getAbility(p);
        if (AbilityUtil.isStashed(p) || a != null && a.inUse(p)) return "능력을 쓰는 중";
        for (Cool c : Cool.values()) if (m.get(p, c) > 0) return "쿨타임 중";
        return null;
    }

    /** 켜기 · 끄기. @return 바뀌었으면 true */
    public static boolean toggle(Player p, int index) {
        Ability a = plugin.getAbilityManager().getAbility(p);
        if (a == null || index < 0 || index >= opened(p, a) || blocked(p) != null) return false;
        List<Integer> on = new java.util.ArrayList<>(Arrays.stream(active(p, a.id())).boxed().toList());
        if (!on.remove((Integer) index)) {
            on.add(index);
            while (on.size() > MAX_ON) on.removeFirst();
        }
        p.getPersistentDataContainer().set(key(a.id()), PersistentDataType.INTEGER_ARRAY, on.stream().mapToInt(i -> i).toArray());
        return true;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        long now = System.currentTimeMillis();
        if (event.getEntity() instanceof Player p) combat.put(p.getUniqueId(), now);
        Entity by = event.getDamageSource().getCausingEntity();
        if (by instanceof Player p) combat.put(p.getUniqueId(), now);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        combat.remove(event.getPlayer().getUniqueId());
    }
}
