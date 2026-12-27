package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 리소스팩 검 모델이 정해진 길을 따라 휘두르는 모습 (2026-12-28, 107 의심돼 · 108 경쟁자).
 * 손에 든 아이템을 숨기는 것은 능력 쪽에서 (CombatStance.setWeaponModel).
 * 각도 : 앞을 0 으로 잰 도 (+ = 오른쪽), roll = 길의 기울기 (+ = 오른쪽이 위, 90 이면 위아래로 벰)
 */
public final class SwordSwing {

    public enum Kind {
        SWEEP,           // 시선을 가운데로 벰
        SPIN,            // 위아래를 안 보고 수평으로 돎
        GROUND,          // 앞쪽 땅을 내려다보며 벰
        THRUST           // 찌르기
    }

    /** next = 이어지는 두 번째 획 (null = 없음) */
    public record Motion(Kind kind, double from, double to, double roll, int ticks, Motion next) {
        public static Motion sweep(double from, double to, double roll) {
            return new Motion(Kind.SWEEP, from, to, roll, 4, null);
        }

        public static Motion thrust() {
            return new Motion(Kind.THRUST, 0, 0, 0, 3, null);
        }

        int total() {
            return ticks + (next == null ? 0 : 1 + next.total());
        }
    }

    /** 휘두르기 시작할 때의 앞 · 오른쪽 · 위 */
    private record Frame(Vector look, Vector right, Vector up) {
        static Frame of(Player p, Kind kind) {
            Vector right = AbilityUtil.horizontalRight(p).normalize(), look;
            if (kind == Kind.SPIN) look = AbilityUtil.horizontalForward(p).normalize();
            else if (kind == Kind.GROUND) look = AbilityUtil.horizontalForward(p).normalize().multiply(0.9).setY(-0.43).normalize();
            else look = p.getEyeLocation().getDirection().normalize();
            return new Frame(look, right, right.clone().crossProduct(look).normalize());
        }

        Vector side(double roll) {
            double r = Math.toRadians(roll);
            return right.clone().multiply(Math.cos(r)).add(up.clone().multiply(Math.sin(r)));
        }

        Vector high(double roll) {
            double r = Math.toRadians(roll);
            return up.clone().multiply(Math.cos(r)).subtract(right.clone().multiply(Math.sin(r)));
        }
    }

    private static final int REST = 2;                       // 다 휘두른 뒤 멈춰 있는 틱
    private static final double LOW = 0.35;                  // 눈보다 이만큼 아래

    private final Vector3f grip;
    private final float scale;
    private final double hilt;
    private ItemDisplay blade;
    private NamespacedKey model;
    private Motion motion;
    private Frame frame;
    private int tick;

    /** grip = 쥐는 곳 (모델 px, 날은 +X), hilt = 몸에서 손잡이까지 */
    public SwordSwing(Vector3f grip, float scale, double hilt) {
        this.grip = grip;
        this.scale = scale;
        this.hilt = hilt;
    }

    public boolean running() {
        return motion != null;
    }

    public void start(Player p, NamespacedKey model, Motion m) {
        motion = m;
        frame = Frame.of(p, m.kind());
        tick = 0;
        pose(p, model);
    }

    /** 다음 틱. 끝나면 false (모델은 그대로 두니 remove 로 지울 것) */
    public boolean tick(Player p) {
        if (motion == null) return false;
        if (++tick > Math.max(4, motion.total()) + REST) {
            motion = null;
            return false;
        }
        pose(p, model);
        return true;
    }

    private void pose(Player p, NamespacedKey model) {
        Vector dir = blade(frame, motion, tick), edge;
        Motion m = part(motion, tick);
        if (m.kind() == Kind.THRUST) {
            show(p, model, dir, frame.up(), dir.clone().multiply(hilt - 0.75 + 1.7 * ease(m, tick)).add(frame.right().clone().multiply(0.25)));
            return;
        }
        double turn = Math.signum(m.to() - m.from());
        edge = frame.high(m.roll()).crossProduct(dir).multiply(-turn);
        show(p, model, dir, edge, dir.clone().multiply(hilt));
    }

