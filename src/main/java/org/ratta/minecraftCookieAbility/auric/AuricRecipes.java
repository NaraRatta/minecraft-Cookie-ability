package org.ratta.minecraftCookieAbility.auric;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemFactory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.recipe.CookingBookCategory;
import org.bukkit.inventory.recipe.CraftingBookCategory;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Auric 시리즈 레시피를 플러그인이 등록 (2026-11-17)
 *
 * 왜 데이터팩이 아니라 여기서 : 데이터팩 레시피는 재료를 아이템 종류로만 확인함 → 주괴마다 다른 기본 블록을 써야 했고,
 *   리소스팩으로 그 블록 그림을 덮어서 진짜 강화된 심층암 · 방벽 등이 주괴처럼 보이는 문제가 생김.
 *   플러그인 레시피는 RecipeChoice.ExactChoice 로 "정확히 그 주괴" (컴포넌트까지 같은 아이템) 만 받음 → 주괴는 전부 구조물 공허 하나에 넣음.
 *
 * 목록 : resources/auric_recipes.json (tools/auric_recipes_to_plugin.py 가 데이터팩 생성 결과에서 만듦)
 *   아이템 = "id[컴포넌트=SNBT,…]" 문자열 → ItemFactory.createItemStack
 *   재료 = exact (주괴) / exact_any (여러 주괴 중 하나) / material (아이템 종류)
 *   furnace = 화로 레시피 (운석 → 달의 주괴, 10분)
 * 열쇠 이름공간은 "auric" (찢어진 편지 해금 · 조합 잠금이 auric 레시피를 찾음)
 */
public final class AuricRecipes {

    private static final List<NamespacedKey> registered = new ArrayList<>();
    /** 레시피 열쇠 (또는 give_only 아이템 이름) → 결과 아이템 (명령어 /wepon-give 용) */
    private static final Map<String, ItemStack> items = new java.util.LinkedHashMap<>();

    /** 이름으로 아이템 하나 (없으면 null). 예 : resin_sword, star_ingot, meteor, torn_letter */
    public static ItemStack item(String name) {
        ItemStack it = items.get(name);
        if (it == null) return null;
        ItemStack c = it.clone();
        c.setAmount(1);
        return c;
    }

    /** 해금 대상 레시피 열쇠들 (주괴의 두 배치 xxx · xxx_b 포함). 없으면 빈 목록 */
    public static List<NamespacedKey> recipeKeys(String name) {
        List<NamespacedKey> out = new ArrayList<>();
        for (NamespacedKey k : registered) {
            String n = k.getKey();
            if (n.equals(name) || n.equals(name + "_b")) out.add(k);
        }
        return out;
    }

    /** 모든 아이템 이름 (등록 순서) */
    public static List<String> names() {
        return new ArrayList<>(items.keySet());
    }

    public static List<NamespacedKey> allKeys() {
        return new ArrayList<>(registered);
    }

    private AuricRecipes() {
    }

    public static void load(JavaPlugin plugin) {
        unload();
        ItemFactory f = Bukkit.getItemFactory();
        int ok = 0, fail = 0;
        try (InputStream in = plugin.getResource("auric_recipes.json")) {
            if (in == null) {
                plugin.getLogger().warning("auric_recipes.json 이 없습니다");
                return;
            }
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement el : root.getAsJsonArray("recipes")) {
                JsonObject o = el.getAsJsonObject();
                String name = o.get("key").getAsString();
                try {
                    NamespacedKey key = new NamespacedKey("auric", name);
                    ItemStack result = f.createItemStack(o.get("result").getAsString());
                    items.put(name.endsWith("_b") ? name.substring(0, name.length() - 2) : name, result.clone());
                    if (o.has("give_only")) {
                        ok++;
                        continue;
                    }
                    result.setAmount(o.has("count") ? o.get("count").getAsInt() : 1);
                    Recipe r;
                    if (o.has("furnace")) {
                        JsonObject fu = o.getAsJsonObject("furnace");
                        FurnaceRecipe fr = new FurnaceRecipe(key, result,
                                new RecipeChoice.ExactChoice(f.createItemStack(fu.get("input").getAsString())),
                                fu.get("xp").getAsFloat(), fu.get("cook_ticks").getAsInt());
                        fr.setCategory(CookingBookCategory.MISC);
                        r = fr;
                    } else if (o.has("shape")) {
                        ShapedRecipe sr = new ShapedRecipe(key, result);
                        JsonArray rows = o.getAsJsonArray("shape");
                        String[] shape = new String[rows.size()];
                        for (int i = 0; i < shape.length; i++) shape[i] = rows.get(i).getAsString();
                        sr.shape(shape);
                        for (Map.Entry<String, JsonElement> en : o.getAsJsonObject("ingredients").entrySet()) {
                            sr.setIngredient(en.getKey().charAt(0), choice(f, en.getValue().getAsJsonObject()));
                        }
                        sr.setCategory(category(o));
                        r = sr;
                    } else {
                        ShapelessRecipe sl = new ShapelessRecipe(key, result);
                        for (JsonElement c : o.getAsJsonArray("shapeless")) sl.addIngredient(choice(f, c.getAsJsonObject()));
                        sl.setCategory(category(o));
                        r = sl;
                    }
                    Bukkit.removeRecipe(key, false);
                    if (Bukkit.addRecipe(r, false)) {
                        registered.add(key);
                        ok++;
                    } else {
                        fail++;
                    }
                } catch (Exception e) {
                    fail++;
                    plugin.getLogger().warning("auric 레시피 " + name + " 등록 실패: " + e.getMessage());
                }
            }
        } catch (Exception e) {
            plugin.getLogger().warning("auric_recipes.json 을 읽지 못했습니다: " + e.getMessage());
        }
        Bukkit.updateRecipes();
        plugin.getLogger().info("auric 레시피 " + ok + "개 등록" + (fail > 0 ? " (실패 " + fail + ")" : ""));
    }

    public static void unload() {
        for (NamespacedKey k : registered) Bukkit.removeRecipe(k, false);
        if (!registered.isEmpty()) Bukkit.updateRecipes();
        registered.clear();
        items.clear();
    }

    private static CraftingBookCategory category(JsonObject o) {
        return "equipment".equals(o.has("category") ? o.get("category").getAsString() : "")
                ? CraftingBookCategory.EQUIPMENT : CraftingBookCategory.MISC;
    }

    private static RecipeChoice choice(ItemFactory f, JsonObject c) {
        if (c.has("exact")) return new RecipeChoice.ExactChoice(f.createItemStack(c.get("exact").getAsString()));
        if (c.has("exact_any")) {
            List<ItemStack> list = new ArrayList<>();
            for (JsonElement e : c.getAsJsonArray("exact_any")) list.add(f.createItemStack(e.getAsString()));
            return new RecipeChoice.ExactChoice(list);
        }
        Material m = Material.matchMaterial(c.get("material").getAsString());
        if (m == null) throw new IllegalArgumentException("아이템 이름 " + c.get("material").getAsString());
        return new RecipeChoice.MaterialChoice(m);
    }
}
