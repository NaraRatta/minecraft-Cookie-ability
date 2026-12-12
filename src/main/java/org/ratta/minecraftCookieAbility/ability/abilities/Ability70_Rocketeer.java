package org.ratta.minecraftCookieAbility.ability.abilities;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.CombatStance;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Grapple;
import org.ratta.minecraftCookieAbility.ability.Hitscan;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 70번 - 로켓병 (이름은 임의로 정함)
 *   [앉기 + F] 전투태세 (69번과 같은 공통 틀 : 9번 칸 = 취소, 줌 없음, 피해는 태세 직전 들고 있던 무기 공격력 기준)
 *   1번 쌍열 로켓런처 (석궁 자세) : 탄약 12, 좌클릭 = 로켓 한 발 (1.2초마다), 초당 25m 일직선 (곡사 X)
 *     → 닿거나 50m 가면 그 자리에서 폭발, 반지름 1.5m 공격력 160%. Q = 재장전 4초
 *   2번 샷건 (2026-11-30, 80번 김바상 클래식에서 옮김) : 좌클릭 = 10알 (탄퍼짐 5%, 알당 20%, 10m 넘으면 1m 당 1% 감소, 한 대상에 맞은 알은 합쳐서 한 번에, 넉백 −60%), 5초마다
 *     우클릭 = 그랩 (공용 Grapple — 80번 채찍 우클릭과 같은 기술, cool_ac 25초)
 */
public class Ability70_Rocketeer extends CombatStance {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val AMMO = Patch.ofInt(70, "1 rocket", "ammo", 12, "AMMO");
    private static final Patch.Val FIRE_GAP_MS = Patch.ofInt(70, "1 rocket", "fire_gap_ms", 1200, "FIRE_GAP_MS");
    private static final Patch.Val DAMAGE = Patch.of(70, "1 rocket", "damage", 1.6, "DAMAGE");
    private static final Patch.Val RADIUS = Patch.of(70, "1 rocket", "radius", 1.5, "RADIUS");
    private static final Patch.Val SPEED = Patch.of(70, "1 rocket", "speed", 25.0 / 20.0, "SPEED");
    private static final Patch.Val RANGE = Patch.of(70, "1 rocket", "range", 50, "RANGE");
    // ===== 여기까지 =====

    private final List<Weapon> weapons;
    private final CubeModel rocketModel;
    private final Map<UUID, Long> nextFire = new HashMap<>();
    private final Map<UUID, Long> nextShotgun = new HashMap<>();
    private static final double SG_MUZZLE = 0.95;

    public Ability70_Rocketeer(MinecraftCookieAbility plugin) {
        super(plugin, "rocketeer");
        CubeModel launcher = CubeModel.load(plugin, "models/weapon_twin_launcher.txt");
        rocketModel = CubeModel.load(plugin, "models/weapon_twin_rocket.txt");
        CubeModel rifle = CubeModel.load(plugin, "models/cowboy_rifle.txt");
        Grapple.init(plugin);
        weapons = List.of(new Weapon(0, "로켓런처", net.kyori.adventure.text.format.NamedTextColor.GOLD, Material.CROSSBOW, true, launcher,
                        new Vector3f(0, -4.5f, 0), 1.0f, CubeModel.X_TO_Z, 0.25, 0.3, 0.15, false, 0, 0),
                new Weapon(1, "샷건 · 그랩", NamedTextColor.GRAY, Material.CROSSBOW, true, rifle, new Vector3f(12f, -14f, 0f), 0.24f,
                        CubeModel.X_TO_Z, 0.3, 0.22, 0.3, false, 0, 0));
    }

    @Override
    public int id() {
        return 70;
    }

    @Override
    public String name() {
        return "로켓병";
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return AMMO.i();
    }

    /** 로켓병은 줌 없음 */
    @Override
    protected boolean zoomable(int slot) {
        return false;
    }

