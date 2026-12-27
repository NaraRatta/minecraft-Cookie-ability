package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 사용자 Blockbench 모델을 블록 디스플레이로 그리는 공통 도구 (69번부터 사용. 66·67번은 같은 내용을 각자 들고 있음)
 *
 * 모델 파일 : resources/models/*.txt (tools/bbmodel_to_cubes.py 로 변환)
 *   한 줄 = 큐브 하나 : 모서리 위치(xyz) 회전 쿼터니언(xyzw) 크기(xyz) 블록 발광(0/1), 단위 px (16 = 1블록)
 *
 * 그리는 법 : 뿌리 ItemDisplay 하나에 큐브 BlockDisplay 를 전부 태우고, 뿌리를 teleport 해서 옮김 (텔레포트 보간 1틱).
 *   회전은 큐브마다 Transformation 으로 (rotate). 모델 원점 = 뿌리 위치.
 *
 * 최적화 (2026-12-28) : txt 맨 위에 "# pack 키 cx cy cz k [블록]" 줄이 있으면 (tools/cube_rp.py) 리소스팩 모델 하나로 그림 → 엔티티 수백 개가 뿌리 하나로.
 *   그 줄의 [블록] 큐브만 블록 디스플레이로 남음 (parts · loose). revealX (72번) 를 쓰는 모델은 바꾸면 안 됨
 */
public final class CubeModel {

    public record Cube(Vector3f corner, Quaternionf rot, Vector3f size, Material mat, boolean glow) {}

    public final List<Cube> cubes;

    /** 블록 디스플레이로 그리는 큐브 (팩 모델이 없으면 전부). Instance.parts 와 순서가 같음 */
    public final List<Cube> loose;
    private org.bukkit.NamespacedKey pack;                    // 리소스팩 모델 (null = 블록 디스플레이만)
    private final Vector3f packMid = new Vector3f();
    private float packK = 1;

    private CubeModel(List<Cube> cubes) {
        this.cubes = cubes;
        this.loose = cubes;
    }

    private CubeModel(List<Cube> cubes, String[] head) {      // # pack 키 cx cy cz k [블록]
        this.cubes = cubes;
        Material keep = head.length > 7 ? Material.matchMaterial(head[7]) : null;
        this.loose = cubes.stream().filter(c -> c.mat() == keep).toList();
        this.pack = org.bukkit.NamespacedKey.fromString(head[2]);
        this.packMid.set(Float.parseFloat(head[3]), Float.parseFloat(head[4]), Float.parseFloat(head[5]));
        this.packK = Float.parseFloat(head[6]);
    }

    /** 팩 모델의 변환 (transform 과 같은 자리에 오게. 아이템 디스플레이는 180도 돌려 그리므로 되돌림) */
    private Transformation packed(Quaternionf base, float scale, Vector3f pivotPx) {
        Vector3f t = base.transform(new Vector3f(packMid).add(pivotPx).mul(scale / 16f));
        return new Transformation(t, new Quaternionf(base).mul(PackModel.TURN), new Vector3f(scale / packK), new Quaternionf());
    }

    public boolean isEmpty() {
        return cubes.isEmpty();
    }

    public static CubeModel load(JavaPlugin plugin, String path) {
        List<Cube> list = new ArrayList<>();
        String[] head = null;
        try (InputStream in = plugin.getResource(path)) {
            if (in == null) {
                plugin.getLogger().warning("모델 파일이 없습니다 (" + path + ")");
                return new CubeModel(list);
            }
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            String line;
            while ((line = r.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("# pack ")) head = line.split("\\s+");
                if (line.isEmpty() || line.startsWith("#")) continue;
                String[] t = line.split("\\s+");
                float[] f = new float[10];
                for (int i = 0; i < 10; i++) f[i] = Float.parseFloat(t[i]);
                Material mat = Material.matchMaterial(t[10]);
                if (mat == null) mat = Material.GRAY_CONCRETE;
                list.add(new Cube(new Vector3f(f[0], f[1], f[2]), new Quaternionf(f[3], f[4], f[5], f[6]),
                        new Vector3f(f[7], f[8], f[9]), mat, "1".equals(t[11])));
            }
        } catch (Exception e) {
            plugin.getLogger().warning("모델을 읽지 못했습니다 (" + path + "): " + e.getMessage());
        }
        return head == null || list.isEmpty() ? new CubeModel(list) : new CubeModel(list, head);
    }

    /**
     * 큐브 변환. 모델 좌표 (px) 에 먼저 pivot (px) 을 더해 원점을 옮기고 (예 : 모델 가운데를 원점으로),
     * base 로 돌리고, scale 배 (16px = 1블록 기준) 한 뒤 offset (블록) 만큼 옮김
     */
    public static Transformation transform(Cube c, Quaternionf base, float scale, Vector3f pivotPx, Vector3f offset) {
        float s = scale / 16f;
        Vector3f corner = new Vector3f(c.corner()).add(pivotPx).mul(s);
        Vector3f t = base.transform(corner).add(offset);
        Quaternionf left = new Quaternionf(base).mul(c.rot());
        return new Transformation(t, left, new Vector3f(c.size()).mul(s), new Quaternionf());
    }

    /** 움직이는 모델 하나 (뿌리 + 큐브들) */
    public static final class Instance {
        public final CubeModel model;
        public final ItemDisplay root;
        public final List<BlockDisplay> parts = new ArrayList<>();
        public Vector3f pivotPx = new Vector3f();
        public float scale = 1f;
        /**
         * 부분 표시 : 큐브 가운데의 모델 x (px, pivot 적용 전) 가 revealX 이상인 큐브만 보임 (NaN = 전부).
         * 예) 뒤 (+X) 에서부터 나타나게 하려면 revealX 를 최대 x 에서 최소 x 로 줄여 감 (72번 역작)
         */
        public double revealX = Double.NaN;
        private double lastReveal = Double.NaN;
        private Quaternionf lastRot;
        private float lastScale = Float.NaN;

