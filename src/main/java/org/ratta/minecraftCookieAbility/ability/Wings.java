package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 입체 날개 (2026-12-02) : 플레이어 등에 다는 빛의 날개 한 쌍. 매 틱 tick() 을 부르면 자세에 맞춰 움직임
 *   한쪽 = 팔 (어깨 관절) + 손 (손목 관절) 두 조각의 아이템 디스플레이, 플레이어에 태워서 위치가 안 밀림
 *   방향 = 몸통 방향 (고개 X). 그림 · 모델 = tools/WingTextures.java (리소스팩 v42 auric:wing_arm_l · r, wing_hand_l · r)
 *   몸 기준 좌표 : +x = 왼쪽, +y = 위, +z = 앞
 */
public final class Wings {

    // 관절 (블록) — WingTextures 의 WX · WY 와 같게
    private static final float WRIST_X = 0.78f, WRIST_Y = 0.46f;
    private static final float MODEL_SCALE = 2f;                 // 모델이 절반 크기
    private static final float SIZE = 0.85f;                     // 날개 크기 — 임의로 정한 값
    private static final float SHOULDER_X = 0.10f;               // 등 가운데에서 좌우
    private static final float FOLLOW = 0.28f;                   // 자세가 바뀔 때 매 틱 따라가는 비율 (부드러움)

    /** 자세 하나 : 뒤로 젖힘 · 들어 올림 · 손 접기 (도), 퍼덕임 크기 (도) · 빠르기 (라디안/틱) */
    private record Posture(float sweep, float lift, float hand, float beat, float speed) { }

    // — 전부 임의로 정한 값
    private static final Posture IDLE = new Posture(38, 8, -20, 3, 0.07f);
    private static final Posture WALK = new Posture(44, 8, -24, 4, 0.14f);
    private static final Posture SPRINT = new Posture(54, 6, -34, 6, 0.28f);
    private static final Posture SNEAK = new Posture(64, 48, -112, 1.5f, 0.06f);
    private static final Posture RISE = new Posture(24, 10, -12, 34, 0.75f);
    private static final Posture FALL = new Posture(18, 30, 2, 4, 0.5f);
    private static final Posture FLY = new Posture(22, 8, -8, 26, 0.42f);
    private static final Posture GLIDE = new Posture(14, 5, -2, 2.5f, 0.12f);
    private static final Posture SWIM = new Posture(62, 30, -80, 5, 0.2f);

    private final ItemDisplay[] parts = new ItemDisplay[4];      // 왼팔 · 왼손 · 오른팔 · 오른손
    private float sweep = 64, lift = 48, hand = -112, beat, speed = 0.06f, phase;   // 접힌 채로 나타나서 펼쳐짐
    private final Quaternionf body = new Quaternionf();
    private final Vector3f shoulder = new Vector3f(0, 1.2f, -0.15f);
    private double lastX, lastY, lastZ;
    private boolean placed;

    public void tick(Player p) {
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.isInvisible()) {
            remove();
            return;
        }
        var at = p.getLocation();
        if (!placed) {
            lastX = at.getX();
            lastY = at.getY();
            lastZ = at.getZ();
            placed = true;
        }
        double dx = at.getX() - lastX, dy = at.getY() - lastY, dz = at.getZ() - lastZ;
        lastX = at.getX();
        lastY = at.getY();
        lastZ = at.getZ();

        Posture t = posture(p, Math.sqrt(dx * dx + dz * dz), dy);
        sweep += (t.sweep() - sweep) * FOLLOW;
        lift += (t.lift() - lift) * FOLLOW;
        hand += (t.hand() - hand) * FOLLOW;
        beat += (t.beat() - beat) * FOLLOW;
        speed += (t.speed() - speed) * FOLLOW;
        phase += speed;
        if (phase > Math.PI * 2) phase -= (float) (Math.PI * 2);

