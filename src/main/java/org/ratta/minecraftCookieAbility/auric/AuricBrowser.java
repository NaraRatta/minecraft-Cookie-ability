package org.ratta.minecraftCookieAbility.auric;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * /wepon-give inventory (인벤토리) : auric 아이템 전부를 보는 54칸 창 (2026-12-01)
 *   위 5줄 = 아이템 45개씩 (시리즈 순서 : 주괴 → 무기 · 도구 → 갑옷, 마지막에 운석 · 편지 등 나머지)
 *   맨 아래 줄 = ◀ 이전 · 페이지 n/m · 다음 ▶
 *   아이템 클릭 = 1개 받기, 앉기(Shift) + 클릭 = 한 묶음 (최대 쌓기 수) 받기. 창 안 아이템은 그대로 남음
 */
public final class AuricBrowser implements InventoryHolder, Listener {

    private static final int ROWS = 6, PER_PAGE = 45;
    private static final int PREV = 45, INFO = 49, NEXT = 53;
    private static final String[] SERIES = {"star", "amethyst", "echo", "resin", "tear", "frost", "prismarine", "jade", "magma",
            "cherry", "berry", "moon", "slime", "honey", "wheat", "carrot", "quartz", "lapis"};
    private static final String[] KINDS = {"ingot", "sword", "greatsword", "darksword", "lightsword", "axe", "spear", "bow", "crossbow",
            "pickaxe", "shovel", "hoe", "helmet", "chestplate", "leggings", "boots"};

    private static boolean registered;

    private final List<String> names;
    private final Inventory inv;
    private int page;

    private AuricBrowser(List<String> names) {
        this.names = names;
        this.inv = Bukkit.createInventory(this, ROWS * 9, Component.text("Auric 아이템"));
    }

    @Override
    public Inventory getInventory() {
        return inv;
    }

    public static void open(Player p) {
        if (!registered) {
            registered = true;
            JavaPlugin pl = JavaPlugin.getProvidingPlugin(AuricBrowser.class);
            pl.getServer().getPluginManager().registerEvents(new AuricBrowser(List.of()), pl);
        }
        AuricBrowser b = new AuricBrowser(order());
        b.render();
        p.openInventory(b.inv);
    }

    /** 보여줄 순서 : 시리즈마다 주괴 → 무기 · 도구 → 갑옷, 그 뒤 나머지 (운석 · 편지 · 달의 주괴 등) */
    private static List<String> order() {
        Set<String> all = new LinkedHashSet<>(AuricRecipes.names());
        List<String> out = new ArrayList<>();
        for (String s : SERIES) {
            for (String k : KINDS) {
                String n = AuricCommands.itemName(s, k);
                if (n != null && all.remove(n)) out.add(n);
            }
            // 이 시리즈의 다른 아이템 (위 종류에 없는 것)
            for (String n : new ArrayList<>(all)) {
                if (n.startsWith(s + "_")) {
                    all.remove(n);
                    out.add(n);
                }
            }
        }
        out.addAll(all);
        return out;
    }

    private int pages() {
        return Math.max(1, (names.size() + PER_PAGE - 1) / PER_PAGE);
    }

    private void render() {
        inv.clear();
        int start = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && start + i < names.size(); i++) {
            ItemStack it = AuricRecipes.item(names.get(start + i));
            if (it != null) inv.setItem(i, it);
        }
        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "));
        for (int s = PER_PAGE; s < ROWS * 9; s++) inv.setItem(s, filler);
        if (page > 0) inv.setItem(PREV, button(Material.ARROW, Component.text("◀ 이전 페이지", NamedTextColor.YELLOW)));
        if (page < pages() - 1) inv.setItem(NEXT, button(Material.ARROW, Component.text("다음 페이지 ▶", NamedTextColor.YELLOW)));
        inv.setItem(INFO, button(Material.PAPER, Component.text("페이지 " + (page + 1) + " / " + pages(), NamedTextColor.WHITE)));
    }

    private static ItemStack button(Material m, Component name) {
        ItemStack b = new ItemStack(m);
        ItemMeta meta = b.getItemMeta();
        meta.itemName(name);
        b.setItemMeta(meta);
        return b;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof AuricBrowser b)) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        boolean top = e.getClickedInventory() == e.getView().getTopInventory();
        // 내 인벤토리 쪽 일반 클릭은 허용, 창으로 옮기기 (Shift · 모으기) 는 막음
        if (!top) {
            if (e.isShiftClick() || e.getClick().name().contains("DOUBLE")) e.setCancelled(true);
            return;
        }
        e.setCancelled(true);
        int slot = e.getRawSlot();
        if (slot == PREV && b.page > 0) {
            b.page--;
            b.render();
            p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.2f);
            return;
        }
        if (slot == NEXT && b.page < b.pages() - 1) {
            b.page++;
            b.render();
            p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.7f, 1.2f);
            return;
        }
        if (slot >= PER_PAGE) return;
        int idx = b.page * PER_PAGE + slot;
        if (idx >= b.names.size()) return;
        ItemStack it = AuricRecipes.item(b.names.get(idx));
        if (it == null) return;
        it.setAmount(e.isShiftClick() ? it.getMaxStackSize() : 1);
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.5f, 1.4f);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof AuricBrowser)) return;
        int topSize = e.getView().getTopInventory().getSize();
        for (int s : e.getRawSlots()) {
            if (s < topSize) {
                e.setCancelled(true);
                return;
            }
        }
    }
}
