package com.hbm_m.platform.recipe;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.Map;
import java.util.Optional;

//? if >= 1.21.1 {
/*import net.minecraft.world.item.crafting.RecipeHolder;
*///?}

public final class RecipeHooks {

    private RecipeHooks() {}

    public static ItemStack readItem(FriendlyByteBuf buf) {
        //? if < 1.21.1 {
        return buf.readItem();
        //?} else {
        /*return ItemStack.OPTIONAL_STREAM_CODEC.decode((net.minecraft.network.RegistryFriendlyByteBuf) buf);
        *///?}
    }
    
    public static void writeItem(FriendlyByteBuf buf, ItemStack stack) {
        //? if < 1.21.1 {
        buf.writeItem(stack);
        //?} else {
        /*ItemStack.OPTIONAL_STREAM_CODEC.encode((net.minecraft.network.RegistryFriendlyByteBuf) buf, stack);
        *///?}
    }

    public static Ingredient readIngredient(FriendlyByteBuf buf) {
        //? if < 1.21.1 {
        return Ingredient.fromNetwork(buf);
        //?} elif <26.1 {
        /*return Ingredient.CONTENTS_STREAM_CODEC.decode((net.minecraft.network.RegistryFriendlyByteBuf) buf);
        *///?} else {
        /*// 26.x: leere Zutaten (leere Slots, fehlende Tags) lassen sich nicht als Ingredient dekodieren
        return Ingredient.OPTIONAL_CONTENTS_STREAM_CODEC.decode((net.minecraft.network.RegistryFriendlyByteBuf) buf)
                .orElse(Ingredient.EMPTY);
        *///?}
    }

    public static void writeIngredient(FriendlyByteBuf buf, Ingredient ingredient) {
        //? if < 1.21.1 {
        ingredient.toNetwork(buf);
        //?} elif <26.1 {
        /*Ingredient.CONTENTS_STREAM_CODEC.encode((net.minecraft.network.RegistryFriendlyByteBuf) buf, ingredient);
        *///?} else {
        /*boolean empty = ingredient == null || ingredient == Ingredient.EMPTY || ingredient.isEmpty();
        Ingredient.OPTIONAL_CONTENTS_STREAM_CODEC.encode((net.minecraft.network.RegistryFriendlyByteBuf) buf,
                empty ? java.util.Optional.empty() : java.util.Optional.of(ingredient));
        *///?}
    }

    public static Ingredient ingredientFromJson(JsonElement json) {
        //? if < 1.21.1 {
        return Ingredient.fromJson(json);
        //?} elif <26.1 {
        /*// На 1.21.1 Ingredient.CODEC ожидает тот же формат, что и 1.20.1: "item" / "tag",
        // но forge:difference (переписанный в c:difference) должен быть neoforge:difference.
        return Ingredient.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, normalizeIngredientJson121(json)).getOrThrow();
        *///?} else {
        /*return ingredientFromJson26(normalizeIngredientJson26(json));
        *///?}
    }

    //? if >=1.21.1 && <26.1 {
    /*private static JsonElement normalizeIngredientJson121(JsonElement json) {
        if (json == null) return null;
        if (json.isJsonArray()) {
            com.google.gson.JsonArray out = new com.google.gson.JsonArray();
            for (JsonElement e : json.getAsJsonArray()) out.add(normalizeIngredientJson121(e));
            return out;
        }
        if (!json.isJsonObject()) return json;
        JsonObject o = json.getAsJsonObject();
        if (o.has("type") && o.get("type").isJsonPrimitive()) {
            String type = o.get("type").getAsString();
            if ("c:difference".equals(type) || "forge:difference".equals(type)) {
                JsonObject copy = o.deepCopy();
                copy.addProperty("type", "neoforge:difference");
                if (copy.has("base")) copy.add("base", normalizeIngredientJson121(copy.get("base")));
                if (copy.has("subtracted")) copy.add("subtracted", normalizeIngredientJson121(copy.get("subtracted")));
                return copy;
            }
        }
        return json;
    }
    *///?}

