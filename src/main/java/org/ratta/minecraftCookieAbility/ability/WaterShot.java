package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Projectile;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 물을 지나는 능력 투사체 · 즉시 명중 (히트스캔) 공용 규칙 — 2026-12-07 사용자
 *
 * 투사체 (날아가는 것) :
 *   - 물을 1블록 이상 지나가면 남은 사거리 절반 (물에 들어갈 때마다 또)
 *   - 물속에 있는 동안 지금 속도 × 0.9 / 초 (틱마다 0.9^(1/20)). 처음 속도의 10% 아래로 느려지면 사라짐
 *   - 피해도 같은 비율 (속도 50% = 피해 50%)
 * 즉시 명중 (탄속 없음) :
 *   - 물에 들어가는 순간 남은 사거리 절반, 물속 1블록마다 남은 사거리 −5%
 * 공통 효과 : 물 표면을 지날 때 물 튀김, 물속에서는 보글보글 물방울
 *
 * 쓰는 법 (직접 움직이는 투사체) :
 *   1. 쏠 때 {@code x.water = new WaterShot(최대 사거리);}
 *   2. 틱마다 움직일 거리 = 원래 속도 × {@code x.water.speed()}
 *   3. 이번 틱 구간 a → b 를 정한 뒤 {@code if (!x.water.advance(world, a, b)) → 투사체 끝 (사라짐)}
 *   4. 피해 × {@code x.water.damage()}
 * 즉시 명중 : 사거리 = {@link #clip(World, Vector, Vector, double)}
 * 엔티티 투사체 (manager.tagProjectile 한 것) 는 자동 : 물속 감속 · 10% 아래 사라짐 · 맞힐 때 피해 비율 (onProjectileHit 동안 {@link #scope})
 */
public final class WaterShot {

    public static final double ENTRY_RANGE_MULT = 0.5;      // 물에 들어가면 남은 사거리 × 0.5
    public static final double SLOW_PER_SEC = 0.9;          // 물속 : 지금 속도 × 0.9 / 초
    public static final double MIN_SPEED = 0.1;             // 처음 속도의 10% 아래 = 사라짐 — 임의로 정한 값 (사용자 : '지금 속도의 10% 씩' 선택)
    public static final double HITSCAN_PER_BLOCK = 0.95;    // 즉시 명중 : 물속 1블록마다 남은 사거리 −5%
    private static final double ENTER_RUN = 1.0;            // 투사체 : 물을 이만큼 지나야 사거리 절반
    private static final double SAMPLE = 0.25;              // 물 검사 간격 (m)
    private static final double PER_TICK = Math.pow(SLOW_PER_SEC, 1.0 / 20.0);

    private double range, travelled, speed = 1, run;
    private boolean wet, halved;
    private int lastWetTick = Integer.MIN_VALUE;
    private double bubbleAcc;

    public WaterShot(double range) {
        this.range = range;
    }

    /** 원래 속도에 곱할 값 (1 = 그대로) */
    public double speed() {
        return speed;
    }

    /** 원래 피해에 곱할 값 (= 속도 비율) */
    public double damage() {
        return speed;
    }

    /** 물 때문에 줄어든 지금의 최대 사거리 (처음 값 이하) */
    public double range() {
        return range;
    }

    public boolean inWater() {
        return wet;
    }

    /**
     * 이번 틱에 a → b 를 지남. 물 검사 · 효과 · 사거리 · 감속. 사라져야 하면 false
     * (사거리를 다 썼거나 너무 느려짐). 한 틱에 여러 번 불러도 감속은 틱당 한 번
     */
    public boolean advance(World w, Vector a, Vector b) {
        double len = a.distance(b);
        ShotTouch.segment(w, a, b);                          // 문 · 버튼 · 발판 · 부서지는 능력 블록 (2026-12-21)
        boolean anyWet = false;
        Vector dir = len < 1e-9 ? new Vector() : b.clone().subtract(a).multiply(1 / len);
        for (double s = 0; s <= len; s += SAMPLE) {
            Vector pt = a.clone().add(dir.clone().multiply(s));
            boolean in = isWater(w, pt);
            if (in != wet) splash(w, pt, in);
            if (in) {
                anyWet = true;
                run += SAMPLE;
                if (!halved && run >= ENTER_RUN) {
                    double at = travelled + s;
                    range = at + Math.max(0, range - at) * ENTRY_RANGE_MULT;
                    halved = true;
                }
                bubbleAcc += SAMPLE;
                if (bubbleAcc >= 0.5) {
                    bubbleAcc = 0;
                    bubbles(w, pt);
                }
            } else {
                run = 0;
                halved = false;
            }
            wet = in;
            if (travelled + s >= range) {
                travelled += s;
                return false;
            }
        }
        travelled += len;
        int tick = Bukkit.getCurrentTick();
        if (anyWet && tick != lastWetTick) {
            lastWetTick = tick;
            speed *= PER_TICK;
        }
        return travelled < range && speed >= MIN_SPEED;
    }

    // =========================================================================
    // 즉시 명중 (히트스캔)
    // =========================================================================

    /** from 에서 dir 로 range 만큼 쏠 때, 물 때문에 줄어든 사거리 (물 효과도 여기서 냄) */
    public static double clip(World w, Vector from, Vector dir, double range) {
        Vector d = dir.clone().normalize();
        boolean wet = false;
        double bubbleAcc = 0, blockAcc = 0;
        for (double s = 0; s < range; s += SAMPLE) {
            Vector pt = from.clone().add(d.clone().multiply(s));
            boolean in = isWater(w, pt);
            if (in != wet) {
                splash(w, pt, in);
                if (in) range = s + (range - s) * ENTRY_RANGE_MULT;
            }
            if (in) {
                blockAcc += SAMPLE;
                if (blockAcc >= 1) {
                    blockAcc -= 1;
                    range = s + (range - s) * HITSCAN_PER_BLOCK;
                }
                bubbleAcc += SAMPLE;
                if (bubbleAcc >= 0.5) {
                    bubbleAcc = 0;
                    bubbles(w, pt);
                }
            } else blockAcc = 0;
            wet = in;
        }
        RayTraceResult wall = range <= 1e-6 ? null : w.rayTraceBlocks(from.toLocation(w), d, range, FluidCollisionMode.NEVER, true);
        ShotTouch.segment(w, from, wall != null ? wall.getHitPosition() : from.clone().add(d.clone().multiply(range)));   // 문 · 버튼 · 발판 (2026-12-21)
        return range;
    }

    // =========================================================================
    // 공용
    // =========================================================================

    public static boolean isWater(World w, Vector p) {
        Block b = w.getBlockAt(p.getBlockX(), p.getBlockY(), p.getBlockZ());
        Material m = b.getType();
        if (m == Material.WATER || m == Material.BUBBLE_COLUMN || m == Material.KELP || m == Material.KELP_PLANT
                || m == Material.SEAGRASS || m == Material.TALL_SEAGRASS) return true;
        return b.getBlockData() instanceof Waterlogged wl && wl.isWaterlogged();
    }

    private static void splash(World w, Vector p, boolean entering) {
        w.spawnParticle(Particle.SPLASH, p.getX(), p.getY(), p.getZ(), 14, 0.25, 0.1, 0.25, 0.1);
        w.spawnParticle(Particle.BUBBLE_POP, p.getX(), p.getY(), p.getZ(), 4, 0.15, 0.05, 0.15, 0.02);
        if (entering) w.playSound(p.toLocation(w), Sound.ENTITY_GENERIC_SPLASH, 0.35f, 1.6f);
    }

    private static void bubbles(World w, Vector p) {
        w.spawnParticle(Particle.BUBBLE, p.getX(), p.getY(), p.getZ(), 3, 0.08, 0.08, 0.08, 0.02);
    }

    // =========================================================================
    // 피해 비율 범위 — 이 안에서 주는 능력 피해 (AbilityUtil.hit) 에 곱함
    // =========================================================================

    private static double scope = 1;

    public static double scopeMult() {
        return scope;
    }

    /** 엔티티 투사체가 맞았을 때 (AbilityListener) 피해 비율을 걸고 실행 */
    public static void scope(double mult, Runnable r) {
        double before = scope;
        scope = before * mult;
        try {
            r.run();
        } finally {
            scope = before;
        }
    }

    // =========================================================================
    // 엔티티 투사체 (manager.tagProjectile) : 물속 감속 · 사라짐 · 피해 비율
    // =========================================================================

    private static final class Tracked {
        final Projectile p;
        double ratio = 1;
        boolean wet;
        final Vector last;

        Tracked(Projectile p) {
            this.p = p;
            this.last = p.getLocation().toVector();
        }
    }

    private static final Map<UUID, Tracked> tracked = new HashMap<>();
    private static boolean started;

    public static void init(JavaPlugin plugin) {
        if (started) return;
        started = true;
        ShotTouch.init(plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, WaterShot::tickEntities, 1L, 1L);
    }

    public static void track(Projectile p) {
        tracked.put(p.getUniqueId(), new Tracked(p));
    }

    /** 엔티티 투사체의 지금 피해 비율 (추적 안 하면 1) */
    public static double ratio(Entity p) {
        Tracked t = p == null ? null : tracked.get(p.getUniqueId());
        return t == null ? 1 : t.ratio;
    }

    private static void tickEntities() {
        for (Iterator<Tracked> it = tracked.values().iterator(); it.hasNext(); ) {
            Tracked t = it.next();
            if (!t.p.isValid()) {
                it.remove();
                continue;
            }
            World w = t.p.getWorld();
            Vector now = t.p.getLocation().toVector();
            boolean in = isWater(w, now);
            if (in != t.wet) splash(w, now, in);
            t.wet = in;
            if (in) {
                bubbles(w, now);
                t.ratio *= PER_TICK;
                t.p.setVelocity(t.p.getVelocity().multiply(PER_TICK));
                if (t.ratio < MIN_SPEED) {
                    t.p.remove();
                    it.remove();
                    continue;
                }
            }
            ShotTouch.segment(w, t.last, now);                // 문 · 버튼 · 발판 (2026-12-21)
            t.last.copy(now);
        }
    }
}
