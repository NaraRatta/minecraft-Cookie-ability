package org.ratta.minecraftCookieAbility;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;

/**
 * 캐릭터 전환 연결 (2026-12-22 사용자) — 메뉴 플러그인 (cookie-menu) 이 리플렉션으로 부름. 이름 · 인자를 바꾸면 메뉴도 같이 고칠 것
 *   능력 정보 = 능력 번호 · 뽑기 되돌리기 · 쿨타임 4칸 · 플레이어에 저장된 능력 데이터 (PDC : 창고 · 부적 · 화로 등) 전부 캐릭터별
 *   탄약 · 토큰 같은 메모리 값은 AbilityManager 가 능력마다 그대로 들고 있음 (서버를 껐다 켜면 꽉 참 = 원래 규칙)
 */
public final class CharacterLink {

    private final MinecraftCookieAbility plugin;

    CharacterLink(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

    /** 진짜로 받은 능력 번호 (없으면 0) */
    public int ability(Player p) {
        return plugin.getAbilityStorage().getAbility(p.getUniqueId());
    }

    /** 능력 이름 (없으면 null) */
    public String abilityName(int id) {
        Ability a = plugin.getAbilityManager().getAbilityById(id);
        return a == null ? null : a.name();
    }

    /** 고급 뽑기에서 고르는 중이면 전환 X */
    public boolean busy(Player p) {
        return Gacha.isPending(p);
    }

    /** 하던 기술 · 전투태세를 끝내고 핫바 · 갑옷을 원래대로. false = 아직 보관 중인 물건이 있어 전환하면 안 됨 */
    public boolean settle(Player p, int slot) {
        plugin.getAbilityManager().leaveCharacter(p, slot);
        return !AbilityUtil.isStashed(p);
    }

    /** 지금 능력 정보 (settle 뒤에 부름) */
    public Map<String, Object> capture(Player p) {
        AbilityManager m = plugin.getAbilityManager();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ability", ability(p));
        out.put("undo", Gacha.undoOf(p));
        out.put("cools", m.copyCooldowns(p));
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        PersistentDataContainer copy = pdc.getAdapterContext().newPersistentDataContainer();
        pdc.copyTo(copy, true);
        for (NamespacedKey k : copy.getKeys()) if (!k.getNamespace().equals(namespace())) copy.remove(k);
        try {
            out.put("pdc", copy.serializeToBytes());
        } catch (IOException e) {
            throw new IllegalStateException("능력 데이터를 저장하지 못함", e);
        }
        return out;
    }

    /** 다른 캐릭터의 능력 정보를 넣음. 빈 map = 새 캐릭터 (능력 없음) */
    public void apply(Player p, int slot, Map<String, Object> in) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        for (NamespacedKey k : pdc.getKeys()) if (k.getNamespace().equals(namespace())) pdc.remove(k);
        int ability = in.get("ability") instanceof Integer i ? i : AbilityStorage.NONE;
        plugin.getAbilityManager().dropForeign(p, slot, ability);      // 같은 능력을 다른 캐릭터가 쓰던 값이면 비움 (PDC 를 넣기 전에)
        if (in.get("pdc") instanceof byte[] b && b.length > 0) {
            try {
                pdc.readFromBytes(b, false);
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "능력 데이터를 읽지 못함 : " + p.getName(), e);
            }
        }
        setAbility(p, ability);
        Gacha.setUndo(p, in.get("undo") instanceof Integer u ? u : -1);
        int[] cools = new int[Cool.values().length];
        if (in.get("cools") instanceof int[] c) System.arraycopy(c, 0, cools, 0, Math.min(c.length, cools.length));
        plugin.getAbilityManager().enterCharacter(p, slot, ability, cools);
    }

    // ===== 다른 플러그인 (cookie-warp, 2026-12-23) =====

    /** 능력 기술을 쓰는 중 (무장 · 사용 중 표시 · 대시 판정 중) */
    public boolean inAction(Player p) {
        Ability a = plugin.getAbilityManager().getAbility(p);
        return AbilityUtil.isStashed(p) || a != null && a.inUse(p) || org.ratta.minecraftCookieAbility.ability.SprintDash.isGhost(p);
    }

    /** 다른 화면을 보는 동안 F · 클릭 · 대시 같은 능력 입력을 막음 */
    public void freeze(Player p, boolean on) {
        AbilityUtil.setFrozen(p.getUniqueId(), on);
    }

    // ===== 애드온 (2026-12-22) =====

    /** 지금 능력의 애드온 : {이름, 설명 List<String>, 아이콘 Material, 켜짐 Boolean, 열림 Boolean} */
    public java.util.List<Object[]> addOns(Player p) {
        java.util.List<Object[]> out = new java.util.ArrayList<>();
        Ability a = plugin.getAbilityManager().getAbility(p);
        if (a == null) return out;
        int opened = org.ratta.minecraftCookieAbility.ability.AddOns.opened(p, a), i = 0;
        for (var x : a.addOns()) {
            out.add(new Object[]{x.name(), x.lore(), x.icon(), org.ratta.minecraftCookieAbility.ability.AddOns.on(p, a.id(), i), i < opened});
            i++;
        }
        return out;
    }

    /** 지금 애드온을 바꿀 수 없는 까닭 (바꿀 수 있으면 null) */
    public String addOnBlocked(Player p) {
        return org.ratta.minecraftCookieAbility.ability.AddOns.blocked(p);
    }

    public boolean toggleAddOn(Player p, int index) {
        return org.ratta.minecraftCookieAbility.ability.AddOns.toggle(p, index);
    }

    /** 전환 도중 서버가 꺼졌을 때 능력 번호만 맞춤 */
    public void setAbility(Player p, int ability) {
        if (ability(p) != ability) plugin.getAbilityStorage().setAbility(p, ability);
        plugin.getAbilityManager().refresh(p);
    }

    private String namespace() {
        return new NamespacedKey(plugin, "x").getNamespace();
    }
}