    //? if >=26.1 {
    /*// 26.x: Rezepte sind eine Registry. Tags kommen aus den Registry-Ops des Ladevorgangs (RecipeParseContext);
    // fehlende Tags werden zu leeren Zutaten statt das ganze Weltladen abzubrechen. Listen mit Tags/Custom-Zutaten
    // (Original: OreDict-Alternativen) werden zu neoforge:compound.
    private static Ingredient ingredientFromJson26(JsonElement json) {
        boolean plainItemList = json != null && json.isJsonArray() && json.getAsJsonArray().size() > 0;
        if (plainItemList) {
            for (JsonElement e : json.getAsJsonArray()) {
                if (!e.isJsonPrimitive() || e.getAsString().startsWith("#")) { plainItemList = false; break; }
            }
        }
        if (json != null && json.isJsonArray() && !plainItemList) {
            java.util.List<Ingredient> children = new java.util.ArrayList<>();
            for (JsonElement e : json.getAsJsonArray()) {
                Ingredient child = ingredientFromJson26(e);
                // Kein isEmpty(): Tags sind beim Registry-Laden noch nicht gebunden, Zugriff darauf wirft
                if (child != Ingredient.EMPTY) children.add(child);
            }
            if (children.isEmpty()) return Ingredient.EMPTY;
            if (children.size() == 1) return children.get(0);
            return net.neoforged.neoforge.common.crafting.CompoundIngredient.of(children.toArray(Ingredient[]::new));
        }
        if (json != null && json.isJsonPrimitive() && json.getAsString().startsWith("#")) {
            return Ingredient.of(net.minecraft.tags.TagKey.create(
                    net.minecraft.core.registries.Registries.ITEM, ResourceLocation.parse(json.getAsString().substring(1))));
        }
        return Ingredient.CODEC.parse(RecipeParseContext.jsonOps(), json).getOrThrow();
    }

    // 26.x: Ingredient.CODEC nimmt nur noch "id", "#tag" oder ["id", ...]. Alte Objekte {"item"}/{"tag"} und
    // c:partial_nbt (-> neoforge:components) werden hier umgeschrieben; "count" usw. lesen die Aufrufer selbst.
    // Custom-Zutaten erkennt NeoForge 26.x am Schluessel "neoforge:ingredient_type" statt "type".
    public static JsonElement normalizeIngredientJson26(JsonElement json) {
        if (json == null) return null;
        if (json.isJsonArray()) {
            com.google.gson.JsonArray in = json.getAsJsonArray();
            com.google.gson.JsonArray out = new com.google.gson.JsonArray();
            boolean allItems = true;
            for (JsonElement e : in) {
                JsonElement n = normalizeIngredientJson26(e);
                out.add(n);
                if (!(n.isJsonPrimitive() && !n.getAsString().startsWith("#"))) allItems = false;
            }
            if (out.size() == 1) return out.get(0);
            // Gemischte Listen bleiben Listen; ingredientFromJson26 baut daraus neoforge:compound
            return out;
        }
        if (!json.isJsonObject()) return json;
        JsonObject o = json.getAsJsonObject();
        String type = o.has("type") && o.get("type").isJsonPrimitive() ? o.get("type").getAsString()
                : o.has("neoforge:ingredient_type") ? o.get("neoforge:ingredient_type").getAsString() : null;
        if (type != null && (type.equals("c:difference") || type.equals("forge:difference") || type.equals("neoforge:difference"))) {
            JsonObject copy = o.deepCopy();
            copy.remove("type");
            copy.addProperty("neoforge:ingredient_type", "neoforge:difference");
            if (copy.has("base")) copy.add("base", normalizeIngredientJson26(copy.get("base")));
            if (copy.has("subtracted")) copy.add("subtracted", normalizeIngredientJson26(copy.get("subtracted")));
            return copy;
        }
        if (type == null && o.has("item")) return o.get("item");
        if (type == null && o.has("tag")) return new com.google.gson.JsonPrimitive("#" + o.get("tag").getAsString());
        if (type != null && o.has("type")) {
            // Custom-Zutat (hbm_m:fluid_container, c:nbt, c:partial_nbt -> LegacyNbtIngredients):
            // Typ-Schluessel fuer NeoForge 26.x umbenennen (bewahrt Partial-NBT + BlockStateTag-Matching).
            JsonObject copy = o.deepCopy();
            copy.add("neoforge:ingredient_type", copy.remove("type"));
            return copy;
        }
        return json;
    }
    *///?}