        private Instance(CubeModel model, ItemDisplay root) {
            this.model = model;
            this.root = root;
        }

        /** 위치 이동 (뿌리 텔레포트) */
        public void moveTo(Location at) {
            if (!root.isValid()) return;
            Location l = at.clone();
            l.setYaw(0);
            l.setPitch(0);
            root.teleport(l);
        }

        /** 회전·크기 적용 (거의 같으면 건너뜀). interp = 보간 틱 */
        public void pose(Quaternionf rot, float scale, int interp) {
            boolean sameReveal = Double.isNaN(revealX) ? Double.isNaN(lastReveal) : revealX == lastReveal;
            if (sameReveal && lastRot != null && lastScale == scale && Math.abs(lastRot.dot(rot)) > 0.99995f) return;
            lastRot = new Quaternionf(rot);
            lastScale = scale;
            lastReveal = revealX;
            this.scale = scale;
            if (model.pack != null) {
                root.setInterpolationDelay(0);
                root.setInterpolationDuration(interp);
                root.setTransformation(model.packed(rot, scale, pivotPx));
            }
            for (int i = 0; i < parts.size() && i < model.loose.size(); i++) {
                BlockDisplay d = parts.get(i);
                if (!d.isValid()) continue;
                Cube c = model.loose.get(i);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(interp);
                boolean shown = Double.isNaN(revealX) || c.corner().x + c.size().x / 2 >= revealX;
                d.setTransformation(shown ? transform(c, rot, scale, pivotPx, new Vector3f())
                        : new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(), new Quaternionf()));
            }
        }

        /** 발광 큐브를 뺀 밝기 */
        public void brightness(Display.Brightness b) {
            if (model.pack != null) root.setBrightness(b);
            for (int i = 0; i < parts.size() && i < model.loose.size(); i++) if (!model.loose.get(i).glow()) parts.get(i).setBrightness(b);
        }

        public boolean isValid() {
            return root.isValid();
        }

        /** 이 사람에게만 보이게 */
        public void onlyFor(org.bukkit.plugin.Plugin plugin, org.bukkit.entity.Player viewer) {
            root.setVisibleByDefault(false);
            viewer.showEntity(plugin, root);
            for (BlockDisplay d : parts) {
                d.setVisibleByDefault(false);
                viewer.showEntity(plugin, d);
            }
        }

        /** 이 사람에게만 안 보이게 */
        public void hideFrom(org.bukkit.plugin.Plugin plugin, org.bukkit.entity.Player viewer) {
            viewer.hideEntity(plugin, root);
            for (BlockDisplay d : parts) viewer.hideEntity(plugin, d);
        }

        public void remove() {
            for (BlockDisplay d : parts) d.remove();
            parts.clear();
            root.remove();
        }

        public Location location() {
            return root.getLocation();
        }
    }

    /** 모델을 at 에 만듦 (처음 회전 rot, 크기 scale, 원점 보정 pivotPx) */
    public Instance spawn(Location at, Quaternionf rot, float scale, Vector3f pivotPx, float viewRange) {
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        ItemDisplay root = l.getWorld().spawn(l, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
            if (pack == null) return;
            d.setItemStack(PackModel.item(pack));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setViewRange(viewRange);
            d.setTransformation(packed(rot, scale, pivotPx));
        });
        Instance inst = new Instance(this, root);
        inst.pivotPx = new Vector3f(pivotPx);
        inst.scale = scale;
        for (Cube c : loose) {
            BlockDisplay d = l.getWorld().spawn(l, BlockDisplay.class, e -> {
                e.setBlock(c.mat().createBlockData());
                e.setPersistent(false);
                if (c.glow()) e.setBrightness(new Display.Brightness(15, 15));
                e.setViewRange(viewRange);
                e.setTransformation(transform(c, rot, scale, pivotPx, new Vector3f()));
            });
            root.addPassenger(d);
            inst.parts.add(d);
        }
        inst.lastRot = new Quaternionf(rot);
        inst.lastScale = scale;
        return inst;
    }

    // ===== 방향 도우미 =====

    /** 마인크래프트 yaw·pitch 를 보는 방향 (+Z → 시선) 쿼터니언으로 */
    public static Quaternionf look(float yaw, float pitch) {
        return new Quaternionf().rotateY((float) Math.toRadians(-yaw)).rotateX((float) Math.toRadians(pitch));
    }

    /** +Z 를 dir 쪽으로 돌리는 쿼터니언 (위아래 포함) */
    public static Quaternionf lookAlong(Vector dir) {
        double h = Math.hypot(dir.getX(), dir.getZ());
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
        float pitch = (float) Math.toDegrees(Math.atan2(-dir.getY(), h));
        return look(yaw, pitch);
    }

    /** 모델 앞쪽이 +X 인 모델을 +Z 앞으로 맞추는 회전 */
    public static final Quaternionf X_TO_Z = new Quaternionf().rotateY((float) Math.toRadians(-90));
    /** 모델 앞쪽이 -X 인 모델을 +Z 앞으로 맞추는 회전 */
    public static final Quaternionf NEG_X_TO_Z = new Quaternionf().rotateY((float) Math.toRadians(90));

    public static void removeAll(List<? extends Entity> list) {
        for (Entity e : list) e.remove();
        list.clear();
    }
}
