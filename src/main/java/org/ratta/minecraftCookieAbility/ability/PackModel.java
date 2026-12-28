package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/**
 * 리소스팩 아이템 모델 하나를 아이템 디스플레이로 세상에 그림 (2026-12-28, 107 · 108 의 Eclipse 모델).
 * 방향은 "모델의 +X · +Y 가 세상의 어느 쪽인지" 로 정함 (basis). 게임이 아이템 디스플레이를 180도 돌려 그리는 것은 여기서 되돌림.
 */
public final class PackModel {

    private static final Set<ItemDisplay> live = new HashSet<>();
    static final Quaternionf TURN = new Quaternionf().rotateY((float) Math.PI);

    private PackModel() {
    }

    /** 그 모델로 보이는 아이템 */
    public static ItemStack item(NamespacedKey model) {
        ItemStack it = new ItemStack(Material.STICK);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(model);
        it.setItemMeta(meta);
        return it;
    }

    /** 모델 +X → x, +Y → y 쪽 (x 와 직각이 되게 맞춤) */
    public static Quaternionf basis(Vector x, Vector y) {
        Vector3f a = x.toVector3f().normalize(), b = y.toVector3f();
        b.sub(new Vector3f(a).mul(a.dot(b)));
        if (b.lengthSquared() < 1e-6f) b.set(Math.abs(a.y) < 0.9f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0)).sub(new Vector3f(a).mul(Math.abs(a.y) < 0.9f ? a.y : a.x));
        b.normalize();
        return new Quaternionf().setFromNormalized(new Matrix3f(a, b, new Vector3f(a).cross(b)));
    }

    /** 모델의 pivotPx 가 디스플레이 자리 + offset 에 오게 */
    private static Transformation pose(Quaternionf rot, Vector offset, Vector3f pivotPx, Vector3f scale) {
        Vector3f t = rot.transform(new Vector3f(8, 8, 8).sub(pivotPx).mul(scale).div(16)).add(offset.toVector3f());
        return new Transformation(t, new Quaternionf(rot).mul(TURN), new Vector3f(scale), new Quaternionf());
    }

    private static Location flat(Location at) {
        Location l = at.clone();
        l.setYaw(0);
        l.setPitch(0);
        return l;
    }

    /** 밝기는 at 자리의 빛을 따름 → 벽에 묻힐 수 있는 모델은 at = 플레이어, offset = 떨어진 만큼 */
    public static ItemDisplay spawn(Location at, NamespacedKey model, Quaternionf rot, Vector offset, Vector3f pivotPx, float scale, boolean glow) {
        return spawn(at, model, rot, offset, pivotPx, new Vector3f(scale), glow);
    }

    /** scale = 모델의 x · y · z 방향으로 따로 늘림 */
    public static ItemDisplay spawn(Location at, NamespacedKey model, Quaternionf rot, Vector offset, Vector3f pivotPx, Vector3f scale, boolean glow) {
        ItemDisplay e = at.getWorld().spawn(flat(at), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(item(model));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setTeleportDuration(1);
            d.setViewRange(1.5f);
            if (glow) d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(pose(rot, offset, pivotPx, scale));
        });
        live.add(e);
        return e;
    }

    /** 다음 틱까지 부드럽게 옮김 */
    public static void move(ItemDisplay d, Location at, Quaternionf rot, Vector offset, Vector3f pivotPx, float scale) {
        move(d, at, rot, offset, pivotPx, new Vector3f(scale));
    }

    public static void move(ItemDisplay d, Location at, Quaternionf rot, Vector offset, Vector3f pivotPx, Vector3f scale) {
        if (!d.isValid()) return;
        d.teleport(flat(at));
        Transformation to = pose(rot, offset, pivotPx, scale);
        if (same(d.getTransformation(), to)) return;      // 그대로인데 보간만 다시 시작하면 클라이언트가 직전 움직임을 매 틱 되풀이함 = 떨림
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(1);
        d.setTransformation(to);
    }

    private static boolean same(Transformation a, Transformation b) {
        return a.getTranslation().distanceSquared(b.getTranslation()) < 1e-8f && a.getScale().distanceSquared(b.getScale()) < 1e-8f
                && Math.abs(a.getLeftRotation().dot(b.getLeftRotation())) > 0.999999f;
    }

    public static void remove(ItemDisplay d) {
        if (d == null) return;
        live.remove(d);
        d.remove();
    }

    /** 1틱에 한 장씩 보여 주고 사라짐 (at 은 모델 한가운데) */
    public static void frames(Plugin plugin, Location at, NamespacedKey[] models, Quaternionf rot, float scale, long delay) {
        new BukkitRunnable() {
            ItemDisplay d;
            int i;

            @Override
            public void run() {
                if (i >= models.length || d != null && !d.isValid()) {
                    remove(d);
                    cancel();
                    return;
                }
                if (d == null) d = spawn(at, models[i], rot, new Vector(), new Vector3f(8, 8, 8), scale, true);
                else d.setItemStack(item(models[i]));
                i++;
            }
        }.runTaskTimer(plugin, delay, 1L);
    }

    /** 플러그인이 꺼질 때 */
    public static void removeAll() {
        for (ItemDisplay d : live) d.remove();
        live.clear();
    }
}
