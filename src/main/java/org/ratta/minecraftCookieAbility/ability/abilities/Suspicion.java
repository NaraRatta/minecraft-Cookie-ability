package org.ratta.minecraftCookieAbility.ability.abilities;

import org.bukkit.GameRules;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.PigZombie;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootContext;
import org.bukkit.loot.LootTable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cc;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/** 107번 의심돼 — 2번 칸 관찰의 문구 (2026-12-26, 사용자 목록). 같은 번호 (group) 끼리는 한 대상에게 하나만, 0 = 번호 없음 */
final class Suspicion {

    /** 문구 하나. red = 빨강 (피해 증가), 아니면 흰색 */
    record Line(String text, boolean red, int group, Predicate<Seen> when) {
    }

    /** 관찰한 순간의 상황 */
    record Seen(Player me, LivingEntity e, boolean moving, boolean attacked, boolean loot, double near) {
        Player player() {
            return e instanceof Player p ? p : null;
        }

        boolean undead() {
            return Tag.ENTITY_TYPES_UNDEAD.isTagged(e.getType());
        }

        boolean boss() {
            return e instanceof Boss || Cc.isBoss(e);
        }

        /** 나를 바라보는 중 (약 25도 안) */
        boolean facing() {
            Vector to = me.getEyeLocation().toVector().subtract(e.getEyeLocation().toVector());
            return to.lengthSquared() < 1e-6 || to.normalize().dot(e.getEyeLocation().getDirection()) > 0.9;
        }

        boolean healthy() {
            return ratio(e) >= 0.5;
        }

        /** 공격적이지 않은 몹 (중립 포함) */
        boolean friendly() {
            return !(e instanceof Player) && (!(e instanceof Enemy) || e instanceof Enderman || e instanceof PigZombie);
        }

        /** 플레이어 : 주변에 (나 말고) 플레이어 · 언데드가 아닌 몹이 없음 / 몹 : 주변에 같은 종류가 없음 */
        boolean alone() {
            for (LivingEntity o : e.getWorld().getNearbyLivingEntities(e.getLocation(), near)) {
                if (o == e || o == me || o.isDead() || o.getScoreboardTags().contains(AbilityUtil.DECOY_TAG)) continue;
                if (e instanceof Player ? o instanceof Player || o instanceof Mob && !Tag.ENTITY_TYPES_UNDEAD.isTagged(o.getType()) : o.getType() == e.getType()) return false;
            }
            return true;
        }

        /** 입은 갑옷 수 */
        int armor() {
            int n = 0;
            for (ItemStack it : armorOf(e)) if (it != null && !it.getType().isAir()) n++;
            return n;
        }

        /** 네 부위가 모두 같은 재질 */
        boolean fullSet() {
            String kind = null;
            for (ItemStack it : armorOf(e)) {
                if (it == null || it.getType().isAir()) return false;
                String name = it.getType().name(), k = name.contains("_") ? name.substring(0, name.lastIndexOf('_')) : name;
                if (kind != null && !kind.equals(k)) return false;
                kind = k;
            }
            return kind != null;
        }

        boolean poor() {
            if (e.getArrowsInBody() > 0) return true;
            Player p = player();
            if (p == null) return false;
            int n = 0;
            for (ItemStack it : p.getInventory().getContents()) if (it != null && !it.getType().isAir()) n += it.getAmount();
            return n < 15;
        }

        boolean aggressive() {
            if (attacked || e instanceof Mob m && m.isAggressive()) return true;
            return e.hasActiveItem() && shoots(e.getActiveItem().getType());
        }

        boolean armed() {
            if (e instanceof Player p && AbilityUtil.stanceWeapon(p) != null) return true;
            EntityEquipment eq = e.getEquipment();
            if (eq == null) return false;
            ItemStack it = eq.getItemInMainHand();
            return AbilityUtil.isMeleeWeapon(it) || it.getType() == Material.MACE || shoots(it.getType());
        }
    }

    private static final Predicate<Seen> ANY = s -> true;

