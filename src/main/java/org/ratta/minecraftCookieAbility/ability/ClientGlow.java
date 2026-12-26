package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.logging.Level;

/**
 * 한 사람에게만 보이는 발광 (2026-12-26, 107번 관찰부터)
 * API 로는 모두에게 보이는 발광뿐 → 엔티티 공용 상태 (0번 데이터) 에 발광 비트를 켠 패킷을 그 사람에게만 보냄 (서버 쪽 엔티티는 그대로)
 * 대상이 앉기 · 달리기를 하면 서버가 진짜 상태를 다시 보내므로 켜 둘 동안 2틱마다 show 를 부를 것. 끝나면 hide
 * 서버 내부 이름이 바뀌어 실패하면 경고를 한 번 남기고, 대신 나만 보이는 입자를 띄움
 */
public final class ClientGlow {

    private static final byte GLOW = 0x40;
    private static final Particle.DustOptions FALLBACK = new Particle.DustOptions(Color.WHITE, 0.7f);
    private static boolean ready, broken;
    private static Object flags;                             // EntityDataAccessor<Byte>
    private static Method getData, get, create, send;
    private static Constructor<?> packet;
    private static Field connection;

    private ClientGlow() {
    }

    public static void show(Player viewer, Entity e) {
        if (send(viewer, e, true)) return;
        Location at = e.getLocation().add(0, e.getHeight() + 0.3, 0);
        viewer.spawnParticle(Particle.DUST, at, 2, 0.1, 0.05, 0.1, 0, FALLBACK);
    }

    /** 진짜 상태로 되돌림 */
    public static void hide(Player viewer, Entity e) {
        if (viewer.isOnline() && e.isValid()) send(viewer, e, false);
    }

    private static boolean send(Player viewer, Entity e, boolean glow) {
        if (broken) return false;
        try {
            Object target = handle(e), to = handle(viewer);
            if (!ready) prepare(to);
            byte now = (Byte) get.invoke(getData.invoke(target), flags);
            Object value = create.invoke(null, flags, glow ? (byte) (now | GLOW) : now);
            send.invoke(connection.get(to), packet.newInstance(e.getEntityId(), List.of(value)));
            return true;
        } catch (ReflectiveOperationException | RuntimeException ex) {
            broken = true;
            org.bukkit.Bukkit.getLogger().log(Level.WARNING, "[ClientGlow] 나만 보이는 발광을 쓸 수 없음 → 입자로 대신함", ex);
            return false;
        }
    }

    private static Object handle(Entity e) throws ReflectiveOperationException {
        return e.getClass().getMethod("getHandle").invoke(e);
    }

    private static void prepare(Object serverPlayer) throws ReflectiveOperationException {
        ClassLoader cl = serverPlayer.getClass().getClassLoader();
        String syncher = "net.minecraft.network.syncher.";
        Class<?> entityC = Class.forName("net.minecraft.world.entity.Entity", true, cl), dataC = Class.forName(syncher + "SynchedEntityData", true, cl);
        Class<?> accessorC = Class.forName(syncher + "EntityDataAccessor", true, cl), valueC = Class.forName(syncher + "SynchedEntityData$DataValue", true, cl);
        Class<?> packetC = Class.forName("net.minecraft.network.protocol.Packet", true, cl);
        Field f = entityC.getDeclaredField("DATA_SHARED_FLAGS_ID");
        f.setAccessible(true);
        flags = f.get(null);
        getData = entityC.getMethod("getEntityData");
        get = dataC.getMethod("get", accessorC);
        create = valueC.getMethod("create", accessorC, Object.class);
        packet = Class.forName("net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket", true, cl).getConstructor(int.class, List.class);
        connection = serverPlayer.getClass().getField("connection");
        send = connection.getType().getMethod("send", packetC);
        ready = true;
    }
}
