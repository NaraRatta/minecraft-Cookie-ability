package org.ratta.minecraftCookieAbility.ability;

import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.AttackRange;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 날개 활공 중 무기 좌클릭 = 창 찌르기 (2026-12-09 사용자, 88 · 89 · 99 · 100 공통 — WingFlight 가 want() 를 부름)
 *   같은 재질 창의 찌르기 손동작 (ATTACK_ANIMATION) · 찌르기 판정 (PIERCING_WEAPON + MINIMUM_ATTACK_CHARGE) 을 복사,
 *   사거리 (ATTACK_RANGE) = 내 공격 사거리 × 1.5, 최소 0
 *   진짜 아이템에 붙이므로 PDC 로 표시 → 활공이 끝나거나 · 손에서 벗어나거나 · 창이 열리거나 · 땅에 떨어지면 바로 원래대로
 *   이미 그 부품이 따로 붙은 무기 (데이터팩 · 다른 능력 무기) 는 건드리지 않음
 *   ※ 창 찌르기를 허공에 쓰면 서버에 좌클릭 신호가 오지 않음 → 능력의 좌클릭 기술과 겹치지 않음 (대신 감지도 못 함)
 */
public final class GlideStab implements Listener {

    public static final double REACH_MULT = 1.5;                 // 사용자
    private static final List<DataComponentType> PARTS = List.of(DataComponentTypes.ATTACK_ANIMATION,
            DataComponentTypes.PIERCING_WEAPON, DataComponentTypes.MINIMUM_ATTACK_CHARGE, DataComponentTypes.ATTACK_RANGE);

    private static NamespacedKey key, oldKey;
    private static final Map<UUID, Integer> wantTick = new HashMap<>();
    private static boolean started;
    private static Plugin owner;

    private GlideStab() {
    }

    public static void init(Plugin plugin) {
        if (started) return;
        started = true;
        owner = plugin;
        key = new NamespacedKey(plugin, "glide_stab");
        oldKey = new NamespacedKey(plugin, "lightwing_spear");      // 없앤 89 창술 (2026-12-09) 이 남긴 검도 정리
        Bukkit.getPluginManager().registerEvents(new GlideStab(), plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, GlideStab::tick, 1L, 1L);
    }

    /** 활공 중 무기 좌클릭 = 창 찌르기 (근접 무기 · 철퇴) — 임의로 정한 범위 */
    public static boolean stabbable(ItemStack it) {
        return it != null && (AbilityUtil.isMeleeWeapon(it) || it.getType() == Material.MACE);
    }

    /** 이번 틱에 이 사람 손의 무기를 창 찌르기로 (WingFlight 가 매 틱 부름) */
    public static void want(Player p) {
        wantTick.put(p.getUniqueId(), Bukkit.getCurrentTick());
    }

    private static boolean marked(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return false;
        var pdc = it.getItemMeta().getPersistentDataContainer();
        return pdc.has(key) || pdc.has(oldKey);
    }

    private static double reach(Player p) {
        AttributeInstance r = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        return r == null ? 3 : r.getValue();
    }

    /** 같은 재질의 창 (없으면 철 창) */
    private static ItemStack spearFor(Material m) {
        String n = m.name();
        for (String tier : new String[]{"WOODEN", "STONE", "COPPER", "IRON", "GOLDEN", "DIAMOND", "NETHERITE"})
            if (n.startsWith(tier + "_")) return new ItemStack(Material.valueOf(tier + "_SPEAR"));
        return new ItemStack(Material.IRON_SPEAR);
    }

    private static boolean apply(ItemStack it, float max) {
        for (DataComponentType t : PARTS) if (it.isDataOverridden(t)) return false;
        ItemStack spear = spearFor(it.getType());
        it.copyDataFrom(spear, t -> t == DataComponentTypes.ATTACK_ANIMATION || t == DataComponentTypes.PIERCING_WEAPON
                || t == DataComponentTypes.MINIMUM_ATTACK_CHARGE);
        AttackRange base = spear.getData(DataComponentTypes.ATTACK_RANGE);
        AttackRange.Builder range = AttackRange.attackRange().minReach(0f).maxReach(max)
                .minCreativeReach(0f).maxCreativeReach(Math.max(max, base == null ? max : base.maxCreativeReach()));
        if (base != null) range.hitboxMargin(base.hitboxMargin()).mobFactor(base.mobFactor());
        it.setData(DataComponentTypes.ATTACK_RANGE, range.build());
        it.editPersistentDataContainer(pdc -> pdc.set(key, PersistentDataType.FLOAT, max));
        return true;
    }

    private static void strip(ItemStack it) {
        for (DataComponentType t : PARTS) it.resetData(t);
        it.editPersistentDataContainer(pdc -> {
            pdc.remove(key);
            pdc.remove(oldKey);
        });
    }

    private static void tick() {
        int now = Bukkit.getCurrentTick();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Integer w = wantTick.get(p.getUniqueId());
            boolean want = w != null && now - w <= 1
                    && p.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING;
            if (w != null && now - w > 1) wantTick.remove(p.getUniqueId());
            PlayerInventory inv = p.getInventory();
            int held = inv.getHeldItemSlot();
            float max = (float) (reach(p) * REACH_MULT);
            for (int i = 0; i < inv.getSize(); i++) {
                ItemStack it = inv.getItem(i);
                if (it == null) continue;
                if (want && i == held && stabbable(it)) {
                    Float had = it.hasItemMeta() ? it.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.FLOAT) : null;
                    if (had != null && Math.abs(had - max) < 0.01) continue;
                    if (marked(it)) strip(it);
                    if (apply(it, max)) inv.setItem(i, it);
                } else if (marked(it)) {
                    strip(it);
                    inv.setItem(i, it);
                }
            }
            ItemStack cursor = p.getItemOnCursor();
            if (marked(cursor)) {
                strip(cursor);
                p.setItemOnCursor(cursor);
            }
        }
    }

    /** 떨어뜨리거나 죽어서 땅에 생긴 아이템도 원래대로 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onItemSpawn(ItemSpawnEvent event) {
        ItemStack it = event.getEntity().getItemStack();
        if (marked(it)) {
            strip(it);
            event.getEntity().setItemStack(it);
        }
    }

    /** 상자 등을 열면 바로 원래대로 (창 부품이 붙은 채 옮겨지지 않게) */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player p) stripAll(p);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != owner) return;
        for (Player p : Bukkit.getOnlinePlayers()) stripAll(p);
    }

    private static void stripAll(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (marked(it)) {
                strip(it);
                inv.setItem(i, it);
            }
        }
    }
}
