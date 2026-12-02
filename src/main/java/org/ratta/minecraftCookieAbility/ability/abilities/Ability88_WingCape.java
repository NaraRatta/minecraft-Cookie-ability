package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 88번 - 날개 시험 1 (겉날개) [앉기 + F] 날개 달기 · 떼기 (Claude, 2026-12-02, 시험용 · 기술 없음)
 *   가슴 칸 장비의 겉모습만 auric:light_wings (겉날개 층) 로 속여서 보냄. 실제 장비는 안 바뀜
 *   다는 동안 흉갑 모습은 안 보임, 활공할 때만 펼쳐짐 (바닐라 겉날개 동작)
 */
public class Ability88_WingCape implements Ability, Listener {

    private static final long RESEND_TICKS = 10;                 // 갑옷 갱신 · 새로 온 사람에게 다시 보내기 — 임의로 정한 값

    private final Set<UUID> on = new HashSet<>();

    public Ability88_WingCape(MinecraftCookieAbility plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID id : on) {
                Player p = Bukkit.getPlayer(id);
                if (p != null) send(p, fake(p));
            }
        }, 1L, RESEND_TICKS);
    }

    @Override
    public int id() {
        return 88;
    }

    @Override
    public String name() {
        return "날개 시험 1 (겉날개)";
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (on.contains(player.getUniqueId())) {
            off(player.getUniqueId());
        } else {
            on.add(player.getUniqueId());
            send(player, fake(player));
        }
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_ELYTRA, 1f, 1.4f);
        return true;
    }

    /** 입고 있는 가슴 장비의 복사본 (없으면 종이) 에 날개 겉모습만 */
    private static ItemStack fake(Player p) {
        ItemStack worn = p.getInventory().getChestplate();
        ItemStack it = worn == null || worn.isEmpty() ? new ItemStack(Material.PAPER) : worn.clone();
        it.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(EquipmentSlot.CHEST).assetId(Key.key("auric", "light_wings")).build());
        return it;
    }

    private static void send(Player p, ItemStack it) {
        p.sendEquipmentChange(p, EquipmentSlot.CHEST, it);
        for (Player v : p.getTrackedBy()) v.sendEquipmentChange(p, EquipmentSlot.CHEST, it);
    }

    private void off(UUID uuid) {
        if (!on.remove(uuid)) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p == null) return;
        ItemStack worn = p.getInventory().getChestplate();
        send(p, worn == null ? ItemStack.empty() : worn);
        p.updateInventory();
    }

    @Override
    public void clear(UUID uuid) {
        off(uuid);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        for (UUID id : new HashSet<>(on)) off(id);
    }
}
