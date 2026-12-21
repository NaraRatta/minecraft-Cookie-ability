package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.SmokingRecipe;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.view.AnvilView;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitRunnable;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.HotbarStash;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * 59번 - 전설의 대장장이
 *
 * [앉기 + F] 선택창 : 핫바가 버튼으로 바뀜 (끝나면 원래대로). 숫자키로 칸을 들고 좌클릭. F = 닫기
 *   1페이지 : 1 작업대 / 2 제작기 / 3 화로 / 4 훈연기 / 5 용광로 / 6 양조기 / 7 모루 / 8 다음 / 9 종료
 *   2페이지 : 1 대장장이 작업대 / 2 화살 작업대 / 3 숫돌 / 4 석재 절단기 / 5 지도 제작대 / 6 마법 부여대 / 7 대장장이의 망치 / 8 이전 / 9 종료
 *   작업 블록 없이 창만 열림 (창을 고르면 핫바는 원래대로).
 *   화로·훈연기·용광로·양조기는 플러그인이 직접 굽고 끓임 (각각 한 개씩, 창을 닫으면 멈추고 안의 아이템은 돌려받음).
 *   제작기 : 만들 아이템을 올려두면 (아이템은 그대로, 견본만 등록) 가방에 재료가 충분할 때마다 자동으로 하나씩 만듦 (만든 뒤 1초 쉼).
 *     견본은 플레이어 데이터에 저장. 견본 칸을 다시 누르면 지움.
 *   화살 작업대 : 원래 기능이 없음 → "이거 기획하는 사람이 기능 없는지 몰랐데요"
 *   모루 · 마법 부여대 : 요구 레벨 최대 10 (넘으면 10으로 줄여서). 모루 "너무 비쌈" 없음.
 *   마법 부여대 : 항상 책장 15개 상태 (최대 30레벨 선택지), 청금석·경험치는 그대로.
 *   대장장이의 망치 (철퇴) : 꺼낼 때 가지고 있던 망치는 지우고 새로. 나만 사용 가능 —
 *     버리기·상자·깔때기·액자·거치대·엔더 상자 등 어디든 넣으면, 죽으면, 다른 사람 손에 들어가면 바로 사라짐.
 *     이 능력의 모루·마법 부여대·숫돌·대장장이 작업대에는 넣을 수 있음 (인챈트 가능).
 *
 * 패시브
 *   점프 : 점프키를 0.2초 안에 두 번 누르면 (땅·공중 상관없이) 위로 9m + 마법 2당 0.5m. 쿨타임 8초
 *   철퇴를 들고 있는 동안 낙하 피해 무시
 *   모든 철퇴로 주는 피해 +25%
 */
