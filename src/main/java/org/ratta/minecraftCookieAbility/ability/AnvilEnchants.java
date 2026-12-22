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
 *   같은 단계끼리 합치면 +1 (최대 단계까지), 다르면 높은 쪽.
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
        if (!target(left) || right == null || right.getType().isAir()) return;
        boolean book = right.getType() == Material.ENCHANTED_BOOK;
        if (!book && right.getType() != left.getType()) return;          // 같은 종류 아이템끼리 합치기만
        Map<Enchantment, Integer> from = enchantsOf(right);
        ItemStack base = event.getResult();
        boolean vanilla = base != null && !base.getType().isAir();
        ItemStack result = vanilla ? base.clone() : left.clone();
        int added = 0;
        for (Enchantment e : EXTRA) {
            Integer lv = from.get(e);
            if (lv == null || lv <= 0) continue;
            boolean inf = e == Enchantment.INFINITY;                       // 무한은 III 까지 (활도 바닐라 I 대신 여기서, 2026-12-23)
            if (!inf && e.canEnchantItem(left)) continue;                  // 바닐라가 원래 붙이는 것 = 바닐라 계산 그대로
            int max = inf ? INFINITY_MAX : e.getMaxLevel();
            int was = left.getEnchantmentLevel(e);
            int want = was == lv ? Math.min(max, lv + 1) : Math.max(was, Math.min(max, lv));
            int have = result.getEnchantmentLevel(e);
            if (want <= have) continue;
            boolean blocked = false;
            for (Enchantment o : result.getEnchantments().keySet()) {
                if (o != e && o.conflictsWith(e)) blocked = true;
            }
            if (blocked) continue;
            result.addUnsafeEnchantment(e, want);
            added += want - have;
        }
        if (added == 0) return;
        event.setResult(result);
        int cost = (vanilla ? view.getRepairCost() : 0) + added * COST_PER_LEVEL;
        view.setRepairCost(Math.max(1, cost));
    }
}