    public static JsonElement ingredientToJson(Ingredient ingredient) {
        //? if < 1.21.1 {
        return ingredient.toJson();
        //?} else {
        /*return Ingredient.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, ingredient).getOrThrow();
        *///?}
    }

    public static ItemStack itemStackFromJson(JsonObject json) {
        //? if < 1.21.1 {
        return net.minecraft.world.item.crafting.ShapedRecipe.itemStackFromJson(json);
        //?} elif >=26.1 {
        /*return itemStackFromJson26(json);
        *///?} else {
        /*// На 1.21.1 ItemStack.CODEC ожидает "id" вместо "item" (Data Components).
        // JSON-рецепты мода в формате 1.20.1 — нормализуем legacy-ключи перед парсингом.
        return ItemStack.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, normalizeLegacyItemStackJson(json)).getOrThrow();
        *///?}
    }

    //? if >=26.1 {
    /*// 26.x: Rezepte laden vor dem Binden der Item-Komponenten; ItemStack.CODEC lehnt das ab ("does not have
    // components yet"). Darum ohne die Bound-Pruefung bauen - die Komponenten haengen per
    // HolderReferenceLazyComponentsMixin nach dem Binden automatisch dran.
    private static ItemStack itemStackFromJson26(JsonObject json) {
        JsonObject n = normalizeLegacyItemStackJson(json);
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        // Alte Daten nutzen "minecraft:air" als "kein Output"; Item.CODEC lehnt Luft in 26.x ab
        if (n.has("id") && n.get("id").isJsonPrimitive()
                && ResourceLocation.parse(n.get("id").getAsString()).equals(ResourceLocation.parse("minecraft:air"))) {
            return ItemStack.EMPTY;
        }
        var item = net.minecraft.world.item.Item.CODEC.parse(ops, n.get("id")).getOrThrow();
        int count = n.has("count") ? n.get("count").getAsInt() : 1;
        var patch = n.has("components")
                ? net.minecraft.core.component.DataComponentPatch.CODEC.parse(ops, n.get("components")).getOrThrow()
                : net.minecraft.core.component.DataComponentPatch.EMPTY;
        return new ItemStack(item, count, patch);
    }
    *///?}

    //? if >= 1.21.1 {

    /*private static <R extends Recipe<?>> R unwrap(net.minecraft.world.item.crafting.RecipeHolder<R> holder) {
        R recipe = holder.value();
        if (recipe instanceof PlatformRecipe pr) {
            pr.setRecipeId(holder.id());
        }
        return recipe;
    }

    // =====================================================================================
    //  Legacy JSON normalization (1.21.1 only).
    //
    //  Datagen генерирует рецепты в формате 1.20.1: {"item": "...", "count": N}.
    //  На 1.21.1 ItemStack.CODEC ожидает {"id": "...", "count": N} (Data Components),
    //  но Ingredient.CODEC по-прежнему ожидает "item"/"tag" (формат не изменился).
    //  Поэтому нормализуем только ItemStack, а Ingredient передаётся как есть.
    // =====================================================================================

    private static JsonObject normalizeLegacyItemStackJson(JsonObject json) {
        JsonObject copy = json.deepCopy();
        if (copy.has("item") && !copy.has("id")) {
            copy.add("id", copy.get("item"));
            copy.remove("item");
        }
        // Phase C (P3): 1.20.1-"nbt" (SNBT-String oder Objekt) -> Komponenten. Damage -> minecraft:damage,
        // BlockStateTag bleibt in custom_data (eigene Leser) und zusaetzlich minecraft:block_state, Rest custom_data.
        if (copy.has("nbt") && !copy.has("components")) {
            try {
                JsonElement nbtJson = copy.remove("nbt");
                // BlockStateTag читаем из ИСХОДНОГО JsonObject: после конвертации JsonOps->NbtOps
                // числовые/булевы значения превращаются в ByteTag и getAsString() даёт суффиксы
                // типа "1b", которые BlockItemStateProperties не парсит.
                JsonObject bstFromJson = null;
                if (nbtJson.isJsonObject()) {
                    JsonObject nbtObj = nbtJson.getAsJsonObject();
                    if (nbtObj.has("BlockStateTag") && nbtObj.get("BlockStateTag").isJsonObject()) {
                        bstFromJson = nbtObj.getAsJsonObject("BlockStateTag");
                    }
                }
                net.minecraft.nbt.CompoundTag nbt = nbtJson.isJsonPrimitive()
                        ? net.minecraft.nbt.TagParser.parseTag(nbtJson.getAsString())
                        : (net.minecraft.nbt.CompoundTag) com.mojang.serialization.JsonOps.INSTANCE.convertTo(net.minecraft.nbt.NbtOps.INSTANCE, nbtJson);
                JsonObject comps = new JsonObject();
                if (nbt.contains("Damage", net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)) {
                    comps.addProperty("minecraft:damage", nbt.getInt("Damage"));
                    nbt.remove("Damage");
                }
                if (bstFromJson != null) {
                    JsonObject props = new JsonObject();
                    for (java.util.Map.Entry<String, JsonElement> e : bstFromJson.entrySet()) {
                        if (e.getValue().isJsonPrimitive()) {
                            props.addProperty(e.getKey(), e.getValue().getAsString());
                        }
                    }
                    comps.add("minecraft:block_state", props);
                } else if (nbt.contains("BlockStateTag", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                    // Fallback (SNBT-строка): из NBT, скаляры — без NBT-суффиксов типов
                    net.minecraft.nbt.CompoundTag bst = nbt.getCompound("BlockStateTag");
                    JsonObject props = new JsonObject();
                    for (String k : bst.getAllKeys()) props.addProperty(k, com.hbm_m.platform.StackNbt.scalarToString(bst.get(k)));
                    comps.add("minecraft:block_state", props);
                }
                if (!nbt.isEmpty()) comps.addProperty("minecraft:custom_data", nbt.toString());
                if (comps.size() > 0) copy.add("components", comps);
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException e) {
                throw new com.google.gson.JsonSyntaxException("Invalid nbt in item stack: " + e.getMessage(), e);
            }
        }
        return copy;
    }
    *///?}

