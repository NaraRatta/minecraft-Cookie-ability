package org.ratta.minecraftCookieAbility;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * 능력 뽑기 (2026-12-18 사용자) — 코인은 메뉴 플러그인 (cookie-menu) 이 받고 콘솔로 부름
 *   /ck-gacha roll <대상> : 지금 능력 빼고 같은 확률로 하나 (제목 X, 소리 O)
 *   /ck-gacha undo <대상> : 바로 전 뽑기 전 능력으로 되돌림. 뽑기 한 번에 한 번만 (두 번 연속 X)
 *   /ck-gacha pick <대상> : 고급 뽑기 — 지금 능력 빼고 서로 다른 5개를 띄워 무조건 하나 고름 (창을 닫으면 다시 열림, 나갔다 와도)
 * 메뉴가 읽는 스코어보드 : gacha_count = 성공할 때마다 +1 (메뉴가 실패하면 코인 돌려줌), gacha_undo = 되돌릴 능력 번호 (-1 = 못 함), gacha_pending = 1 이면 고급 뽑기 고르는 중
 */
public final class Gacha implements Listener {

    public static final String UNDO = "gacha_undo", PENDING = "gacha_pending", COUNT = "gacha_count";
    private static final int CHOICES = 5;

    private final JavaPlugin plugin;
    private final AbilityStorage storage;
    private final org.ratta.minecraftCookieAbility.ability.AbilityManager manager;
    private final AbilityDescriptions descriptions;
    private final Consumer<Player> afterGive;
    private final NamespacedKey choicesKey;

    /** 고급 뽑기 창 */
    private static final class Choice implements InventoryHolder {
        final List<Integer> ids;
        Inventory inv;

