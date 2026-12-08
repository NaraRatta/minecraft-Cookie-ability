package org.ratta.minecraftCookieAbility.ability.abilities;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Openable;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** 57 빌더 작업모드 도우미 : 나는 마네킹 길찾기 (A*) · 작업대 레시피 계산 · 화로 재료 판정 (Bukkit 상태 없음) */
final class BuilderWork {
    private BuilderWork() {}

    // =========================================================================
    // 길찾기 — 나는 마네킹 (발·머리 두 칸이 비어 있으면 지나감, 나무 문·다락문·울타리 문은 열고 지나감)
    // =========================================================================

    static final int PATH_MAX_NODES = 4000;     // — 임의로 정한 값

    /** 열고 지나갈 수 있는 블록 (철문·철 다락문은 레드스톤이 필요해서 X) */
    static boolean openable(Block b) {
        Material t = b.getType();
        return b.getBlockData() instanceof Openable && t != Material.IRON_DOOR && t != Material.IRON_TRAPDOOR;
    }

    static boolean passable(Block b) {
        return b.isPassable() && !b.isLiquid() || b.getType() == Material.WATER || openable(b);
    }

    static boolean standable(World w, int x, int y, int z) {
        if (y < w.getMinHeight() || y + 1 >= w.getMaxHeight()) return false;
        return passable(w.getBlockAt(x, y, z)) && passable(w.getBlockAt(x, y + 1, z));
    }

