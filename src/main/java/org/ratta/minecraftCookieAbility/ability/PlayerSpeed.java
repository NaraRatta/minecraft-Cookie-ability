package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 플레이어 이동 속도 · 이동 불가 공용 관리 (64·65·66·67·68·69번이 함께 씀)
 *
 * 작업 규칙 13 : 이동 속도가 바뀌어도 시야(FOV)가 변하면 안 됨 → 포션·MOVEMENT_SPEED 속성 대신 setWalkSpeed / setFlySpeed.
 * 능력마다 직접 walkSpeed 를 바꾸면, 두 효과가 겹쳤을 때 먼저 끝난 쪽이 0.2 로 되돌려서 다른 효과가 풀려 버림.
 * → 효과마다 "출처" 이름으로 배율을 등록하고, 실제 속도 = 기본 × 모든 배율의 곱 (하나라도 이동 불가면 0, 점프도 막음).
 *
 *   PlayerSpeed.set(p, "jester_speed", 1.3, 1.0, false)   // 걷기 +30%
 *   PlayerSpeed.lock(p, "pillar_root")                     // 이동 불가 (걷기 0 + 점프 X)
 *   PlayerSpeed.clear(p, "pillar_root")                    // 그 출처만 풀기
 *
 * 퇴장할 때는 기본 속도로 되돌려 저장 (나갔다 들어오면 풀린 상태). 접속 때 PDC 표시가 남아 있으면 (서버가 꺼졌던 경우 등) 기본값으로 정리.
 */
public final class PlayerSpeed implements Listener {

    public static final float DEFAULT_WALK = 0.2f;
    public static final float DEFAULT_FLY = 0.1f;

    private record Mod(double walk, double fly, boolean noJump, boolean air) {}

    private static PlayerSpeed instance;
    private static final double AIR_FACTOR = 1.5;            // 달리며 점프하는 이득까지 없애는 정도
    private static NamespacedKey markKey, jumpKey, airKey;
    private static final Map<UUID, Map<String, Mod>> mods = new HashMap<>();

    /** 예전에 능력마다 따로 쓰던 PDC 표시 · 점프 속성 키 (접속 때 정리) */
    private static final String[] LEGACY = {"ronova_root", "ronova_jump", "jester_root", "jester_jump", "jester_speed",
            "pillar_root", "pillar_jump", "chap_root", "chap_jump", "emerald_slow", "gunner_v4"};
    private static JavaPlugin plugin;

    private PlayerSpeed() {
    }

    /** 능력 생성자에서 불러도 됨 (한 번만 등록) */
    public static void init(JavaPlugin p) {
        if (instance != null) return;
        plugin = p;
        markKey = new NamespacedKey(p, "speed_managed");
        jumpKey = new NamespacedKey(p, "speed_no_jump");
        airKey = new NamespacedKey(p, "speed_air");
        instance = new PlayerSpeed();
        p.getServer().getPluginManager().registerEvents(instance, p);
    }

    /** 출처 source 의 배율 등록 (walk · fly 배율, noJump = 점프 막기) */
    public static void set(Player p, String source, double walk, double fly, boolean noJump) {
        mods.computeIfAbsent(p.getUniqueId(), k -> new LinkedHashMap<>()).put(source, new Mod(walk, fly, noJump, false));
        apply(p);
    }

    /**
     * 점프로 피할 수 없는 감속 (2026-12-03) : 점프는 되지만 공중에서도 같이 느림.
     * 걷기 속도는 공중 움직임에 영향이 없어서 공기 저항 속성 (air_drag_modifier) 을 함께 올림
     */
    public static void slow(Player p, String source, double mult) {
        mods.computeIfAbsent(p.getUniqueId(), k -> new LinkedHashMap<>()).put(source, new Mod(mult, 1, false, true));
        apply(p);
    }

    /** 이동 불가 (걷기 0 + 점프 X, 비행 속도는 그대로) */
    public static void lock(Player p, String source) {
        set(p, source, 0, 1, true);
    }

    public static void clear(Player p, String source) {
        Map<String, Mod> m = mods.get(p.getUniqueId());
        if (m == null || m.remove(source) == null) return;
        if (m.isEmpty()) mods.remove(p.getUniqueId());
        apply(p);
    }

    public static boolean has(Player p, String source) {
        Map<String, Mod> m = mods.get(p.getUniqueId());
        return m != null && m.containsKey(source);
    }

    private static void apply(Player p) {
        Map<String, Mod> m = mods.get(p.getUniqueId());
        double walk = 1, fly = 1, air = 1;
        boolean noJump = false;
        if (m != null) {
            for (Mod mod : m.values()) {
                walk *= mod.walk();
                fly *= mod.fly();
                noJump |= mod.noJump();
                if (mod.air() && mod.walk() < 1) air *= Math.max(0.1, mod.walk());
            }
        }
        AttributeInstance drag = p.getAttribute(Attribute.AIR_DRAG_MODIFIER);
        if (drag != null) {
            drag.removeModifier(airKey);
            if (air < 1) {
                double k = AIR_FACTOR / air;
                drag.addTransientModifier(new AttributeModifier(airKey, k - 1, AttributeModifier.Operation.ADD_NUMBER));
                walk *= (1 - 0.6 * Math.max(0, 1 - 0.09 * k)) / (1 - 0.6 * 0.91);      // 저항은 땅에서도 걸림 → 걷기 속도로 되돌림
            }
        }
        float walkSpeed = (float) Math.max(-1, Math.min(1, DEFAULT_WALK * walk));
        p.setWalkSpeed(walkSpeed);
        // 시야 (FOV) = 이동 속도 속성 ÷ 걷기 속도. 바닐라는 속성 기본값을 다음 틱에야 걷기 속도로 맞춰서
        // 그 사이 1틱 동안 시야가 넓어졌다 돌아옴 (자주 켜고 끄면 확대 · 축소가 보임, 2026-12-04 94번) → 지금 바로 맞춤
        AttributeInstance move = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (move != null) move.setBaseValue(Math.max(0, walkSpeed / 2));
        p.setFlySpeed((float) Math.max(-1, Math.min(1, DEFAULT_FLY * fly)));
        AttributeInstance jump = p.getAttribute(Attribute.JUMP_STRENGTH);
        if (jump != null) {
            jump.removeModifier(jumpKey);
            if (noJump) jump.addModifier(new AttributeModifier(jumpKey, -1.0, AttributeModifier.Operation.ADD_SCALAR));
        }
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (m != null && !m.isEmpty()) pdc.set(markKey, PersistentDataType.BYTE, (byte) 1);
        else pdc.remove(markKey);
    }

    /** 기본값으로 (출처 모두 지움) */
    private static void reset(Player p) {
        mods.remove(p.getUniqueId());
        apply(p);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        if (mods.containsKey(event.getPlayer().getUniqueId())) reset(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        boolean dirty = pdc.has(markKey, PersistentDataType.BYTE);
        // 예전 방식의 흔적 정리
        AttributeInstance jump = p.getAttribute(Attribute.JUMP_STRENGTH);
        AttributeInstance move = p.getAttribute(Attribute.MOVEMENT_SPEED);
        for (String name : LEGACY) {
            NamespacedKey k = new NamespacedKey(plugin, name);
            if (pdc.has(k, PersistentDataType.BYTE)) {
                pdc.remove(k);
                dirty = true;
            }
            if (jump != null) jump.removeModifier(k);
            if (move != null) move.removeModifier(k);
        }
        if (dirty && !mods.containsKey(p.getUniqueId())) reset(p);
    }
}
