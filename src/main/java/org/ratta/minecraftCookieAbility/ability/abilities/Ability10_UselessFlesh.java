package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 10번 - 고유능력 : 쓸모 없는 피와 살   [유틸: 앉기 + F]
 *
 * 최대 체력의 10% 를 소모하고, 지속시간 동안
 *   - 이동속도 +30%
 *   - 사정거리(공격·블록 상호작용 거리) +1m
 *   - 흡수 보호막: 최대 체력의 100% + 마법 1당 0.5칸(1)
 * 지속시간 = 3초 + 마법 1당 0.1초 (cool_ac 로 표시). 끝나면 모든 효과(남은 보호막 포함)가 사라짐.
 * 쿨타임: 효과가 끝난 뒤 cool_ab 20초
 */
public class Ability10_UselessFlesh implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(10, "sit F", "cooldown", 2.0, "쿨타임 (cool_ab) — 2026-12-04 메모 : 20 → 2초, 기술가속 적용 X");
    private static final Patch.Val COST_RATIO = Patch.of(10, "sit F", "cost_ratio", 0.10, "최대 체력의 10% 소모");
    private static final Patch.Val BASE_DURATION = Patch.of(10, "sit F", "base_duration", 3.0, "기본 지속시간 (초)");
    private static final Patch.Val DURATION_PER_AP = Patch.of(10, "sit F", "duration_per_ap", 0.1, "마법 1당 +0.1초");
    private static final Patch.Val SPEED_BONUS = Patch.of(10, "sit F", "speed_bonus", 0.30, "이동속도 +30%");
    private static final Patch.Val REACH_BONUS = Patch.of(10, "sit F", "reach_bonus", 1.0, "사정거리 +1m");
    private static final Patch.Val SHIELD_RATIO = Patch.of(10, "sit F", "shield_ratio", 1.0, "보호막 = 최대 체력 × 100%");
    private static final Patch.Val SHIELD_PER_AP = Patch.of(10, "sit F", "shield_per_ap", 1.0, "마법 1당 보호막 +0.5칸 (= 체력 1)");
    // ===== 여기까지 =====

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey modKey;
    private final Set<UUID> active = new HashSet<>();

    public Ability10_UselessFlesh(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.modKey = new NamespacedKey(plugin, "ability10_flesh");
    }

    @Override
    public int id() {
        return 10;
    }

    @Override
    public String name() {
        return "쓸모 없는 피와 살";
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (active.contains(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;

        AttributeInstance maxHealthAttr = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealthAttr == null) return true;
        double maxHealth = maxHealthAttr.getValue();
        double ap = StatBridge.getMagic(player);

        // 체력 소모 (이걸로 죽지는 않게 최소 1 남김)
        player.setHealth(Math.max(1.0, player.getHealth() - maxHealth * COST_RATIO.d()));

        // 효과 적용
        addMod(player, Attribute.MOVEMENT_SPEED, SPEED_BONUS.d(), AttributeModifier.Operation.ADD_SCALAR);
        addMod(player, Attribute.ENTITY_INTERACTION_RANGE, REACH_BONUS.d(), AttributeModifier.Operation.ADD_NUMBER);
        addMod(player, Attribute.BLOCK_INTERACTION_RANGE, REACH_BONUS.d(), AttributeModifier.Operation.ADD_NUMBER);
        double shield = maxHealth * SHIELD_RATIO.d() + ap * SHIELD_PER_AP.d();
        addMod(player, Attribute.MAX_ABSORPTION, shield, AttributeModifier.Operation.ADD_NUMBER); // 흡수 한도부터 열어 줌
        player.setAbsorptionAmount(shield);

        active.add(player.getUniqueId());
        manager.set(player, Cool.AC, BASE_DURATION.d() + ap * DURATION_PER_AP.d()); // 지속시간 (쿨타임 아님)

        player.getWorld().spawnParticle(Particle.DUST, player.getLocation().add(0, 1, 0), 40, 0.4, 0.6, 0.4, 0,
                new Particle.DustOptions(Color.fromRGB(0x8B0000), 1.4f));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT_SWEET_BERRY_BUSH, 1.0f, 0.6f);
        return true;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        if (!active.contains(player.getUniqueId())) return;
        if (manager.isReady(player, Cool.AC)) {
            end(player);
            manager.set(player, Cool.AB, COOLDOWN.d());   // 기술가속 X
        }
    }

    private void end(Player player) {
        active.remove(player.getUniqueId());
        removeMod(player, Attribute.MOVEMENT_SPEED);
        removeMod(player, Attribute.ENTITY_INTERACTION_RANGE);
        removeMod(player, Attribute.BLOCK_INTERACTION_RANGE);
        player.setAbsorptionAmount(0); // 남은 보호막도 함께 사라짐
        removeMod(player, Attribute.MAX_ABSORPTION);
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.7f, 1.4f);
    }

    private void addMod(Player player, Attribute attribute, double amount, AttributeModifier.Operation op) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        removeMod(player, attribute);
        instance.addModifier(new AttributeModifier(modKey, amount, op));
    }

    private void removeMod(Player player, Attribute attribute) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        for (AttributeModifier mod : new ArrayList<>(instance.getModifiers())) {
            if (mod.getKey().equals(modKey)) instance.removeModifier(mod);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double left = manager.get(player, Cool.AC);
        if (active.contains(player.getUniqueId()) && left > 0) {
            return Component.text("쓸모 없는 피와 살 : " + Cool.format(left) + "s", NamedTextColor.DARK_RED);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab > 0) return Component.text("피와 살 쿨타임 : " + Cool.format(ab) + "s", NamedTextColor.GRAY);
        return null;
    }

    @Override
    public void clear(UUID uuid) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player != null && active.contains(uuid)) end(player);
        active.remove(uuid);
    }
}