    private record Node(int x, int y, int z, double g, double f, Node parent) {}

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** start → goal 칸 경로 (start 제외, goal 포함). 못 찾으면 null */
    static List<int[]> findPath(World w, int[] start, int[] goal) {
        if (!standable(w, goal[0], goal[1], goal[2])) return null;
        double limit = Math.sqrt(sq(start[0] - goal[0]) + sq(start[1] - goal[1]) + sq(start[2] - goal[2])) + 24;
        PriorityQueue<Node> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
        Map<Long, Double> best = new HashMap<>();
        Set<Long> closed = new HashSet<>();
        open.add(new Node(start[0], start[1], start[2], 0, h(start, goal[0], goal[1], goal[2]), null));
        best.put(key(start[0], start[1], start[2]), 0.0);
        int expanded = 0;
        while (!open.isEmpty() && expanded < PATH_MAX_NODES) {
            Node n = open.poll();
            long k = key(n.x, n.y, n.z);
            if (!closed.add(k)) continue;
            expanded++;
            if (n.x == goal[0] && n.y == goal[1] && n.z == goal[2]) {
                List<int[]> out = new ArrayList<>();
                for (Node c = n; c.parent != null; c = c.parent) out.add(new int[]{c.x, c.y, c.z});
                Collections.reverse(out);
                return out;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        int moves = Math.abs(dx) + Math.abs(dy) + Math.abs(dz);
                        if (moves == 0 || (dy != 0 && moves > 1)) continue;   // 위·아래는 똑바로만
                        int x = n.x + dx, y = n.y + dy, z = n.z + dz;
                        if (h(start, x, y, z) > limit && h(goal, x, y, z) > limit) continue;
                        if (closed.contains(key(x, y, z)) || !standable(w, x, y, z)) continue;
                        // 대각선은 양옆 두 칸도 비어 있어야 (모서리 끼임 X)
                        if (dx != 0 && dz != 0 && (!standable(w, n.x + dx, n.y, n.z) || !standable(w, n.x, n.y, n.z + dz))) continue;
                        double g = n.g + (moves == 2 ? 1.414 : 1.0);
                        long nk = key(x, y, z);
                        Double old = best.get(nk);
                        if (old != null && old <= g) continue;
                        best.put(nk, g);
                        open.add(new Node(x, y, z, g, g + h(goal, x, y, z), n));
                    }
                }
            }
        }
        return null;
    }

    private static double h(int[] a, int x, int y, int z) {
        return Math.sqrt(sq(a[0] - x) + sq(a[1] - y) + sq(a[2] - z));
    }

    private static double sq(double v) {
        return v * v;
    }

    /** 블록 옆 (또는 위) 에서 마네킹이 설 칸 — from 에 가장 가까운 곳. 없으면 null */
    static int[] standSpot(Block station, int[] from) {
        World w = station.getWorld();
        int[][] offs = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {1, -1, 0}, {-1, -1, 0}, {0, -1, 1}, {0, -1, -1}, {0, 1, 0}};
        // 정면 (상자 · 화로처럼 방향이 있는 블록) 이 비어 있으면 거기
        if (station.getBlockData() instanceof org.bukkit.block.data.Directional d && d.getFacing().getModY() == 0) {
            int fx = station.getX() + d.getFacing().getModX(), fz = station.getZ() + d.getFacing().getModZ();
            for (int dy : new int[]{0, -1}) if (standable(w, fx, station.getY() + dy, fz)) return new int[]{fx, station.getY() + dy, fz};
        }
        int[] best = null;
        double bd = Double.MAX_VALUE;
        for (int[] o : offs) {
            int x = station.getX() + o[0], y = station.getY() + o[1], z = station.getZ() + o[2];
            if (!standable(w, x, y, z)) continue;
            double d = sq(x - from[0]) + sq(y - from[1]) + sq(z - from[2]);
            if (d < bd) {
                bd = d;
                best = new int[]{x, y, z};
            }
        }
        return best;
    }

    // =========================================================================
    // 작업대 레시피
    // =========================================================================

    /** 레시피 재료 칸들 (재료 하나 = 고를 수 있는 아이템 목록). 특수 재료 (이름·인챈트 등) 가 있으면 null */
    static List<List<Material>> ingredients(Recipe r) {
        List<RecipeChoice> choices = new ArrayList<>();
        if (r instanceof ShapedRecipe sr) {
            Map<Character, RecipeChoice> map = sr.getChoiceMap();
            for (String row : sr.getShape()) {
                for (char c : row.toCharArray()) {
                    RecipeChoice ch = map.get(c);
                    if (ch != null) choices.add(ch);
                }
            }
        } else if (r instanceof ShapelessRecipe sl) {
            choices.addAll(sl.getChoiceList());
        } else {
            return null;
        }
        List<List<Material>> out = new ArrayList<>();
        for (RecipeChoice ch : choices) {
            if (!(ch instanceof RecipeChoice.MaterialChoice mc)) return null;
            List<Material> mats = new ArrayList<>();
            for (Material m : mc.getChoices()) if (m != null && !m.isAir()) mats.add(m);
            if (mats.isEmpty()) return null;
            out.add(mats);
        }
        return out.isEmpty() ? null : out;
    }

    /** times 번 만들 재료 배정 (가진 것이 많은 쪽부터). 모자라면 null */
    static Map<Material, Integer> allocate(List<List<Material>> ing, int times, Map<Material, Integer> pool) {
        Map<Material, Integer> left = new EnumMap<>(Material.class);
        left.putAll(pool);
        Map<Material, Integer> used = new EnumMap<>(Material.class);
        for (int t = 0; t < times; t++) {
            for (List<Material> slot : ing) {
                Material pick = null;
                int most = 0;
                for (Material m : slot) {
                    int n = left.getOrDefault(m, 0);
                    if (n > most) {
                        most = n;
                        pick = m;
                    }
                }
                if (pick == null) return null;
                left.put(pick, most - 1);
                used.merge(pick, 1, Integer::sum);
            }
        }
        return used;
    }

    /** 최대 몇 번 만들 수 있는지 (cap 까지) */
    static int maxCrafts(List<List<Material>> ing, Map<Material, Integer> pool, int cap) {
        int lo = 0, hi = cap;
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (allocate(ing, mid, pool) != null) lo = mid;
            else hi = mid - 1;
        }
        return lo;
    }

    /** 지금 가진 재료로 한 번이라도 만들 수 있는 작업대 레시피 (결과가 같은 레시피는 하나만) */
    static List<Recipe> craftable(Map<Material, Integer> pool) {
        List<Recipe> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Iterator<Recipe> it = Bukkit.recipeIterator(); it.hasNext(); ) {
            Recipe r = it.next();
            ItemStack res = r.getResult();
            if (res.isEmpty()) continue;
            List<List<Material>> ing = ingredients(r);
            if (ing == null || allocate(ing, 1, pool) == null) continue;
            if (!seen.add(res.getType() + "x" + res.getAmount() + ing)) continue;
            out.add(r);
        }
        return out;
    }

    // =========================================================================
    // 화로 · 용광로 · 훈연기
    // =========================================================================

    /** 이 화로 종류로 구울 수 있는 아이템이면 결과 (아니면 null) */
    static ItemStack cookResult(Material furnace, ItemStack input) {
        if (input == null || input.isEmpty()) return null;
        for (Iterator<Recipe> it = Bukkit.recipeIterator(); it.hasNext(); ) {
            Recipe r = it.next();
            boolean kind = switch (furnace) {
                case FURNACE -> r instanceof org.bukkit.inventory.FurnaceRecipe;
                case BLAST_FURNACE -> r instanceof org.bukkit.inventory.BlastingRecipe;
                case SMOKER -> r instanceof org.bukkit.inventory.SmokingRecipe;
                default -> false;
            };
            if (kind && ((CookingRecipe<?>) r).getInputChoice().test(input)) return r.getResult();
        }
        return null;
    }

    static boolean isFuel(ItemStack it) {
        return it != null && !it.isEmpty() && it.getType().isFuel();
    }

    static boolean isFurnace(Material m) {
        return m == Material.FURNACE || m == Material.BLAST_FURNACE || m == Material.SMOKER;
    }

    /** 상자 · 덫 상자 · 통 · 구리 상자 (산화 · 밀랍 전부) · 셜커 상자 */
    static boolean isChest(Material m) {
        return m == Material.CHEST || m == Material.TRAPPED_CHEST || m == Material.BARREL
                || m.name().endsWith("COPPER_CHEST") || org.bukkit.Tag.SHULKER_BOXES.isTagged(m);
    }

    /** 같은 아이템끼리 개수 합치기 (개수 1 짜리 아이템 → 개수) */
    static Map<ItemStack, Integer> tally(ItemStack[] items) {
        Map<ItemStack, Integer> out = new java.util.LinkedHashMap<>();
        if (items == null) return out;
        for (ItemStack it : items) if (it != null && !it.isEmpty()) out.merge(it.asOne(), it.getAmount(), Integer::sum);
        return out;
    }

    /** 개수 맵 → 최대 묶음 크기로 나눈 아이템들 */
    static List<ItemStack> stacks(Map<ItemStack, Integer> tally) {
        List<ItemStack> out = new ArrayList<>();
        for (Map.Entry<ItemStack, Integer> en : tally.entrySet()) {
            int left = en.getValue();
            int max = Math.max(1, en.getKey().getMaxStackSize());
            while (left > 0) {
                int n = Math.min(max, left);
                out.add(en.getKey().asQuantity(n));
                left -= n;
            }
        }
        return out;
    }

    /**
     * 경로 다듬기 : 곧게 갈 수 있는 중간 칸은 건너뜀 (같은 높이 · 사이가 모두 빈 칸 · 문은 건너뛰지 않음).
     * 계단처럼 칸칸이 꺾이던 움직임이 자연스러운 직선이 됨
     */
    static List<int[]> smooth(World w, org.bukkit.util.Vector from, List<int[]> raw) {
        List<int[]> out = new ArrayList<>();
        double ax = from.getX(), ay = Math.floor(from.getY()), az = from.getZ();
        int i = 0;
        while (i < raw.size()) {
            int far = i;
            for (int j = i + 1; j < raw.size() && j < i + 12; j++) {
                int[] c = raw.get(j);
                if (c[1] != (int) ay || !clearLine(w, ax, ay, az, c[0] + 0.5, c[2] + 0.5)) break;
                far = j;
            }
            int[] c = raw.get(far);
            out.add(c);
            ax = c[0] + 0.5;
            ay = c[1];
            az = c[2] + 0.5;
            i = far + 1;
        }
        return out;
    }

    /** 높이 y 에서 (x1,z1) → (x2,z2) 직선 위 칸이 (몸 폭까지) 모두 지나갈 수 있고 문이 아님 */
    private static boolean clearLine(World w, double x1, double y, double z1, double x2, double z2) {
        double dx = x2 - x1, dz = z2 - z1, len = Math.sqrt(dx * dx + dz * dz);
        int steps = Math.max(1, (int) Math.ceil(len / 0.25));
        int yy = (int) y;
        for (int k = 0; k <= steps; k++) {
            double x = x1 + dx * k / steps, z = z1 + dz * k / steps;
            for (double ox : new double[]{-0.3, 0.3})
                for (double oz : new double[]{-0.3, 0.3}) {
                    int bx = (int) Math.floor(x + ox), bz = (int) Math.floor(z + oz);
                    if (!standable(w, bx, yy, bz) || openable(w.getBlockAt(bx, yy, bz)) || openable(w.getBlockAt(bx, yy + 1, bz))) return false;
                    if (passable(w.getBlockAt(bx, yy - 1, bz)) != passable(w.getBlockAt((int) Math.floor(x1), yy - 1, (int) Math.floor(z1)))) return false;
                }
        }
        return true;
    }

    static boolean openableData(BlockData d) {
        return d instanceof Openable;
    }
}
