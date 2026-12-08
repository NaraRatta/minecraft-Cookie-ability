package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;

/**
 * CC (상태이상 · 강제 이동) 중앙 관리 — 2026-12-07 사용자 : "모든 cc기 류를 일단 따로 빼서 관리할 수 있도록"
 *
 * 모든 능력의 CC 는 여기를 거친다. 지금은 규칙이 없어서 배율 = 1 (아무것도 안 바뀜).
 * 나중에 보스전 등에서 약하게 하려면 {@link #addRule} 로 규칙만 추가하면 됨. 예)
 * <pre>
 *   Cc.addRule((e, t) -> Boss.is(e) ? (t == Cc.Type.CHARM ? 0 : 0.5) : 1);
 * </pre>
 *
 * 배율 m 의 뜻 :
 *   - 시간형 (속박 · 경직 · 구속 · 실명 · 매혹 …) = 지속 시간 × m, m = 0 이면 안 걸림
 *   - 이동형 (밀치기 · 끌기 · 띄우기 · 납치 …) = 원래 속도에서 바꿀 속도 쪽으로 m 만큼만 (0 = 안 밀림, 1 = 그대로)
 *   - 켜짐/꺼짐형 (도발 · 테이밍 · 되돌리기 순간이동) = m = 0 이면 막힘
 *
 * 쓰는 법 :
 *   - 공용 도구 (Root · Slow · HealBan · AbilityUtil.silence) 는 이미 여기를 거침
 *   - 포션 CC (구속 · 실명 · 나약함 · 멀미 · 공중부양 · 채굴 피로 · 발광) 는 포션 이벤트에서 자동으로 거침
 *   - 다른 대상을 날리는 setVelocity 는 {@link #push} 로
 *   - 그 밖의 CC (도발 · 매혹 · 테이밍 · 납치 등) 는 걸기 전에 {@link #blocked} 확인, 시간은 {@link #ms} · {@link #ticks}
 */
public final class Cc implements Listener {

    public enum Type {
        ROOT("속박"), STAGGER("경직"), DISARM("무장해제"), HACK("해킹"), SILENCE("침묵"),
        SLOW("구속"), BLIND("실명"), WEAKEN("나약함"), NAUSEA("멀미"), FATIGUE("채굴 피로"),
        LEVITATE("공중부양"), REVEAL("발광"), HEAL_BAN("치유 금지"),
        KNOCKBACK("밀치기"), PULL("끌어오기"), LAUNCH("띄우기"), HOLD("붙잡기"), TELEPORT("강제 순간이동"),
        TAUNT("도발"), CHARM("매혹"), TAME("테이밍"), KIDNAP("납치");

        public final String label;

        Type(String label) {
            this.label = label;
        }
    }

    /** 대상 · 종류 → 배율 (1 = 그대로, 0 = 무효). 여러 규칙은 곱해짐 */
    @FunctionalInterface
    public interface Rule {
        double mult(Entity target, Type type);
    }

    private static final List<Rule> rules = new ArrayList<>();
    private static Cc instance;
    private static boolean reapplying;
    private static int unscaled;

    // =========================================================================
    // 보스 (cookie-boss 플러그인이 보스에 붙이는 태그) — 2026-12-07 사용자
    //   경직 · 속박 · 무장해제 = 50%, 테이밍 = 안 걸리고 대신 5초 공격 금지 (무장해제, 줄이지 않음)
    // =========================================================================

    public static final String BOSS_TAG = "cookie_boss";
    public static final long BOSS_TAME_DISARM_MS = 5000;

    public static boolean isBoss(Entity e) {
        return e != null && e.getScoreboardTags().contains(BOSS_TAG);
    }

    static {
        rules.add((e, t) -> {
            if (!isBoss(e)) return 1;
            return switch (t) {
                case STAGGER, ROOT, DISARM -> 0.5;
                case TAME -> 0;
                default -> 1;
            };
        });
    }