public class Ability59_Blacksmith implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_LEVEL_COST = Patch.ofInt(59, "sit F", "max_level_cost", 10, "MAX_LEVEL_COST");
    private static final Patch.Val CRAFT_DELAY_TICKS = Patch.ofInt(59, "sit F", "craft_delay_ticks", 20, "CRAFT_DELAY_TICKS");
    private static final Patch.Val BREW_TICKS = Patch.ofInt(59, "sit F", "brew_ticks", 400, "BREW_TICKS");
    private static final Patch.Val JUMP_COOLDOWN = Patch.of(59, "passive jump", "jump_cooldown", 8.0, "JUMP_COOLDOWN");
    private static final Patch.Val JUMP_BASE = Patch.of(59, "passive jump", "jump_base", 9.0, "JUMP_BASE");
    private static final Patch.Val JUMP_PER_2_MAGIC = Patch.of(59, "passive jump", "jump_per_2_magic", 0.5, "JUMP_PER_2_MAGIC");
    private static final Patch.Val JUMP_WINDOW_TICKS = Patch.ofInt(59, "passive jump", "jump_window_ticks", 4, "0.2초");
    private static final Patch.Val MACE_BONUS = Patch.of(59, "passive mace", "mace_bonus", 1.25, "MACE_BONUS");
    // ===== 여기까지 =====
    private static final double MAX_SKILL_HASTE = 90.0;

    private enum Station { WORKBENCH, CRAFTER, FURNACE, SMOKER, BLAST, BREWING, ANVIL, SMITHING, FLETCHING, GRINDSTONE, STONECUTTER, CARTOGRAPHY, ENCHANTING }

    private static final class State {
        boolean menuOn;
        int page;
        ItemStack[] saved;
        int savedHeld;
        boolean restoreOnRespawn;
        long jumpCdUntil;
        int lastJumpTick = -100;
        boolean jumpDown;
        int craftWait;
        // 지금 열려 있는 창
        InventoryView view;
        Station station;
        // 화로 · 훈연기 · 용광로 · 양조기 : 기구마다 칸 · 진행을 따로 들고 있음 (창을 닫아도 계속 구워짐, PDC 에 저장)
        final Map<Station, Machine> machines = new java.util.EnumMap<>(Station.class);
        boolean machinesLoaded;     // 저장된 기구를 불러왔는지 (서버 재시작 뒤 창을 안 열어도 계속 굽게)
        // 마법 부여대 : 버튼별 실제 마법
        final List<Map<Enchantment, Integer>> enchantRolls = new ArrayList<>();
        final int[] enchantCosts = new int[3];
    }

    /** 가상 화로 · 양조기 하나 (창이 닫혀 있어도 이 inv 로 계속 굽기 · 끓이기) */
    private static final class Machine {
        final Inventory inv;
        int burn, burnTotal, cook, cookTotal;
        double xp;
        int brewFuel, brewTime;
        Material brewIngredient;

        Machine(Inventory inv) {
            this.inv = inv;
        }
    }

    /** 제작기 창 구분용 */
    private static final class CrafterHolder implements InventoryHolder {
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey buttonKey, hammerKey;
    private HotbarStash hotbar;                             // 핫바 보관 (공용)
    private final NamespacedKey[] crafterKeys = new NamespacedKey[9];
    private final Map<UUID, State> states = new HashMap<>();
    private final Random random = new Random();
    private int serverTick;
    private List<CookingRecipe<?>> cookingRecipes;
    private Map<Material, List<Recipe>> craftRecipes;

    public Ability59_Blacksmith(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.buttonKey = new NamespacedKey(plugin, "smith_button");
        this.hotbar = new HotbarStash(plugin, "smith_saved_", "smith_saved_held", this::isButton);
        this.hammerKey = new NamespacedKey(plugin, "smith_hammer");
        for (int i = 0; i < 9; i++) {
            crafterKeys[i] = new NamespacedKey(plugin, "smith_crafter_" + i);
        }
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickAll();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 59;
    }

    @Override
    public String name() {
        return "전설의 대장장이";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    // =========================================================================
    // 입력 : 선택창
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        State s = state(p);
        if (s.menuOn) {
            exitMenu(p, s);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(p)) return false;
        enterMenu(p, s);
        return true;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.menuOn) return false;
        int slot = p.getInventory().getHeldItemSlot();
        if (slot == 8) {
            exitMenu(p, s);
            return true;
        }
        if (slot == 7) {
            s.page = 1 - s.page;
            setButtons(p, s);
            p.playSound(p.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 0.8f, 1.2f);
            return true;
        }
        if (s.page == 0) {
            switch (slot) {
                case 0 -> open(p, s, Station.WORKBENCH);
                case 1 -> open(p, s, Station.CRAFTER);
                case 2 -> open(p, s, Station.FURNACE);
                case 3 -> open(p, s, Station.SMOKER);
                case 4 -> open(p, s, Station.BLAST);
                case 5 -> open(p, s, Station.BREWING);
                case 6 -> open(p, s, Station.ANVIL);
                default -> {
                }
            }
        } else {
            switch (slot) {
                case 0 -> open(p, s, Station.SMITHING);
                case 1 -> open(p, s, Station.FLETCHING);
                case 2 -> open(p, s, Station.GRINDSTONE);
                case 3 -> open(p, s, Station.STONECUTTER);
                case 4 -> open(p, s, Station.CARTOGRAPHY);
                case 5 -> open(p, s, Station.ENCHANTING);
                case 6 -> giveHammer(p, s);
                default -> {
                }
            }
        }
        return true;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        return s != null && s.menuOn;                          // 선택창 중 우클릭은 아무것도 안 함
    }

    private void enterMenu(Player p, State s) {
        if (s.menuOn) return;
        saveHotbar(p, s);
        s.menuOn = true;
        s.page = 0;
        setButtons(p, s);
        p.getInventory().setHeldItemSlot(8);
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_PLACE, 0.4f, 1.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void exitMenu(Player p, State s) {
        restoreHotbar(p, s);
        s.menuOn = false;
        plugin.getAbilityManager().showActionBar(p);
    }

    private static final String[][] LABELS = {
            {"작업대", "제작기 (자동 제작)", "화로", "훈연기", "용광로", "양조기", "모루", "다음 페이지 →", "종료"},
            {"대장장이 작업대", "화살 작업대", "숫돌", "석재 절단기", "지도 제작대", "마법 부여대 (항상 풀레벨)", "대장장이의 망치", "← 이전 페이지", "종료"}};
    private static final Material[][] ICONS = {
            {Material.CRAFTING_TABLE, Material.CRAFTER, Material.FURNACE, Material.SMOKER, Material.BLAST_FURNACE,
                    Material.BREWING_STAND, Material.ANVIL, Material.ARROW, Material.BARRIER},
            {Material.SMITHING_TABLE, Material.FLETCHING_TABLE, Material.GRINDSTONE, Material.STONECUTTER,
                    Material.CARTOGRAPHY_TABLE, Material.ENCHANTING_TABLE, Material.MACE, Material.ARROW, Material.BARRIER}};

    private void setButtons(Player p, State s) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            NamedTextColor color = i == 8 ? NamedTextColor.GRAY : i == 7 ? NamedTextColor.YELLOW : NamedTextColor.GOLD;
            String label = (i < 7 ? (i + 1) + ". " : "") + LABELS[s.page][i];
            inv.setItem(i, button(ICONS[s.page][i], label, color, "b" + s.page + i));
        }
    }

    private ItemStack button(Material m, String name, NamedTextColor color, String id) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(buttonKey, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    private boolean isButton(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(buttonKey, PersistentDataType.STRING);
    }

    // ----- 핫바 저장·복구 -----

    private void saveHotbar(Player p, State s) {
        s.saved = hotbar.save(p);                          // 공용 HotbarStash (PDC 에도 저장)
        s.savedHeld = p.getInventory().getHeldItemSlot();
    }

    private void restoreHotbar(Player p, State s) {
        if (s.saved == null) return;
        hotbar.restore(p, s.saved, s.savedHeld);          // 공용 HotbarStash
        s.saved = null;
    }

    private void clearSavedPdc(Player p) {
        hotbar.clearPdc(p);
    }

    private static void giveOrDrop(Player p, ItemStack it) {
        HotbarStash.giveOrDrop(p, it);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        hotbar.restoreOnJoin(p);                         // 공용 HotbarStash
        purgeForeignHammers(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        event.getDrops().removeIf(this::isHammer);                // 망치는 죽으면 사라짐
        if (event.getKeepInventory()) {
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) if (isHammer(inv.getItem(i))) inv.setItem(i, null);
        }
        State s = states.get(p.getUniqueId());
        if (s == null || !s.menuOn) return;
        event.getDrops().removeIf(this::isButton);
        if (event.getKeepInventory()) {
            s.restoreOnRespawn = true;
        } else {
            if (s.saved != null) for (ItemStack it : s.saved) if (it != null && !it.getType().isAir() && !isHammer(it)) event.getDrops().add(it);
            for (int i = 0; i < 9; i++) if (isButton(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
            s.saved = null;
            clearSavedPdc(p);
        }
        s.menuOn = false;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.restoreOnRespawn) return;
        s.restoreOnRespawn = false;
        Bukkit.getScheduler().runTask(plugin, () -> restoreHotbar(p, s));
    }

    // ----- 버튼 보호 -----

    private boolean inMenu(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.menuOn;
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickupButtonMode(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && inMenu(p)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteractMenu(PlayerInteractEvent event) {
        if (!inMenu(event.getPlayer())) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlaceButton(BlockPlaceEvent event) {
        if (isButton(event.getItemInHand()) || inMenu(event.getPlayer())) event.setCancelled(true);
    }

    // =========================================================================
    // 창 열기
    // =========================================================================

    private void open(Player p, State s, Station st) {
        if (st == Station.FLETCHING) {
            p.sendMessage(Component.text("[전설의 대장장이] 이거 기획하는 사람이 기능 없는지 몰랐데요", NamedTextColor.YELLOW));
            plugin.getAbilityManager().flash(p, Component.text("이거 기획하는 사람이 기능 없는지 몰랐데요", NamedTextColor.YELLOW), 2.0);
            p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.8f, 1f);
            return;
        }
        exitMenu(p, s);                                         // 창을 쓰려면 핫바가 원래대로여야 함
        Component title = Component.text(LABELS[st.ordinal() < 7 ? 0 : 1][pageIndex(st)].replace(" (항상 풀레벨)", "").replace(" (자동 제작)", ""));
        InventoryView view;
        switch (st) {
            case WORKBENCH -> view = atPlayer(MenuType.CRAFTING, p, title);
            case ANVIL -> view = atPlayer(MenuType.ANVIL, p, title);
            case SMITHING -> view = atPlayer(MenuType.SMITHING, p, title);
            case GRINDSTONE -> view = atPlayer(MenuType.GRINDSTONE, p, title);
            case STONECUTTER -> view = atPlayer(MenuType.STONECUTTER, p, title);
            case CARTOGRAPHY -> view = atPlayer(MenuType.CARTOGRAPHY_TABLE, p, title);
            case ENCHANTING -> view = atPlayer(MenuType.ENCHANTMENT, p, title);
            case FURNACE -> view = virtual(MenuType.FURNACE, p, title);
            case SMOKER -> view = virtual(MenuType.SMOKER, p, title);
            case BLAST -> view = virtual(MenuType.BLAST_FURNACE, p, title);
            case BREWING -> view = virtual(MenuType.BREWING_STAND, p, title);
            case CRAFTER -> {
                openCrafter(p, s);
                return;
            }
            default -> {
                return;
            }
        }
        s.enchantRolls.clear();
        p.openInventory(view);
        s.view = view;
        s.station = st;
        if (isMachine(st)) {                                    // 저장된 칸 · 진행 그대로 보여줌
            Machine m = machine(p, s, st);
            Inventory top = view.getTopInventory();
            for (int i = 0; i < top.getSize() && i < m.inv.getSize(); i++) {
                ItemStack it = m.inv.getItem(i);
                top.setItem(i, it == null ? null : it.clone());
            }
            setProps(view, st, m);
        }
        if (view instanceof AnvilView av) av.setMaximumRepairCost(Integer.MAX_VALUE);    // "너무 비쌈" 없음
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.3f, 1.4f);
    }

    private static int pageIndex(Station st) {
        return switch (st) {
            case WORKBENCH, SMITHING -> 0;
            case CRAFTER, FLETCHING -> 1;
            case FURNACE, GRINDSTONE -> 2;
            case SMOKER, STONECUTTER -> 3;
            case BLAST, CARTOGRAPHY -> 4;
            case BREWING, ENCHANTING -> 5;
            case ANVIL -> 6;
        };
    }

    /** 내 자리 기준 창 (작업대·모루·마법 부여대 등). 거리 확인 X */
    private static InventoryView atPlayer(MenuType.Typed<? extends InventoryView, ? extends org.bukkit.inventory.view.builder.LocationInventoryViewBuilder<? extends InventoryView>> type,
                                          Player p, Component title) {
        var b = type.builder();
        b.title(title);
        b.location(p.getLocation());
        b.checkReachable(false);
        return b.build(p);
    }

    /** 블록 없는 가상 창 (화로·양조기 : 굽기·끓이기는 이 능력이 직접) */
    private static InventoryView virtual(MenuType.Typed<? extends InventoryView, ? extends org.bukkit.inventory.view.builder.InventoryViewBuilder<? extends InventoryView>> type,
                                         Player p, Component title) {
        var b = type.builder();
        b.title(title);
        return b.build(p);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (event.getInventory().getHolder() instanceof CrafterHolder ch) {
            saveCrafter(p, ch.inv);
            return;
        }
        if (s.view == null || !sameView(event.getView(), s.view)) return;
        // 화로 · 양조기 : 닫아도 아이템을 돌려주지 않고 기구에 그대로 둠 → 계속 구워짐
        if (isMachine(s.station)) {
            Machine m = machine(p, s, s.station);
            syncIn(event.getView(), m);
            Inventory top = event.getView().getTopInventory();
            for (int i = 0; i < top.getSize(); i++) top.setItem(i, null);    // 가상 창이 아이템을 바닥에 떨어뜨리지 않게
            saveMachine(p, s.station, m);
        }
        s.view = null;
        s.station = null;
    }

    private static boolean isMachine(Station st) {
        return st == Station.FURNACE || st == Station.SMOKER || st == Station.BLAST || st == Station.BREWING;
    }

    /** 기구 하나 (처음이면 PDC 에서 불러옴) */
    private Machine machine(Player p, State s, Station st) {
        return s.machines.computeIfAbsent(st, k -> {
            Machine m = new Machine(Bukkit.createInventory(null, k == Station.BREWING ? InventoryType.BREWING : InventoryType.FURNACE));
            loadMachine(p, k, m);
            return m;
        });
    }

    private NamespacedKey machineKey(Station st, String suffix) {
        return new NamespacedKey(plugin, "smith_m_" + st.name().toLowerCase() + suffix);
    }

    private void loadMachine(Player p, Station st, Machine m) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        byte[] bytes = pdc.get(machineKey(st, ""), PersistentDataType.BYTE_ARRAY);
        if (bytes != null) {
            ItemStack[] items = ItemStack.deserializeItemsFromBytes(bytes);
            for (int i = 0; i < items.length && i < m.inv.getSize(); i++) {
                m.inv.setItem(i, items[i] == null || items[i].getType().isAir() ? null : items[i]);
            }
        }
        int[] n = pdc.get(machineKey(st, "_n"), PersistentDataType.INTEGER_ARRAY);
        if (n != null && n.length >= 7) {
            m.burn = n[0];
            m.burnTotal = n[1];
            m.cook = n[2];
            m.cookTotal = n[3];
            m.brewFuel = n[4];
            m.brewTime = n[5];
            m.xp = n[6] / 1000.0;
        }
        String ing = pdc.get(machineKey(st, "_ing"), PersistentDataType.STRING);
        m.brewIngredient = ing == null ? null : Material.matchMaterial(ing);
    }

    private void saveMachine(Player p, Station st, Machine m) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        ItemStack[] c = m.inv.getContents();
        boolean empty = true;
        for (int i = 0; i < c.length; i++) {
            if (c[i] == null) c[i] = ItemStack.empty();
            else if (!c[i].getType().isAir()) empty = false;
        }
        if (empty && m.burn <= 0 && m.brewFuel <= 0 && m.xp < 1) {
            pdc.remove(machineKey(st, ""));
            pdc.remove(machineKey(st, "_n"));
            pdc.remove(machineKey(st, "_ing"));
            return;
        }
        pdc.set(machineKey(st, ""), PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(c));
        pdc.set(machineKey(st, "_n"), PersistentDataType.INTEGER_ARRAY,
                new int[]{m.burn, m.burnTotal, m.cook, m.cookTotal, m.brewFuel, m.brewTime, (int) Math.round(m.xp * 1000)});
        if (m.brewIngredient != null) pdc.set(machineKey(st, "_ing"), PersistentDataType.STRING, m.brewIngredient.name());
        else pdc.remove(machineKey(st, "_ing"));
    }

    /** 열린 창 → 기구 (플레이어가 넣고 뺀 것 반영, 망치는 버림) */
    private void syncIn(InventoryView v, Machine m) {
        Inventory top = v.getTopInventory();
        for (int i = 0; i < top.getSize() && i < m.inv.getSize(); i++) {
            ItemStack it = top.getItem(i);
            if (isHammer(it)) {
                top.setItem(i, null);
                it = null;
            }
            m.inv.setItem(i, it == null || it.getType().isAir() ? null : it.clone());
        }
    }

    /** 기구 → 열린 창 (굽기 · 끓이기로 바뀐 칸만) */
    private static void syncOut(InventoryView v, Machine m) {
        Inventory top = v.getTopInventory();
        for (int i = 0; i < top.getSize() && i < m.inv.getSize(); i++) {
            ItemStack a = m.inv.getItem(i), b = top.getItem(i);
            boolean ea = a == null || a.getType().isAir(), eb = b == null || b.getType().isAir();
            if (ea && eb) continue;
            if (ea != eb || !a.equals(b)) top.setItem(i, ea ? null : a.clone());
        }
    }

    private static void setProps(InventoryView v, Station st, Machine m) {
        if (st == Station.BREWING) {
            v.setProperty(InventoryView.Property.BREW_TIME, m.brewTime);
            v.setProperty(InventoryView.Property.FUEL_TIME, m.brewFuel);
        } else {
            v.setProperty(InventoryView.Property.BURN_TIME, m.burn);
            v.setProperty(InventoryView.Property.TICKS_FOR_CURRENT_FUEL, Math.max(1, m.burnTotal));
            v.setProperty(InventoryView.Property.COOK_TIME, m.cook);
            v.setProperty(InventoryView.Property.TICKS_FOR_CURRENT_SMELTING, Math.max(1, m.cookTotal));
        }
    }

    private static void giveXp(Player p, Machine m) {
        int whole = (int) Math.floor(m.xp);
        if (whole > 0) p.giveExp(whole);
        m.xp -= whole;
    }

    // =========================================================================
    // 화로 · 훈연기 · 용광로 (직접 굽기)
    // =========================================================================

    private List<CookingRecipe<?>> cookingRecipes() {
        if (cookingRecipes == null) {
            cookingRecipes = new ArrayList<>();
            Iterator<Recipe> it = Bukkit.recipeIterator();
            while (it.hasNext()) {
                Recipe r = it.next();
                if (r instanceof CookingRecipe<?> cr) cookingRecipes.add(cr);
            }
        }
        return cookingRecipes;
    }

    private CookingRecipe<?> findCooking(Station st, ItemStack input) {
        if (input == null || input.getType().isAir()) return null;
        for (CookingRecipe<?> r : cookingRecipes()) {
            boolean kind = switch (st) {
                case FURNACE -> r instanceof FurnaceRecipe;
                case SMOKER -> r instanceof SmokingRecipe;
                case BLAST -> r instanceof BlastingRecipe;
                default -> false;
            };
            if (kind && r.getInputChoice().test(input)) return r;
        }
        return null;
    }

    /** 연료 타는 시간 (틱). 훈연기·용광로는 절반 */
    private static int burnTime(ItemStack fuel) {
        if (fuel == null || fuel.getType().isAir()) return 0;
        Material m = fuel.getType();
        String n = m.name();
        if (m == Material.LAVA_BUCKET) return 20000;
        if (m == Material.COAL_BLOCK) return 16000;
        if (m == Material.DRIED_KELP_BLOCK) return 4000;
        if (m == Material.BLAZE_ROD) return 2400;
        if (m == Material.COAL || m == Material.CHARCOAL) return 1600;
        if (m == Material.BAMBOO || m == Material.SCAFFOLDING) return 50;
        if (m == Material.STICK || n.endsWith("_SAPLING") || n.endsWith("_PROPAGULE") || n.endsWith("_BUTTON") || m == Material.BOWL) return 100;
        if (n.endsWith("_SLAB") && m.isFuel()) return 150;
        if (n.endsWith("_BOAT") || n.endsWith("_RAFT")) return 1200;
        if (m.isFuel()) return 300;
        return 0;
    }

    private static boolean fits(ItemStack result, ItemStack out) {
        if (out == null || out.getType().isAir()) return true;
        return out.isSimilar(result) && out.getAmount() + result.getAmount() <= out.getMaxStackSize();
    }

    /** 화로류 한 틱. 창이 열려 있으면 v 에 게이지도 보여줌 (닫혀 있으면 v = null, 그래도 계속 구워짐) */
    private void tickFurnace(Player p, Station st, Machine m, InventoryView v) {
        Inventory inv = m.inv;
        ItemStack input = inv.getItem(0), fuel = inv.getItem(1), out = inv.getItem(2);
        CookingRecipe<?> r = findCooking(st, input);
        boolean can = r != null && fits(r.getResult(), out);
        if (m.burn > 0) m.burn--;
        if (m.burn <= 0 && can) {
            int bt = burnTime(fuel);
            if (bt > 0) {
                if (st != Station.FURNACE) bt /= 2;
                m.burn = m.burnTotal = bt;
                Material rem = fuel.getType().getCraftingRemainingItem();
                if (fuel.getAmount() <= 1) inv.setItem(1, rem == null ? null : new ItemStack(rem));
                else fuel.setAmount(fuel.getAmount() - 1);
            }
        }
        if (m.burn > 0 && can) {
            m.cookTotal = r.getCookingTime();
            if (++m.cook >= m.cookTotal) {
                m.cook = 0;
                if (input.getAmount() <= 1) inv.setItem(0, null);
                else input.setAmount(input.getAmount() - 1);
                ItemStack result = r.getResult().clone();
                if (out == null || out.getType().isAir()) inv.setItem(2, result);
                else out.setAmount(out.getAmount() + result.getAmount());
                m.xp += r.getExperience();
                giveXp(p, m);
            }
        } else if (!can) {
            m.cook = 0;
        } else {
            m.cook = Math.max(0, m.cook - 2);
        }
        if (v != null) setProps(v, st, m);
    }

    // =========================================================================
    // 양조기 (직접 끓이기 : 바닐라 조합 표)
    // =========================================================================

    private static final Map<String, String> BREW_AWKWARD = new HashMap<>();
    private static final Map<String, String> BREW_FERMENT = new HashMap<>();

    static {
        BREW_AWKWARD.put("SUGAR", "swiftness");
        BREW_AWKWARD.put("RABBIT_FOOT", "leaping");
        BREW_AWKWARD.put("BLAZE_POWDER", "strength");
        BREW_AWKWARD.put("GLISTERING_MELON_SLICE", "healing");
        BREW_AWKWARD.put("SPIDER_EYE", "poison");
        BREW_AWKWARD.put("GHAST_TEAR", "regeneration");
        BREW_AWKWARD.put("MAGMA_CREAM", "fire_resistance");
        BREW_AWKWARD.put("PUFFERFISH", "water_breathing");
        BREW_AWKWARD.put("GOLDEN_CARROT", "night_vision");
        BREW_AWKWARD.put("TURTLE_HELMET", "turtle_master");
        BREW_AWKWARD.put("PHANTOM_MEMBRANE", "slow_falling");
        BREW_AWKWARD.put("BREEZE_ROD", "wind_charged");
        BREW_AWKWARD.put("SLIME_BLOCK", "oozing");
        BREW_AWKWARD.put("STONE", "infested");
        BREW_AWKWARD.put("COBWEB", "weaving");
        BREW_FERMENT.put("water", "weakness");
        BREW_FERMENT.put("swiftness", "slowness");
        BREW_FERMENT.put("long_swiftness", "long_slowness");
        BREW_FERMENT.put("leaping", "slowness");
        BREW_FERMENT.put("long_leaping", "long_slowness");
        BREW_FERMENT.put("healing", "harming");
        BREW_FERMENT.put("strong_healing", "strong_harming");
        BREW_FERMENT.put("poison", "harming");
        BREW_FERMENT.put("long_poison", "harming");
        BREW_FERMENT.put("strong_poison", "strong_harming");
        BREW_FERMENT.put("night_vision", "invisibility");
        BREW_FERMENT.put("long_night_vision", "long_invisibility");
    }

    private static PotionType potion(String key) {
        return Registry.POTION.get(NamespacedKey.minecraft(key));
    }

    /** 병 하나에 재료를 넣었을 때 결과 (안 바뀌면 null) */
    private static ItemStack brewResult(ItemStack bottle, Material ing) {
        if (bottle == null || ing == null) return null;
        Material type = bottle.getType();
        if (type != Material.POTION && type != Material.SPLASH_POTION && type != Material.LINGERING_POTION) return null;
        if (!(bottle.getItemMeta() instanceof PotionMeta pm)) return null;
        PotionType base = pm.getBasePotionType();
        if (base == null) return null;
        if (ing == Material.GUNPOWDER && type == Material.POTION) return bottle.withType(Material.SPLASH_POTION);
        if (ing == Material.DRAGON_BREATH && type == Material.SPLASH_POTION) return bottle.withType(Material.LINGERING_POTION);
        String key = base.getKey().getKey();
        String to = null;
        if (ing == Material.NETHER_WART && key.equals("water")) to = "awkward";
        else if (ing == Material.REDSTONE) to = key.equals("water") ? "mundane" : key.startsWith("long_") || key.startsWith("strong_") ? null : "long_" + key;
        else if (ing == Material.GLOWSTONE_DUST) to = key.equals("water") ? "thick" : key.startsWith("long_") || key.startsWith("strong_") ? null : "strong_" + key;
        else if (ing == Material.FERMENTED_SPIDER_EYE) to = BREW_FERMENT.get(key);
        else if (key.equals("awkward")) to = BREW_AWKWARD.get(ing.name());
        if (to == null) return null;
        PotionType result = potion(to);
        if (result == null) return null;
        ItemStack out = bottle.clone();
        PotionMeta meta = (PotionMeta) out.getItemMeta();
        meta.setBasePotionType(result);
        out.setItemMeta(meta);
        return out;
    }

    /** 양조기 한 틱 (창이 닫혀 있어도 계속 끓임) */
    private void tickBrewing(Player p, Machine m, InventoryView v) {
        Inventory inv = m.inv;
        ItemStack ingredient = inv.getItem(3), fuel = inv.getItem(4);
        Material ing = ingredient == null || ingredient.getType().isAir() ? null : ingredient.getType();
        if (m.brewFuel <= 0 && fuel != null && fuel.getType() == Material.BLAZE_POWDER) {
            m.brewFuel = 20;
            if (fuel.getAmount() <= 1) inv.setItem(4, null);
            else fuel.setAmount(fuel.getAmount() - 1);
        }
        boolean can = false;
        if (ing != null) for (int i = 0; i < 3; i++) if (brewResult(inv.getItem(i), ing) != null) can = true;
        if (m.brewTime > 0) {
            m.brewTime--;
            if (!can || ing != m.brewIngredient) {
                m.brewTime = 0;
            } else if (m.brewTime == 0) {                       // 완성
                for (int i = 0; i < 3; i++) {
                    ItemStack r = brewResult(inv.getItem(i), ing);
                    if (r != null) inv.setItem(i, r);
                }
                Material rem = ing.getCraftingRemainingItem();
                if (ingredient.getAmount() <= 1) inv.setItem(3, rem == null ? null : new ItemStack(rem));
                else ingredient.setAmount(ingredient.getAmount() - 1);
                if (v != null) p.playSound(p.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 0.8f, 1f);
            }
        } else if (can && m.brewFuel > 0) {
            m.brewFuel--;
            m.brewTime = BREW_TICKS.i();
            m.brewIngredient = ing;
        }
        if (v != null) setProps(v, Station.BREWING, m);
    }

    // =========================================================================
    // 제작기 (견본 아이템 → 재료가 모이면 자동 제작)
    // =========================================================================

    private void openCrafter(Player p, State s) {
        CrafterHolder h = new CrafterHolder();
        Inventory inv = Bukkit.createInventory(h, 9, Component.text("제작기 - 만들 아이템을 올려두세요"));
        h.inv = inv;
        ItemStack[] templates = loadCrafter(p);
        for (int i = 0; i < 9; i++) if (templates[i] != null) inv.setItem(i, templates[i]);
        p.openInventory(inv);
        p.playSound(p.getLocation(), Sound.BLOCK_CRAFTER_CRAFT, 0.6f, 1.2f);
    }

    private ItemStack[] loadCrafter(Player p) {
        ItemStack[] out = new ItemStack[9];
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        for (int i = 0; i < 9; i++) {
            byte[] bytes = pdc.get(crafterKeys[i], PersistentDataType.BYTE_ARRAY);
            if (bytes != null) out[i] = ItemStack.deserializeBytes(bytes);
        }
        return out;
    }

    private void saveCrafter(Player p, Inventory inv) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        for (int i = 0; i < 9; i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && !it.getType().isAir()) pdc.set(crafterKeys[i], PersistentDataType.BYTE_ARRAY, it.serializeAsBytes());
            else pdc.remove(crafterKeys[i]);
        }
    }

    /** 제작기 창 : 아이템을 실제로 넣지 않고 견본(1개)만 등록. 견본 칸 클릭 = 지움 */
    private boolean handleCrafterClick(InventoryClickEvent event, Player p, CrafterHolder h) {
        event.setCancelled(true);
        Inventory top = event.getView().getTopInventory();
        ItemStack sample = null;
        int slot = -1;
        int raw = event.getRawSlot();
        if (raw >= 0 && raw < top.getSize()) {                  // 위 9칸 (인벤토리 객체 비교 대신 칸 번호로)
            slot = raw;
            ItemStack cursor = event.getCursor();
            if (cursor == null || cursor.getType().isAir()) {
                if (top.getItem(slot) != null) {
                    top.setItem(slot, null);
                    p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.8f);
                }
                return true;
            }
            sample = cursor;
        } else if (raw >= top.getSize() && event.isShiftClick() && event.getCurrentItem() != null && !event.getCurrentItem().getType().isAir()) {
            sample = event.getCurrentItem();
            slot = top.firstEmpty();
            if (slot < 0) {
                plugin.getAbilityManager().flashError(p, "견본 칸이 꽉 찼습니다");
                return true;
            }
        }
        if (sample == null) return true;
        if (recipesFor(sample.getType()).isEmpty()) {
            plugin.getAbilityManager().flashError(p, "조합법이 없는 아이템입니다");
            return true;
        }
        ItemStack t = new ItemStack(sample.getType());
        top.setItem(slot, t);
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.4f);
        return true;
    }

    private List<Recipe> recipesFor(Material m) {
        if (craftRecipes == null) {
            craftRecipes = new HashMap<>();
            Iterator<Recipe> it = Bukkit.recipeIterator();
            while (it.hasNext()) {
                Recipe r = it.next();
                if (r instanceof ShapedRecipe || r instanceof ShapelessRecipe) {
                    craftRecipes.computeIfAbsent(r.getResult().getType(), k -> new ArrayList<>()).add(r);
                }
            }
        }
        return craftRecipes.getOrDefault(m, List.of());
    }

    /** 조합법의 재료 목록 (칸마다 하나) */
    private static List<RecipeChoice> ingredients(Recipe r) {
        List<RecipeChoice> out = new ArrayList<>();
        if (r instanceof ShapedRecipe sr) {
            Map<Character, RecipeChoice> map = sr.getChoiceMap();
            for (String row : sr.getShape()) {
                for (char c : row.toCharArray()) {
                    RecipeChoice ch = map.get(c);
                    if (ch != null) out.add(ch);
                }
            }
        } else if (r instanceof ShapelessRecipe sl) {
            out.addAll(sl.getChoiceList());
        }
        return out;
    }

    /** 가방(0~35칸)에서 재료를 뺄 수 있으면 빼고 true. 안 되면 아무것도 안 바꾸고 false */
    private static boolean takeIngredients(Player p, List<RecipeChoice> need) {
        PlayerInventory inv = p.getInventory();
        ItemStack[] copy = new ItemStack[36];
        for (int i = 0; i < 36; i++) {
            ItemStack it = inv.getItem(i);
            copy[i] = it == null ? null : it.clone();
        }
        List<ItemStack> leftovers = new ArrayList<>();
        for (RecipeChoice ch : need) {
            boolean found = false;
            for (int i = 0; i < 36 && !found; i++) {
                ItemStack it = copy[i];
                if (it == null || it.getType().isAir() || !ch.test(it)) continue;
                Material rem = it.getType().getCraftingRemainingItem();
                if (rem != null) leftovers.add(new ItemStack(rem));
                if (it.getAmount() <= 1) copy[i] = null;
                else it.setAmount(it.getAmount() - 1);
                found = true;
            }
            if (!found) return false;
        }
        for (int i = 0; i < 36; i++) inv.setItem(i, copy[i]);
        for (ItemStack l : leftovers) giveOrDrop(p, l);
        return true;
    }

    private void tickCrafter(Player p, State s) {
        if (s.craftWait > 0) {
            s.craftWait--;
            return;
        }
        if (s.menuOn || s.view != null) return;
        ItemStack[] templates = loadCrafter(p);
        for (ItemStack t : templates) {
            if (t == null) continue;
            for (Recipe r : recipesFor(t.getType())) {
                List<RecipeChoice> need = ingredients(r);
                if (need.isEmpty()) continue;
                if (!takeIngredients(p, need)) continue;
                ItemStack result = r.getResult().clone();
                giveOrDrop(p, result);
                p.playSound(p.getLocation(), Sound.BLOCK_CRAFTER_CRAFT, 0.5f, 1.3f);
                s.craftWait = CRAFT_DELAY_TICKS.i();                // 만든 뒤 1초 쉼
                return;
            }
        }
        s.craftWait = CRAFT_DELAY_TICKS.i();                        // 재료 확인도 1초마다
    }

    // =========================================================================
    // 모루 · 마법 부여대 : 요구 레벨 최대 10
    // =========================================================================

    private boolean isMine(Player p, InventoryView view) {
        State s = states.get(p.getUniqueId());
        return s != null && s.view != null && sameView(s.view, view);
    }

    private static boolean sameView(InventoryView a, InventoryView b) {
        if (a == null || b == null) return false;
        return a == b || a.getTopInventory().equals(b.getTopInventory());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        if (!(event.getView().getPlayer() instanceof Player p) || !isMine(p, event.getView())) return;
        AnvilView v = event.getView();
        v.setMaximumRepairCost(Integer.MAX_VALUE);
        if (v.getRepairCost() > MAX_LEVEL_COST.i()) v.setRepairCost(MAX_LEVEL_COST.i());
        Bukkit.getScheduler().runTask(plugin, () -> {            // 다른 계산이 뒤에 다시 올려도 한 번 더 맞춤
            if (isMine(p, v) && v.getRepairCost() > MAX_LEVEL_COST.i()) v.setRepairCost(MAX_LEVEL_COST.i());
        });
    }

    /** 책장 15개 상태로 선택지 계산 (요구 레벨은 10까지만 보이게), 실제 마법은 원래 레벨로 */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPrepareEnchant(PrepareItemEnchantEvent event) {
        Player p = event.getEnchanter();
        if (!isMine(p, event.getView())) return;
        State s = states.get(p.getUniqueId());
        ItemStack item = event.getItem();
        Random r = new Random(p.getEnchantmentSeed() + item.getType().ordinal() * 31L);
        int shelves = 15;
        int base = r.nextInt(8) + 1 + (shelves >> 1) + r.nextInt(shelves + 1);
        int[] costs = {Math.max(base / 3, 1), base * 2 / 3 + 1, Math.max(base, shelves * 2)};
        EnchantmentOffer[] offers = event.getOffers();
        s.enchantRolls.clear();
        event.setCancelled(false);
        for (int i = 0; i < 3; i++) {
            ItemStack rolled = Bukkit.getItemFactory().enchantWithLevels(item.clone(), costs[i], false, new Random(p.getEnchantmentSeed() + i * 7919L));
            Map<Enchantment, Integer> ench = new HashMap<>(rolled.getEnchantments());
            if (rolled.getItemMeta() instanceof EnchantmentStorageMeta esm) ench.putAll(esm.getStoredEnchants());
            s.enchantRolls.add(ench);
            s.enchantCosts[i] = costs[i];
            if (ench.isEmpty()) {
                offers[i] = null;
                continue;
            }
            Map.Entry<Enchantment, Integer> first = ench.entrySet().iterator().next();
            offers[i] = new EnchantmentOffer(first.getKey(), first.getValue(), Math.min(MAX_LEVEL_COST.i(), costs[i]));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEnchant(EnchantItemEvent event) {
        Player p = event.getEnchanter();
        if (!isMine(p, event.getView())) return;
        State s = states.get(p.getUniqueId());
        int b = event.whichButton();
        if (b < 0 || b >= s.enchantRolls.size() || s.enchantRolls.get(b).isEmpty()) return;
        event.getEnchantsToAdd().clear();
        event.getEnchantsToAdd().putAll(s.enchantRolls.get(b));
        event.setExpLevelCost(Math.min(MAX_LEVEL_COST.i(), s.enchantCosts[b]));
    }

    // =========================================================================
    // 대장장이의 망치
    // =========================================================================

    private boolean isHammer(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(hammerKey, PersistentDataType.STRING);
    }

    private UUID hammerOwner(ItemStack it) {
        if (!isHammer(it)) return null;
        try {
            return UUID.fromString(it.getItemMeta().getPersistentDataContainer().get(hammerKey, PersistentDataType.STRING));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void giveHammer(Player p, State s) {
        exitMenu(p, s);
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (isHammer(inv.getItem(i))) inv.setItem(i, null);   // 가지고 있던 건 지움
        if (isHammer(p.getItemOnCursor())) p.setItemOnCursor(null);
        ItemStack h = new ItemStack(Material.MACE);
        ItemMeta meta = h.getItemMeta();
        meta.customName(Component.text("대장장이의 망치", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text(p.getName() + " 전용 - 내려놓으면 사라짐", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(hammerKey, PersistentDataType.STRING, p.getUniqueId().toString());
        h.setItemMeta(meta);
        giveOrDrop(p, h);
        p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.5f, 1.4f);
    }

    private void vanish(Player p) {
        if (p != null) {
            p.playSound(p.getLocation(), Sound.BLOCK_ANVIL_DESTROY, 0.4f, 1.6f);
            plugin.getAbilityManager().flash(p, Component.text("대장장이의 망치가 사라졌습니다", NamedTextColor.GRAY), 1.5);
        }
    }

    /** 내 것이 아닌 망치, 능력이 없는 사람의 망치는 지움 */
    private void purgeForeignHammers(Player p) {
        boolean mine = owns(p);
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (!isHammer(it)) continue;
            if (!mine || !p.getUniqueId().equals(hammerOwner(it))) {
                inv.setItem(i, null);
                vanish(p);
            }
        }
        if (isHammer(p.getItemOnCursor()) && (!mine || !p.getUniqueId().equals(hammerOwner(p.getItemOnCursor())))) p.setItemOnCursor(null);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack it = event.getItemDrop().getItemStack();
        if (isButton(it)) {
            event.setCancelled(true);
            return;
        }
        if (isHammer(it)) {                                       // 던지면 바로 사라짐
            event.getItemDrop().remove();
            vanish(event.getPlayer());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickupHammer(EntityPickupItemEvent event) {
        ItemStack it = event.getItem().getItemStack();
        if (!isHammer(it)) return;
        event.setCancelled(true);
        event.getItem().remove();
    }

    @EventHandler(ignoreCancelled = true)
    public void onHopperPickup(InventoryPickupItemEvent event) {
        if (isHammer(event.getItem().getItemStack())) {
            event.setCancelled(true);
            event.getItem().remove();
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMoveItem(InventoryMoveItemEvent event) {
        if (isHammer(event.getItem())) {
            event.setCancelled(true);
            event.getSource().removeItem(event.getItem());
        }
    }

    /** 이 능력의 창(모루·마법 부여대 등)이나 내 가방 화면이 아닌 곳에 넣으려 하면 사라짐 */
    private boolean hammerAllowedIn(Player p, InventoryView view) {
        InventoryType t = view.getTopInventory().getType();
        if (t == InventoryType.CRAFTING) return true;              // 내 가방 화면
        return isMine(p, view) && (t == InventoryType.ANVIL || t == InventoryType.ENCHANTING || t == InventoryType.GRINDSTONE
                || t == InventoryType.SMITHING || t == InventoryType.WORKBENCH);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInvClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() instanceof CrafterHolder ch) {
            handleCrafterClick(event, p, ch);
            return;
        }
        // 버튼 보호
        if (isButton(event.getCurrentItem()) || isButton(event.getCursor())
                || (event.getHotbarButton() >= 0 && isButton(p.getInventory().getItem(event.getHotbarButton())))) {
            event.setCancelled(true);
            return;
        }
        // 망치
        if (hammerAllowedIn(p, event.getView())) return;
        boolean intoTop = false;
        ItemStack moving = null;
        if (event.getClickedInventory() == top) {
            if (isHammer(event.getCursor())) {
                intoTop = true;
                moving = event.getCursor();
            } else if (event.getAction() == InventoryAction.HOTBAR_SWAP && event.getHotbarButton() >= 0
                    && isHammer(p.getInventory().getItem(event.getHotbarButton()))) {
                intoTop = true;
            } else if (event.getClick() == org.bukkit.event.inventory.ClickType.SWAP_OFFHAND && isHammer(p.getInventory().getItemInOffHand())) {
                intoTop = true;
            }
        } else if (event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY && isHammer(event.getCurrentItem())) {
            intoTop = true;
        }
        if (!intoTop) return;
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (isHammer(p.getItemOnCursor())) p.setItemOnCursor(null);
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) if (isHammer(inv.getItem(i))) inv.setItem(i, null);
            for (int i = 0; i < top.getSize(); i++) if (isHammer(top.getItem(i))) top.setItem(i, null);
            vanish(p);
        });
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInvDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getHolder() instanceof CrafterHolder) {         // 끌어서 놓기도 견본 등록
            event.setCancelled(true);
            ItemStack cursor = event.getOldCursor();
            if (cursor == null || cursor.getType().isAir()) return;
            if (recipesFor(cursor.getType()).isEmpty()) {
                plugin.getAbilityManager().flashError(p, "조합법이 없는 아이템입니다");
                return;
            }
            boolean any = false;
            for (int raw : event.getRawSlots()) {
                if (raw < top.getSize()) {
                    top.setItem(raw, new ItemStack(cursor.getType()));
                    any = true;
                }
            }
            if (any) p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 1.4f);
            return;
        }
        if (isButton(event.getOldCursor())) {
            event.setCancelled(true);
            return;
        }
        if (!isHammer(event.getOldCursor()) || hammerAllowedIn(p, event.getView())) return;
        boolean intoTop = false;
        for (int raw : event.getRawSlots()) if (raw < top.getSize()) intoTop = true;
        if (!intoTop) return;
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (isHammer(p.getItemOnCursor())) p.setItemOnCursor(null);
            vanish(p);
        });
    }

    /** 액자·거치대에 넣으려 하면 사라짐 */
    @EventHandler(priority = EventPriority.LOW)
    public void onFrame(PlayerInteractEntityEvent event) {
        Player p = event.getPlayer();
        ItemStack hand = event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND ? p.getInventory().getItemInOffHand() : p.getInventory().getItemInMainHand();
        if (!isHammer(hand)) return;
        Entity e = event.getRightClicked();
        if (e instanceof ItemFrame || e instanceof org.bukkit.entity.Allay || e instanceof org.bukkit.entity.Fox) {
            event.setCancelled(true);
            if (event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) p.getInventory().setItemInOffHand(null);
            else p.getInventory().setItemInMainHand(null);
            vanish(p);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (!isHammer(event.getPlayerItem())) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        if (event.getHand() == org.bukkit.inventory.EquipmentSlot.OFF_HAND) p.getInventory().setItemInOffHand(null);
        else p.getInventory().setItemInMainHand(null);
        vanish(p);
    }

    // =========================================================================
    // 패시브 : 점프 · 낙하 피해 · 철퇴 피해
    // =========================================================================

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = state(p);
        boolean jump = event.getInput().isJump();
        boolean edge = jump && !s.jumpDown;
        s.jumpDown = jump;
        if (!edge) return;
        if (serverTick - s.lastJumpTick > JUMP_WINDOW_TICKS.i()) {
            s.lastJumpTick = serverTick;
            return;
        }
        s.lastJumpTick = -100;
        if (System.currentTimeMillis() < s.jumpCdUntil) return;
        double height = JUMP_BASE.d() + Math.floor(StatBridge.getMagic(p) / 2.0) * JUMP_PER_2_MAGIC.d();
        org.bukkit.util.Vector v = p.getVelocity();
        p.setVelocity(new org.bukkit.util.Vector(v.getX(), AbilityUtil.upwardSpeedForHeight(height), v.getZ()));
        double haste = Math.max(0, Math.min(MAX_SKILL_HASTE, StatBridge.getSkillHaste(p)));
        s.jumpCdUntil = System.currentTimeMillis() + (long) (JUMP_COOLDOWN.d() * (1 - haste / 100.0) * 1000);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 12, 0.3, 0.05, 0.3, 0.05);
        p.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1f, 1.1f);
        plugin.getAbilityManager().showActionBar(p);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p) || !owns(p)) return;
        if (p.getInventory().getItemInMainHand().getType() == Material.MACE) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMaceHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || !owns(p)) return;
        if (AbilityUtil.isDealingAbilityDamage()) return;
        if (p.getInventory().getItemInMainHand().getType() != Material.MACE) return;
        event.setDamage(event.getDamage() * MACE_BONUS.d());
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        serverTick++;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null) continue;
            if (!owns(p)) {
                s.view = null;
                continue;
            }
            if (s.view != null && !sameView(p.getOpenInventory(), s.view)) {
                s.view = null;
                s.station = null;
            }
            // 화로 · 훈연기 · 용광로 · 양조기 : 창이 닫혀 있어도 계속 진행
            if (!s.machinesLoaded) {
                for (Station k : new Station[]{Station.FURNACE, Station.SMOKER, Station.BLAST, Station.BREWING}) machine(p, s, k);
                s.machinesLoaded = true;
            }
            for (Map.Entry<Station, Machine> me : s.machines.entrySet()) {
                Station st = me.getKey();
                Machine m = me.getValue();
                InventoryView v = s.view != null && s.station == st ? s.view : null;
                if (v != null) syncIn(v, m);
                if (st == Station.BREWING) tickBrewing(p, m, v);
                else tickFurnace(p, st, m, v);
                if (v != null) syncOut(v, m);
                if (serverTick % 200 == 0) saveMachine(p, st, m);       // 10초마다 저장 (서버가 갑자기 꺼져도)
            }
            tickCrafter(p, s);
            if (s.menuOn || System.currentTimeMillis() < s.jumpCdUntil) plugin.getAbilityManager().showActionBar(p);
        }
        if (serverTick % 20 == 0) for (Player p : Bukkit.getOnlinePlayers()) purgeForeignHammers(p);
    }

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null) return null;
        if (s.menuOn) {
            return Component.text("⚒ " + (s.page + 1) + "/2 페이지 - 숫자키로 칸을 들고 좌클릭 · F = 닫기", NamedTextColor.GOLD);
        }
        long left = s.jumpCdUntil - System.currentTimeMillis();
        if (left > 0) return Component.text("⚒ 점프 " + String.format("%.1f", left / 1000.0) + "초", NamedTextColor.GRAY);
        return null;
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        State s = states.get(uuid);
        if (s != null) s.jumpCdUntil = 0;   // 능력을 새로 받으면 더블 점프 쿨타임도 초기화
        // 능력이 다른 것으로 바뀌었으면 화로 · 양조기 안의 아이템을 돌려주고 비움 (같은 능력을 다시 받은 경우는 그대로)
        Player p = Bukkit.getPlayer(uuid);
        if (p != null && !owns(p)) {
            State st = s != null ? s : new State();
            for (Station k : new Station[]{Station.FURNACE, Station.SMOKER, Station.BLAST, Station.BREWING}) {
                Machine m = machine(p, st, k);
                for (ItemStack it : m.inv.getContents()) if (it != null && !it.getType().isAir()) giveOrDrop(p, it);
                m.inv.clear();
                m.burn = m.brewFuel = m.brewTime = m.cook = 0;
                giveXp(p, m);
                saveMachine(p, k, m);
            }
            st.machines.clear();
            st.machinesLoaded = false;
        }
    }

    /** 다시 들어오면 나가 있던 시간만큼 더블 점프 쿨타임을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.jumpCdUntil > System.currentTimeMillis() - offlineMs) s.jumpCdUntil += offlineMs;
    }

    /** 캐릭터 전환 : 화로 등을 저장하고 메모리는 비움 (다른 캐릭터 화로와 섞이지 않게) */
    @Override
    public void onCharacterLeave(Player player) {
        onQuit(player.getUniqueId());
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        s.machines.clear();
        s.machinesLoaded = false;
    }

    /** 나갈 때 : 창·망치만 정리하고 더블 점프 쿨타임은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (s != null && p != null && s.menuOn) exitMenu(p, s);
        if (s != null) {
            if (p != null) {                                   // 열린 화로 창 내용 반영 후 저장
                if (s.view != null && isMachine(s.station)) syncIn(s.view, machine(p, s, s.station));
                for (Map.Entry<Station, Machine> me : s.machines.entrySet()) saveMachine(p, me.getKey(), me.getValue());
            }
            s.view = null;
            s.station = null;
        }
        if (p != null) {
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) if (isHammer(inv.getItem(i))) inv.setItem(i, null);   // 능력이 바뀌면 망치도 사라짐
        }
    }
}