    // =====================================================================================
    //  FluidStack (Architectury) — кросс-лоадерная сериализация жидкостных стаков.
    //
    //  Общий формат FriendlyByteBuf:
    //    - boolean present
    //    - ResourceLocation fluidId
    //    - varLong amount (mB)
    //  Используется рецептами с жидкостными выходами (ChemicalPlant, ArcFurnace, ...).
    //  Перенесено из ChemicalPlantRecipe.Serializer (private) — общий доступ без дублирования.
    // =====================================================================================

    public static dev.architectury.fluid.FluidStack readFluidStack(FriendlyByteBuf buf) {
        // Резолв/валидация жидкости — в fluidStackOf (единая точка)
        return buf.readBoolean()
                ? fluidStackOf(buf.readResourceLocation(), buf.readVarLong())
                : dev.architectury.fluid.FluidStack.empty();
    }

    public static void writeFluidStack(FriendlyByteBuf buf, dev.architectury.fluid.FluidStack stack) {
        if (stack == null || stack.isEmpty()) {
            buf.writeBoolean(false);
            return;
        }
        buf.writeBoolean(true);
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(stack.getFluid());
        buf.writeResourceLocation(id != null ? id : ResourceLocation.tryParse("minecraft:empty"));
        buf.writeVarLong(stack.getAmount());
    }

    /** Создаёт FluidStack из ResourceLocation жидкости (с резолвом через {@code BuiltInRegistries.FLUID}) — null/empty-safe. */
    public static dev.architectury.fluid.FluidStack fluidStackOf(ResourceLocation fluidId, long amount) {
        if (fluidId == null || amount <= 0) {
            return dev.architectury.fluid.FluidStack.empty();
        }
        net.minecraft.world.level.material.Fluid fluid = net.minecraft.core.registries.BuiltInRegistries.FLUID.get(fluidId);
        if (fluid == null || fluid == net.minecraft.world.level.material.Fluids.EMPTY) {
            return dev.architectury.fluid.FluidStack.empty();
        }
        return dev.architectury.fluid.FluidStack.create(fluid, amount);
    }

    // =====================================================================================
    //  RecipeManager access (кросс-версионный: прячет RecipeHolder на 1.21.1).
    //
    //  1.20.1: getAllRecipesFor/getRecipeFor/byKey возвращают сами рецепты; Recipe несёт
    //          свой id через getId().
    //  1.21.1: те же методы возвращают RecipeHolder<T>; id живёт ТОЛЬКО на holder
    //          (recipe.id == dummy, т.к. PlatformRecipeSerializer передаёт dummy-id при декоде).
    //  Все потребители зовут эти хелперы — ветвление собрано здесь, нигде больше.
    // =====================================================================================