    @Override
    protected void fire(Player p, Data d, int slot) {
        if (slot == 1) {
            shotgun(p, d);
            return;
        }
        if (slot != 0) return;
        long now = System.currentTimeMillis();
        if (now < nextFire.getOrDefault(p.getUniqueId(), 0L)) return;
        if (reloading(d)) return;
        if (!useAmmo(p, d)) {
            plugin.getAbilityManager().flashError(p, "탄약이 없습니다 (Q = 재장전)");
            p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.8f, 1.4f);
            return;
        }
        markAction(d);
        nextFire.put(p.getUniqueId(), now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(p, FIRE_GAP_MS.l()));   // 공격속도 (2026-12-01)
        Vector look = p.getEyeLocation().getDirection().normalize();
        Shot s = new Shot();
        s.owner = p;
        s.model = rocketModel;
        s.pos = muzzle(p, weaponAt(0), 0.8);
        s.vel = look.clone().multiply(SPEED.d());
        s.gravity = 0;
        s.maxDist = RANGE.d();
        s.hitRadius = 0.4;
        s.trail = at -> {
            at.getWorld().spawnParticle(Particle.FLAME, at, 2, 0.05, 0.05, 0.05, 0.01);
            at.getWorld().spawnParticle(Particle.SMOKE, at, 2, 0.08, 0.08, 0.08, 0.01);
        };
        UUID owner = p.getUniqueId();
        s.onEnd = at -> explode(owner, at, s.damageMult());
        launch(s);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.5f, 0.7f);
        p.getWorld().spawnParticle(Particle.CLOUD, s.pos, 8, 0.15, 0.15, 0.15, 0.03);
    }

    /** 2번 샷건 : 10알, 5초마다 */
    private void shotgun(Player p, Data d) {
        long now = System.currentTimeMillis();
        if (now < nextShotgun.getOrDefault(p.getUniqueId(), 0L)) return;
        nextShotgun.put(p.getUniqueId(), now + Hitscan.SG_GAP_MS);
        markAction(d);
        Hitscan.shotgun(p, atk(p), muzzle(p, weaponAt(1), SG_MUZZLE), Hitscan.SG_SPREAD);
    }

    /** 2번 칸 우클릭 = 그랩 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!inStance(player)) return super.onRightClick(player, manager);
        if (player.getInventory().getHeldItemSlot() == 1 && manager.isFreshRightClick(player)) {
            Data d = data.get(player.getUniqueId());
            if (d != null) markAction(d);
            Grapple.use(player, manager);
            return true;
        }
        return super.onRightClick(player, manager);
    }

    @Override
    protected Component slotBar(Player p, Data d, int slot) {
        if (slot != 1) return null;
        long now = System.currentTimeMillis();
        long next = nextShotgun.getOrDefault(p.getUniqueId(), 0L);
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        Component sg = now < next ? Component.text("샷건 " + Cool.format((next - now) / 1000.0) + "s", NamedTextColor.GRAY)
                : Component.text("샷건", NamedTextColor.WHITE);
        String g = switch (Grapple.stage(p)) {
            case 1 -> "그랩 : 우클릭 - 당기기";
            case 2 -> "그랩 : 우클릭 - 날기";
            default -> null;
        };
        if (g != null) return sg.append(sep).append(Component.text(g, NamedTextColor.AQUA));
        double cd = plugin.getAbilityManager().get(p, Cool.AC);
        return sg.append(sep).append(cd > 0 ? Component.text("그랩 " + Cool.format(cd) + "s", NamedTextColor.GRAY)
                : Component.text("그랩", NamedTextColor.WHITE));
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Grapple.cancel(p.getUniqueId());
    }

    private void explode(UUID ownerId, Location at, double damageMult) {
        boom(at, RADIUS.d());
        Player o = plugin.getServer().getPlayer(ownerId);
        if (o == null) return;
        double dmg = atk(o) * DAMAGE.d() * damageMult;
        damageArea(o, at, RADIUS.d(), (e, dist) -> dmg);
    }

    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);
        nextFire.remove(uuid);
        nextShotgun.remove(uuid);
        Grapple.cancel(uuid);
    }
}