        Choice(List<Integer> ids) {
            this.ids = ids;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    public Gacha(JavaPlugin plugin, AbilityStorage storage, org.ratta.minecraftCookieAbility.ability.AbilityManager manager,
                 AbilityDescriptions descriptions, Consumer<Player> afterGive) {
        this.plugin = plugin;
        this.storage = storage;
        this.manager = manager;
        this.descriptions = descriptions;
        this.afterGive = afterGive;
        this.choicesKey = new NamespacedKey(plugin, "gacha_choices");
        objective(UNDO, "되돌릴 능력");
        objective(PENDING, "고급 뽑기 중");
        objective(COUNT, "뽑기 횟수");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    // ===== 스코어보드 =====

    private static Objective objective(String name, String shown) {
        var board = Bukkit.getScoreboardManager().getMainScoreboard();
        Objective o = board.getObjective(name);
        if (o == null) o = board.registerNewObjective(name, Criteria.DUMMY, Component.text(shown));
        return o;
    }

    private static void setScore(Player p, String name, int v) {
        objective(name, name).getScore(p).setScore(v);
    }

    private static int score(Player p, String name, int def) {
        Score s = objective(name, name).getScore(p);
        return s.isScoreSet() ? s.getScore() : def;
    }

    private static void bump(Player p) {
        setScore(p, COUNT, score(p, COUNT, 0) + 1);
    }

    /** 관리자가 /ck-ability 로 바꾸면 되돌리기 없앰 */
    public static void clearUndo(Player p) {
        setScore(p, UNDO, -1);
    }

    /** 캐릭터 전환용 (CharacterLink) */
    static int undoOf(Player p) {
        return score(p, UNDO, -1);
    }

    static void setUndo(Player p, int back) {
        setScore(p, UNDO, back);
    }

    static boolean isPending(Player p) {
        return score(p, PENDING, 0) == 1;
    }

    // ===== 명령 =====

    public LiteralCommandNode<CommandSourceStack> build() {
        return Commands.literal("ck-gacha")
                .requires(s -> s.getSender().hasPermission(AbilityCommand.PERMISSION))
                .then(Commands.literal("roll").then(target(this::roll)))
                .then(Commands.literal("undo").then(target(this::undo)))
                .then(Commands.literal("pick").then(target(this::pick)))
                .build();
    }

    private interface Action {
        boolean run(Player p);
    }

    private com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ?> target(Action action) {
        return Commands.argument("대상", ArgumentTypes.players()).executes(ctx -> {
            int ok = 0;
            for (Player p : ctx.getArgument("대상", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource())) {
                if (action.run(p)) ok++;
            }
            return ok > 0 ? Command.SINGLE_SUCCESS : 0;
        });
    }

    private List<Integer> pool(Player p) {
        List<Integer> pool = manager.ids();
        pool.remove(Integer.valueOf(storage.getAbility(p.getUniqueId())));
        return pool;
    }

    /** 능력 주기 + 되돌리기 준비 (바로 전 능력) */
    private void give(Player p, int ability) {
        int before = storage.getAbility(p.getUniqueId());
        storage.setAbility(p, ability);
        afterGive.accept(p);
        setScore(p, UNDO, before);
        p.sendMessage(Component.text("능력 " + ability + "번이 부여되었습니다.", NamedTextColor.GREEN));
        descriptions.show(p, ability);
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
    }

    private boolean roll(Player p) {
        if (pending(p) != null) return false;
        List<Integer> pool = pool(p);
        if (pool.isEmpty()) return false;
        give(p, pool.get(ThreadLocalRandom.current().nextInt(pool.size())));
        bump(p);
        return true;
    }

    private boolean undo(Player p) {
        int back = score(p, UNDO, -1);
        if (back < 0 || pending(p) != null) return false;
        storage.setAbility(p, back);
        afterGive.accept(p);
        setScore(p, UNDO, -1);                               // 두 번 연속 X
        bump(p);
        if (back == AbilityStorage.NONE) {
            p.sendMessage(Component.text("되돌렸습니다. (능력 없음)", NamedTextColor.GRAY));
        } else {
            p.sendMessage(Component.text("능력 " + back + "번으로 되돌렸습니다.", NamedTextColor.GREEN));
            descriptions.show(p, back);
        }
        p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.5f, 1.4f);
        return true;
    }

    private boolean pick(Player p) {
        if (pending(p) != null) return false;
        List<Integer> pool = pool(p);
        if (pool.isEmpty()) return false;
        Collections.shuffle(pool);
        List<Integer> ids = new ArrayList<>(pool.subList(0, Math.min(CHOICES, pool.size())));
        p.getPersistentDataContainer().set(choicesKey, PersistentDataType.STRING,
                String.join(",", ids.stream().map(String::valueOf).toList()));
        setScore(p, PENDING, 1);
        bump(p);
        p.playSound(p.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 0.8f, 1.0f);
        open(p, ids);
        return true;
    }

    private List<Integer> pending(Player p) {
        String s = p.getPersistentDataContainer().get(choicesKey, PersistentDataType.STRING);
        if (s == null || s.isBlank()) return null;
        List<Integer> ids = new ArrayList<>();
        for (String part : s.split(",")) {
            try {
                int id = Integer.parseInt(part.trim());
                if (manager.getAbilityById(id) != null) ids.add(id);
            } catch (NumberFormatException ignored) {
            }
        }
        return ids.isEmpty() ? null : ids;
    }

    // ===== 고급 뽑기 창 (호퍼 = 딱 5칸) =====

    private void open(Player p, List<Integer> ids) {
        Choice c = new Choice(ids);
        c.inv = Bukkit.createInventory(c, InventoryType.HOPPER, Component.text("능력을 하나 고르세요"));
        for (int i = 0; i < ids.size(); i++) {
            int id = ids.get(i);
            ItemStack it = new ItemStack(Material.ENCHANTED_BOOK);
            it.editMeta(m -> {
                m.customName(Component.text(id + "번 - " + descriptions.name(id), NamedTextColor.GOLD)
                        .decoration(TextDecoration.ITALIC, false).decorate(TextDecoration.BOLD));
                List<Component> lore = new ArrayList<>();
                for (String line : descriptions.plain(id)) {
                    for (String w : wrap(line, 34)) {
                        lore.add(Component.text(w, line.startsWith("[") ? NamedTextColor.YELLOW : NamedTextColor.GRAY)
                                .decoration(TextDecoration.ITALIC, false));
                    }
                }
                lore.add(Component.empty());
                lore.add(Component.text("클릭해서 고르기", NamedTextColor.GREEN).decoration(TextDecoration.ITALIC, false));
                m.lore(lore);
            });
            c.inv.setItem(i, it);
        }
        p.openInventory(c.inv);
    }

    private static List<String> wrap(String s, int width) {
        List<String> out = new ArrayList<>();
        while (s.length() > width) {
            int cut = s.lastIndexOf(' ', width);
            if (cut <= width / 2) cut = width;
            out.add(s.substring(0, cut));
            s = "  " + s.substring(cut).trim();
        }
        out.add(s);
        return out;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder(false) instanceof Choice c)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() != e.getView().getTopInventory() || !(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();
        if (slot < 0 || slot >= c.ids.size()) return;
        List<Integer> now = pending(p);
        if (now == null || !now.contains(c.ids.get(slot))) return;
        p.getPersistentDataContainer().remove(choicesKey);
        setScore(p, PENDING, 0);
        Bukkit.getScheduler().runTask(plugin, () -> {
            p.closeInventory();
            give(p, c.ids.get(slot));
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof Choice) e.setCancelled(true);
    }

    /** 닫으면 다음 틱에 다시 (무조건 골라야 함) */
    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder(false) instanceof Choice)) return;
        if (e.getReason() == InventoryCloseEvent.Reason.DISCONNECT || !(e.getPlayer() instanceof Player p)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> reopen(p), 2L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (pending(p) == null) setScore(p, PENDING, 0);
        Bukkit.getScheduler().runTaskLater(plugin, () -> reopen(p), 40L);
    }

    /** 죽어 있거나 다른 창이 막아도 1초마다 다시 */
    private void tick() {
        for (Player p : Bukkit.getOnlinePlayers()) reopen(p);
    }

    private void reopen(Player p) {
        if (!p.isOnline() || p.isDead()) return;
        if (p.getOpenInventory().getTopInventory().getHolder(false) instanceof Choice) return;
        List<Integer> ids = pending(p);
        if (ids != null) open(p, ids);
    }
}
