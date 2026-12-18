package com.hbm_m.platform.recipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;

//? if < 1.21.1 {
import net.minecraft.world.Container;
import net.minecraft.core.RegistryAccess;
//?} else {
/*import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.core.HolderLookup;
*///?}

public abstract class PlatformRecipe implements net.minecraft.world.item.crafting.Recipe<
        //? if < 1.21.1 {
        Container//?} else {
        /*RecipeInput*///?}
        > {

    protected ResourceLocation id;

    public PlatformRecipe(ResourceLocation id) {
        this.id = id;
    }

    /**
     * Кросс-версионный доступ к id рецепта: в 1.21.1 ванильный {@code Recipe#getId()}
     * удалён (id живёт в RecipeHolder), поэтому общий код зовёт этот метод.
     *
     * <p>На 1.21.1 сериализатор декодирует рецепт с dummy-id ({@code minecraft:dummy});
     * реальный id инжектируется сюда при разворачивании {@code RecipeHolder}
     * ({@code RecipeHooks}/{@code ModRecipeIndex}) — только для {@code PlatformRecipe}.
     */
    public ResourceLocation getRecipeId() {
        return id;
    }

    /** Инъекция реального id из RecipeHolder (1.21.1). Публичный для ModRecipeIndex (др. пакет). */
    public void setRecipeId(ResourceLocation id) {
        // field is final on 1.20.1 semantics; on 1.21.1 the dummy id must be replaceable
        //? if >= 1.21.1 {
        /*this.id = id;
        *///?}
    }
    public abstract boolean matchesRecipe(RecipeInputWrapper input, Level level);
    public abstract ItemStack assembleSafe();
    public abstract ItemStack getResultItemSafe();

    //? if < 1.21.1 {
    
    @Override
    public boolean matches(@NotNull Container container, @NotNull Level level) {
        return matchesRecipe(new RecipeInputWrapper(container), level);
    }

    @Override
    public @NotNull ItemStack assemble(@NotNull Container container, @NotNull RegistryAccess registryAccess) {
        return assembleSafe();
    }

    @Override
    public @NotNull ItemStack getResultItem(@NotNull RegistryAccess registryAccess) {
        return getResultItemSafe();
    }

    @Override
    public @NotNull ResourceLocation getId() {
        return id;
    }
    //?} elif <26.1 {
    /*@Override
    public boolean matches(@NotNull RecipeInput input, @NotNull Level level) {
        return matchesRecipe(new RecipeInputWrapper(input), level);
    }

    @Override
    public @NotNull ItemStack assemble(@NotNull RecipeInput input, @NotNull HolderLookup.Provider provider) {
        return assembleSafe();
    }

    @Override
    public @NotNull ItemStack getResultItem(@NotNull HolderLookup.Provider provider) {
        return getResultItemSafe();
    }
    *///?} else {
    /*// 26.x: assemble ohne Provider, kein getResultItem/canCraftInDimensions mehr, dafür Rezeptbuch-Metadaten.
    // RecipeSerializer ist ein finaler Record -> die Rezeptklassen liefern ihren PlatformRecipeSerializer über
    // getLegacySerializer() (Regel mc26_recipe_serializer), hier wird daraus der registrierte Vanilla-Serializer.
    @Override
    public boolean matches(@NotNull RecipeInput input, @NotNull Level level) {
        return matchesRecipe(new RecipeInputWrapper(input), level);
    }

    @Override
    public @NotNull ItemStack assemble(@NotNull RecipeInput input) {
        return assembleSafe();
    }

    /^* RecipeHolder#id() ist in 26.x ein ResourceKey. ^/
    public void setRecipeId(net.minecraft.resources.ResourceKey<?> key) {
        setRecipeId(key.identifier());
    }

    /^* Alter Zugriff (1.21.1) für Mod-Code; Vanilla fragt ihn nicht mehr ab. ^/
    public @NotNull ItemStack getResultItem(@NotNull HolderLookup.Provider provider) {
        return getResultItemSafe();
    }

    /^* Maschinenrezepte erscheinen nicht im Rezeptbuch. ^/
    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean showNotification() {
        return false;
    }

    @Override
    public @NotNull String group() {
        return "";
    }

    @Override
    public net.minecraft.world.item.crafting.PlacementInfo placementInfo() {
        return net.minecraft.world.item.crafting.PlacementInfo.NOT_PLACEABLE;
    }

    @Override
    public net.minecraft.world.item.crafting.RecipeBookCategory recipeBookCategory() {
        return net.minecraft.world.item.crafting.RecipeBookCategories.CRAFTING_MISC;
    }

    /^* 1.21.1 {@code Recipe#getIngredients()}: in 26.x entfernt (placementInfo); bleibt für JEI/Mod-Code als eigene Methode. ^/
    public net.minecraft.core.NonNullList<net.minecraft.world.item.crafting.Ingredient> getIngredients() {
        return net.minecraft.core.NonNullList.create();
    }

    // Alte Haken (1.21.1) für Mod-Code; Vanilla fragt sie in 26.x nicht mehr ab.
    public String getGroup() {
        return "";
    }

    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    /^* PlatformRecipeSerializer (Regelfall) oder ein Vanilla-RecipeSerializer; Object, weil die Regel beide Fälle abdeckt. ^/
    public abstract Object getLegacySerializer();

    public abstract net.minecraft.world.item.crafting.RecipeType<?> getLegacyType();

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public final net.minecraft.world.item.crafting.RecipeSerializer<? extends net.minecraft.world.item.crafting.Recipe<RecipeInput>> getSerializer() {
        return (net.minecraft.world.item.crafting.RecipeSerializer) toVanillaSerializer(getLegacySerializer());
    }

    /^* Wandelt das Ergebnis von getLegacySerializer() in den registrierten Vanilla-Serializer. ^/
    public static net.minecraft.world.item.crafting.RecipeSerializer<?> toVanillaSerializer(Object serializer) {
        return serializer instanceof PlatformRecipeSerializer<?> platform
                ? platform.vanilla()
                : (net.minecraft.world.item.crafting.RecipeSerializer<?>) serializer;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @Override
    public final net.minecraft.world.item.crafting.RecipeType<? extends net.minecraft.world.item.crafting.Recipe<RecipeInput>> getType() {
        return (net.minecraft.world.item.crafting.RecipeType) getLegacyType();
    }
    *///?}

    //? if <26.1 {
    /** Maschinenrezepte erscheinen nicht im Rezeptbuch (sonst "Unknown recipe category" je Rezept). */
    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }
    //?}
}