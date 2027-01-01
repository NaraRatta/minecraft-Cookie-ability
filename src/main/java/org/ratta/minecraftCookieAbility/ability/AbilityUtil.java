package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** 여러 능력에서 같이 쓰는 도구 모음 */
public final class AbilityUtil {

    private AbilityUtil() {}

    // =========================================================================
    // 손에 든 아이템
    // =========================================================================

    public static ItemStack mainHand(Player player) {
        return player.getInventory().getItemInMainHand();
    }

    /** 모든 종류의 검 */
    public static boolean isSword(ItemStack item) {
        return item != null && Tag.ITEMS_SWORDS.isTagged(item.getType());
    }

    /** 모든 종류의 도끼 */
    public static boolean isAxe(ItemStack item) {
        return item != null && Tag.ITEMS_AXES.isTagged(item.getType());
    }

    /** 모든 종류의 낫(괭이) */
    public static boolean isHoe(ItemStack item) {
        return item != null && Tag.ITEMS_HOES.isTagged(item.getType());
    }

    /** 막대기 */
    public static boolean isStick(ItemStack item) {
        return item != null && item.getType() == Material.STICK;
    }

    /** 근접 무기: 검·도끼·낫 */
    public static boolean isMeleeWeapon(ItemStack item) {
        return isSword(item) || isAxe(item) || isHoe(item);
    }

    // =========================================================================
    // 키 입력
    // =========================================================================

    /**
     * 능력 설명의 "Ctrl" 키.
     * 💡 이 서버의 키 설정은 Ctrl = 앉기, Shift = 달리기 이므로 "앉아 있는지"로 판정합니다.
     */
    public static boolean isCtrl(Player player) {
        return player.isSneaking();
    }

    // =========================================================================
    // 방향
    // =========================================================================

