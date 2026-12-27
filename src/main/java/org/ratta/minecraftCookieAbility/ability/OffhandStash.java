package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * 무장하는 동안 왼손 아이템을 보관하고 왼손 무기를 쥐여 줌 (107 리볼버에서 나눔 2026-12-28, 108 개틀링).
 * PDC 에도 저장해서 서버가 갑자기 꺼져도 접속할 때 돌려받음. onJoin · onDeath 는 능력 쪽 이벤트에서 부를 것
 */
public final class OffhandStash {

    private final NamespacedKey item, mark;
    private final Predicate<ItemStack> weapon;
    private final Map<UUID, ItemStack[]> saved = new HashMap<>();             // 칸 하나짜리 (null = 빈손)

    public OffhandStash(Plugin plugin, String prefix, Predicate<ItemStack> weapon) {
        item = new NamespacedKey(plugin, prefix + "_offhand");
        mark = new NamespacedKey(plugin, prefix + "_offhand_saved");
        this.weapon = weapon;
    }

    public boolean holding(Player p) {
        return saved.containsKey(p.getUniqueId());
    }

    public void take(Player p, ItemStack gun) {
        if (holding(p)) return;
        PlayerInventory inv = p.getInventory();
        ItemStack off = inv.getItemInOffHand();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        ItemStack keep = off.getType().isAir() ? null : off.clone();
        saved.put(p.getUniqueId(), new ItemStack[]{keep});
        if (keep != null) pdc.set(item, PersistentDataType.BYTE_ARRAY, keep.serializeAsBytes());
        else pdc.remove(item);
        pdc.set(mark, PersistentDataType.BYTE, (byte) 1);
        inv.setItemInOffHand(gun);
    }

    public void give(Player p) {
        ItemStack[] s = saved.remove(p.getUniqueId());
        if (s == null) return;
        PlayerInventory inv = p.getInventory();
        if (weapon.test(inv.getItemInOffHand())) inv.setItemInOffHand(null);
        if (s[0] != null) {
            if (inv.getItemInOffHand().getType().isAir()) inv.setItemInOffHand(s[0]);
            else HotbarStash.giveOrDrop(p, s[0]);
        }
        clearPdc(p);
    }

    /** 서버가 갑자기 꺼졌던 경우 */
    public void onJoin(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (!pdc.has(mark, PersistentDataType.BYTE)) return;
        byte[] bytes = pdc.get(item, PersistentDataType.BYTE_ARRAY);
        saved.put(p.getUniqueId(), new ItemStack[]{bytes == null ? null : ItemStack.deserializeBytes(bytes)});
        give(p);
    }

    /** 죽을 때 : 왼손 무기 대신 보관한 아이템 (LOWEST = CombatStance 의 정리보다 먼저) */
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        if (!holding(p)) return;
        if (event.getKeepInventory()) {
            give(p);
            return;
        }
        ItemStack keep = saved.remove(p.getUniqueId())[0];
        event.getDrops().removeIf(weapon);
        p.getInventory().setItemInOffHand(null);
        if (keep != null) event.getDrops().add(keep);
        clearPdc(p);
    }

    private void clearPdc(Player p) {
        p.getPersistentDataContainer().remove(item);
        p.getPersistentDataContainer().remove(mark);
    }
}