    /** 휘두르지 않을 때 : 겨눈 자세 등 (dir = 날 방향, offset = 눈 조금 아래에서 손잡이까지) */
    public void show(Player p, NamespacedKey model, Vector dir, Vector edge, Vector offset) {
        Location at = p.getEyeLocation().subtract(0, LOW, 0);
        Quaternionf rot = PackModel.basis(dir, edge);
        if (blade != null && (!blade.isValid() || blade.getWorld() != p.getWorld())) remove();
        if (blade != null && !model.equals(this.model)) blade.setItemStack(PackModel.item(model));
        this.model = model;
        if (blade == null) blade = PackModel.spawn(at, model, rot, offset, grip, scale, false);
        else PackModel.move(blade, at, rot, offset, grip, scale);
    }

    /** 지금 날이 향하는 쪽 (휘두르는 중이 아니면 null) */
    public Vector direction() {
        return motion == null ? null : blade(frame, motion, tick);
    }

    /** 다 휘두르고 거두는 중 */
    public boolean resting() {
        return motion != null && tick > motion.total();
    }

    /** 모델만 지움 (휘두르기도 멈춤) */
    public void stop() {
        motion = null;
        remove();
    }

    private void remove() {
        PackModel.remove(blade);
        blade = null;
    }

    private static Motion part(Motion m, int tick) {
        return m.next() != null && tick > m.ticks() ? part(m.next(), tick - m.ticks() - 1) : m;
    }

    private static double ease(Motion m, int tick) {
        return 1 - Math.pow(1 - Math.min(1, tick / (double) m.ticks()), 1.5);          // 처음이 빠르게
    }

    private static Vector blade(Frame f, Motion m, int tick) {
        if (m.next() != null && tick > m.ticks()) return blade(f, m.next(), tick - m.ticks() - 1);
        if (m.kind() == Kind.THRUST) return f.look().clone();
        return at(f, m, m.from() + (m.to() - m.from()) * ease(m, tick));
    }

    private static Vector at(Frame f, Motion m, double deg) {
        double a = Math.toRadians(deg);
        return f.look().clone().multiply(Math.cos(a)).add(f.side(m.roll()).multiply(Math.sin(a)));
    }

    /** 동작 m 의 시작 자세 방향 (힘을 모을 때) */
    public static Vector first(Player p, Motion m) {
        return blade(Frame.of(p, m.kind()), m, 0);
    }

    // =========================================================================
    // 참격 · 궤적
    // =========================================================================

    /** cut = 왼쪽 → 오른쪽으로 그어지는 참격 모델 (순서대로), dust = 궤적 색 */
    public static void effect(Plugin plugin, Player p, Motion m, double reach, NamespacedKey[] cut, Particle.DustTransition dust) {
        Frame f = Frame.of(p, m.kind());
        Location at = p.getEyeLocation().subtract(0, LOW, 0);
        switch (m.kind()) {
            case THRUST -> {
                Location c = at.clone().add(f.look().clone().multiply(2.3)).add(f.right().clone().multiply(0.25));
                PackModel.frames(plugin, c, cut, PackModel.basis(f.look(), f.right().clone().add(f.up())), 1.2f, 1L);
                line(at.clone().add(f.right().clone().multiply(0.25)), f, reach, dust);
            }
            case GROUND -> ground(plugin, p, cut);
            case SPIN -> {
                slash(plugin, at, f, m, 110, 1.4f, 0, cut);
                slash(plugin, at, f, m, 0, 1.4f, 2, cut);
                slash(plugin, at, f, m, -110, 1.4f, 3, cut);
                arc(plugin, p, f, m, reach, dust);
            }
            case SWEEP -> {
                slash(plugin, at, f, m, 0, 1.2f, 0, cut);
                arc(plugin, p, f, m, reach, dust);
            }
        }
    }

