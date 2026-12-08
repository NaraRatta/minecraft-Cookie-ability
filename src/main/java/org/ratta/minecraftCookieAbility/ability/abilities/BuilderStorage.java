package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.ratta.minecraftCookieAbility.ability.HotbarStash;

import java.text.Collator;
import org.ratta.minecraftCookieAbility.ability.KoreanNames;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** 빌더의 재료 창고. 창고 원본은 캐시에 두고, 화면에 보여주는 복사본에만 99개 설정을 붙인다. */
final class BuilderStorage implements Listener {
    private static final int STORAGE_COUNT = 2;
    private static final int PAGES = 10;
    private static final int PAGE_ITEMS = 45;
    private static final int VIEW_SIZE = 54;
    private static final int LEGACY_SIZE = 54;
    private static final int CAPACITY = PAGES * PAGE_ITEMS;
    private static final int MATERIAL_STACK = 99;
    private static final int PREVIOUS = PAGE_ITEMS, NEXT = VIEW_SIZE - 1;
    private static final String RECENT_PREFIX = "builder_store_used_";

    private enum Sort {
        CATEGORY(Material.BRICKS, "종류별", "종류를 묶고 각 종류 안에서 아이템 ID 순으로 정렬", "종류 순", "역순"),
        AMOUNT(Material.COMPARATOR, "개수순", "같은 재료 종류의 전체 개수로 정렬", "많은 것 먼저", "적은 것 먼저"),
        KOREAN(Material.NAME_TAG, "가나다순", "한글 이름 가나다순 (붙인 이름이 있으면 그 이름)", "가나다순", "역순"),
        ID(Material.BOOK, "abcd순", "아이템 ID로 정렬", "abcd순", "역순"),
        RECENT(Material.CLOCK, "최근 사용순", "넣거나 꺼내거나 건축에 쓴 시각으로 정렬", "최근 사용 먼저", "오래된 사용 먼저"),
        SPECIAL(Material.ENCHANTED_BOOK, "특수 아이템 먼저", "이름·마법 부여·모델·설명·플러그인 정보가 붙은 아이템으로 구분", "특수 아이템 먼저", "일반 아이템 먼저"),
        PICK(Material.COMPASS, "특정 아이템 먼저", "창고에서 고른 재료 종류를 맨 앞으로 이동", "", "");

        final Material icon;
        final String name, description, forward, reverse;

        Sort(Material icon, String name, String description, String forward, String reverse) {
            this.icon = icon;
            this.name = name;
            this.description = description;
            this.forward = forward;
            this.reverse = reverse;
        }
    }

    private static final Sort[] SORTS = Sort.values();

    /** 개수 1인 원본 아이템과 창고에 든 수량을 따로 보관한다. */
    private record Stock(ItemStack item, int amount) {
        static Stock of(ItemStack stack) {
            return stack == null || stack.isEmpty() ? null : new Stock(stack.asQuantity(1), stack.getAmount());
        }

        Stock withAmount(int count) {
            return count > 0 ? new Stock(item, count) : null;
        }
    }

    private static final class Warehouse {
        final Stock[] slots = new Stock[CAPACITY];
        Sort sort;
        boolean reversed;
        Material picked;
    }

    private static final class PlayerStorage {
        final Warehouse[] warehouses = {new Warehouse(), new Warehouse()};
        final Map<Material, Integer> plainCounts = new EnumMap<>(Material.class);
        final Map<Material, Long> recent = new EnumMap<>(Material.class);
        Page view;
    }

    private static final class Page implements InventoryHolder {
        final UUID owner;
        final int warehouse;
        Inventory inventory;
        int number;
        boolean picking;

