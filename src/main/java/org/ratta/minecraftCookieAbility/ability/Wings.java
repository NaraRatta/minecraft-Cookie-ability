package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.GameMode;
import org.bukkit.Location;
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
 * 입체 날개 (2026-12-02) : 플레이어 등에 다는 거대한 빛의 날개 한 쌍. 매 틱 tick() 을 부르면 자세에 맞춰 움직임
 *   한쪽 = 세로로 자른 세 조각 (어깨 · 가운데 · 끝) 의 아이템 디스플레이, 플레이어에 태워서 위치가 안 밀림
 *   접히지 않고 늘 양옆으로 펼침. 달 때 작은 날개가 양옆으로 커지며 펼쳐짐. 조각은 앞뒤로만 휨 (겹치지 않아 이음매 X)
 *   방향 = 클라이언트와 같은 계산의 몸통 방향 (turnBody). 그림 · 모델 = tools/WingModels.java
 *   몸 기준 좌표 : +x = 왼쪽, +y = 위, +z = 앞
 *   급류 회전 (2026-12-06 사용자, 89 간파 찌르기 등) : 회전하는 동안 날개를 아주 빨리 접고 몸과 같이 돌다가, 끝나면 확 펼침
 */
public final class Wings {

    private static final float[] CUT = {0f, 0.80f, 1.70f};       // 조각이 시작하는 자리 (블록, 크기 1 기준) — WingModels 의 CUT 과 같게
    private static final int SEG = CUT.length;
    private static final float MODEL_SCALE = 2f;                 // 모델이 절반 크기
    /** 날개 종류 : 아이템 모델 앞말 (auric:<model>_<0|1|2>_<l|r>) · 크기 · 가로로만 더 늘이는 배율 · 평소 더 들어 올리는 각도 · 날갯짓 배율 */
    public record Style(String model, float size, float wide, float lift, float beat) { }

    // — 크기 · 각도는 임의로 정한 값
    public static final Style LIGHT = new Style("wing", 1.9f, 1.3f, 0, 1f);            // 89 : 한쪽 약 6.9블록
    public static final Style DEMON = new Style("demon_wing", 1.35f, 0.8f, 6, 1.25f);  // 88 : 한쪽 약 2.9블록
    public static final Style PASTRY = new Style("pastry_wing", 1.35f, 0.8f, 6, 1.25f); // 99 요리사의 날개 (사용자 제공, 88 과 같은 틀)

    private static final float SHOULDER_X = 0.08f;               // 등 가운데에서 좌우
    private static final float FOLLOW = 0.22f;                   // 자세가 바뀔 때 매 틱 따라가는 비율 (부드러움)
    private static final int SWING_TICKS = 6;                    // 팔을 휘두르는 동안 몸통 = 고개 방향 (바닐라)

    /** 자세 하나 : 뒤로 젖힘 · 들어 올림 · 끝으로 갈수록 뒤로 휨 (도), 날갯짓 크기 (도) · 빠르기 (라디안/틱) · 크기 배율 */
    private record Posture(float sweep, float lift, float curl, float beat, float speed, float scale) { }

    // — 전부 임의로 정한 값. 접지 않고 앉기 · 수영 때만 조금 작아짐
    private static final Posture IDLE = new Posture(14, 0, 4, 2.5f, 0.06f, 1f);
    private static final Posture WALK = new Posture(18, 0, 5, 3, 0.12f, 1f);
    private static final Posture SPRINT = new Posture(30, 0, 7, 5, 0.24f, 1f);
    private static final Posture SNEAK = new Posture(22, 0, 6, 1.5f, 0.05f, 0.7f);
    private static final Posture RISE = new Posture(14, 2, 4, 18, 0.6f, 1f);
    private static final Posture FALL = new Posture(8, 8, 0, 4, 0.5f, 1.05f);
    private static final Posture FLY = new Posture(12, 1, 4, 15, 0.36f, 1f);
    private static final Posture GLIDE = new Posture(5, 0, 1, 2, 0.1f, 1.05f);
    private static final Posture SWIM = new Posture(38, 0, 8, 5, 0.2f, 0.75f);