    static final List<Line> LINES = List.of(
            w("자상한 외모", 1, ANY),
            w("무해한 외모", 1, ANY),
            w("살아있음", 2, s -> !s.undead()),
            r("기괴하게 생김", 1, Seen::undead),
            r("무언가 숨기는 표정", 1, ANY),
            r("시선회피", 3, s -> !s.facing()),
            w("마주봄", 3, Seen::facing),
            w("시선을 신경쓰지 않음", 3, ANY),
            r("무심함", 3, ANY),
            w("차려입음", 4, s -> s.armor() > 0),
            r("옷을 잘 못입음", 4, s -> s.armor() > 0 && !s.fullSet()),
            r("수상해", 0, ANY),
            r("어딘가 싼거 같음", 0, ANY),
            r("단독행동", 5, Seen::alone),
            w("화목함", 5, s -> !s.alone()),
            r("겁이 많음", 0, ANY),
            w("쉬고 있음", 0, s -> !s.moving()),
            r("길을 헤매는거 같음", 0, Seen::moving),
            r("특이한 체취", 6, ANY),
            w("향수를 씀", 6, ANY),
            r("물에 들어감", 6, s -> s.e().isInWater()),
            r("비를 맞고 있음", 6, s -> s.e().isInRain()),
            w("씻고 다님", 6, ANY),
            w("불쌍함", 6, Seen::poor),
            w("평범함", 6, ANY),
            r("무언가 숨김", 0, ANY),
            w("잘 다님", 0, ANY),
            r("아물지 않는 상처", 7, s -> !s.healthy()),
            r("건강함", 7, Seen::healthy),
            r("배고픈듯함", 7, s -> s.player() != null && s.player().getFoodLevel() < 12),
            w("배부른듯함", 7, s -> s.player() != null && s.player().getFoodLevel() >= 12),
            r("공격성이 보임", 8, Seen::aggressive),
            w("의욕이 없음", 8, s -> !s.armed()),
            w("귀찮음", 9, ANY),
            r("그냥 오해하고 싶음", 9, s -> s.player() != null),
            r("아무튼 넌 늑대임", 9, s -> s.player() != null || s.friendly()),
            r("싸우고 싶음", 9, ANY),
            w("싸우고 싶지 않음", 9, ANY),
            w("어디서나 볼법함", 9, s -> !s.boss()),
            w("바보같음", 9, ANY),
            w("똑똑해보임", 9, s -> s.player() != null || s.e() instanceof Villager),
            r("넌 늑대임", 9, s -> s.e() instanceof Wolf),
            w("위협이 될꺼 같진 않음", 9, s -> !s.boss()),
            r("삥뜯고 싶음", 10, Seen::loot),
            w("가진게 없음", 10, s -> !s.loot()),
            w("졸려보임", 10, s -> !s.undead() && !s.boss()),
            r("나는 지금 예민함", 0, s -> ratio(s.me()) < 0.5 || s.me().getFoodLevel() < 10),
            w("큰 영향력을 행사하지 못함", 10, s -> !s.boss()),
            w("맹해보임", 10, ANY));

    /** 크리에이티브 플레이어 (2026-12-26 사용자) : 노란색, 적힌 순서대로 6개. 피해 증가 · 공격하기 X */
    static final List<Line> CREATIVE = List.of(
            w("죽일 수 없는 상대", 0, ANY),
            w("피해를 줄 수 없을꺼 같다", 0, ANY),
            w("하늘을 날 수 있는것으로 보인다", 0, ANY),
            w("굳이 싸우지 말자", 0, ANY),
            w("크리에이티브 모드로 추정", 0, ANY),
            w("흠...", 0, ANY));

    private Suspicion() {
    }

    private static Line r(String text, int group, Predicate<Seen> when) {
        return new Line(text, true, group, when);
    }

    private static Line w(String text, int group, Predicate<Seen> when) {
        return new Line(text, false, group, when);
    }

    /** 이미 나온 것 · 같은 번호를 빼고 지금 조건에 맞는 것 중 하나 */
    static Line pick(List<Line> already, Seen s) {
        Set<Integer> used = new HashSet<>();
        for (Line l : already) if (l.group() != 0) used.add(l.group());
        List<Line> pool = new ArrayList<>();
        for (Line l : LINES) if (!already.contains(l) && !used.contains(l.group()) && l.when().test(s)) pool.add(l);
        return pool.isEmpty() ? null : pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
    }

    /** 죽이면 아이템이 나오는지 : 플레이어 = 가진 것, 몹 = 장비 또는 전리품 표를 20번 굴려 봄 */
    static boolean dropsLoot(Player me, LivingEntity e) {
        if (e instanceof Player p) return !p.getInventory().isEmpty() && !Boolean.TRUE.equals(p.getWorld().getGameRuleValue(GameRules.KEEP_INVENTORY));
        for (ItemStack it : armorOf(e)) if (it != null && !it.getType().isAir()) return true;
        EntityEquipment eq = e.getEquipment();
        if (eq != null && (!eq.getItemInMainHand().getType().isAir() || !eq.getItemInOffHand().getType().isAir())) return true;
        if (!(e instanceof Mob m)) return false;
        LootTable table = m.getLootTable();
        if (table == null) return false;
        try {
            LootContext c = new LootContext.Builder(e.getLocation()).lootedEntity(e).killer(me).build();
            Random random = ThreadLocalRandom.current();
            for (int i = 0; i < 20; i++) {
                Collection<ItemStack> got = table.populateLoot(random, c);
                for (ItemStack it : got) if (it != null && !it.getType().isAir()) return true;
            }
            return false;
        } catch (RuntimeException ex) {
            return true;                                      // 굴려 볼 수 없는 표 = 나오는 것으로
        }
    }

    private static ItemStack[] armorOf(LivingEntity e) {
        EntityEquipment eq = e.getEquipment();
        return eq == null ? new ItemStack[0] : eq.getArmorContents();
    }

    private static boolean shoots(Material t) {
        return t == Material.BOW || t == Material.CROSSBOW || t == Material.TRIDENT || t.name().endsWith("_SPEAR");
    }

    private static double ratio(LivingEntity e) {
        var max = e.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        return max == null || max.getValue() <= 0 ? 1 : e.getHealth() / max.getValue();
    }

    /** 이동했는지 (같은 월드, 수평 거리) */
    static boolean moved(Location a, Location b) {
        if (a == null || a.getWorld() != b.getWorld()) return false;
        double x = a.getX() - b.getX(), z = a.getZ() - b.getZ();
        return x * x + z * z > 0.15 * 0.15;
    }
}
