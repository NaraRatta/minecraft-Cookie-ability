package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;

/**
 * 다른 플러그인(minecraft-stat 아티팩트)과 스탯을 주고받는 곳
 * 아티팩트 플러그인은 스코어보드에 "합계 × 100" 으로 기록하므로 여기서 100 으로 나눠 읽습니다.
 */
public final class StatBridge {

    private StatBridge() {}

    /** 마법 스탯 (스코어보드 stat_magic) */
    public static double getMagic(Player player) {
        return getArtifactStat(player, "stat_magic");
    }

    /**
     * 기술가속 % (스코어보드 stat_skill_haste) — 아티팩트 첨탑(spire) 세트 효과. 1중첩 10%, 2중첩 20%
     * 예: 10 이면 쿨타임 10% 감소
     */
    public static double getSkillHaste(Player player) {
        return getArtifactStat(player, "stat_skill_haste");
    }

    /** 쿨타임 가속 스탯 (스코어보드 stat_cooldown_haste) — 나중에 쿨타임 감소에 연결할 때 사용 */
    public static double getCooldownHaste(Player player) {
        return getArtifactStat(player, "stat_cooldown_haste");
    }

    /** 현재 공격력 (무기·아티팩트 등 모든 보정이 적용된 최종값) */
    public static double getAttackDamage(Player player) {
        AttributeInstance attr = player.getAttribute(Attribute.ATTACK_DAMAGE);
        return attr == null ? 1.0 : attr.getValue();
    }

    /**
     * 활 · 석궁을 쓰는 능력 (14 · 19 · 28 · 50 · 80번) 의 공격력 (2026-12-03 통일) : 손에 활 · 석궁을 들었으면 그 활 기준, 아니면 평소 공격력
     */
    public static double getBowAttack(Player player) {
        return getBowAttack(player, player.getInventory().getItemInMainHand());
    }

    /** bow 의 화살당 피해 (낮은 값) 가 맨손 공격력 1 을 대신함 + 아티팩트 등 나머지 보정은 그대로. bow 가 활 · 석궁이 아니면 평소 공격력 */
    public static double getBowAttack(Player player, org.bukkit.inventory.ItemStack bow) {
        int arrow = org.ratta.minecraftCookieAbility.auric.AuricGear.arrowDamage(bow);
        AttributeInstance attr = player.getAttribute(Attribute.ATTACK_DAMAGE);
        if (arrow <= 0 || attr == null) return getAttackDamage(player);
        double sum = arrow, scalar = 1, mult = 1;
        for (var mod : attr.getModifiers()) {
            if (mod.getKey().equals(WEAPON_KEY)) continue;
            switch (mod.getOperation()) {
                case ADD_NUMBER -> sum += mod.getAmount();
                case ADD_SCALAR -> scalar += mod.getAmount();
                case MULTIPLY_SCALAR_1 -> mult *= 1 + mod.getAmount();
            }
        }
        return Math.max(0, sum * scalar * mult);
    }

    /** 바닐라 무기의 기본 공격력 보정 키 (손에 든 검·도끼 등이 붙이는 값) */
    private static final org.bukkit.NamespacedKey WEAPON_KEY = org.bukkit.NamespacedKey.minecraft("base_attack_damage");

    /** 무기 공격력: 손에 든 무기가 더해 주는 공격력 */
    public static double getWeaponAttack(Player player) {
        AttributeInstance attr = player.getAttribute(Attribute.ATTACK_DAMAGE);
        if (attr == null) return 0;
        double sum = 0;
        for (var mod : attr.getModifiers()) {
            if (mod.getKey().equals(WEAPON_KEY)) sum += mod.getAmount();
        }
        return sum;
    }

    /** 순수 공격력: 최종 공격력에서 무기 공격력을 뺀 값 (맨손 기본 공격력 + 아티팩트 등) */
    public static double getPureAttack(Player player) {
        return Math.max(0, getAttackDamage(player) - getWeaponAttack(player));
    }

    /** 95 복제 : 다른 플레이어로 변신한 동안 스코어보드 스탯 = 나와 그 사람의 중간값 (그 사람이 나가면 내 값) */
    private static final java.util.Map<java.util.UUID, java.util.UUID> partners = new java.util.HashMap<>();

    public static void setPartner(Player player, Player partner) {
        if (partner == null) partners.remove(player.getUniqueId());
        else partners.put(player.getUniqueId(), partner.getUniqueId());
    }

    private static double getArtifactStat(Player player, String objectiveName) {
        java.util.UUID pid = partners.get(player.getUniqueId());
        Player partner = pid == null ? null : Bukkit.getPlayer(pid);
        double mine = rawStat(player, objectiveName);
        return partner == null ? mine : (mine + rawStat(partner, objectiveName)) / 2;
    }

    private static double rawStat(Player player, String objectiveName) {
        Objective objective = Bukkit.getScoreboardManager().getMainScoreboard().getObjective(objectiveName);
        if (objective == null) return 0;
        Score score = objective.getScore(player.getName());
        return score.isScoreSet() ? score.getScore() / 100.0 : 0;
    }
}