    /** 바라보는 방향의 수평 성분 (길이 1) */
    public static Vector horizontalForward(Player player) {
        double yaw = Math.toRadians(player.getLocation().getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    /** 바라보는 방향 기준 오른쪽 (수평, 길이 1) */
    public static Vector horizontalRight(Player player) {
        double yaw = Math.toRadians(player.getLocation().getYaw());
        return new Vector(-Math.cos(yaw), 0, -Math.sin(yaw));
    }

    // =========================================================================
    // 넉백 (m 단위 → 속도 변환, 근사치)
    // =========================================================================

    /**
     * 살짝 띄워서 밀 때 수평으로 "대략 distance m" 밀려나도록 하는 속도.
     * 마인크래프트는 매 틱 공기저항·마찰로 속도가 줄어들어서, 경험상 초기 속도 × 약 8 ≈ 이동 거리입니다.
     * 실제 거리는 지형·블록 마찰에 따라 조금 달라질 수 있습니다.
     */
    public static Vector knockback(Vector direction, double distance, double lift) {
        Vector horizontal = direction.clone().setY(0);
        if (horizontal.lengthSquared() < 1e-6 || distance <= 0) return new Vector(0, lift, 0);
        return horizontal.normalize().multiply(distance / 8.0).setY(lift);
    }

    /** 대략 height m 높이까지 뜨게 하는 위쪽 속도 (점프 0.42 ≈ 1.25m 기준으로 환산) */
    public static double upwardSpeedForHeight(double height) {
        if (height <= 0) return 0;
        return 0.42 * Math.sqrt(height / 1.25);
    }

    // =========================================================================
    // 충돌·거리
    // =========================================================================

    /** 능력에 맞는 대상 (모든 능력 공통, 2026-12-04). 안 맞음 : 나 · 죽은 대상 · 관전자 · 크리에이티브 · 갑옷 거치대 · 무적인 엔티티 · 내 소환물과 분신 */
    public static boolean canHit(java.util.UUID owner, org.bukkit.entity.Entity e) {
        if (!(e instanceof LivingEntity le) || le.isDead() || le.isInvulnerable() || e instanceof org.bukkit.entity.ArmorStand) return false;
        if (e.getScoreboardTags().contains(DECOY_TAG)) return false;   // 95 복제의 변신한 몸 (맞으면 주인에게 넘김)
        if (e.getScoreboardTags().contains(GHOST_TAG)) return false;   // 공용 대시 판정 중 · 26 환등사 본체 (히트박스 없음)
        if (e instanceof Player p && (p.getGameMode() == org.bukkit.GameMode.SPECTATOR || p.getGameMode() == org.bukkit.GameMode.CREATIVE)) return false;
        return owner == null || !e.getUniqueId().equals(owner) && !e.getScoreboardTags().contains(OWN_TAG + owner);
    }

    public static boolean canHit(Player owner, org.bukkit.entity.Entity e) {
        return canHit(owner == null ? null : owner.getUniqueId(), e);
    }

    private static final String OWN_TAG = "cookie_own_";
    /** 95 복제의 변신한 몸 (겉모습뿐, 능력에 안 맞음) */
    public static final String DECOY_TAG = "cookie_decoy";
    /** 히트박스 없음 (공용 대시 0.3초 · 26 환등사의 투명한 본체) : 능력에 안 맞음 */
    public static final String GHOST_TAG = "cookie_ghost";

    /** 소환물 · 분신의 주인 표시 → 주인의 능력에는 안 맞음 (spawnClone 은 알아서 붙음) */
    public static void own(org.bukkit.entity.Entity e, Player owner) {
        own(e, owner.getUniqueId());
    }

    /** 주인이 나가 있어도 */
    public static void own(org.bukkit.entity.Entity e, java.util.UUID owner) {
        e.addScoreboardTag(OWN_TAG + owner);
    }

    /** 몸 충돌 상자를 offset 만큼 옮겼을 때 단단한 블록에 끼지 않는지 (풀·꽃·물 같은 통과 블록은 통과 가능) */
    public static boolean canFit(World world, BoundingBox body, Vector offset) {
        BoundingBox moved = body.clone().shift(offset).expand(-0.01);
        return !world.hasCollisionsIn(moved);
    }

    /** 공중에 떠 있는 대상 (발밑 0.6블록 안에 바닥이 없고, 물 · 탈것 · 사다리가 아님) */
    public static boolean isAirborne(LivingEntity e) {
        if (e.isOnGround() || e.isInWater() || e.isInLava() || e.isInsideVehicle() || e.isClimbing()) return false;
        return !e.getWorld().hasCollisionsIn(e.getBoundingBox().shift(0, -0.6, 0).expand(-0.02));
    }

    /** 점과 엔티티 몸통 사이의 가장 가까운 거리 (큰 몹도 공평하게 판정) */
    public static double distanceToBody(Vector point, LivingEntity entity) {
        BoundingBox box = entity.getBoundingBox();
        double dx = Math.max(box.getMinX() - point.getX(), Math.max(0, point.getX() - box.getMaxX()));
        double dy = Math.max(box.getMinY() - point.getY(), Math.max(0, point.getY() - box.getMaxY()));
        double dz = Math.max(box.getMinZ() - point.getZ(), Math.max(0, point.getZ() - box.getMaxZ()));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    /** 베는 면에서 위로 떨어진 거리. 면은 눈을 지나고, rise (시선의 위쪽 기울기) 만큼 기울어짐. 아래를 볼 때 · 둘레 전체를 칠 때 = 수평 */
    public static double above(Player p, Vector eye, double rise, LivingEntity e) {
        double flat = Math.sqrt(1 - Math.min(1, rise * rise));
        Vector n = horizontalForward(p).normalize().multiply(-rise).setY(flat);
        BoundingBox b = e.getBoundingBox();
        double half = Math.abs(n.getX()) * b.getWidthX() / 2 + n.getY() * b.getHeight() / 2 + Math.abs(n.getZ()) * b.getWidthZ() / 2;
        return b.getCenter().subtract(eye).dot(n) - half;
    }

    /** 선분 a→b 와 엔티티 몸통 사이의 가장 가까운 거리 */
    public static double distanceToSegment(Vector a, Vector b, LivingEntity entity) {
        Vector center = entity.getBoundingBox().getCenter();
        Vector ab = b.clone().subtract(a);
        double lenSq = ab.lengthSquared();
        double t = lenSq < 1e-9 ? 0 : Math.max(0, Math.min(1, center.clone().subtract(a).dot(ab) / lenSq));
        Vector closest = a.clone().add(ab.multiply(t));
        return distanceToBody(closest, entity);
    }

    // =========================================================================
    // 키 조합 (10번부터 공통 규칙)
    // =========================================================================

    /** 유틸 기술: 앉기 + F */
    public static boolean isUtilCombo(Player player) {
        return player.isSneaking();
    }

    /** 공격 기술: 우클릭 + F (우클릭을 누른 채 F, 또는 우클릭 직후 0.3초 안에 F) */
    public static boolean isAttackCombo(AbilityManager manager, Player player) {
        return manager.rightClickedWithin(player, 300);
    }

    // =========================================================================
    // 지점 찾기
    // =========================================================================

    /**
     * 조준점 방향으로 레이캐스트해서 "바닥"만 찾습니다. 벽·천장에 부딪히면 무시하고 계속 나아가고,
     * 위에서 아래로 블록 윗면에 닿은 지점 중 내가 설 수 있는 첫 지점을 돌려줍니다. 없으면 null.
     */
    public static org.bukkit.Location findFloor(Player player, double range) {
        org.bukkit.Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        World world = eye.getWorld();
        BoundingBox body = player.getBoundingBox();
        Vector feet = player.getLocation().toVector();

        Vector prev = eye.toVector();
        for (double d = 0.05; d <= range; d += 0.05) {
            Vector p = eye.toVector().add(dir.clone().multiply(d));
            org.bukkit.block.Block block = world.getBlockAt(p.getBlockX(), p.getBlockY(), p.getBlockZ());
            if (!block.isPassable()) {
                double top = block.getBoundingBox().getMaxY();
                boolean enteredFromTop = dir.getY() < 0 && prev.getY() >= top - 1e-3 && p.getY() <= top;
                if (enteredFromTop) {
                    Vector target = new Vector(p.getX(), top, p.getZ());
                    if (canFit(world, body, target.clone().subtract(feet))) {
                        org.bukkit.Location loc = target.toLocation(world);
                        loc.setYaw(eye.getYaw());
                        loc.setPitch(eye.getPitch());
                        return loc;
                    }
                }
            }
            prev = p;
        }
        return null;
    }

    /** 아래로 내려가며 처음 만나는 바닥 윗면 (최대 maxDepth m). 없으면 null */
    public static org.bukkit.Location groundBelow(org.bukkit.Location from, double maxDepth) {
        var hit = from.getWorld().rayTraceBlocks(from.clone().add(0, 0.1, 0), new Vector(0, -1, 0), maxDepth,
                org.bukkit.FluidCollisionMode.NEVER, true);
        if (hit == null) return null;
        org.bukkit.Location loc = from.clone();
        loc.setY(hit.getHitPosition().getY());
        return loc;
    }

    // =========================================================================
    // 이펙트
    // =========================================================================

    /** 바닥에 원 모양 파티클 */
    public static void ring(org.bukkit.Location center, double radius, org.bukkit.Particle.DustOptions dust, int points) {
        World world = center.getWorld();
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            world.spawnParticle(org.bukkit.Particle.DUST, center.getX() + Math.cos(a) * radius, center.getY() + 0.1,
                    center.getZ() + Math.sin(a) * radius, 1, 0, 0, 0, 0, dust);
        }
    }

    /** 블록 하나를 네모난 테두리 파티클로 감싸기 */
    public static void outlineBlock(org.bukkit.block.Block block, org.bukkit.Particle.DustOptions dust) {
        World world = block.getWorld();
        double x = block.getX(), y = block.getY(), z = block.getZ();
        for (double t = 0; t <= 1.0001; t += 0.25) {
            double[][] edges = {
                    {x + t, y, z}, {x + t, y + 1, z}, {x + t, y, z + 1}, {x + t, y + 1, z + 1},
                    {x, y + t, z}, {x + 1, y + t, z}, {x, y + t, z + 1}, {x + 1, y + t, z + 1},
                    {x, y, z + t}, {x + 1, y, z + t}, {x, y + 1, z + t}, {x + 1, y + 1, z + t}};
            for (double[] e : edges) world.spawnParticle(org.bukkit.Particle.DUST, e[0], e[1], e[2], 1, 0, 0, 0, 0, dust);
        }
    }

    // =========================================================================
    // 분신 (마네킹)
    // =========================================================================

    /** 내 모습·장비를 그대로 한 분신(마네킹)을 내 자리에 만듦. 서버가 꺼지면 남지 않음 */
    public static org.bukkit.entity.Mannequin spawnClone(Player player) {
        return spawnClone(player, player.getLocation());
    }

    /** loc 자리에 (이동 잔상처럼 내 자리가 아닌 곳) */
    public static org.bukkit.entity.Mannequin spawnClone(Player player, org.bukkit.Location loc) {
        return player.getWorld().spawn(loc, org.bukkit.entity.Mannequin.class, m -> {
            m.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile(player.getPlayerProfile()));
            own(m, player);
            m.setDescription(null);      // 이름 아래 "NPC" 표시 없앰
            m.setImmovable(true);
            m.setInvulnerable(true);
            m.setPersistent(false);
            m.setRotation(loc.getYaw(), loc.getPitch());
            var from = player.getEquipment();
            var to = m.getEquipment();
            if (to != null) {
                to.setHelmet(cloneOrNull(from.getHelmet()));
                to.setChestplate(cloneOrNull(from.getChestplate()));
                to.setLeggings(cloneOrNull(from.getLeggings()));
                to.setBoots(cloneOrNull(from.getBoots()));
                to.setItemInMainHand(cloneOrNull(from.getItemInMainHand()));
                to.setItemInOffHand(cloneOrNull(from.getItemInOffHand()));
            }
        });
    }

    private static ItemStack cloneOrNull(ItemStack item) {
        return item == null ? null : item.clone();
    }

    // =========================================================================
    // 능력 피해
    // =========================================================================

    /**
     * 피해 종류 (2026-12-04)
     * PROJECTILE = 날아가는 것 : 발사체로부터 보호가 먹고 엔더맨이 피함 / HITSCAN = 즉시 명중 : 발사체로부터 보호만 (엔더맨은 맞음)
     * EXTRA · PROJECTILE_EXTRA = 지속 피해 · 딸린 피해 · 소환물 공격 : 무기 내구도를 쓰지 않음
     */
    public enum Kind { ATTACK, PROJECTILE, HITSCAN, EXTRA, PROJECTILE_EXTRA }

    private static org.bukkit.damage.DamageType damageType(LivingEntity target, Kind kind) {
        return switch (kind) {
            case PROJECTILE, PROJECTILE_EXTRA -> org.bukkit.damage.DamageType.ARROW;
            case HITSCAN -> target instanceof org.bukkit.entity.Enderman ? org.bukkit.damage.DamageType.PLAYER_ATTACK : org.bukkit.damage.DamageType.ARROW;
            default -> org.bukkit.damage.DamageType.PLAYER_ATTACK;
        };
    }

    // ===== 무기 내구도 (2026-12-04) =====
    // 능력으로 때릴 때마다 그 공격에 쓴 무기의 내구도 1 (내구성 인챈트 적용). 같은 틱에 여럿을 때려도 1, 연사는 0.25초에 한 번까지
    // 2026-12-19 (사용자) : 투척 · 원거리 (Kind.PROJECTILE · HITSCAN · 던진 무기) 는 맞을 때가 아니라 "쓸 때" 1 (useWear) — 빗나가도 닳음.
    //   맞아도 더 안 닳음. 근접은 그대로 맞을 때. 새 원거리 기술은 쏘는 순간에 useWear 를 부를 것
    private static final int WEAR_GAP_TICKS = 5;
    private static final java.util.Map<java.util.UUID, Integer> wornAt = new java.util.HashMap<>();
    /** 핫바를 능력 아이템으로 바꿔 둔 플레이어 (HotbarStash) : 손에 든 것은 진짜 무기가 아님 */
    static final java.util.Set<java.util.UUID> stashed = new java.util.HashSet<>();

    /** 핫바 · 손의 물건을 능력이 보관 중인지 (캐릭터 전환이 확인) */
    public static boolean isStashed(Player p) {
        return stashed.contains(p.getUniqueId());
    }

    /** 핫바 · 손의 아이템을 능력 아이템으로 바꿔 둔 동안 (HotbarStash 를 안 쓰는 능력, 94 등) */
    public static void setStashed(java.util.UUID id, boolean on) {
        if (on) stashed.add(id);
        else stashed.remove(id);
    }

    /** weapon = 이 공격에 쓴 무기 (복사본이어도 됨, null = 무장 직전 무기 · 주 손) */
    public static void wear(Player p, ItemStack weapon) {
        if (p.getGameMode() == org.bukkit.GameMode.CREATIVE) return;
        int now = org.bukkit.Bukkit.getCurrentTick();
        Integer last = wornAt.get(p.getUniqueId());
        if (last != null && now - last < WEAR_GAP_TICKS) return;
        ItemStack stance = stanceWeapons.get(p.getUniqueId());
        boolean stash = stashed.contains(p.getUniqueId());
        org.bukkit.inventory.PlayerInventory inv = p.getInventory();
        if (weapon == null) weapon = stance != null ? stance : stash ? null : inv.getItemInMainHand();
        if (!wears(weapon)) return;
        if (stash && stance != null && sameWeapon(stance, weapon)) {          // 보관 중인 무기 (핫바를 되돌릴 때 같이 돌아감)
            ItemStack after = wearOne(stance, p);
            if (after.getType().isAir() || after.getAmount() <= 0) {
                stance.setAmount(0);
                stanceWeapons.remove(p.getUniqueId());
            } else if (after != stance) stance.setItemMeta(after.getItemMeta());
            wornAt.put(p.getUniqueId(), now);
            return;
        }
        int slot = !stash && sameWeapon(inv.getItemInMainHand(), weapon) ? inv.getHeldItemSlot() : -1;
        for (int i = stash ? 9 : 0; slot < 0 && i <= 40; i++) if (sameWeapon(inv.getItem(i), weapon)) slot = i;
        if (slot < 0) return;                                                  // 던져서 손을 떠난 무기 등
        ItemStack it = inv.getItem(slot);
        ItemStack after = wearOne(it, p);
        inv.setItem(slot, after.getType().isAir() || after.getAmount() <= 0 ? null : after);
        wornAt.put(p.getUniqueId(), now);
    }

    /** 투척 · 원거리 기술을 쓴 순간 (빗나가도) : 무기 내구도 1. weapon = 쓴 무기 (null = 무장 직전 무기 · 주 손) */
    public static void useWear(Player p, ItemStack weapon) {
        wear(p, weapon);
    }

    private static boolean noWear;

    /** 이 안에서 준 피해는 내구도를 안 깎음 (원거리 기술의 폭발처럼 Kind 가 ATTACK 이지만 이미 쓸 때 닳은 것) */
    public static void withoutWear(Runnable hit) {
        boolean before = noWear;
        noWear = true;
        try {
            hit.run();
        } finally {
            noWear = before;
        }
    }

    /** 맞을 때 닳는 피해인지 (근접 · 그 밖) — 투척 · 원거리 · 지속 피해는 X */
    private static boolean wearsOnHit(Kind kind) {
        return !noWear && kind != Kind.EXTRA && kind != Kind.PROJECTILE_EXTRA && kind != Kind.PROJECTILE && kind != Kind.HITSCAN;
    }

    private static boolean wears(ItemStack it) {
        return it != null && !it.getType().isAir() && it.hasData(io.papermc.paper.datacomponent.DataComponentTypes.MAX_DAMAGE)
                && (it.hasData(io.papermc.paper.datacomponent.DataComponentTypes.WEAPON)
                || it.getType() == Material.BOW || it.getType() == Material.CROSSBOW);
    }

    /** 내구도 · 스택 숫자만 다른 같은 무기인지 */
    private static boolean sameWeapon(ItemStack a, ItemStack b) {
        return a != null && a.getType() == b.getType() && a.getEnchantments().equals(b.getEnchantments())
                && java.util.Objects.equals(a.getData(io.papermc.paper.datacomponent.DataComponentTypes.ITEM_MODEL),
                b.getData(io.papermc.paper.datacomponent.DataComponentTypes.ITEM_MODEL));
    }

    private static boolean dealingAbilityDamage = false;

    /** 능력 피해를 줄 때 사용 — 이 피해가 "좌클릭 공격"으로 잘못 처리되지 않도록 표시해 둡니다. */
    public static void abilityDamage(LivingEntity target, double amount, Player source) {
        abilityDamage(target, amount, source, Kind.ATTACK);
    }

    public static void abilityDamage(LivingEntity target, double amount, Player source, Kind kind) {
        hit(target, amount, source, kind);
        if (source != null && source != target && wearsOnHit(kind)) wear(source, null);
    }

    private static void hit(LivingEntity target, double amount, Player source, Kind kind) {
        amount *= WaterShot.scopeMult();                    // 물을 지난 투사체 피해 비율 (엔티티 투사체가 맞은 동안)
        if (source != null && source != target && (kind == Kind.PROJECTILE || kind == Kind.HITSCAN) && !noRangedCount)
            rangedHits.merge(source.getUniqueId(), 1, Integer::sum);   // 무한 인챈트 : 탄창으로 맞힌 횟수
        Vector from = origin;
        boolean behindTrick = false;
        // ----- 방패 (2026-12-09) -----
        //   from (투사체 · 폭발이 실제로 있는 곳) 이 있으면 그쪽을 바라봐야 막힘 (위에서 떨어지면 위를 봐야) → 직접 처리
        //   없으면 바닐라처럼 시전자 쪽 (수평) — 피해는 바닐라가 막고, 여기선 CC 막기 · 도끼 방패 쿨타임만
        //   막히면 그 틱의 CC 는 무효 (Cc 규칙)
        //   방패 5초 사용 불가 = 도끼로 직접 친 것만 : 던진 도끼 (throwDamage — 9 손도끼 · 93 문도 등) 또는 도끼를 든 근접 (Kind.ATTACK, from 없음)
        //   저격 · 투사체 · 광역 (from 있음) 은 도끼를 들고 있어도 X (2026-12-09 사용자)
        if (source != null && source != target && kind != Kind.EXTRA && kind != Kind.PROJECTILE_EXTRA
                && target instanceof org.bukkit.entity.HumanEntity h && h.isBlocking()) {
            boolean blocked = from != null ? facesShield(h, from, true) : facesShield(h, source.getLocation().toVector(), false);
            if (blocked) {
                shieldBlockedTick.put(h.getUniqueId(), org.bukkit.Bukkit.getCurrentTick());
                if ((thrownWeapon || (kind == Kind.ATTACK && from == null)) && isAxe(currentWeapon(source))) disableShield(h);
                if (from != null) {
                    shieldBlockFx(h, amount);
                    return;
                }
            } else if (from != null) {
                behindTrick = true;                          // 바닐라 (수평 · 시전자 기준) 가 잘못 막지 않게
            }
        }
        ItemStack enchWeapon = source == null ? null : currentWeapon(source);
        amount *= enchantMult(enchWeapon, target);
        int breach = enchWeapon == null ? 0 : enchWeapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.BREACH);
        boolean outer = dealingAbilityDamage;                // 피해 안에서 또 피해를 줘도 바깥 표시가 풀리지 않게
        dealingAbilityDamage = true;
        dealingSource = source;
        if (breach > 0) ignoreArmor(target, Math.min(1, BREACH_PER_LEVEL * breach));
        try {
            if (source == null) {
                target.damage(amount);
            } else {
                // 피해 원인을 '플레이어 공격' (때린 사람 = 직접 원인 = 시전자) 으로 확실히 → 무기 효과 · 피해 표시 등이 시전자의 공격으로 봄 (2026-11-25)
                var b = org.bukkit.damage.DamageSource.builder(damageType(target, kind))
                        .withCausingEntity(source).withDirectEntity(source);
                if (behindTrick) {
                    org.bukkit.Location back = target.getLocation().clone();
                    double yaw = Math.toRadians(back.getYaw());
                    back.subtract(new Vector(-Math.sin(yaw), 0, Math.cos(yaw)).multiply(2));   // 등 뒤 2칸
                    b.withDamageLocation(back);
                }
                target.damage(amount, b.build());
            }
        } finally {
            dealingAbilityDamage = outer;
            dealingSource = null;
            if (breach > 0) ignoreArmor(target, 0);
        }
    }