        follow(p);
        boolean fresh = false;
        for (int i = 0; i < 4; i++) {
            ItemDisplay d = parts[i];
            if (d == null || !d.isValid() || d.getWorld() != p.getWorld() || d.getVehicle() != p) {
                if (d != null) d.remove();
                parts[i] = spawn(p, i);
                fresh = true;
            }
        }
        float yaw = p.getBodyYaw();
        for (int i = 0; i < 4; i++) {
            ItemDisplay d = parts[i];
            if (!fresh) {
                d.setInterpolationDelay(0);
                d.setTransformation(transform(p, i));
            }
            d.setRotation(yaw, 0);
        }
    }

    private static Posture posture(Player p, double moved, double dy) {
        if (p.isGliding()) return GLIDE;
        if (prone(p)) return SWIM;
        if (p.isFlying()) return FLY;
        if (p.isSneaking()) return SNEAK;
        if (!p.isOnGround() && !p.isInWater() && !p.isClimbing() && !p.isInsideVehicle()) {
            if (dy > 0.05) return RISE;
            if (dy < -0.25) return FALL;
        }
        if (p.isSprinting()) return SPRINT;
        return moved > 0.03 ? WALK : IDLE;
    }

    private static boolean prone(Player p) {
        return p.getPose() == Pose.SWIMMING || p.getPose() == Pose.SPIN_ATTACK;
    }

    /** 몸통 기울기 · 어깨 위치 (몸 기준, 발 = 0) 를 자세에 맞춰 부드럽게 */
    private void follow(Player p) {
        Quaternionf q = new Quaternionf();
        Vector3f s;
        if (p.isGliding() || prone(p)) {
            boolean swim = !p.isGliding();
            float pitch = swim && !p.isInWater() ? 0 : p.getPitch();
            q.rotateX((float) Math.toRadians(90 + pitch));       // 머리 쪽 = 보는 방향, 등 = 위
            s = q.transform(new Vector3f(0, swim ? 0.25f : 1.2f, swim ? -0.40f : -0.15f));
        } else if (p.isSneaking()) {
            q.rotateX(0.5f);
            s = new Vector3f(0, 0.98f, -0.20f);
        } else {
            s = new Vector3f(0, 1.2f, -0.15f);
        }
        body.slerp(q, 0.5f);
        shoulder.lerp(s, 0.5f);
    }

    private Transformation transform(Player p, int part) {
        boolean left = part < 2, isHand = part % 2 == 1;
        float m = left ? 1 : -1;
        // 손은 팔보다 조금 늦게 따라옴 → 채찍처럼 휘는 느낌
        float up = lift + beat * (float) Math.sin(phase);
        float bend = hand + beat * 0.7f * (float) Math.sin(phase - 1.0f);
        Quaternionf arm = new Quaternionf(body)
                .rotateY((float) Math.toRadians(m * sweep))
                .rotateZ((float) Math.toRadians(m * up));
        Vector3f pos = new Vector3f(m * SHOULDER_X, 0, 0);
        body.transform(pos).add(shoulder).sub(0, (float) p.getHeight(), 0);      // 탄 자리 = 키 높이
        Quaternionf rot = arm;
        if (isHand) {
            pos.add(arm.transform(new Vector3f(m * WRIST_X * SIZE, WRIST_Y * SIZE, -0.012f)));
            rot = new Quaternionf(arm).rotateZ((float) Math.toRadians(m * bend));
        }
        float k = MODEL_SCALE * SIZE;
        // 아이템 디스플레이는 모델을 180도 돌려 그림 → 오른쪽 회전으로 되돌림
        return new Transformation(pos, rot, new Vector3f(k, k, k), new Quaternionf().rotateY((float) Math.PI));
    }

    private ItemDisplay spawn(Player p, int part) {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("auric", (part % 2 == 0 ? "wing_arm_" : "wing_hand_") + (part < 2 ? "l" : "r")));
        it.setItemMeta(meta);
        var at = p.getLocation().add(0, p.getHeight(), 0);
        at.setYaw(p.getBodyYaw());
        at.setPitch(0);
        ItemDisplay d = p.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setItemStack(it);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setPersistent(false);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setGlowColorOverride(Color.fromRGB(150, 215, 255));
            e.setShadowRadius(0);
            e.setTeleportDuration(1);
            e.setInterpolationDuration(2);
            e.setTransformation(transform(p, part));
        });
        p.addPassenger(d);
        return d;
    }

    public void remove() {
        for (int i = 0; i < 4; i++) {
            if (parts[i] != null) parts[i].remove();
            parts[i] = null;
        }
        placed = false;
    }
}