    /**
     * Все рецепты типа, развёрнутые из {@code RecipeHolder} на 1.21.1.
     * Заменяет {@code manager.getAllRecipesFor(type)} в потребителях.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <R extends Recipe<?>> List<R> getAllRecipes(RecipeManager manager, RecipeType<R> type) {
        //? if < 1.21.1 {
        return (List<R>) manager.getAllRecipesFor((RecipeType) type);
        //?} else {
        /*return ((List<net.minecraft.world.item.crafting.RecipeHolder<R>>) (Object) manager.getAllRecipesFor((RecipeType) type)).stream()
                .map(RecipeHooks::unwrap)
                .toList();
        *///?}
    }

    /**
     * Удобная обёртка: {@code getAllRecipes(level.getRecipeManager(), type)}.
     * ВНИМАНИЕ: делает копию списка на каждый вызов. Для per-tick кэшированного
     * скана рецептов используйте {@link com.hbm_m.recipe.index.CachedRecipeResolver}
     * (сканит по общему PerManagerCache-списку ModRecipeIndex без копии).
     */
    public static <R extends Recipe<?>> List<R> getAllRecipes(Level level, RecipeType<R> type) {
        return getAllRecipes(level.getRecipeManager(), type);
    }

    /**
     * id → recipe. Возвращается кэшированная (неизменяемая, разделяемая) карта из
     * {@link com.hbm_m.recipe.index.ModRecipeIndex} — без перестройки LinkedHashMap на каждый вызов.
     * На 1.21.1 id берётся из {@code holder.id()} (recipe.id ненадёжен — dummy).
     * Заменяет итерации с {@code recipe.getId()} в потребителях.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static <R extends Recipe<?>> Map<ResourceLocation, R> getAllRecipesById(RecipeManager manager, RecipeType<R> type) {
        // Cached shared map from the central index (rebuilt only on reload/sync/tag events or
        // a genuine recipe-count change) — callers must treat it as unmodifiable.
        return (Map<ResourceLocation, R>) com.hbm_m.recipe.index.ModRecipeIndex.of(manager).getByIdMap(type);
    }

    /** Удобная обёртка: {@code getAllRecipesById(level.getRecipeManager(), type)}. */
    public static <R extends Recipe<?>> Map<ResourceLocation, R> getAllRecipesById(Level level, RecipeType<R> type) {
        return getAllRecipesById(level.getRecipeManager(), type);
    }

    /**
     * Vanilla-поиск рецепта по одному входному слоту (SMELTING/CUTTING и т.п.).
     * Заменяет {@code manager.getRecipeFor(type, new SimpleContainer(input), level)} в потребителях:
     * на 1.21.1 нужен {@code SingleRecipeInput}, а результат завёрнут в {@code RecipeHolder}.
     */
    @SuppressWarnings("unchecked")
    public static <R extends Recipe<?>> Optional<R> getRecipeFor(Level level, RecipeType<R> type, ItemStack input) {
        //? if < 1.21.1 {
        return (Optional<R>) (Object) level.getRecipeManager().getRecipeFor((RecipeType) type, new net.minecraft.world.SimpleContainer(input), level);
        //?} else {
        /*return ((Optional<net.minecraft.world.item.crafting.RecipeHolder<R>>) (Object)
                level.getRecipeManager().getRecipeFor((RecipeType) type, new net.minecraft.world.item.crafting.SingleRecipeInput(input), level))
                .map(RecipeHooks::unwrap);
        *///?}
    }

    /**
     * {@code RecipeManager.byKey(id)}, развёрнутый из {@code Optional<RecipeHolder>} на 1.21.1.
     */
    @SuppressWarnings("unchecked")
    public static Optional<Recipe<?>> getRecipeByKey(RecipeManager manager, ResourceLocation id) {
        //? if < 1.21.1 {
        return (Optional<Recipe<?>>) (Object) manager.byKey(id);
        //?} else {
        /*return ((Optional<net.minecraft.world.item.crafting.RecipeHolder<?>>) (Object) manager.byKey(id)).map(RecipeHooks::unwrap);
        *///?}
    }

    /**
     * Поиск vanilla-крафтового рецепта (RecipeType.CRAFTING) по сетке из {@link
     * com.hbm_m.util.SimpleCraftingContainer}: на 1.21.1 нужен {@code CraftingInput},
     * а результат завёрнут в {@code RecipeHolder}.
     */
    @SuppressWarnings("unchecked")
    public static Optional<net.minecraft.world.item.crafting.CraftingRecipe> getCraftingRecipeFor(
            Level level, com.hbm_m.util.SimpleCraftingContainer grid) {
        //? if < 1.21.1 {
        return (Optional<net.minecraft.world.item.crafting.CraftingRecipe>) (Object)
                level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level);
        //?} else {
        /*return ((Optional<net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.CraftingRecipe>>) (Object)
                level.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid.toCraftingInput(), level))
                .map(RecipeHooks::unwrap);
        *///?}
    }

    /**
     * Alle Werkbankrezepte, die auf dieses Gitter passen - nicht nur das erste. Der Autocrafter
     * braucht die ganze Liste, um mit dem Rechtsklick durchblaettern zu koennen.
     */
    @SuppressWarnings("unchecked")
    public static java.util.List<net.minecraft.world.item.crafting.CraftingRecipe> getAllCraftingRecipesFor(
            Level level, com.hbm_m.util.SimpleCraftingContainer grid) {

        java.util.List<net.minecraft.world.item.crafting.CraftingRecipe> out = new java.util.ArrayList<>();

        //? if < 1.21.1 {
        for (net.minecraft.world.item.crafting.CraftingRecipe recipe :
                level.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)) {
            if (recipe.matches(grid, level)) out.add(recipe);
        }
        //?} else {
        /*var input = grid.toCraftingInput();
        for (var holder : level.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)) {
            if (holder.value().matches(input, level)) out.add(unwrap(holder));
        }
        *///?}

        return out;
    }

    /** {@code CraftingRecipe.getRemainingItems} mit versionsuebergreifender Eingabe. */
    public static net.minecraft.core.NonNullList<net.minecraft.world.item.ItemStack> getRemainingItemsCrafting(
            net.minecraft.world.item.crafting.CraftingRecipe recipe,
            com.hbm_m.util.SimpleCraftingContainer grid) {
        //? if < 1.21.1 {
        return recipe.getRemainingItems(grid);
        //?} else {
        /*return recipe.getRemainingItems(grid.toCraftingInput());
        *///?}
    }

    /** {@code CraftingRecipe.matches} mit versionsuebergreifender Eingabe. */
    public static boolean craftingMatches(net.minecraft.world.item.crafting.CraftingRecipe recipe,
                                          com.hbm_m.util.SimpleCraftingContainer grid, Level level) {
        //? if < 1.21.1 {
        return recipe.matches(grid, level);
        //?} else {
        /*return recipe.matches(grid.toCraftingInput(), level);
        *///?}
    }

    /** {@code CraftingRecipe.assemble} с кросс-версионным входом (Container vs CraftingInput). */
    public static ItemStack assembleCrafting(net.minecraft.world.item.crafting.CraftingRecipe recipe,
                                             com.hbm_m.util.SimpleCraftingContainer grid, Level level) {
        //? if < 1.21.1 {
        return recipe.assemble(grid, level.registryAccess());
        //?} else {
        /*return recipe.assemble(grid.toCraftingInput(), level.registryAccess());
        *///?}
    }

    /**
     * Reverse-lookup id рецепта по ссылке — O(1) через кэшированную карту byRecipe
     * в {@link com.hbm_m.recipe.index.ModRecipeIndex} (IdentityHashMap, строится в build()).
     * getById отображает только id→recipe и не может дать обратное соответствие.
     *
     * <p>Drop-in замена для {@code recipe.getId()}. Для редких UI/модульных вызовов;
     * в per-tick hot-loop кэшируйте результат или итерируйте id-карту напрямую.
     */
    public static <R extends Recipe<?>> ResourceLocation recipeId(RecipeManager manager, RecipeType<R> type, R recipe) {
        if (recipe == null) return null;
        return com.hbm_m.recipe.index.ModRecipeIndex.of(manager).getIdOf(type, recipe);
    }
}