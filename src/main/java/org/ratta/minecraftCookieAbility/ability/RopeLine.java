package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 줄 (늘인 블록 디스플레이 하나) — 80번 채찍 · 공용 그랩 (Claude, 2026-11-30 80번에서 꺼냄) */
public final class RopeLine {
    final BlockDisplay d;
    final float w;

    public RopeLine(Location start, Material mat, float width) {
        this.w = width;
        Location at = start.clone();
        at.setYaw(0);
        at.setPitch(0);
        this.d = start.getWorld().spawn(at, BlockDisplay.class, e -> {
            e.setBlock(mat.createBlockData());
            e.setPersistent(false);
            e.setTeleportDuration(1);
            e.setViewRange(3f);
            e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(), new Quaternionf()));
        });
    }

    public void draw(Location from, Location to) {
        if (!d.isValid()) return;
        Vector seg = to.toVector().subtract(from.toVector());
        float len = (float) seg.length();
        Location at = from.clone();
        at.setYaw(0);
        at.setPitch(0);
        d.teleport(at);
        Quaternionf q = len < 1e-4 ? new Quaternionf() : CubeModel.lookAlong(seg);
        Vector3f t = q.transform(new Vector3f(-w / 2, -w / 2, 0));
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(1);
        d.setTransformation(new Transformation(t, q, new Vector3f(w, w, Math.max(0.01f, len)), new Quaternionf()));
    }

    public void remove() {
        if (d.isValid()) d.remove();
    }
}