    // ===== 인챈트 규칙 (2026-12-19, 사용자) — 기술을 쓸 때 든 무기 (늦게 맞는 기술 = 쓸 때 무기, 무장 = 무장 직전 무기) 기준 =====
    //   날카로움 = 모두에게, 강타 = 언데드, 살충 = 절지동물에게 단계마다 ×1.1 (모든 능력 피해, 지속 피해 포함)
    //   격파 = 방어력 · 방어 강도 단계마다 10% 무시 (최대 40% 를 넘으면 100% 까지만)
    //   내구성 = 능력으로 닳는 내구도만 25 · 33 · 50% 확률로 안 닳음 (평타 · 채굴 등 바닐라는 그대로)
    public static final double ENCH_STEP = 1.1;
    private static final double BREACH_PER_LEVEL = 0.10;
    private static final org.bukkit.NamespacedKey BREACH_KEY = new org.bukkit.NamespacedKey("cookie_ability", "breach_ignore");

    /** 날카로움 · 강타 · 살충 배율 */
    public static double enchantMult(ItemStack weapon, LivingEntity target) {
        if (weapon == null || weapon.getType().isAir()) return 1;
        int lv = weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SHARPNESS);
        if (target != null && org.bukkit.Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(target.getType()))
            lv += weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SMITE);
        if (target != null && org.bukkit.Tag.ENTITY_TYPES_SENSITIVE_TO_BANE_OF_ARTHROPODS.isTagged(target.getType()))
            lv += weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.BANE_OF_ARTHROPODS);
        return lv <= 0 ? 1 : Math.pow(ENCH_STEP, lv);
    }

    // ===== 인챈트 2단계 (2026-12-19, 사용자) — 다중 발사 · 관통 · 빠른 장전 · 무한. 무기 = currentWeapon (쓸 때 든 무기) =====
    //   다중 발사 = 투척 · 산탄 +2발 (100%) / 능력마다 따로 정한 효과 (HANDOFF 6번)
    //   관통 = 원거리만, 첫 대상 뒤로 단계만큼 더 뚫고 50%. 원래 관통하는 기술은 뚫을 때마다 +10%
    //   빠른 장전 = 재장전 · 자동 충전 시간 단계마다 10% 단축 (최대 30%), 기술 쿨타임 X
    //   무한 = 탄창을 다 쓰면 그 탄창으로 맞힌 횟수만큼 돌려줌, 직접 재장전 전까지 다시 X
    public static final double MULTI_SPREAD_DEG = 10;
    public static final double PIERCE_AFTER = 0.5;
    public static final double PIERCE_STACK = 0.10;

    public static int ench(Player p, org.bukkit.enchantments.Enchantment e) {
        if (p == null) return 0;
        ItemStack w = currentWeapon(p);
        return w == null || w.getType().isAir() ? 0 : w.getEnchantmentLevel(e);
    }
    public static boolean multishot(Player p) { return ench(p, org.bukkit.enchantments.Enchantment.MULTISHOT) > 0; }
    /** 관통 단계 = 첫 대상 뒤로 더 뚫는 수 */
    public static int piercing(Player p) { return ench(p, org.bukkit.enchantments.Enchantment.PIERCING); }
    public static boolean infinity(Player p) { return ench(p, org.bukkit.enchantments.Enchantment.INFINITY) > 0; }
    /** 무한 I · II · III = 맞힌 만큼의 25 · 50 · 75% 를 돌려줌 (2026-12-23 사용자, III 이 최대) */
    public static double infinityRatio(Player p) { return 0.25 * Math.min(3, ench(p, org.bukkit.enchantments.Enchantment.INFINITY)); }
    /** 맞힌 수 hits 중 돌려줄 수 (단계 비율, 내림 — 임의) */
    public static int infinityShare(Player p, int hits) { return hits <= 0 ? 0 : (int) Math.floor(hits * infinityRatio(p) + 1e-9); }
    /** 빠른 장전 배율 (1 · 0.9 · 0.8 · 0.7) — 재장전 · 충전 시간에 곱함 */
    public static double quickCharge(Player p) { return 1 - 0.1 * Math.min(3, ench(p, org.bukkit.enchantments.Enchantment.QUICK_CHARGE)); }
    public static long quick(Player p, long time) { return Math.round(time * quickCharge(p)); }
    public static int quick(Player p, int ticks) { return (int) Math.round(ticks * quickCharge(p)); }
    /** 원래 관통하는 기술 : n 번째로 뚫은 대상 (0 = 첫 대상) 피해 배율 */
    public static double pierceStack(Player p, int n) { return n <= 0 || piercing(p) <= 0 ? 1 : 1 + PIERCE_STACK * n; }
    /** 관통 (원거리) : 투사체 하나마다 new Pierce(주인). 맞힐 때 fresh → 피해 × mult() → after() 가 true 면 계속 날아감 */
    public static final class Pierce {
        private int left;
        private double mult = 1;
        private final java.util.Set<java.util.UUID> hit = new java.util.HashSet<>();
        public Pierce(Player p) { left = piercing(p); }
        public boolean fresh(org.bukkit.entity.Entity e) { return !hit.contains(e.getUniqueId()); }
        public double mult() { return mult; }
        /** 아직 더 뚫을 수 있음 */
        public boolean canPass() { return left > 0; }
        public boolean after(org.bukkit.entity.Entity e) {
            hit.add(e.getUniqueId());
            if (left <= 0) return false;
            left--;
            mult = PIERCE_AFTER;
            return true;
        }
    }

    /** 원거리 (투사체 · 즉시 명중) 로 맞힌 누적 횟수 — 무한 : 탄창 시작 때 값을 기억해 두고 빼서 씀 */
    private static final java.util.Map<java.util.UUID, Integer> rangedHits = new java.util.HashMap<>();
    public static int rangedHits(Player p) { return rangedHits.getOrDefault(p.getUniqueId(), 0); }

    /** 피해를 합쳐서 한 번에 주는 능력 (산탄 등) : 맞은 알마다 직접 1씩 세고, 합계 피해는 noRangedCount 로 감쌈 (2026-12-23) */
    public static void addRangedHits(Player p, int n) { if (n > 0) rangedHits.merge(p.getUniqueId(), n, Integer::sum); }
    private static boolean noRangedCount;
    public static void noRangedCount(Runnable r) {
        boolean was = noRangedCount;
        noRangedCount = true;
        try { r.run(); } finally { noRangedCount = was; }
    }

    /** 무한 한 탄창 기록 : 탄창을 채울 때 start(), 다 쓰고 쏘려 할 때 refund() = 돌려줄 수 (0 = 없음), 직접 재장전 = rearm() */
    public static final class Infinity {
        private int startHits;
        private boolean armed = true;
        public void start(Player p) { startHits = rangedHits(p); }
        public void rearm(Player p) { armed = true; start(p); }
        public int refund(Player p, int max) {
            if (!armed || !infinity(p)) return 0;
            int n = Math.min(max, infinityShare(p, rangedHits(p) - startHits));   // 단계 비율 (25 · 50 · 75%)
            armed = false;
            if (n > 0) p.getWorld().playSound(p.getLocation(), org.bukkit.Sound.ITEM_CROSSBOW_LOADING_END, 1f, 1.8f);
            return Math.max(0, n);
        }
    }

    public interface PierceHit { void hit(LivingEntity e, double dist, double mult); }

    /**
     * 즉시 명중 관통 : first (처음 맞은 대상) 뒤로 관통 단계만큼 더 맞힘 (블록에 막힘). 피해는 hit(대상, 거리, 배율 0.5) 로 능력이 줌
     */
    public static void hitscanPierce(Player p, org.bukkit.Location eye, Vector dir, double range, double raySize, LivingEntity first, PierceHit hit) {
        Pierce pc = new Pierce(p);
        if (first == null || !pc.after(first)) return;
        while (true) {
            org.bukkit.util.RayTraceResult rt = eye.getWorld().rayTrace(eye, dir, range, org.bukkit.FluidCollisionMode.NEVER, true, raySize,
                    e -> canHit(p, e) && pc.fresh(e));
            if (rt == null || !(rt.getHitEntity() instanceof LivingEntity le)) return;
            hit.hit(le, eye.toVector().distance(rt.getHitPosition()), pc.mult());
            if (!pc.after(le)) return;
        }
    }

    /** 다중 발사 양옆 방향 (−10° · +10°) */
    public static Vector[] multiDirs(Vector dir) {
        return new Vector[]{dir.clone().rotateAroundY(Math.toRadians(-MULTI_SPREAD_DEG)), dir.clone().rotateAroundY(Math.toRadians(MULTI_SPREAD_DEG))};
    }

    /** 대상 방어력 · 방어 강도를 ratio 만큼 잠깐 줄임 (0 = 되돌림). 저장 안 되는 수정자 */
    private static void ignoreArmor(LivingEntity target, double ratio) {
        for (org.bukkit.attribute.Attribute at : new org.bukkit.attribute.Attribute[]{org.bukkit.attribute.Attribute.ARMOR, org.bukkit.attribute.Attribute.ARMOR_TOUGHNESS}) {
            org.bukkit.attribute.AttributeInstance a = target.getAttribute(at);
            if (a == null) continue;
            a.removeModifier(BREACH_KEY);
            if (ratio > 0) a.addTransientModifier(new org.bukkit.attribute.AttributeModifier(BREACH_KEY, -ratio,
                    org.bukkit.attribute.AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    /** 내구성 : 능력으로 닳을 때 안 닳을 확률 (1 · 2 · 3단계 = 25 · 33 · 50%, 그 위도 50%) */
    private static double unbreakingSave(ItemStack it) {
        int lv = it.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.UNBREAKING);
        return lv <= 0 ? 0 : lv == 1 ? 0.25 : lv == 2 ? 1 / 3.0 : 0.5;
    }

    /** 능력 내구도 1 (바닐라 내구성 대신 위 확률). 결과 아이템 (부서지면 공기) */
    private static ItemStack wearOne(ItemStack it, Player p) {
        if (it.hasData(io.papermc.paper.datacomponent.DataComponentTypes.UNBREAKABLE)) return it;
        if (Math.random() < unbreakingSave(it)) return it;
        org.bukkit.event.player.PlayerItemDamageEvent ev = new org.bukkit.event.player.PlayerItemDamageEvent(p, it, 1, 1);
        if (!ev.callEvent() || ev.getDamage() <= 0) return it;
        Integer max = it.getData(io.papermc.paper.datacomponent.DataComponentTypes.MAX_DAMAGE);
        Integer cur = it.getData(io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE);
        int next = (cur == null ? 0 : cur) + ev.getDamage();
        if (max != null && next >= max) {
            p.getWorld().playSound(p.getLocation(), org.bukkit.Sound.ENTITY_ITEM_BREAK, 1f, 1f);
            new org.bukkit.event.player.PlayerItemBreakEvent(p, it).callEvent();
            return new ItemStack(Material.AIR);
        }
        it.setData(io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE, next);
        return it;
    }

    // ===== 방패 방향 (2026-12-09) =====
    private static Vector origin;                           // abilityDamage(..., from) 동안의 투사체 위치
    private static boolean thrownWeapon;                    // throwDamage 동안 : 던진 무기 자체가 맞음

    /** 들고 있던 무기를 던져서 그 무기가 맞음 (도끼면 방패 5초 사용 불가) — weapon = 던진 무기, from = 그 무기 위치 */
    public static void throwDamage(LivingEntity target, double amount, Player source, ItemStack weapon, Vector from) {
        boolean before = thrownWeapon;
        thrownWeapon = true;
        try {
            abilityDamage(target, amount, source, weapon, Kind.PROJECTILE, from);
        } finally {
            thrownWeapon = before;
        }
    }
    private static Player dealingSource;
    private static final java.util.Map<java.util.UUID, Integer> shieldBlockedTick = new java.util.HashMap<>();
    private static final int AXE_SHIELD_DISABLE_TICKS = 100;   // 도끼 = 방패 5초 (바닐라와 같음)

    /** 이번 틱에 능력 공격을 방패로 막았는지 (Cc 규칙 : 막았으면 CC 무효) */
    public static boolean shieldBlockedNow(org.bukkit.entity.Entity e) {
        Integer t = shieldBlockedTick.get(e.getUniqueId());
        return t != null && t == org.bukkit.Bukkit.getCurrentTick();
    }

    /** 방패가 from 쪽을 향하는지. full = 위아래까지 (투사체 위치 기준), 아니면 바닐라처럼 수평만 */
    static boolean facesShield(org.bukkit.entity.HumanEntity h, Vector from, boolean full) {
        Vector look = h.getEyeLocation().getDirection();
        Vector center = h.getLocation().toVector().add(new Vector(0, h.getHeight() * 0.5, 0));
        Vector to = from.clone().subtract(center);
        if (!full) {
            look.setY(0);
            to.setY(0);
        }
        if (look.lengthSquared() < 1e-6 || to.lengthSquared() < 1e-6) return false;
        return look.normalize().dot(to.normalize()) > 0;
    }

    private static void shieldBlockFx(org.bukkit.entity.HumanEntity h, double amount) {
        h.getWorld().playSound(h.getLocation(), org.bukkit.Sound.ITEM_SHIELD_BLOCK, 1f, 1f);
        if (amount < 3 || (h instanceof Player hp && hp.getGameMode() == org.bukkit.GameMode.CREATIVE)) return;
        org.bukkit.inventory.EquipmentSlot hand = h.getActiveItemHand();
        ItemStack it = h.getEquipment().getItem(hand);
        if (it.getType().isAir()) return;
        ItemStack after = it.damage(1 + (int) Math.floor(amount), h);   // 바닐라 : 3 이상이면 1 + 피해
        h.getEquipment().setItem(hand, after.getType().isAir() || after.getAmount() <= 0 ? null : after);
    }

    private static void disableShield(org.bukkit.entity.HumanEntity h) {
        ItemStack it = h.getActiveItem();
        if (it.getType().isAir()) return;
        h.setCooldown(it, AXE_SHIELD_DISABLE_TICKS);
        h.clearActiveItem();
        h.getWorld().playSound(h.getLocation(), org.bukkit.Sound.ITEM_SHIELD_BREAK, 1f, 0.8f + (float) Math.random() * 0.4f);
    }

    /** 이 공격에 쓰는 무기 : 늦게 맞는 기술의 무기 → 무장 직전 무기 → 주 손 */
    static ItemStack currentWeapon(Player p) {
        ItemStack stance = stanceWeapons.get(p.getUniqueId());
        if (stance != null) return stance;
        return stashed.contains(p.getUniqueId()) ? null : p.getInventory().getItemInMainHand();
    }

    /** 능력 피해를 주는 중이면 그 무기 (나무 도끼 추가 피해 등), 아니면 null */
    public static ItemStack dealingWeapon() {
        return dealingSource == null ? null : currentWeapon(dealingSource);
    }

    /** from = 투사체 · 폭발이 실제로 있는 곳 (방패는 그쪽을 바라봐야 막음) */
    public static void abilityDamage(LivingEntity target, double amount, Player source, Kind kind, Vector from) {
        Vector before = origin;
        origin = from;
        try {
            abilityDamage(target, amount, source, kind);
        } finally {
            origin = before;
        }
    }

    public static void abilityDamage(LivingEntity target, double amount, Player source, ItemStack weapon, Kind kind, Vector from) {
        Vector before = origin;
        origin = from;
        try {
            abilityDamage(target, amount, source, weapon, kind);
        } finally {
            origin = before;
        }
    }

    public static void bowDamage(LivingEntity target, double amount, Player source, ItemStack weapon, Kind kind, Vector from) {
        Vector before = origin;
        origin = from;
        try {
            bowDamage(target, amount, source, weapon, kind);
        } finally {
            origin = before;
        }
    }

    /** 방어 불가 (갑옷 · 방패 무시, 갑옷 내구도 X, 넉백 X) 이지만 시전자가 때린 피해 (2026-12-03, 88번 위더 피해) */
    public static void pierceDamage(LivingEntity target, double amount, Player source) {
        var b = org.bukkit.damage.DamageSource.builder(org.bukkit.damage.DamageType.WITHER);
        if (source != null && source != target) b.withCausingEntity(source).withDirectEntity(source);
        asAbilityDamage(() -> target.damage(amount, b.build()));
    }

    /** 직접 때린 것이 아닌 피해 (무기 효과의 추가 피해 등) : 이 표시가 없으면 AbilityListener 가 좌클릭으로 보고 평타를 내보냄 */
    public static void asAbilityDamage(Runnable damage) {
        boolean outer = dealingAbilityDamage;
        dealingAbilityDamage = true;
        try {
            damage.run();
        } finally {
            dealingAbilityDamage = outer;
        }
    }

    // ===== 넉백 배율 (2026-12-04) =====
    private static double knockMult = 1;

    /** hit 안에서 주는 피해의 넉백을 mult 배로 (0 = 없음). 실제 적용은 AbilityListener.onKnockback */
    public static void withKnockback(double mult, Runnable hit) {
        double before = knockMult;
        knockMult = mult;
        try {
            hit.run();
        } finally {
            knockMult = before;
        }
    }

    static double knockMult() {
        return knockMult;
    }

    public static boolean isDealingAbilityDamage() {
        return dealingAbilityDamage;
    }

    // ===== 무장 중 무기 (2026-11-25) =====
    // 무장형 능력 (CombatStance) 은 핫바를 능력 아이템으로 바꿔서 주 손에 진짜 무기가 없음.
    // → 무장 직전 무기를 여기 적어 두고, 무기 효과 (auric/AuricGear) 가 주 손 대신 이걸 봄
    private static final java.util.Map<java.util.UUID, ItemStack> stanceWeapons = new java.util.HashMap<>();

    public static void setStanceWeapon(java.util.UUID id, ItemStack weapon) {
        if (weapon == null || weapon.getType().isAir()) stanceWeapons.remove(id);
        else stanceWeapons.put(id, weapon);
    }

    /** 늦게 맞는 기술 (투사체 · 선딜) : 쓸 때 들고 있던 무기 weapon 으로 때린 것으로 침 → 맞기 전에 무기를 바꿔도 그 무기의 시리즈 효과 */
    public static void abilityDamage(LivingEntity target, double amount, Player source, ItemStack weapon) {
        abilityDamage(target, amount, source, weapon, Kind.ATTACK);
    }

    public static void abilityDamage(LivingEntity target, double amount, Player source, ItemStack weapon, Kind kind) {
        java.util.UUID id = source.getUniqueId();
        ItemStack before = stanceWeapons.get(id);
        setStanceWeapon(id, weapon);
        try {
            hit(target, amount, source, kind);
        } finally {
            setStanceWeapon(id, before);
        }
        if (source != target && wearsOnHit(kind)) wear(source, weapon);
    }

    private static boolean fullHit = false;

    /** 활 · 석궁 기술 (14 · 50번) : 무적시간 무시 + 그 무기 효과 + "공격 쿨타임이 다 찬 타격" 으로 침 (자수정 · 슬라임) */
    public static void bowDamage(LivingEntity target, double amount, Player source, ItemStack weapon, Kind kind) {
        fullHit = true;
        try {
            target.setNoDamageTicks(0);
            abilityDamage(target, amount, source, weapon, kind);
            target.setNoDamageTicks(0);
        } finally {
            fullHit = false;
        }
    }

    public static boolean isFullHit() {
        return fullHit;
    }

    /** 무장 중이면 무장 직전 무기 (없으면 null) */
    public static ItemStack stanceWeapon(Player p) {
        return stanceWeapons.get(p.getUniqueId());
    }

    // ===== 공격속도 기준 (2026-12-01) =====
    // 모든 능력의 공격 간격 · 선딜 = 검 (공격속도 1.6) 을 들었을 때 기준값 × (1.6 ÷ 내 공격속도)
    // 내 공격속도 = 들고 있던 무기 (무장 중이면 무장 직전 무기) + 성급함 · 채굴 피로 등 효과. 빨라지는 쪽은 검의 2배 (3.2) 까지, 느려지는 쪽은 한계 없음
    public static final double SWORD_ATTACK_SPEED = 1.6;
    public static final double MAX_ATTACK_SPEED = SWORD_ATTACK_SPEED * 2;
    private static final double BARE_ATTACK_SPEED = 4.0;

    /** 능력 기준 공격속도 (초당 공격 수) */
    public static double weaponAttackSpeed(Player p) {
        org.bukkit.attribute.AttributeInstance a = p.getAttribute(org.bukkit.attribute.Attribute.ATTACK_SPEED);
        double now = a == null ? SWORD_ATTACK_SPEED : a.getValue();
        ItemStack stance = stanceWeapon(p);
        double base = a == null ? BARE_ATTACK_SPEED : a.getBaseValue();
        double speed;
        // 2026-12-04 사용자 : "무기는 검보다 빠르게 X" — 무기 (맨손 포함) 자체 공격속도는 검 (1.6) 까지만. 성급함 · 다른 보정 (순수 공격속도) 은 그대로 빨라짐
        if (stance != null) {
            // 무장 중 : 손에는 능력 아이템 (공격속도 변화 없음) → 지금 값 = 맨손 4 × 효과 배율. 무장 직전 무기의 변화량을 더해 같은 배율로
            double factor = base > 0 ? now / base : 1;
            speed = Math.min(SWORD_ATTACK_SPEED, base + weaponSpeedMod(stance)) * factor;
        } else {
            double weapon = base + weaponSpeedMod(mainHand(p));
            speed = weapon > SWORD_ATTACK_SPEED ? now * SWORD_ATTACK_SPEED / weapon : now;
        }
        return Math.max(0.05, Math.min(MAX_ATTACK_SPEED, speed));
    }

    /** 간격 배율 = 1.6 ÷ 내 공격속도 (검 = 1, 빠른 무기 ≥ 0.5, 느린 무기는 한계 없이 커짐) */
    public static double attackIntervalMult(Player p) {
        return SWORD_ATTACK_SPEED / weaponAttackSpeed(p);
    }

    /** 검 기준 간격 (ms) → 내 공격속도에 맞춘 간격 */
    public static long attackInterval(Player p, long swordMs) {
        return Math.round(swordMs * attackIntervalMult(p));
    }

    /** 곡사 투사체 (화살 제외, 2026-12-01) : 공격속도가 검보다 느릴 때만 f = 1.6 ÷ 내 공격속도 (> 1) → 속도 ÷ f, 중력 × f. 빠른 쪽은 1 */
    public static double arcSlow(Player p) {
        return Math.max(1, attackIntervalMult(p));
    }

    private static final java.util.Map<Object, Double> arcs = new java.util.WeakHashMap<>();

    /** 투사체 객체에 곡사 배율 기록 (중력 계산 때 arcOf 로 꺼냄) */
    public static void setArc(Object proj, double f) {
        if (f > 1) arcs.put(proj, f);
    }

    public static double arcOf(Object proj) {
        Double f = arcs.get(proj);
        return f == null ? 1 : f;
    }

    /** 무기 아이템의 공격속도 변화량 (주 손, 더하기 연산) — 기본값 포함 (data component) */
    private static double weaponSpeedMod(ItemStack it) {
        try {
            io.papermc.paper.datacomponent.item.ItemAttributeModifiers mods = it.getData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (mods == null) return 0;
            double sum = 0;
            for (io.papermc.paper.datacomponent.item.ItemAttributeModifiers.Entry e : mods.modifiers()) {
                if (e.attribute() != org.bukkit.attribute.Attribute.ATTACK_SPEED) continue;
                if (e.modifier().getOperation() != org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER) continue;
                if (!e.getGroup().test(org.bukkit.inventory.EquipmentSlot.HAND)) continue;
                sum += e.modifier().getAmount();
            }
            return sum;
        } catch (Throwable t) {
            return SWORD_ATTACK_SPEED - BARE_ATTACK_SPEED;
        }
    }

    // ===== 침묵 (능력 사용 불가) — 80번 납치 (2026-11-25) =====
    private static final java.util.Map<java.util.UUID, Long> silenced = new java.util.HashMap<>();

    /** untilMs (System.currentTimeMillis 기준) 까지 F · 좌클릭 · 우클릭 능력 입력을 막음 (AbilityListener 가 확인) */
    // ===== 상태이상 면역 (2026-12-01, 86번 야만인 돼지 탑승 중) =====
    // 속박 · 경직 · 무장해제 · 해킹 · 납치를 막을 대상을 능력이 등록 (Root · silence · 80번 납치가 확인)
    private static final java.util.List<java.util.function.Predicate<org.bukkit.entity.Entity>> ccImmune = new java.util.ArrayList<>();

    public static void addCcImmunity(java.util.function.Predicate<org.bukkit.entity.Entity> test) {
        ccImmune.add(test);
    }

    /**
     * 파티클로 그린 능력 투사체가 target 에 닿을 때 (2026-12-04, 42번부터) : 진짜 투사체처럼
     *   엔더맨 = 피함 (아무 데로 순간이동) → DODGED, 방패로 막는 중 + 투사체가 앞쪽 → BLOCKED (막는 소리), 나머지 → HIT
     *   from = 투사체가 지금 있는 곳
     */
    public enum ProjectileResult { HIT, BLOCKED, DODGED }

    public static ProjectileResult projectileHit(LivingEntity target, Vector from) {
        if (target instanceof org.bukkit.entity.Enderman en) {
            en.teleportRandomly();
            return ProjectileResult.DODGED;
        }
        if (target instanceof org.bukkit.entity.HumanEntity h && h.isBlocking() && facesShield(h, from, true)) {   // 위아래까지 (2026-12-09)
            h.getWorld().playSound(h.getLocation(), org.bukkit.Sound.ITEM_SHIELD_BLOCK, 1f, 1f);
            shieldBlockedTick.put(h.getUniqueId(), org.bukkit.Bukkit.getCurrentTick());
            return ProjectileResult.BLOCKED;
        }
        return ProjectileResult.HIT;
    }

    /** (source 는 예전 호출 호환용 — 파티클 투사체는 던진 무기가 아니라 방패 사용 불가 X) */
    public static ProjectileResult projectileHit(LivingEntity target, Vector from, Player source) {
        return projectileHit(target, from);
    }

    public static boolean isCcImmune(org.bukkit.entity.Entity e) {
        if (e == null) return false;
        for (java.util.function.Predicate<org.bukkit.entity.Entity> t : ccImmune) if (t.test(e)) return true;
        return false;
    }

    public static void silence(java.util.UUID id, long untilMs) {
        org.bukkit.entity.Player sp = org.bukkit.Bukkit.getPlayer(id);
        if (sp != null && isCcImmune(sp)) return;
        if (sp != null) {
            long now = System.currentTimeMillis();
            untilMs = now + Cc.ms(sp, Cc.Type.SILENCE, untilMs - now);   // CC 중앙 관리
            if (untilMs <= now) return;
        }
        silenced.merge(id, untilMs, Math::max);
    }

    public static void unsilence(java.util.UUID id) {
        silenced.remove(id);
    }

    // ===== 다른 플러그인 화면 중 능력 입력 막기 (2026-12-23, cookie-warp 지도) — CC 가 아니라 저지불가 · 면역과 상관없음 =====
    private static final java.util.Set<java.util.UUID> frozen = new java.util.HashSet<>();

    public static void setFrozen(java.util.UUID id, boolean on) {
        if (on) frozen.add(id);
        else frozen.remove(id);
    }

    public static boolean isSilenced(Player p) {
        if (frozen.contains(p.getUniqueId())) return true;
        Long until = silenced.get(p.getUniqueId());
        if (until == null) return false;
        if (System.currentTimeMillis() >= until) {
            silenced.remove(p.getUniqueId());
            return false;
        }
        return !Unstoppable.is(p);
    }

    // =========================================================================
    // 설치(조준) 모드 공용 (47·65·66번)
    // =========================================================================

    /**
     * 바라보는 수평 방향으로 dist m 떨어진 칸의 바닥 (내 발 높이에 가장 가까운 것).
     * up · down = 내 발에서 위·아래로 찾는 칸 수, headroom = 바닥 위로 비어 있어야 하는 칸 수 (1 = 블록 1칸, 2 = 사람이 설 수 있음). 없으면 null
     */
    public static org.bukkit.Location floorAhead(Player p, double dist, int up, int down, int headroom) {
        World w = p.getWorld();
        Vector fwd = horizontalForward(p);
        org.bukkit.Location feet = p.getLocation();
        double x = feet.getX() + fwd.getX() * dist, z = feet.getZ() + fwd.getZ() * dist;
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int top = Math.min(w.getMaxHeight() - 1 - headroom, (int) Math.floor(feet.getY()) + up);
        int bottom = Math.max(w.getMinHeight(), (int) Math.floor(feet.getY()) - down);
        Double best = null;
        double bestGap = Double.MAX_VALUE;
        for (int y = top; y >= bottom; y--) {
            org.bukkit.block.Block b = w.getBlockAt(bx, y, bz);
            if (b.isPassable()) continue;
            boolean free = true;
            for (int h = 1; h <= headroom; h++) {
                if (!w.getBlockAt(bx, y + h, bz).isPassable()) {
                    free = false;
                    break;
                }
            }
            if (!free) continue;
            double surface = b.getBoundingBox().getVolume() > 0 ? b.getBoundingBox().getMaxY() : y + 1;
            double gap = Math.abs(surface - feet.getY());
            if (gap < bestGap) {
                bestGap = gap;
                best = surface;
            }
        }
        return best == null ? null : new org.bukkit.Location(w, x, best, z);
    }

    /** 나에게만 보이는 바닥 원 (조준 표시). perMeter = 둘레 1m 당 점 수 */
    public static void selfRing(Player p, org.bukkit.Location c, double r, org.bukkit.Color color, float size, double perMeter) {
        org.bukkit.Particle.DustOptions dust = new org.bukkit.Particle.DustOptions(color, size);
        int n = Math.max(10, (int) (r * perMeter));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            p.spawnParticle(org.bukkit.Particle.DUST, c.getX() + Math.cos(a) * r, c.getY() + 0.12, c.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0, dust);
        }
    }
}