    private static final Posture FOLD = new Posture(76, 30, 16, 0, 0.05f, 0.75f);    // 접기 : 뒤로 모음
    // 급류 회전 — 임의로 정한 값
    private static final Posture TUCK = new Posture(84, 26, 18, 0, 0f, 0.55f);       // 회전 중 : 등에 바짝 접음
    private static final Posture BURST = new Posture(0, 10, 0, 14, 0.5f, 1.12f);     // 끝나면 : 활짝 (조금 넘치게)
    private static final float TUCK_FOLLOW = 0.6f, BURST_FOLLOW = 0.55f;          // 아주 빨리 접고 · 확 펼침
    private static final int BURST_TICKS = 4;
    private static final float SPIN_DEG = -75f;                                    // 틱당 — 바닐라 급류 회전 모습과 같은 빠르기
    private static final Posture GONE = new Posture(84, 34, 18, 0, 0.05f, 0.02f);    // 마지막 : 작아지며 사라짐

    private final Style style;
    private final ItemDisplay[] parts = new ItemDisplay[SEG * 2];      // 왼쪽 세 조각 · 오른쪽 세 조각
    private float sweep = 60, lift = 8, curl = 10, beat, speed = 0.06f, scale = 0.05f, phase;   // 작게 나타나서 양옆으로 커짐
    private final Quaternionf body = new Quaternionf();
    private final Vector3f shoulder = new Vector3f(0, 1.2f, -0.15f);
    private double lastX, lastY, lastZ;
    private float bodyYaw;
    private int swing;
    private int fold = -1, foldTotal;         // 접는 중이면 남은 틱
    private boolean spinning;                 // 급류 회전 중
    private int burst;                        // 회전이 끝나고 확 펼치는 남은 틱
    private float spin;                       // 몸과 같이 도는 각도 (도)
    private boolean placed;

    public Wings(Style style) {
        this.style = style;
    }

    /** 팔을 휘두름 (몸통이 고개 쪽으로 돌아감) */
    public void swing() {
        swing = SWING_TICKS;
    }

    /** ticks 동안 천천히 접으며 사라짐 (다 접히면 folded) */
    public void fold(int ticks) {
        fold = foldTotal = Math.max(1, ticks);
    }

    public boolean folded() {
        return fold == 0;
    }

    public void tick(Player p) {
        if (fold > 0) fold--;
        if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.isInvisible()) {
            remove();
            return;
        }
        Location at = p.getLocation();
        if (!placed) {
            lastX = at.getX();
            lastY = at.getY();
            lastZ = at.getZ();
            bodyYaw = p.getBodyYaw();
            placed = true;
        }
        double dx = at.getX() - lastX, dy = at.getY() - lastY, dz = at.getZ() - lastZ;
        lastX = at.getX();
        lastY = at.getY();
        lastZ = at.getZ();
        turnBody(p, at.getYaw(), dx, dz);

        boolean closing = fold >= 0, slow = closing && fold > foldTotal * 0.3;
        boolean spin = p.getPose() == Pose.SPIN_ATTACK || p.isRiptiding();
        if (spinning && !spin) burst = BURST_TICKS;
        spinning = spin;
        if (spin) this.spin = (this.spin + SPIN_DEG) % 360f;
        else this.spin = 0;
        if (burst > 0) burst--;
        Posture t = !closing ? spin ? TUCK : burst > 0 ? BURST : posture(p, Math.sqrt(dx * dx + dz * dz), dy) : slow ? FOLD : GONE;
        float follow = !closing ? spin ? TUCK_FOLLOW : burst > 0 ? BURST_FOLLOW : FOLLOW
                : slow ? Math.min(FOLLOW, 3.5f / foldTotal) : FOLLOW;       // 접을 때는 쿨타임에 맞춰 천천히
        sweep += (t.sweep() - sweep) * follow;
        lift += (t.lift() - lift) * follow;
        curl += (t.curl() - curl) * follow;
        beat += (t.beat() - beat) * follow;
        speed += (t.speed() - speed) * follow;
        scale += (t.scale() - scale) * follow;
        phase += speed;
        if (phase > Math.PI * 2) phase -= (float) (Math.PI * 2);