    private static void slash(Plugin plugin, Location at, Frame f, Motion m, double deg, float scale, long delay, NamespacedKey[] cut) {
        double a = Math.toRadians(deg);
        Vector way = f.side(m.roll()).multiply(Math.cos(a)).subtract(f.look().clone().multiply(Math.sin(a))).multiply(Math.signum(m.to() - m.from()));
        PackModel.frames(plugin, at.clone().add(at(f, m, deg).multiply(2.2)), cut, PackModel.basis(way, f.high(m.roll())), scale, delay);
    }

    /** 앞쪽 땅에 X 자 */
    private static void ground(Plugin plugin, Player p, NamespacedKey[] cut) {
        World w = p.getWorld();
        Vector fwd = AbilityUtil.horizontalForward(p).normalize(), right = AbilityUtil.horizontalRight(p).normalize();
        Location c = p.getLocation().add(fwd.clone().multiply(2.8));
        var floor = w.rayTraceBlocks(c.clone().add(0, 1, 0), new Vector(0, -1, 0), 3, org.bukkit.FluidCollisionMode.NEVER, true);
        if (floor != null) c.setY(floor.getHitPosition().getY());
        for (int s = 1; s >= -1; s -= 2) {                                            // 오른쪽 위 → 왼쪽 아래, 왼쪽 위 → 오른쪽 아래
            Vector way = right.clone().multiply(-s).subtract(fwd);
            PackModel.frames(plugin, c.clone().add(0, s > 0 ? 0.08 : 0.1, 0), cut, PackModel.basis(way, right.clone().multiply(-s).add(fwd)), 1.2f, s > 0 ? 1L : 4L);
        }
        if (floor != null && floor.getHitBlock() != null)
            w.spawnParticle(Particle.BLOCK, c.getX(), c.getY() + 0.1, c.getZ(), 24, 0.7, 0.05, 0.7, 0.1, floor.getHitBlock().getBlockData());
    }

    /** 찌르기 : 앞으로 뻗는 가는 줄 */
    private static void line(Location from, Frame f, double reach, Particle.DustTransition dust) {
        for (double t = 0.8; t < reach; t += 0.2) {
            double wide = 0.22 * (1 - t / reach);
            for (int s = -1; s <= 1; s += 2) {
                Vector q = f.look().clone().multiply(t).add(f.right().clone().multiply(wide * s)).add(f.up().clone().multiply(wide * s * 0.5));
                from.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, from.getX() + q.getX(), from.getY() + q.getY(), from.getZ() + q.getZ(), 1, 0, 0, 0, 0, dust);
            }
        }
    }

    /** 궤적 (3틱 동안, 끝으로 갈수록 가늘게) */
    private static void arc(Plugin plugin, Player p, Frame f, Motion m, double reach, Particle.DustTransition dust) {
        Location eye = p.getEyeLocation().subtract(0, LOW, 0);
        World w = p.getWorld();
        boolean big = Math.abs(m.to() - m.from()) > 220;
        int points = big ? 60 : 27, rows = big ? 3 : 2;
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                for (int i = t * points / 3; i < (t + 1) * points / 3; i++) {
                    double k = i / (double) (points - 1);
                    Vector d = at(f, m, m.from() + (m.to() - m.from()) * k);
                    double thick = Math.sin(Math.PI * Math.min(1, k * 1.15)) * (big ? 0.6 : 0.35);
                    for (int j = 0; j < rows; j++) {
                        Vector q = d.clone().multiply(reach - thick * j / rows);
                        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, eye.getX() + q.getX(), eye.getY() + q.getY(), eye.getZ() + q.getZ(), 1, 0, 0, 0, 0, dust);
                    }
                }
                if (++t >= 3) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }
}
