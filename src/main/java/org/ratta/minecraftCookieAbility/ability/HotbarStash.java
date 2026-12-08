package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.function.Predicate;

/**
 * 핫바 9칸 임시 보관 공용 (57·58·59·62번 버튼 선택창, 69·70번 전투태세)
 *
 * save : 핫바 9칸 + 들고 있던 칸을 복사해서 돌려주고, 플레이어 데이터(PDC)에도 직렬화 → 서버가 꺼져도 다음 접속 때 복구
 * restore : 칸마다 (내 버튼·무기가 아닌) 다른 물건이 들어와 있으면 가방으로 옮기고 (꽉 차면 바닥) 저장한 물건을 되돌림
 * restoreOnJoin : 접속 때 PDC 에 남아 있으면 (서버가 꺼졌던 경우) 버튼을 지우고 복구. 남아 있었으면 true
 *
 * 💡 PDC 키 이름은 능력마다 예전 그대로 (builder_saved_0 … / gunner_saved0 …) — 바꾸면 이미 보관 중인 핫바를 못 찾음
 */
public final class HotbarStash {

    private final NamespacedKey[] savedKeys = new NamespacedKey[9];
    private final NamespacedKey heldKey;
    private final Predicate<ItemStack> ours;

    /**
     * @param savedPrefix 칸 키 앞부분 (뒤에 0~8 이 붙음)
     * @param heldName    들고 있던 칸 키
     * @param ours        이 능력의 버튼·무기 아이템인지 (복구할 때 지움)
     */
    public HotbarStash(JavaPlugin plugin, String savedPrefix, String heldName, Predicate<ItemStack> ours) {
        for (int i = 0; i < 9; i++) savedKeys[i] = new NamespacedKey(plugin, savedPrefix + i);
        this.heldKey = new NamespacedKey(plugin, heldName);
        this.ours = ours;
    }

    /** 핫바 9칸 복사 (+ PDC 저장). 들고 있던 칸 번호도 PDC 에 */
    public ItemStack[] save(Player p) {
        PlayerInventory inv = p.getInventory();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        ItemStack[] saved = new ItemStack[9];
        AbilityUtil.stashed.add(p.getUniqueId());
        for (int i = 0; i < 9; i++) {
            ItemStack it = inv.getItem(i);
            saved[i] = it == null ? null : it.clone();
            if (it != null && !it.getType().isAir()) pdc.set(savedKeys[i], PersistentDataType.BYTE_ARRAY, it.serializeAsBytes());
            else pdc.remove(savedKeys[i]);
        }
        pdc.set(heldKey, PersistentDataType.INTEGER, inv.getHeldItemSlot());
        // 핫바를 바꾸는 능력 중 무기 효과는 보관 직전 들고 있던 무기 기준 (CombatStance 는 이 뒤에 자기 기준으로 덮어씀)
        AbilityUtil.setStanceWeapon(p.getUniqueId(), saved[inv.getHeldItemSlot()]);
        return saved;
    }

    /** 보관 중인 핫바를 고쳤을 때 (예 : 57번이 재료를 빼감) PDC 저장본도 다시 씀 */
    public void updateSaved(Player p, ItemStack[] saved) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        for (int i = 0; i < 9; i++) {
            ItemStack it = saved == null ? null : saved[i];
            if (it != null && !it.getType().isAir()) pdc.set(savedKeys[i], PersistentDataType.BYTE_ARRAY, it.serializeAsBytes());
            else pdc.remove(savedKeys[i]);
        }
    }

    /** 저장한 핫바로 되돌림 (saved 가 null 이면 칸을 비움) + PDC 정리 */
    public void restore(Player p, ItemStack[] saved, int held) {
        PlayerInventory inv = p.getInventory();
        // 그 칸에 다른 물건이 들어와 있으면 가방으로 — 핫바를 다 되돌린 뒤에 넣음
        // (2026-12-08 : 먼저 넣으면 아직 안 되돌린 핫바 빈 칸에 들어갔다가 덮어써져 사라짐)
        java.util.List<ItemStack> foreign = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            ItemStack cur = inv.getItem(i);
            if (cur != null && !cur.getType().isAir() && !ours.test(cur)) foreign.add(cur);
            inv.setItem(i, saved == null ? null : saved[i]);
        }
        for (ItemStack it : foreign) giveOrDrop(p, it);
        inv.setHeldItemSlot(held);
        clearPdc(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
    }

    /** 접속 때 : PDC 에 보관된 핫바가 있으면 복구하고 true */
    public boolean restoreOnJoin(Player p) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (!pdc.has(heldKey, PersistentDataType.INTEGER)) return false;
        PlayerInventory inv = p.getInventory();
        java.util.List<ItemStack> foreign = new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) {
            if (ours.test(inv.getItem(i))) inv.setItem(i, null);
            byte[] bytes = pdc.get(savedKeys[i], PersistentDataType.BYTE_ARRAY);
            if (bytes != null) {
                ItemStack back = ItemStack.deserializeBytes(bytes);
                ItemStack cur = inv.getItem(i);
                if (cur != null && !cur.getType().isAir()) foreign.add(cur);
                inv.setItem(i, back);
            }
        }
        for (ItemStack it : foreign) giveOrDrop(p, it);
        Integer held = pdc.get(heldKey, PersistentDataType.INTEGER);
        if (held != null) inv.setHeldItemSlot(held);
        clearPdc(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        return true;
    }

    public void clearPdc(Player p) {
        AbilityUtil.stashed.remove(p.getUniqueId());
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        for (NamespacedKey k : savedKeys) pdc.remove(k);
        pdc.remove(heldKey);
    }

    /** 가방에 넣고, 꽉 차면 발밑에 떨어뜨림 */
    public static void giveOrDrop(Player p, ItemStack it) {
        if (it == null || it.getType().isAir()) return;
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
    }
}
