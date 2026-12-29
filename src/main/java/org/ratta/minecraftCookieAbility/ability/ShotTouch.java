package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.AnaloguePowerable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.block.data.Powerable;
import org.bukkit.block.data.type.Door;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 능력 투사체 · 즉시 명중이 지나가거나 맞은 블록 처리 (2026-12-21, 사용자)
 *   - 문 · 다락문 · 울타리 문 (철문 · 철 다락문 제외) = 열림 ↔ 닫힘, 버튼 · 발판 = 눌림, 레버 = 당김
 *   - 부서지는 능력 블록 (105 유리 벽) = 등록해 둔 일을 실행
 * WaterShot 이 부름 (advance · clip · 엔티티 투사체) → 그 규칙을 쓰는 능력은 따로 할 일 없음.
 * 실제 작동은 다음 틱에 : 쏜 순간 문이 열려서 그 총알이 문을 지나가 버리지 않게.
 * 이어서 맞는 동안 (연사 · 빔) 은 한 번만 작동 — 0.4초 동안 안 맞아야 다시 (임의로 정한 값)
 */
public final class ShotTouch {

    private static final int GAP_TICKS = 8;
    private static final double PAST = 0.06;                 // 맞은 면 바로 안쪽 칸까지 봄

    private static JavaPlugin plugin;
    private static Set<Material> usable;
    private static final Map<Block, Integer> lastTouch = new HashMap<>();
    private static final Map<Block, Runnable> breakables = new HashMap<>();
    private static final Set<Block> queued = new HashSet<>();

    private ShotTouch() {
    }

    public static void init(JavaPlugin pl) {
        plugin = pl;
        Set<Material> set = EnumSet.noneOf(Material.class);
        for (Tag<Material> t : java.util.List.of(Tag.DOORS, Tag.TRAPDOORS, Tag.FENCE_GATES, Tag.BUTTONS, Tag.PRESSURE_PLATES)) set.addAll(t.getValues());
        set.add(Material.LEVER);
        set.remove(Material.IRON_DOOR);
        set.remove(Material.IRON_TRAPDOOR);
        usable = set;
        Bukkit.getScheduler().runTaskTimer(pl, () -> {
            int now = Bukkit.getCurrentTick();
            lastTouch.values().removeIf(t -> now - t > GAP_TICKS);
        }, 100L, 100L);
    }

    /** 능력 공격에 맞으면 부서지는 블록 등록 (다음 틱에 실행) */
    public static void breakable(Block b, Runnable onHit) {
        breakables.put(b, onHit);
    }

    public static void unbreakable(Block b) {
        breakables.remove(b);
    }

    /** a → b 를 지나간 공격이 닿은 블록 */
    public static void segment(World w, Vector a, Vector b) {
        if (plugin == null) return;
        Vector d = b.clone().subtract(a);
        double len = d.length();
        if (len < 1e-6 || len > 512) return;
        d.multiply(1 / len);
        len += PAST;
        int x = a.getBlockX(), y = a.getBlockY(), z = a.getBlockZ();
        int sx = d.getX() > 0 ? 1 : -1, sy = d.getY() > 0 ? 1 : -1, sz = d.getZ() > 0 ? 1 : -1;
        double dx = Math.abs(1 / d.getX()), dy = Math.abs(1 / d.getY()), dz = Math.abs(1 / d.getZ());   // 0 이면 무한대
        double tx = first(a.getX(), x, d.getX()), ty = first(a.getY(), y, d.getY()), tz = first(a.getZ(), z, d.getZ());
        Location from = null;
        while (true) {
            if (y >= w.getMinHeight() && y < w.getMaxHeight() && w.isChunkLoaded(x >> 4, z >> 4)) {
                Block block = w.getBlockAt(x, y, z);
                if (breakables.containsKey(block)) touch(block);
                else if (usable.contains(block.getType())) {
                    if (from == null) from = a.toLocation(w);
                    RayTraceResult hit = block.rayTrace(from, d, len, FluidCollisionMode.NEVER);   // 얇은 버튼 · 문짝은 모양에 맞아야
                    if (hit != null) touch(block);
                }
            }
            double t = Math.min(tx, Math.min(ty, tz));
            if (t > len) return;
            if (t == tx) {
                x += sx;
                tx += dx;
            } else if (t == ty) {
                y += sy;
                ty += dy;
            } else {
                z += sz;
                tz += dz;
            }
        }
    }

