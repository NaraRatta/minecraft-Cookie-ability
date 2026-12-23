package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.view.AnvilView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 모루로 능력용 인챈트 붙이기 (2026-12-19, 사용자 "이번 플러그인에 넣자")
 *   검 · 도끼 · 활 에 다중 발사 · 관통 · 빠른 장전 · 무한 을 책 (또는 그 인챈트가 붙은 아이템) 으로 붙일 수 있게 함.
 *   바닐라가 원래 붙이는 것 (활 무한 등) 은 바닐라 그대로. 서로 막는 인챈트 (다중 발사 ↔ 관통, 무한 ↔ 수선) 는 그대로 막음.
 *   책 + 책 은 무한만 여기서 (바닐라는 I 이 최대라 I + I = I 로 나옴, 2026-12-23 사용자 제보), 나머지 책은 바닐라 그대로.
 *   같은 단계끼리 합치면 +1 (최대 단계까지), 다르면 높은 쪽. 무한만 두 단계를 더함 (최대 III).
 */
public final class AnvilEnchants implements Listener {

    private static final List<Enchantment> EXTRA = List.of(
            Enchantment.MULTISHOT, Enchantment.PIERCING, Enchantment.QUICK_CHARGE, Enchantment.INFINITY);
    /** 붙이는 단계마다 더하는 레벨 비용 — 임의로 정한 값 */
    private static final int COST_PER_LEVEL = 2;
    /** 무한 최대 단계 (I · II · III = 25 · 50 · 75% 돌려줌) */
    public static final int INFINITY_MAX = 3;

    private static boolean target(ItemStack it) {
        if (it == null || it.getType().isAir()) return false;
        Material m = it.getType();
        return Tag.ITEMS_SWORDS.isTagged(m) || Tag.ITEMS_AXES.isTagged(m) || m == Material.BOW;
    }

    /** 인챈트 책이면 책에 담긴 쪽, 아니면 아이템에 붙은 쪽에 넣음 */
    private static void put(ItemStack it, Enchantment e, int level) {
        if (it.getItemMeta() instanceof EnchantmentStorageMeta esm) {
            esm.addStoredEnchant(e, level, true);
            it.setItemMeta(esm);
        } else it.addUnsafeEnchantment(e, level);
    }

    private static Map<Enchantment, Integer> enchantsOf(ItemStack it) {
        Map<Enchantment, Integer> out = new HashMap<>(it.getEnchantments());
        if (it.getItemMeta() instanceof EnchantmentStorageMeta esm) out.putAll(esm.getStoredEnchants());
        return out;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPrepare(PrepareAnvilEvent event) {
        AnvilView view = event.getView();
        ItemStack left = view.getTopInventory().getItem(0);
        ItemStack right = view.getTopInventory().getItem(1);
        boolean leftBook = left != null && left.getType() == Material.ENCHANTED_BOOK;
        if (!leftBook && !target(left) || right == null || right.getType().isAir()) return;
        boolean book = right.getType() == Material.ENCHANTED_BOOK;
        if (!book && right.getType() != left.getType()) return;          // 같은 종류 아이템끼리 합치기만
        Map<Enchantment, Integer> from = enchantsOf(right);
        ItemStack base = event.getResult();
        boolean vanilla = base != null && !base.getType().isAir();
        ItemStack result = vanilla ? base.clone() : left.clone();
        Map<Enchantment, Integer> mine = enchantsOf(left);
        int added = 0;
        boolean changed = false;
        for (Enchantment e : EXTRA) {
            Integer lv = from.get(e);
            if (lv == null || lv <= 0) continue;
            boolean inf = e == Enchantment.INFINITY;                       // 무한은 III 까지 (활도 바닐라 I 대신 여기서, 2026-12-23)
            if (!inf && (leftBook || e.canEnchantItem(left))) continue;                  // 바닐라가 원래 붙이는 것 = 바닐라 계산 그대로
            int max = inf ? INFINITY_MAX : e.getMaxLevel();
            int was = mine.getOrDefault(e, 0);
            int want = inf ? Math.min(max, was + lv)                        // 무한은 단계를 더함 (II + I = III, 2026-12-23 사용자)
                    : was == lv ? Math.min(max, lv + 1) : Math.max(was, Math.min(max, lv));
            Map<Enchantment, Integer> now = enchantsOf(result);
            int have = now.getOrDefault(e, 0);
            if (want <= have) continue;
            boolean blocked = false;
            for (Enchantment o : now.keySet()) {
                if (o != e && o.conflictsWith(e)) blocked = true;
            }
            if (blocked) continue;
            put(result, e, want);
            changed = true;
            // 바닐라도 계산하는 무한 (책 · 활) 은 바닐라 비용 그대로 : 화면이 먼저 보여 주는 숫자와 같아야 안 깜빡임 (4 → 6)
            if (!(inf && vanilla && (leftBook || e.canEnchantItem(left)))) added += Math.max(0, want - Math.max(was, have));
        }
        if (!changed) return;
        event.setResult(result);
        if (added == 0 && vanilla) return;                                 // 비용은 바닐라 그대로
        int cost = (vanilla ? view.getRepairCost() : 0) + added * COST_PER_LEVEL;
        view.setRepairCost(Math.max(1, cost));
    }
}