        Page(UUID owner, int warehouse) {
            this.owner = owner;
            this.warehouse = warehouse;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final JavaPlugin plugin;
    private final Predicate<ItemStack> isButton;
    private final Map<UUID, PlayerStorage> players = new HashMap<>();
    private final NamespacedKey[][] legacyKeys = new NamespacedKey[STORAGE_COUNT][LEGACY_SIZE];
    private final NamespacedKey[][] itemKeys = new NamespacedKey[STORAGE_COUNT][CAPACITY];
    private final NamespacedKey[][] amountKeys = new NamespacedKey[STORAGE_COUNT][CAPACITY];
    private final Map<Material, NamespacedKey> recentKeys = new EnumMap<>(Material.class);
    private final Collator korean = Collator.getInstance(Locale.KOREAN);

    BuilderStorage(JavaPlugin plugin, Predicate<ItemStack> isButton) {
        this.plugin = plugin;
        this.isButton = isButton;
        for (int store = 0; store < STORAGE_COUNT; store++) {
            String prefix = "builder_store" + (store + 1) + "_";
            for (int i = 0; i < LEGACY_SIZE; i++) legacyKeys[store][i] = new NamespacedKey(plugin, prefix + i);
            for (int i = 0; i < CAPACITY; i++) {
                String slot = prefix + "p" + (i / PAGE_ITEMS + 1) + "_" + (i % PAGE_ITEMS);
                itemKeys[store][i] = new NamespacedKey(plugin, slot);
                amountKeys[store][i] = new NamespacedKey(plugin, slot + "_amount");
            }
        }
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    private PlayerStorage data(Player p) {
        return players.computeIfAbsent(p.getUniqueId(), id -> load(p.getPersistentDataContainer()));
    }

    private PlayerStorage load(PersistentDataContainer pdc) {
        PlayerStorage data = new PlayerStorage();
        String namespace = itemKeys[0][0].getNamespace();
        for (NamespacedKey key : pdc.getKeys()) {
            if (!key.getNamespace().equals(namespace) || !key.getKey().startsWith(RECENT_PREFIX)) continue;
            Material material = Material.matchMaterial(key.getKey().substring(RECENT_PREFIX.length()));
            Long timestamp = pdc.get(key, PersistentDataType.LONG);
            if (material != null && timestamp != null) data.recent.put(material, timestamp);
        }
        for (int store = 0; store < STORAGE_COUNT; store++) {
            Stock[] slots = data.warehouses[store].slots;
            for (int i = 0; i < CAPACITY; i++) {
                byte[] bytes = pdc.get(itemKeys[store][i], PersistentDataType.BYTE_ARRAY);
                if (bytes == null) continue;
                Stock stock = Stock.of(ItemStack.deserializeBytes(bytes));
                if (stock == null) continue;
                slots[i] = stock.withAmount(pdc.getOrDefault(amountKeys[store][i], PersistentDataType.INTEGER, stock.amount));
            }
            migrate(pdc, store, slots);
            for (Stock stock : slots) updateCount(data, stock, 1);
        }
        return data;
    }

    private void migrate(PersistentDataContainer pdc, int store, Stock[] slots) {
        Map<Integer, Stock> moved = new LinkedHashMap<>();
        List<NamespacedKey> oldKeys = new ArrayList<>();
        for (int i = 0; i < LEGACY_SIZE; i++) {
            NamespacedKey key = legacyKeys[store][i];
            byte[] bytes = pdc.get(key, PersistentDataType.BYTE_ARRAY);
            if (bytes == null) continue;
            oldKeys.add(key);
            Stock stock = Stock.of(ItemStack.deserializeBytes(bytes));
            if (stock == null) continue;
            int dest = i;
            if (slots[dest] != null) {
                dest = LEGACY_SIZE;
                while (dest < CAPACITY && slots[dest] != null) dest++;
                if (dest == CAPACITY) {
                    dest = 0;
                    while (dest < LEGACY_SIZE && slots[dest] != null) dest++;
                    if (dest == LEGACY_SIZE) throw new IllegalStateException("재료 창고에 이전 데이터를 옮길 빈 칸이 없습니다");
                }
            }
            slots[dest] = stock;
            moved.put(dest, stock);
        }
        moved.forEach((slot, stock) -> saveSlot(pdc, store, slot, null, stock));
        oldKeys.forEach(pdc::remove);
    }

    private void saveSlot(PersistentDataContainer pdc, int store, int slot, Stock old, Stock stock) {
        NamespacedKey key = itemKeys[store][slot];
        NamespacedKey amountKey = amountKeys[store][slot];
        if (stock == null) {
            pdc.remove(key);
            pdc.remove(amountKey);
            return;
        }
        // 바닐라 최대치 안에서 직렬화하고 초과한 스택의 실제 수량은 따로 저장한다.
        int max = stock.item.getMaxStackSize();
        int savedAmount = Math.min(stock.amount, max);
        if (old == null || !old.item.isSimilar(stock.item) || Math.min(old.amount, max) != savedAmount) {
            pdc.set(key, PersistentDataType.BYTE_ARRAY, stock.item.asQuantity(savedAmount).serializeAsBytes());
        }
        if (stock.amount > max) pdc.set(amountKey, PersistentDataType.INTEGER, stock.amount);
        else if (old == null || old.amount > old.item.getMaxStackSize()) pdc.remove(amountKey);
    }

    private static void updateCount(PlayerStorage data, Stock stock, int sign) {
        if (stock == null || stock.item.hasItemMeta()) return;
        Material type = stock.item.getType();
        int total = data.plainCounts.getOrDefault(type, 0) + sign * stock.amount;
        if (total == 0) data.plainCounts.remove(type);
        else data.plainCounts.put(type, total);
    }

    private boolean setSlot(Player p, PlayerStorage data, int store, int index, Stock stock, boolean render) {
        Stock[] slots = data.warehouses[store].slots;
        Stock old = slots[index];
        if (Objects.equals(old, stock)) return false;
        saveSlot(p.getPersistentDataContainer(), store, index, old, stock);
        updateCount(data, old, -1);
        slots[index] = stock;
        updateCount(data, stock, 1);
        Page page = data.view;
        if (render && page != null && page.warehouse == store && page.number == index / PAGE_ITEMS) {
            page.inventory.setItem(index % PAGE_ITEMS, display(stock));
        }
        return true;
    }

    int count(Player p, Material material) {
        return data(p).plainCounts.getOrDefault(material, 0);
    }

    /** 이름·인챈트 없는 아이템 종류별 창고 개수 (복사본) */
    Map<Material, Integer> counts(Player p) {
        return new EnumMap<>(data(p).plainCounts);
    }

    int take(Player p, Material material, int amount) {
        PlayerStorage data = data(p);
        int remaining = Math.min(amount, data.plainCounts.getOrDefault(material, 0));
        int fromStorage = remaining;
        for (int store = 0; store < STORAGE_COUNT && remaining > 0; store++) {
            Stock[] slots = data.warehouses[store].slots;
            for (int i = 0; i < CAPACITY && remaining > 0; i++) {
                Stock stock = slots[i];
                if (stock == null || stock.item.getType() != material || stock.item.hasItemMeta()) continue;
                int used = Math.min(stock.amount, remaining);
                setSlot(p, data, store, i, stock.withAmount(stock.amount - used), true);
                remaining -= used;
            }
        }
        return amount - fromStorage + remaining;
    }

    /** 마네킹이 가져온 아이템을 창고 1 → 2 에 넣음 (같은 아이템 칸 먼저, 그다음 빈 칸). 못 넣은 개수 반환 */
    int put(Player p, ItemStack item) {
        if (item == null || item.isEmpty() || isButton.test(item)) return item == null ? 0 : item.getAmount();
        PlayerStorage data = data(p);
        int left = item.getAmount();
        int max = storageMax(item);
        for (int pass = 0; pass < 2 && left > 0; pass++) {
            for (int store = 0; store < STORAGE_COUNT && left > 0; store++) {
                Stock[] slots = data.warehouses[store].slots;
                for (int i = 0; i < CAPACITY && left > 0; i++) {
                    Stock stock = slots[i];
                    if (pass == 0 ? stock == null || !stock.item.isSimilar(item) || stock.amount >= max : stock != null) continue;
                    int have = stock == null ? 0 : stock.amount;
                    int add = Math.min(left, max - have);
                    setSlot(p, data, store, i, new Stock(item.asQuantity(1), have + add), true);
                    left -= add;
                }
            }
        }
        return left;
    }

    void markUsed(Player p, Material material) {
        long now = System.currentTimeMillis();
        data(p).recent.put(material, now);
        NamespacedKey key = recentKeys.computeIfAbsent(material,
                m -> new NamespacedKey(plugin, RECENT_PREFIX + m.getKey().getKey()));
        p.getPersistentDataContainer().set(key, PersistentDataType.LONG, now);
    }

    static boolean isStorage(Inventory inventory) {
        return inventory.getHolder() instanceof Page;
    }

    void open(Player p, int store) {
        PlayerStorage data = data(p);
        if (data.view != null) {
            if (data.view.warehouse == store && data.view.inventory.equals(p.getOpenInventory().getTopInventory())) return;
            close(p, data);
        }
        Page page = new Page(p.getUniqueId(), store);
        page.inventory = Bukkit.createInventory(page, VIEW_SIZE, Component.text("재료 창고 " + (store + 1)));
        page.inventory.setMaxStackSize(MATERIAL_STACK);
        data.view = page;
        render(data, page);
        if (p.openInventory(page.inventory) == null) data.view = null;
    }

    private static void close(Player p, PlayerStorage data) {
        Page page = data.view;
        data.view = null; // 모든 변경은 이미 PDC에 저장되어 있다. 화면을 다시 읽지 않는다.
        if (page != null && page.inventory.equals(p.getOpenInventory().getTopInventory())) p.closeInventory();
    }

    void release(Player p) {
        PlayerStorage data = players.remove(p.getUniqueId());
        if (data != null) close(p, data);
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getInventory().getHolder() instanceof Page page)) return;
        PlayerStorage data = players.get(page.owner);
        if (!page.owner.equals(event.getPlayer().getUniqueId()) || data == null || data.view != page) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof Page page) || !page.owner.equals(event.getPlayer().getUniqueId())) return;
        PlayerStorage data = players.get(page.owner);
        if (data != null && data.view == page) data.view = null;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        release(event.getPlayer());
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Player p : Bukkit.getOnlinePlayers()) release(p);
        players.clear();
    }

    private static boolean expands(ItemStack item) {
        // 최대 내구도 컴포넌트가 있는 아이템은 바닐라에서 스택 크기를 늘릴 수 없다.
        return Ability57_Builder.isBuildingMaterial(item.getType()) && !item.hasData(DataComponentTypes.MAX_DAMAGE);
    }

    private static int storageMax(ItemStack item) {
        return expands(item) ? MATERIAL_STACK : item.getMaxStackSize();
    }

    private static ItemStack display(Stock stock) {
        if (stock == null) return null;
        ItemStack item = stock.item.clone();
        if (expands(item)) item.setData(DataComponentTypes.MAX_STACK_SIZE, MATERIAL_STACK);
        item.setAmount(stock.amount);
        return item;
    }

    private static void render(PlayerStorage data, Page page) {
        renderItems(data, page);
        renderControls(data.warehouses[page.warehouse], page);
    }

    private static void renderItems(PlayerStorage data, Page page) {
        Stock[] slots = data.warehouses[page.warehouse].slots;
        for (int i = 0; i < PAGE_ITEMS; i++) page.inventory.setItem(i, display(slots[page.number * PAGE_ITEMS + i]));
    }

    private static void renderControls(Warehouse warehouse, Page page) {
        String counter = " (" + (page.number + 1) + " / " + PAGES + ")";
        page.inventory.setItem(PREVIOUS, control(Material.ARROW, "이전 페이지" + counter, false, "앞 페이지로 이동",
                Component.text(page.number == 0 ? "첫 페이지" : "클릭하여 이동")));
        page.inventory.setItem(NEXT, control(Material.ARROW, "다음 페이지" + counter, false, "뒤 페이지로 이동",
                Component.text(page.number == PAGES - 1 ? "마지막 페이지" : "클릭하여 이동")));
        for (int i = 0; i < SORTS.length; i++) {
            Sort sort = SORTS[i];
            boolean active = warehouse.sort == sort;
            Component status;
            if (sort == Sort.PICK) {
                if (page.picking) status = Component.text("고를 아이템을 클릭 · 버튼을 다시 누르면 취소");
                else if (active) status = Component.text("맨 앞에 둔 종류 · ")
                        .append(Component.translatable(warehouse.picked.getItemTranslationKey()));
                else status = Component.text("누른 뒤 창고에서 아이템 선택");
            } else if (active) {
                String direction = warehouse.reversed ? sort.reverse : sort.forward;
                status = Component.text("현재 정렬 · " + direction + " · 다시 누르면 반대로");
            } else {
                status = Component.text("클릭하면 " + sort.forward);
            }
            page.inventory.setItem(PREVIOUS + 1 + i, control(sort.icon, sort.name,
                    sort == Sort.PICK ? page.picking : active, sort.description, status));
        }
    }

    private static ItemStack control(Material icon, String name, boolean glint, String description, Component status) {
        ItemStack item = new ItemStack(icon);
        ItemMeta meta = item.getItemMeta();
        meta.customName(Component.text(name, NamedTextColor.YELLOW).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text(description, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                status.color(NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        if (glint) meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    private static boolean active(Player p, PlayerStorage data, Page page) {
        return page.owner.equals(p.getUniqueId()) && data != null && data.view == page
                && page.inventory.equals(p.getOpenInventory().getTopInventory());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        InventoryView view = event.getView();
        if (!(view.getTopInventory().getHolder() instanceof Page page) || !(event.getWhoClicked() instanceof Player p)) return;
        PlayerStorage data = players.get(page.owner);
        ItemStack cursor = view.getCursor();
        int raw = event.getRawSlot();
        boolean top = raw >= 0 && raw < VIEW_SIZE;
        int hotbar = event.getHotbarButton();
        if (!active(p, data, page) || p.isDead() || isButton.test(cursor) || isButton.test(event.getCurrentItem())
                || (!top && hotbar >= 0 && isButton.test(p.getInventory().getItem(hotbar)))) {
            event.setCancelled(true);
            return;
        }
        ClickType click = event.getClick();
        boolean collect = click == ClickType.DOUBLE_CLICK || event.getAction() == InventoryAction.COLLECT_TO_CURSOR;
        if (top) {
            event.setCancelled(true);
            if (raw >= PAGE_ITEMS) {
                if (click == ClickType.LEFT || click == ClickType.RIGHT) clickControl(p, data, page, raw);
                return;
            }
            int index = page.number * PAGE_ITEMS + raw;
            Stock stock = data.warehouses[page.warehouse].slots[index];
            if (page.picking && stock != null) {
                page.picking = false;
                sort(p, data, page, Sort.PICK, stock.item.getType());
                return;
            }
            if (!collect) {
                switch (click) {
                    case LEFT, RIGHT -> clickWithCursor(p, data, page, index, view, cursor, stock, click == ClickType.RIGHT);
                    case SHIFT_LEFT, SHIFT_RIGHT -> withdrawToBag(p, data, page.warehouse, index, stock);
                    case NUMBER_KEY, SWAP_OFFHAND -> {
                        if (click == ClickType.SWAP_OFFHAND || hotbar >= 0) swapHand(p, data, page.warehouse, index, stock, hotbar);
                    }
                    case DROP, CONTROL_DROP -> drop(p, data, page.warehouse, index, stock, click == ClickType.DROP);
                    case MIDDLE -> {
                        if (stock != null && cursor.isEmpty() && p.getGameMode() == GameMode.CREATIVE) {
                            view.setCursor(stock.item.asQuantity(stock.item.getMaxStackSize()));
                        }
                    }
                    default -> { }
                }
                return;
            }
        }
        if (collect) {
            event.setCancelled(true);
            collect(p, data, page, view, cursor);
        } else if (raw >= VIEW_SIZE && event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) {
            event.setCancelled(true);
            Stock incoming = Stock.of(event.getCurrentItem());
            if (incoming == null) return;
            int left = deposit(p, data, page, incoming);
            event.getClickedInventory().setItem(event.getSlot(), left == 0 ? null : incoming.item.asQuantity(left));
        }
    }

    private void clickControl(Player p, PlayerStorage data, Page page, int raw) {
        if (raw == PREVIOUS || raw == NEXT) {
            int target = page.number + (raw == PREVIOUS ? -1 : 1);
            if (target < 0 || target >= PAGES) return;
            // 창고 칸은 바뀔 때마다 저장한다. 같은 창에서 페이지와 표시 아이템만 교체한다.
            page.number = target;
            render(data, page);
            return;
        }
        Sort sort = SORTS[raw - PREVIOUS - 1];
        if (sort == Sort.PICK) {
            page.picking = !page.picking;
            renderControls(data.warehouses[page.warehouse], page);
        } else {
            page.picking = false;
            sort(p, data, page, sort, null);
        }
    }

    private void clickWithCursor(Player p, PlayerStorage data, Page page, int index, InventoryView view,
                                 ItemStack cursor, Stock stock, boolean right) {
        int store = page.warehouse;
        Stock incoming = Stock.of(cursor);
        if (incoming == null) {
            if (stock == null) return;
            int amount = right ? (stock.amount + 1) / 2 : stock.amount;
            setSlot(p, data, store, index, stock.withAmount(stock.amount - amount), true);
            markUsed(p, stock.item.getType());
            moveOutside(p, stock.withAmount(amount), view::setCursor);
        } else if (stock == null || stock.item.isSimilar(incoming.item)) {
            int existing = stock == null ? 0 : stock.amount;
            int amount = Math.min(right ? 1 : incoming.amount, storageMax(incoming.item) - existing);
            if (amount <= 0) return;
            setSlot(p, data, store, index, incoming.withAmount(existing + amount), true);
            markUsed(p, incoming.item.getType());
            int left = incoming.amount - amount;
            view.setCursor(left == 0 ? null : incoming.item.asQuantity(left));
        } else if (incoming.amount <= storageMax(incoming.item)) {
            setSlot(p, data, store, index, incoming, true);
            markUsed(p, incoming.item.getType());
            markUsed(p, stock.item.getType());
            moveOutside(p, stock, view::setCursor);
        }
    }

    private int deposit(Player p, PlayerStorage data, Page page, Stock incoming) {
        Stock[] slots = data.warehouses[page.warehouse].slots;
        int start = page.number * PAGE_ITEMS;
        int remaining = incoming.amount;
        int max = storageMax(incoming.item);
        for (int i = start; i < start + PAGE_ITEMS && remaining > 0; i++) {
            Stock stock = slots[i];
            if (stock == null || stock.amount >= max || !stock.item.isSimilar(incoming.item)) continue;
            int amount = Math.min(remaining, max - stock.amount);
            setSlot(p, data, page.warehouse, i, stock.withAmount(stock.amount + amount), true);
            remaining -= amount;
        }
        for (int i = start; i < start + PAGE_ITEMS && remaining > 0; i++) {
            if (slots[i] != null) continue;
            int amount = Math.min(remaining, max);
            setSlot(p, data, page.warehouse, i, incoming.withAmount(amount), true);
            remaining -= amount;
        }
        if (remaining < incoming.amount) markUsed(p, incoming.item.getType());
        return remaining;
    }

    private void withdrawToBag(Player p, PlayerStorage data, int store, int index, Stock stock) {
        if (stock == null) return;
        setSlot(p, data, store, index, null, true);
        markUsed(p, stock.item.getType());
        moveOutside(p, stock, null);
    }

    private void swapHand(Player p, PlayerStorage data, int store, int index, Stock stock, int hotbar) {
        PlayerInventory bag = p.getInventory();
        ItemStack item = hotbar < 0 ? bag.getItemInOffHand() : bag.getItem(hotbar);
        if (isButton.test(item)) {
            if (hotbar >= 0) withdrawToBag(p, data, store, index, stock);
            return;
        }
        Stock incoming = Stock.of(item);
        if (incoming == null ? stock == null : incoming.amount > storageMax(incoming.item)) return;
        setSlot(p, data, store, index, incoming, true);
        if (incoming != null) markUsed(p, incoming.item.getType());
        Consumer<ItemStack> setHand = stack -> {
            if (hotbar < 0) bag.setItemInOffHand(stack);
            else bag.setItem(hotbar, stack);
        };
        if (stock == null) setHand.accept(null);
        else {
            markUsed(p, stock.item.getType());
            moveOutside(p, stock, setHand);
        }
        if (hotbar < 0) p.updateInventory();
    }

    private void drop(Player p, PlayerStorage data, int store, int index, Stock stock, boolean one) {
        if (stock == null) return;
        int amount = one ? 1 : stock.amount;
        int dropped = 0;
        while (dropped < amount) {
            int size = Math.min(amount - dropped, stock.item.getMaxStackSize());
            if (p.dropItem(stock.item.asQuantity(size)) == null) break;
            dropped += size;
            setSlot(p, data, store, index, stock.withAmount(stock.amount - dropped), true);
        }
        if (dropped > 0) markUsed(p, stock.item.getType());
    }

    private static void moveOutside(Player p, Stock stock, Consumer<ItemStack> first) {
        for (int left = stock.amount; left > 0;) {
            int size = Math.min(left, stock.item.getMaxStackSize());
            ItemStack item = stock.item.asQuantity(size);
            if (first != null) {
                first.accept(item);
                first = null;
            } else HotbarStash.giveOrDrop(p, item);
            left -= size;
        }
    }

    private void collect(Player p, PlayerStorage data, Page page, InventoryView view, ItemStack cursor) {
        if (cursor.isEmpty()) return;
        int room = cursor.getMaxStackSize() - cursor.getAmount();
        int initial = room;
        Stock[] storage = data.warehouses[page.warehouse].slots;
        int start = page.number * PAGE_ITEMS;
        for (int i = start; i < start + PAGE_ITEMS && room > 0; i++) {
            Stock stock = storage[i];
            if (stock == null || !stock.item.isSimilar(cursor)) continue;
            int use = Math.min(room, stock.amount);
            setSlot(p, data, page.warehouse, i, stock.withAmount(stock.amount - use), true);
            room -= use;
        }
        if (room != initial) markUsed(p, cursor.getType());
        PlayerInventory bag = p.getInventory();
        ItemStack[] contents = bag.getStorageContents();
        for (int i = 0; i < contents.length && room > 0; i++) {
            ItemStack item = contents[i];
            if (item == null || !item.isSimilar(cursor) || isButton.test(item)) continue;
            int use = Math.min(room, item.getAmount());
            int left = item.getAmount() - use;
            bag.setItem(i, left == 0 ? null : item.asQuantity(left));
            room -= use;
        }
        if (room != initial) view.setCursor(cursor.asQuantity(cursor.getAmount() + initial - room));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protectDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Page page) || !(event.getWhoClicked() instanceof Player p)) return;
        if (!active(p, players.get(page.owner), page) || p.isDead() || isButton.test(event.getOldCursor())
                || event.getRawSlots().stream().anyMatch(slot -> slot >= PAGE_ITEMS && slot < VIEW_SIZE)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void saveDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof Page page) || !(event.getWhoClicked() instanceof Player p)) return;
        PlayerStorage data = players.get(page.owner);
        if (!active(p, data, page)) return;
        boolean changed = false;
        for (var entry : event.getNewItems().entrySet()) {
            int raw = entry.getKey();
            if (raw < 0 || raw >= PAGE_ITEMS) continue;
            int index = page.number * PAGE_ITEMS + raw;
            Stock stock = Stock.of(entry.getValue());
            changed |= setSlot(p, data, page.warehouse, index, stock, false);
        }
        if (changed) {
            markUsed(p, event.getOldCursor().getType());
            // Paper가 드래그의 커서와 슬롯을 적용한 다음 창고 화면에만 99개 설정을 붙인다.
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (active(p, data, page)) renderItems(data, page);
            });
        }
    }

    private void sort(Player p, PlayerStorage data, Page page, Sort sort, Material first) {
        Warehouse warehouse = data.warehouses[page.warehouse];
        boolean reversed = sort != Sort.PICK && warehouse.sort == sort && !warehouse.reversed;
        Map<ItemStack, Integer> grouped = new LinkedHashMap<>();
        Map<Material, Integer> totals = new EnumMap<>(Material.class);
        for (Stock stock : warehouse.slots) {
            if (stock == null) continue;
            grouped.merge(stock.item, stock.amount, Integer::sum);
            totals.merge(stock.item.getType(), stock.amount, Integer::sum);
        }
        Comparator<ItemStack> id = Comparator.comparing(item -> item.getType().getKey().toString());
        Comparator<ItemStack> order = switch (sort) {
            case CATEGORY -> Comparator.comparing(BuilderStorage::category);
            case AMOUNT -> Comparator.comparingInt((ItemStack item) -> totals.get(item.getType())).reversed();
            case KOREAN -> Comparator.comparing(BuilderStorage::nameKey, korean);
            case ID -> id;
            case RECENT -> Comparator.comparingLong((ItemStack item) -> data.recent.getOrDefault(item.getType(), 0L)).reversed();
            case SPECIAL -> Comparator.comparing(BuilderStorage::isSpecial).reversed();
            case PICK -> Comparator.comparing(item -> item.getType() != first);
        };
        if (sort != Sort.PICK && sort != Sort.ID) order = order.thenComparing(id);
        if (reversed) order = order.reversed();
        List<ItemStack> items = new ArrayList<>(grouped.keySet());
        items.sort(order);
        Stock[] packed = new Stock[CAPACITY];
        int index = 0;
        for (ItemStack item : items) {
            int max = storageMax(item);
            for (int left = grouped.get(item); left > 0; left -= max) {
                packed[index++] = new Stock(item, Math.min(left, max));
            }
        }
        for (int i = 0; i < CAPACITY; i++) setSlot(p, data, page.warehouse, i, packed[i], false);
        warehouse.sort = sort;
        warehouse.reversed = reversed;
        warehouse.picked = first;
        page.number = 0;
        render(data, page);
    }

    private enum Category { BLOCK, PLANT, EQUIPMENT, FOOD, REDSTONE, MISC }

    private static Category category(ItemStack item) {
        Material type = item.getType();
        String id = type.getKey().getKey();
        if (Tag.ITEMS_BUTTONS.isTagged(type) || Tag.PRESSURE_PLATES.isTagged(type) || Tag.ITEMS_RAILS.isTagged(type)
                || id.endsWith("copper_bulb")) return Category.REDSTONE;
        return switch (type) {
            case REDSTONE, REDSTONE_BLOCK, REDSTONE_TORCH, REDSTONE_LAMP,
                    PISTON, STICKY_PISTON, OBSERVER, REPEATER, COMPARATOR, DISPENSER, DROPPER, HOPPER, CRAFTER,
                    TARGET, LEVER, TRIPWIRE_HOOK, STRING, DAYLIGHT_DETECTOR, SCULK_SENSOR, CALIBRATED_SCULK_SENSOR,
                    NOTE_BLOCK, TNT -> Category.REDSTONE;
            case COMPASS, RECOVERY_COMPASS, CLOCK, SPYGLASS, ARROW, TIPPED_ARROW, SPECTRAL_ARROW, BUCKET,
                    WIND_CHARGE, FIRE_CHARGE -> Category.EQUIPMENT;
            case BAMBOO, SUGAR_CANE, CACTUS, KELP, SEAGRASS, VINE, WEEPING_VINES, TWISTING_VINES, GLOW_LICHEN,
                    NETHER_WART, RED_MUSHROOM, BROWN_MUSHROOM, CRIMSON_FUNGUS, WARPED_FUNGUS, BONE_MEAL,
                    SHORT_GRASS, TALL_GRASS, FERN, LARGE_FERN, DEAD_BUSH, HANGING_ROOTS, WHEAT,
                    AZALEA, FLOWERING_AZALEA, MOSS_CARPET, PALE_MOSS_CARPET, PALE_HANGING_MOSS, SPORE_BLOSSOM,
                    CHORUS_PLANT, CHORUS_FLOWER, BIG_DRIPLEAF, SMALL_DRIPLEAF, LILY_PAD, SEA_PICKLE -> Category.PLANT;
            default -> {
                if (Ability57_Builder.isPlantingItem(type) || Tag.ITEMS_FLOWERS.isTagged(type)
                        || Tag.ITEMS_SAPLINGS.isTagged(type) || Tag.LEAVES.isTagged(type)) yield Category.PLANT;
                if (type.getMaxDurability() > 0 || id.endsWith("_armor")) yield Category.EQUIPMENT;
                if (type.isEdible()) yield Category.FOOD;
                yield type.isBlock() ? Category.BLOCK : Category.MISC;
            }
        };
    }

    private static String nameKey(ItemStack item) {
        if (!item.hasItemMeta()) return KoreanNames.of(item);
        ItemMeta meta = item.getItemMeta();
        Component name = meta.customName();
        if (name == null) name = meta.itemName();
        return name == null ? KoreanNames.of(item) : PlainTextComponentSerializer.plainText().serialize(name);
    }

    private static boolean isSpecial(ItemStack item) {
        if (!item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta.hasCustomName() || meta.hasItemName() || meta.hasEnchants() || meta.hasCustomModelDataComponent()
                || meta.hasLore() || !meta.getPersistentDataContainer().isEmpty()
                || meta instanceof EnchantmentStorageMeta stored && stored.hasStoredEnchants();
    }
}
