package org.ratta.minecraftCookieAbility.test;

import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.datacomponent.DataComponentType;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.ratta.minecraftCookieAbility.AbilityCommand;

import java.util.Set;

/**
 * [테스트] 창 동작을 다른 무기에 붙이기.
 *
 * 창의 손동작 · 판정은 아이템 부품(데이터 컴포넌트)이라, 같은 재질의 창에서 부품을 복사해 옵니다.
 *   anim   = 좌클릭 손동작 (찌르기)            ATTACK_ANIMATION
 *   pierce = 좌클릭 찌르기 판정 (일직선 관통)   PIERCING_WEAPON + MINIMUM_ATTACK_CHARGE
 *   charge = 우클릭 꾹 = 돌격 자세             KINETIC_WEAPON + USE_EFFECTS + INTERACT_ANIMATION
 *   range  = 창 사거리                        ATTACK_RANGE
 *
 * /spear-test <anim|pierce|charge|range|all|reset> : 손에 든 무기에 붙이기 / 되돌리기
 *
 * 모루 : 무기 + 돌진(Lunge) 마법 부여 책 → 돌진 + 찌르기 손동작 · 판정 (돌진은 찌르기 공격에서 나감)
 */
public class SpearMotion implements Listener {

    private static final Set<DataComponentType> ANIM = Set.of(DataComponentTypes.ATTACK_ANIMATION);
    private static final Set<DataComponentType> PIERCE = Set.of(DataComponentTypes.PIERCING_WEAPON, DataComponentTypes.MINIMUM_ATTACK_CHARGE);
    private static final Set<DataComponentType> CHARGE = Set.of(DataComponentTypes.KINETIC_WEAPON, DataComponentTypes.USE_EFFECTS,
            DataComponentTypes.INTERACT_ANIMATION);
    private static final Set<DataComponentType> RANGE = Set.of(DataComponentTypes.ATTACK_RANGE);

    /** 돌진 책 레벨당 모루 비용 (임의로 정한 값) */
    private static final int COST_PER_LEVEL = 4;

    public SpearMotion(Plugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    /** 무기류 = 검 · 도끼 · 괭이(낫) · 철퇴 · 삼지창 (창은 원래 됨, 활 · 쇠뇌는 제외 — 임의로 정한 범위) */
    public static boolean isWeapon(ItemStack it) {
        if (it == null) return false;
        Material m = it.getType();
        if (Tag.ITEMS_SPEARS.isTagged(m)) return false;
        return Tag.ITEMS_SWORDS.isTagged(m) || Tag.ITEMS_AXES.isTagged(m) || Tag.ITEMS_HOES.isTagged(m)
                || m == Material.MACE || m == Material.TRIDENT;
    }

    /** 같은 재질의 창 (없으면 철 창) */
    private static ItemStack spearFor(Material m) {
        String n = m.name();
        for (String tier : new String[]{"WOODEN", "STONE", "COPPER", "IRON", "GOLDEN", "DIAMOND", "NETHERITE"}) {
            if (n.startsWith(tier + "_")) return new ItemStack(Material.valueOf(tier + "_SPEAR"));
        }
        return new ItemStack(Material.IRON_SPEAR);
    }

    private static void copy(ItemStack weapon, Set<DataComponentType> parts) {
        ItemStack spear = spearFor(weapon.getType());
        weapon.copyDataFrom(spear, parts::contains);
    }

    private static void reset(ItemStack weapon) {
        for (Set<DataComponentType> s : java.util.List.of(ANIM, PIERCE, CHARGE, RANGE))
            for (DataComponentType t : s) weapon.resetData(t);
    }

    // =========================================================================
    // 명령어
    // =========================================================================

    public LiteralCommandNode<CommandSourceStack> build() {
        var root = Commands.literal("spear-test")
                .requires(s -> s.getSender() instanceof Player && s.getSender().hasPermission(AbilityCommand.PERMISSION));
        for (String mode : new String[]{"anim", "pierce", "charge", "range", "all", "reset"}) {
            root.then(Commands.literal(mode).executes(ctx -> run((Player) ctx.getSource().getSender(), mode)));
        }
        return root.build();
    }

    private int run(Player p, String mode) {
        ItemStack hand = p.getInventory().getItemInMainHand();
        if (!isWeapon(hand)) {
            p.sendMessage(Component.text("무기(검 · 도끼 · 낫 · 철퇴 · 삼지창)를 손에 들어 주세요.", NamedTextColor.RED));
            return 0;
        }
        switch (mode) {
            case "anim" -> copy(hand, ANIM);
            case "pierce" -> copy(hand, PIERCE);
            case "charge" -> copy(hand, CHARGE);
            case "range" -> copy(hand, RANGE);
            case "all" -> { copy(hand, ANIM); copy(hand, PIERCE); copy(hand, CHARGE); copy(hand, RANGE); }
            default -> reset(hand);
        }
        p.getInventory().setItemInMainHand(hand);
        p.sendMessage(Component.text("[창 테스트] " + mode + " 적용 → " + hand.getType().name(), NamedTextColor.GREEN));
        return 1;
    }

    // =========================================================================
    // 모루 : 무기 + 돌진 책
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH)
    public void onAnvil(PrepareAnvilEvent e) {
        ItemStack left = e.getInventory().getItem(0), right = e.getInventory().getItem(1);
        if (!isWeapon(left) || right == null || right.getType() != Material.ENCHANTED_BOOK) return;
        if (!(right.getItemMeta() instanceof EnchantmentStorageMeta book)) return;
        int bookLv = book.getStoredEnchantLevel(Enchantment.LUNGE);
        if (bookLv <= 0) return;

        // 책에 다른 인챈트도 있어 바닐라가 결과를 만들었으면 그 위에 얹고, 아니면 왼쪽 무기에서 시작
        ItemStack base = e.getResult();
        ItemStack out = (base != null && !base.getType().isAir()) ? base.clone() : left.clone();
        int had = left.getEnchantmentLevel(Enchantment.LUNGE);
        int lv = had == bookLv ? had + 1 : Math.max(had, bookLv);
        lv = Math.min(lv, Enchantment.LUNGE.getMaxLevel());
        // 이미 같은 이상 레벨 + 찌르기 판정이 있으면 올려 줄 게 없음 → 바닐라 결과 그대로
        if (lv <= had && left.hasData(DataComponentTypes.PIERCING_WEAPON)) return;

        out.addUnsafeEnchantment(Enchantment.LUNGE, lv);
        copy(out, ANIM);
        copy(out, PIERCE);
        String rename = e.getView().getRenameText();
        if (rename != null && !rename.isBlank()) {
            ItemMeta meta = out.getItemMeta();
            meta.customName(Component.text(rename));
            out.setItemMeta(meta);
        }
        e.setResult(out);
        int vanilla = (base != null && !base.getType().isAir()) ? e.getView().getRepairCost() : 0;
        e.getView().setRepairCost(Math.max(1, vanilla + COST_PER_LEVEL * lv));
    }
}