    /** 테이밍이 보스에게 막혔을 때 : 5초 공격 금지. 보스면 true (테이밍은 하지 말 것) */
    public static boolean bossTame(LivingEntity e) {
        if (!isBoss(e)) return false;
        unscaled(() -> Root.disarm(e, BOSS_TAME_DISARM_MS));
        return true;
    }

    /** 이 안에서는 배율을 적용하지 않음 (경직 안의 속박 · 무장해제가 두 번 줄지 않게 등) */
    public static void unscaled(Runnable r) {
        unscaled++;
        try {
            r.run();
        } finally {
            unscaled--;
        }
    }

    private Cc() {
    }

    public static void init(JavaPlugin plugin) {
        if (instance != null) return;
        instance = new Cc();
        addRule((e, t) -> AbilityUtil.shieldBlockedNow(e) ? 0 : 1);   // 능력 공격을 방패로 막은 틱 = CC 무효 (2026-12-09)
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
    }

    public static void addRule(Rule r) {
        rules.add(r);
    }

    public static double mult(Entity e, Type t) {
        if (e == null || rules.isEmpty() || unscaled > 0) return 1;
        double m = 1;
        for (Rule r : rules) m *= r.mult(e, t);
        return Math.max(0, m);
    }

    public static boolean blocked(Entity e, Type t) {
        return mult(e, t) <= 0;
    }

    /** 지속 시간 (ms) 에 배율 적용 */
    public static long ms(Entity e, Type t, long ms) {
        double m = mult(e, t);
        return m == 1 ? ms : Math.round(ms * m);
    }

    /** 지속 시간 (틱) 에 배율 적용 */
    public static int ticks(Entity e, Type t, int ticks) {
        double m = mult(e, t);
        return m == 1 ? ticks : (int) Math.round(ticks * m);
    }

    /** 다른 대상을 날리는 setVelocity 대신 — 배율만큼만 바뀜 */
    public static void push(Entity e, Type t, Vector v) {
        if (e == null || v == null) return;
        double m = mult(e, t);
        if (m == 1) {
            e.setVelocity(v);
            return;
        }
        if (m <= 0) return;
        Vector cur = e.getVelocity();
        e.setVelocity(cur.clone().add(v.clone().subtract(cur).multiply(m)));
    }

    // =========================================================================
    // 포션 CC
    // =========================================================================

    public static Type potionType(PotionEffectType p) {
        if (p.equals(PotionEffectType.SLOWNESS)) return Type.SLOW;
        if (p.equals(PotionEffectType.BLINDNESS) || p.equals(PotionEffectType.DARKNESS)) return Type.BLIND;
        if (p.equals(PotionEffectType.WEAKNESS)) return Type.WEAKEN;
        if (p.equals(PotionEffectType.NAUSEA)) return Type.NAUSEA;
        if (p.equals(PotionEffectType.LEVITATION)) return Type.LEVITATE;
        if (p.equals(PotionEffectType.MINING_FATIGUE)) return Type.FATIGUE;
        if (p.equals(PotionEffectType.GLOWING)) return Type.REVEAL;
        return null;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (reapplying || rules.isEmpty()) return;
        PotionEffect ne = event.getNewEffect();
        if (ne == null || !(event.getEntity() instanceof LivingEntity le)) return;
        Type t = potionType(ne.getType());
        if (t == null) return;
        double m = mult(le, t);
        if (m == 1 || (m > 0 && ne.isInfinite())) return;
        event.setCancelled(true);
        if (m <= 0) return;
        int dur = (int) Math.round(ne.getDuration() * m);
        if (dur <= 0) return;
        reapply(le, ne.withDuration(dur));
    }

    private static void reapply(LivingEntity le, PotionEffect e) {
        reapplying = true;
        try {
            le.addPotionEffect(e);
        } finally {
            reapplying = false;
        }
    }
}