    private static double first(double p, int cell, double d) {
        if (d == 0) return Double.POSITIVE_INFINITY;
        return (d > 0 ? cell + 1 - p : p - cell) / Math.abs(d);
    }

    /** 이 블록이 공격에 맞음 */
    public static void touch(Block b) {
        if (plugin == null || b == null) return;
        boolean breaks = breakables.containsKey(b);
        if (!breaks && !usable.contains(b.getType())) return;
        if (!breaks) {
            b = lower(b);
            int now = Bukkit.getCurrentTick();
            Integer last = lastTouch.put(b, now);
            if (last != null && now - last <= GAP_TICKS) return;
        }
        if (!queued.add(b)) return;
        Block at = b;
        Bukkit.getScheduler().runTask(plugin, () -> {
            queued.remove(at);
            Runnable r = breakables.get(at);
            if (r != null) r.run();
            else if (usable.contains(at.getType())) use(at);
        });
    }

    /**
     * 상자 안의 문 · 버튼 · 레버를 모두 한 번씩 작동 (109 우클릭 돌진). done = 이미 본 것.
     * 이미 열려 있는 문은 later 에 담기만 함 → 지나간 뒤 touch 로 닫기 (눈앞에서 닫혀 막히지 않게). 부서지는 능력 블록은 X
     * @return 닫혀 있던 문이 이제 열리는지
     */
    public static boolean around(World w, org.bukkit.util.BoundingBox box, Set<Block> done, Set<Block> later) {
        if (plugin == null) return false;
        boolean opening = false;
        int y0 = Math.max(w.getMinHeight(), (int) Math.floor(box.getMinY())), y1 = Math.min(w.getMaxHeight() - 1, (int) Math.floor(box.getMaxY()));
        for (int x = (int) Math.floor(box.getMinX()); x <= Math.floor(box.getMaxX()); x++) {
            for (int z = (int) Math.floor(box.getMinZ()); z <= Math.floor(box.getMaxZ()); z++) {
                if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
                for (int y = y0; y <= y1; y++) {
                    Block b = w.getBlockAt(x, y, z);
                    if (!usable.contains(b.getType()) || breakables.containsKey(b)) continue;
                    b = lower(b);
                    if (!done.add(b)) continue;
                    if (b.getBlockData() instanceof Openable o) {
                        if (o.isOpen()) {
                            later.add(b);
                            continue;
                        }
                        opening = true;
                    }
                    touch(b);
                }
            }
        }
        return opening;
    }

    /** 문은 아래 칸 하나로 침 */
    private static Block lower(Block b) {
        return b.getBlockData() instanceof Door d && d.getHalf() == Bisected.Half.TOP ? b.getRelative(0, -1, 0) : b;
    }

    // =========================================================================

