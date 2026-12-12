package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Level;

/**
 * 능력 수치를 플러그인 밖 (plugins/minecraft-Cookie-ability/patch.yml) 에서 바꿀 수 있게 하는 저장소
 *
 * 능력 파일에서 쓰는 법 (상수 대신):
 *   private static final Patch.Val COOLDOWN = Patch.of(24, "right F", "cooldown", 20.0, "쿨타임 (cool_ab, 초)");
 *   ... COOLDOWN.d()   // double
 *   ... BASE_EGGS.i()  // int    (반올림)
 *   ... DASH_MS.l()    // long   (반올림)
 *   목록 : Patch.ofList(14, "sit F", "shots", new double[]{0.35, 0.68}, "...") → SHOTS.d(n) · SHOTS.len()
 *
 * - 기본값은 코드에 있고, patch.yml 에는 바꾼 값만 저장됩니다. (코드에서 기본값을 고치면 그대로 따라감)
 * - 값은 쓸 때마다 새로 읽으므로 /rk-patch 로 바꾸면 다음 사용부터 적용됩니다.
 * - 이름 (key) = 코드의 상수 이름을 소문자로, 묶음 (category) = 입력 방식 (sit F · right F · left · passive ...)
 *
 * patch.yml 형식:
 *   "24":
 *     cooldown: 15.0
 *   "14":
 *     shots: [0.35, 0.7, 0.92, 1.25, 1.6]
 */
public final class Patch {

    private Patch() {
    }

    /** 수치 하나 (또는 같은 길이의 목록 — 사격 순서별 계수 등) */
    public static final class Val {
        public final int ability;
        public final String category;
        public final String key;
        public final boolean integer;
        public final boolean list;
        public final String note;
        private final double[] def;
        private double[] value;

        private Val(int ability, String category, String key, double[] def, boolean integer, boolean list, String note) {
            this.ability = ability;
            this.category = category;
            this.key = key;
            this.def = def.clone();
            this.integer = integer;
            this.list = list;
            this.note = note;
            this.value = def.clone();
        }

        public double d() {
            return value[0];
        }

        public int i() {
            return (int) Math.round(value[0]);
        }

        public long l() {
            return Math.round(value[0]);
        }

        /** 목록의 n 번째 */
        public double d(int n) {
            return value[n];
        }

        public int i(int n) {
            return (int) Math.round(value[n]);
        }

        public long l(int n) {
            return Math.round(value[n]);
        }

        /** 목록 길이 */
        public int len() {
            return value.length;
        }

        public boolean changed() {
            return !java.util.Arrays.equals(value, def);
        }

        public String showValue() {
            return show(value);
        }

        public String showDefault() {
            return show(def);
        }

        /** 표시용 (코드에 쓰는 모양 그대로 : 20.0 · 0.2 · 3 · 0.35, 0.68) */
        private String show(double[] arr) {
            StringBuilder b = new StringBuilder();
            for (int n = 0; n < arr.length; n++) {
                if (n > 0) b.append(", ");
                b.append(one(arr[n]));
            }
            return b.toString();
        }

        private String one(double v) {
            if (integer) return Long.toString(Math.round(v));
            String s = BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
            return s.contains(".") ? s : s + ".0";
        }
    }

    /** 능력 번호 → (이름 → 수치), 등록한 순서대로 */
    private static final Map<Integer, LinkedHashMap<String, Val>> REGISTRY = new HashMap<>();
    /** patch.yml 에서 읽은 값 (능력 클래스가 아직 안 불렸어도 보관) */
    private static final Map<Integer, Map<String, double[]>> OVERRIDES = new HashMap<>();

    private static JavaPlugin plugin;
    private static File file;

    /** 실수 값 등록 */
    public static Val of(int ability, String category, String key, double def, String note) {
        return register(new Val(ability, category, key, new double[]{def}, false, false, note));
    }

    /** 정수 값 등록 (개수 · 틱 · ms 등) */
    public static Val ofInt(int ability, String category, String key, long def, String note) {
        return register(new Val(ability, category, key, new double[]{def}, true, false, note));
    }

    /** 실수 목록 등록 — 쓰는 곳 X.d(n) · X.len() */
    public static Val ofList(int ability, String category, String key, double[] def, String note) {
        return register(new Val(ability, category, key, def, false, true, note));
    }

    /** 정수 목록 등록 — 쓰는 곳 X.i(n) · X.l(n) · X.len() */
    public static Val ofIntList(int ability, String category, String key, long[] def, String note) {
        double[] d = new double[def.length];
        for (int n = 0; n < def.length; n++) d[n] = def[n];
        return register(new Val(ability, category, key, d, true, true, note));
    }

    public static Val ofIntList(int ability, String category, String key, int[] def, String note) {
        double[] d = new double[def.length];
        for (int n = 0; n < def.length; n++) d[n] = def[n];
        return register(new Val(ability, category, key, d, true, true, note));
    }