        follow(p);
        for (int i = 0; i < parts.length; i++) {
            ItemDisplay d = parts[i];
            if (d == null || !d.isValid() || d.getWorld() != p.getWorld() || d.getVehicle() != p) {
                if (d != null) d.remove();
                parts[i] = spawn(p, i);
                continue;
            }
            d.setInterpolationDelay(0);
            d.setTransformation(transform(p, i));
            d.setRotation(bodyYaw, 0);
        }
    }

    /**
     * 몸통 방향 = 클라이언트 LivingEntity.tick · tickHeadTurn 과 같은 계산 (26.3 코드 확인).
     * 서버의 getBodyYaw 는 플레이어가 움직일 때의 회전을 반영하지 않아서, 고개만 돌린 채 걷기 시작하면 날개가 옆으로 돌아가 있었음
     */
    private void turnBody(Player p, float yaw, double dx, double dz) {
        float want = bodyYaw;
        if (dx * dx + dz * dz > 0.0025) {
            float walk = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
            float diff = Math.abs(Location.normalizeYaw(yaw) - Location.normalizeYaw(walk));
            want = diff > 95 && diff < 265 ? walk - 180 : walk;      // 뒷걸음은 몸을 앞으로 둔 채
        }
        if (swing > 0) {
            swing--;
            want = yaw;
        }
        bodyYaw += Location.normalizeYaw(want - bodyYaw) * 0.3f;
        float head = Location.normalizeYaw(yaw - bodyYaw), max = p.isBlocking() ? 15 : 50;
        if (Math.abs(head) > max) bodyYaw += head - Math.signum(head) * max;
        bodyYaw = Location.normalizeYaw(bodyYaw);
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
            float pitch = swim && !p.isInWater() && p.getPose() != Pose.SPIN_ATTACK ? 0 : p.getPitch();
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
        boolean left = part < SEG;
        int seg = part % SEG;
        float m = left ? 1 : -1, size = style.size() * scale, beat = this.beat * style.beat();
        // 급류 회전 중 : 몸의 긴 축 (머리 쪽 = 몸 기준 +y) 둘레로 같이 돎
        Quaternionf base = new Quaternionf(body).rotateY((float) Math.toRadians(spin));
        // 어깨는 위아래 · 앞뒤로 같이 젓고, 바깥 조각일수록 늦게 앞뒤로 휨 → 끝이 채찍처럼 따라옴
        Quaternionf rot = new Quaternionf(base)
                .rotateY((float) Math.toRadians(m * (sweep + beat * 0.6f * (float) Math.sin(phase + 0.6f))))
                .rotateZ((float) Math.toRadians(m * (lift + style.lift() + beat * (float) Math.sin(phase))));
        Vector3f pos = new Vector3f(m * SHOULDER_X, 0, 0);
        Vector3f sh = spin == 0 ? new Vector3f(shoulder)                          // 어깨도 몸 축 둘레로 같이 돎
                : new Quaternionf(base).mul(new Quaternionf(body).conjugate()).transform(new Vector3f(shoulder));
        base.transform(pos).add(sh).sub(0, (float) p.getHeight(), 0);      // 탄 자리 = 키 높이
        for (int i = 1; i <= seg; i++) {
            pos.add(rot.transform(new Vector3f(m * (CUT[i] - CUT[i - 1]) * size * style.wide(), 0, 0)));
            rot.rotateY((float) Math.toRadians(m * (curl + beat * 0.6f * (float) Math.sin(phase - 0.8f * i))));
        }
        float k = MODEL_SCALE * size;
        // 아이템 디스플레이는 모델을 180도 돌려 그림 → 오른쪽 회전으로 되돌림
        return new Transformation(pos, rot, new Vector3f(k * style.wide(), k, k), new Quaternionf().rotateY((float) Math.PI));
    }

    private ItemDisplay spawn(Player p, int part) {
        ItemStack it = new ItemStack(Material.PAPER);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("auric", style.model() + "_" + part % SEG + (part < SEG ? "_l" : "_r")));
        it.setItemMeta(meta);
        Location at = p.getLocation().add(0, p.getHeight(), 0);
        at.setYaw(bodyYaw);
        at.setPitch(0);
        ItemDisplay d = p.getWorld().spawn(at, ItemDisplay.class, e -> {
            e.setItemStack(it);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            e.setPersistent(false);
            e.setBrightness(new Display.Brightness(15, 15));
            e.setShadowRadius(0);
            e.setTeleportDuration(1);
            e.setInterpolationDuration(2);
            e.setTransformation(transform(p, part));
        });
        p.addPassenger(d);
        return d;
    }

    public void remove() {
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] != null) parts[i].remove();
            parts[i] = null;
        }
        placed = false;
    }
}