    private static void use(Block b) {
        BlockData data = b.getBlockData();
        if (data instanceof Openable o) {
            boolean open = !o.isOpen();
            o.setOpen(open);
            b.setBlockData(o, data instanceof Door ? false : true);
            if (data instanceof Door) {
                Block top = b.getRelative(0, 1, 0);
                if (top.getBlockData() instanceof Door td) {
                    td.setOpen(open);
                    top.setBlockData(td, false);
                }
            }
            b.getWorld().playSound(b.getLocation().add(0.5, 0.5, 0.5), openSound(b.getType(), open), 1f, 1f);
            return;
        }
        try {
            Nms.press(b);
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!warned) plugin.getLogger().log(java.util.logging.Level.WARNING, "투사체로 버튼 · 발판을 누르지 못했습니다", e);
            warned = true;
        }
    }

    private static boolean warned;

    private static Sound openSound(Material m, boolean open) {
        boolean copper = m.name().contains("COPPER");
        if (Tag.FENCE_GATES.isTagged(m)) return open ? Sound.BLOCK_FENCE_GATE_OPEN : Sound.BLOCK_FENCE_GATE_CLOSE;
        if (Tag.TRAPDOORS.isTagged(m)) {
            if (copper) return open ? Sound.BLOCK_COPPER_TRAPDOOR_OPEN : Sound.BLOCK_COPPER_TRAPDOOR_CLOSE;
            return open ? Sound.BLOCK_WOODEN_TRAPDOOR_OPEN : Sound.BLOCK_WOODEN_TRAPDOOR_CLOSE;
        }
        if (copper) return open ? Sound.BLOCK_COPPER_DOOR_OPEN : Sound.BLOCK_COPPER_DOOR_CLOSE;
        return open ? Sound.BLOCK_WOODEN_DOOR_OPEN : Sound.BLOCK_WOODEN_DOOR_CLOSE;
    }

    /** 버튼 · 레버 · 발판 : API 로는 붙은 블록 너머까지 신호가 안 가고 다시 올라오지도 않음 → 서버 메서드를 그대로 부름 */
    private static final class Nms {
        private static final String PKG = "net.minecraft.world.level.block.";

        static void press(Block b) throws ReflectiveOperationException {
            Object level = b.getWorld().getClass().getMethod("getHandle").invoke(b.getWorld());
            Class<?> levelC = Class.forName("net.minecraft.world.level.Level"), posC = Class.forName("net.minecraft.core.BlockPos");
            Class<?> stateC = Class.forName(PKG + "state.BlockState"), playerC = Class.forName("net.minecraft.world.entity.player.Player");
            Class<?> blockC = Class.forName(PKG + "Block");
            Object pos = posC.getConstructor(int.class, int.class, int.class).newInstance(b.getX(), b.getY(), b.getZ());
            Object state = levelC.getMethod("getBlockState", posC).invoke(level, pos);
            Object block = stateC.getMethod("getBlock").invoke(state);
            Material m = b.getType();
            BlockData data = b.getBlockData();
            if (m == Material.LEVER) {
                Class.forName(PKG + "LeverBlock").getMethod("pull", stateC, levelC, posC, playerC).invoke(block, state, level, pos, null);
                return;
            }
            if (Tag.BUTTONS.isTagged(m)) {
                if (data instanceof Powerable pw && pw.isPowered()) return;
                Class.forName(PKG + "ButtonBlock").getMethod("press", stateC, levelC, posC, playerC).invoke(block, state, level, pos, null);
                return;
            }
            // 발판 : 눌린 상태로 → 20틱 뒤 바닐라 검사가 위에 아무도 없으면 다시 올림
            if (data instanceof Powerable pw) {
                if (pw.isPowered()) return;
                pw.setPowered(true);
            } else if (data instanceof AnaloguePowerable ap) {
                if (ap.getPower() > 0) return;
                ap.setPower(1);
            } else return;
            b.setBlockData(data, true);
            Method up = Class.forName(PKG + "BasePressurePlateBlock").getDeclaredMethod("updateNeighbours", levelC, posC);
            up.setAccessible(true);
            up.invoke(block, level, pos);
            levelC.getMethod("scheduleTick", posC, blockC, int.class).invoke(level, pos, block, 20);
            b.getWorld().playSound(b.getLocation().add(0.5, 0.1, 0.5), Tag.WOODEN_PRESSURE_PLATES.isTagged(m)
                    ? Sound.BLOCK_WOODEN_PRESSURE_PLATE_CLICK_ON : Sound.BLOCK_STONE_PRESSURE_PLATE_CLICK_ON, 1f, 1f);
        }
    }
}