    private static Val register(Val v) {
        LinkedHashMap<String, Val> map = REGISTRY.computeIfAbsent(v.ability, k -> new LinkedHashMap<>());
        if (map.containsKey(v.key)) {
            throw new IllegalStateException("Patch 이름 중복 : " + v.ability + "번 " + v.key);
        }
        map.put(v.key, v);
        apply(v);
        return v;
    }

    /** 능력들을 만들기 전에 한 번 (onEnable) */
    public static void init(JavaPlugin owner) {
        plugin = owner;
        file = new File(owner.getDataFolder(), "patch.yml");
        load();
    }

    /** patch.yml 을 다시 읽고, 등록된 값에 반영 (파일에서 지운 값은 기본값으로) */
    public static void load() {
        OVERRIDES.clear();
        if (file != null && file.exists()) {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
            for (String id : yml.getKeys(false)) {
                ConfigurationSection sec = yml.getConfigurationSection(id);
                if (sec == null) continue;
                int ability;
                try {
                    ability = Integer.parseInt(id);
                } catch (NumberFormatException e) {
                    continue;
                }
                Map<String, double[]> map = new HashMap<>();
                for (String key : sec.getKeys(false)) {
                    if (sec.isList(key)) {
                        java.util.List<Double> l = sec.getDoubleList(key);
                        double[] arr = new double[l.size()];
                        for (int n = 0; n < arr.length; n++) arr[n] = l.get(n);
                        map.put(key, arr);
                    } else if (sec.isDouble(key) || sec.isInt(key) || sec.isLong(key)) {
                        map.put(key, new double[]{sec.getDouble(key)});
                    }
                }
                OVERRIDES.put(ability, map);
            }
        }
        for (LinkedHashMap<String, Val> map : REGISTRY.values()) {
            for (Val v : map.values()) apply(v);
        }
    }

    /** 덮어쓴 값이 있으면 넣음 (길이가 다르면 무시하고 로그) */
    private static void apply(Val v) {
        Map<String, double[]> o = OVERRIDES.get(v.ability);
        double[] x = o != null ? o.get(v.key) : null;
        if (x != null && x.length == v.def.length) {
            v.value = x.clone();
        } else {
            if (x != null && plugin != null) {
                plugin.getLogger().warning("patch.yml " + v.ability + "." + v.key + " : 값 " + x.length + "개 (" + v.def.length + "개여야 함) → 기본값");
            }
            v.value = v.def.clone();
        }
    }

    /** 값 바꾸고 바로 저장. value = null 이면 기본값으로. 길이는 기본값과 같아야 함 */
    public static void set(Val v, double[] value) {
        Map<String, double[]> o = OVERRIDES.computeIfAbsent(v.ability, k -> new HashMap<>());
        if (value == null || java.util.Arrays.equals(value, v.def)) {
            o.remove(v.key);
            v.value = v.def.clone();
        } else {
            if (value.length != v.def.length) throw new IllegalArgumentException("길이");
            double[] x = value.clone();
            if (v.integer) for (int n = 0; n < x.length; n++) x[n] = Math.round(x[n]);
            o.put(v.key, x);
            v.value = x.clone();
        }
        save();
    }

    private static void save() {
        if (file == null) return;
        YamlConfiguration yml = new YamlConfiguration();
        OVERRIDES.keySet().stream().sorted().forEach(id -> {
            Map<String, double[]> o = OVERRIDES.get(id);
            LinkedHashMap<String, Val> reg = REGISTRY.get(id);
            for (Map.Entry<String, double[]> e : o.entrySet()) {
                Val v = reg != null ? reg.get(e.getKey()) : null;
                boolean integer = v != null && v.integer;
                boolean list = v != null ? v.list : e.getValue().length != 1;
                double[] x = e.getValue();
                Object out;
                if (list) {
                    java.util.List<Object> l = new java.util.ArrayList<>();
                    for (double d : x) l.add(integer ? (Object) Math.round(d) : (Object) d);
                    out = l;
                } else {
                    out = integer ? (Object) Math.round(x[0]) : (Object) x[0];
                }
                yml.set(id + "." + e.getKey(), out);
            }
        });
        try {
            if (!file.getParentFile().exists()) file.getParentFile().mkdirs();
            yml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "patch.yml 을 저장하지 못했습니다.", ex);
        }
    }

    /** 이 능력의 수치 목록 (등록 순서) */
    public static Collection<Val> list(int ability) {
        LinkedHashMap<String, Val> map = REGISTRY.get(ability);
        return map == null ? Collections.emptyList() : map.values();
    }

    public static Val get(int ability, String key) {
        LinkedHashMap<String, Val> map = REGISTRY.get(ability);
        return map == null ? null : map.get(key);
    }
}
