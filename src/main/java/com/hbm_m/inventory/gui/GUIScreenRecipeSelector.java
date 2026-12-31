package com.hbm_m.inventory.gui;
import com.hbm_m.client.GuiCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import com.hbm_m.api.fluids.FluidLocalization;
import com.hbm_m.blockentity.machines.MachineAdvancedAssemblerBlockEntity;
import com.hbm_m.blockentity.machines.MachineChemicalFactoryBlockEntity;
import com.hbm_m.blockentity.machines.MachineCrucibleBlockEntity;
import com.hbm_m.inventory.material.MaterialStack;
import com.hbm_m.item.material.MaterialShape;
import com.hbm_m.item.material.ModMaterialItems;
import com.hbm_m.item.material.ModMaterials;
import com.hbm_m.network.SetCrucibleRecipeC2SPacket;
import com.hbm_m.recipe.MoltenAlloyRecipe;
import com.hbm_m.blockentity.machines.MachineChemicalPlantBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionTorusBlockEntity;
import com.hbm_m.blockentity.machines.fusion.FusionPlasmaForgeBlockEntity;
import com.hbm_m.recipe.PlasmaForgeRecipe;
import com.hbm_m.recipe.FusionRecipe;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.network.ModPacketHandler;
import com.hbm_m.network.SetAssemblerRecipeC2SPacket;
import com.hbm_m.network.SetChemFactoryRecipeC2SPacket;
import com.hbm_m.network.SetChemPlantRecipeC2SPacket;
import com.hbm_m.network.SetFusionRecipeC2SPacket;
import com.hbm_m.network.SetPlasmaForgeRecipeC2SPacket;
import com.hbm_m.recipe.AssemblerRecipe;
import com.hbm_m.recipe.ChemicalPlantRecipe;
import com.hbm_m.platform.recipe.RecipeHooks;

import com.hbm_m.item.liquids.ItemFluidTank;
import dev.architectury.fluid.FluidStack;
import dev.architectury.hooks.fluid.FluidStackHooks;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

public class GUIScreenRecipeSelector extends Screen {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            RefStrings.MODID, "textures/gui/processing/gui_recipe_selector.png");

    
    public static final String NULL_SELECTION = "null";
    
    private final int xSize = 176;
    private final int ySize = 132;
    private int guiLeft;
    private int guiTop;
    
    private EditBox searchBox;
    private int pageIndex = 0;
    private int pageCount;
    
    private final List<RecipeEntry> allRecipes = new ArrayList<>();
    private List<RecipeEntry> filteredRecipes = new ArrayList<>();
    
    private final BlockPos machinePos;
    private final Screen parentScreen;
    private ItemStack lastFolderStack = ItemStack.EMPTY;
    
    private ResourceLocation selectedRecipe = null;

    @Nullable
    private MachineAdvancedAssemblerBlockEntity assembler;

    @Nullable
    private MachineChemicalPlantBlockEntity chemicalPlant;

    @Nullable
    private FusionTorusBlockEntity fusionTorus;

    @Nullable
    private FusionPlasmaForgeBlockEntity plasmaForge;

    @Nullable
    private MachineCrucibleBlockEntity crucible;

    @Nullable
    private com.hbm_m.blockentity.machines.MachinePUREXBlockEntity purex;
    @Nullable
    private com.hbm_m.blockentity.machines.MachineSuperComputerBlockEntity supercomputer;
    @Nullable
    private com.hbm_m.blockentity.machines.MachineRockMillBlockEntity rockMill;
    private com.hbm_m.blockentity.machines.MachinePrecAssBlockEntity precass;
    @Nullable
    private com.hbm_m.blockentity.machines.MachineChemicalFactoryBlockEntity chemFactory;
    /** Montagefabrik: vier Felder, Rezeptwahl je Modul (Original GUIMachineAssemblyFactory). */
    private com.hbm_m.blockentity.machines.MachineAssemblyFactoryBlockEntity assemFactory;
    /** Modulindex der Chemiefabrik (Original openSelector(..., index, ...)). */
    private final int moduleIndex;

    private record RecipeEntry(ResourceLocation id, ItemStack icon, @Nullable net.minecraft.world.item.crafting.Recipe<?> recipe) {}

    static ItemStack chemicalIcon(@Nullable ChemicalPlantRecipe recipe) {
        ItemStack icon = recipe == null ? ItemStack.EMPTY : recipe.getResultItemSafe();
        return icon.isEmpty() ? new ItemStack(com.hbm_m.item.ModItems.TEMPLATE_FOLDER.get()) : icon;
    }

    @Nullable
    private static FluidStack fluidIcon(@Nullable net.minecraft.world.item.crafting.Recipe<?> recipe, ItemStack icon) {
        if (recipe instanceof ChemicalPlantRecipe chemical) return chemical.getFluidIcon(icon);
        // AssemblyMachineRecipes sets an explicit fluid icon for unpacking only.
        if (recipe instanceof AssemblerRecipe assembler && !assembler.getFluidOutputs().isEmpty()
                && icon.is(com.hbm_m.item.ModItems.FLUID_PACK_EMPTY.get())) {
            return assembler.getFluidOutputs().get(0);
        }
        return null;
    }

    static Component recipeName(AssemblerRecipe recipe) {
        return recipeName(recipe, recipe.getResultItemSafe());
    }

    private static Component recipeName(@Nullable net.minecraft.world.item.crafting.Recipe<?> recipe, ItemStack icon) {
        FluidStack fluid = fluidIcon(recipe, icon);
        return fluid == null ? icon.getHoverName() : ItemFluidTank.fluidName(fluid.getFluid());
    }

    static void renderRecipeIcon(GuiGraphics graphics, @Nullable net.minecraft.world.item.crafting.Recipe<?> recipe,
                                 ItemStack icon, int x, int y) {
        FluidStack fluid = fluidIcon(recipe, icon);
        if (fluid != null) {
            com.hbm_m.client.gui.FluidGuiRendering.renderFluidIcon(graphics, fluid, x, y, 16, 16);
        } else {
            graphics.renderItem(icon, x, y);
        }
    }

    private static boolean matchesFluid(List<FluidStack> fluids, String query) {
        for (FluidStack stack : fluids) {
            if (stack.isEmpty()) continue;
            var fluid = stack.getFluid();
            if (BuiltInRegistries.FLUID.getKey(fluid).toString().contains(query)
                    || ItemFluidTank.fluidName(fluid).getString().toLowerCase(Locale.ROOT).contains(query)) return true;
        }
        return false;
    }

    private static boolean recipeSelectorEntryMatches(RecipeEntry entry, String lowerQuery) {
        if (recipeHeader(entry).getString().toLowerCase(Locale.ROOT).contains(lowerQuery)) {
            return true;
        }
        if (entry.recipe instanceof ChemicalPlantRecipe chemical
                && (matchesFluid(chemical.getFluidInputs(), lowerQuery) || matchesFluid(chemical.getFluidOutputs(), lowerQuery))) return true;
        if (entry.recipe instanceof AssemblerRecipe assembler
                && (matchesFluid(assembler.getFluidInputs(), lowerQuery) || matchesFluid(assembler.getFluidOutputs(), lowerQuery))) return true;
        ResourceLocation rl = entry.id;
        return rl != null && (rl.getPath().toLowerCase(Locale.ROOT).contains(lowerQuery)
                || rl.getNamespace().toLowerCase(Locale.ROOT).contains(lowerQuery));
    }
    
    public GUIScreenRecipeSelector(BlockPos machinePos, ResourceLocation currentRecipe, Screen parentScreen) {
        this(machinePos, currentRecipe, parentScreen, 0);
    }

    public GUIScreenRecipeSelector(BlockPos machinePos, ResourceLocation currentRecipe, Screen parentScreen, int moduleIndex) {
        super(Component.translatable("gui.hbm_m.assembler_recipe_selector"));
        this.moduleIndex = moduleIndex;
        this.machinePos = machinePos;
        this.parentScreen = parentScreen;
        this.selectedRecipe = currentRecipe;
    }

    public GUIScreenRecipeSelector(BlockPos machinePos, int factoryLane, ResourceLocation currentRecipe, Screen parentScreen) {
        this(machinePos, currentRecipe, parentScreen, factoryLane);
    }
    
    @Override
    protected void init() {
        super.init();
        this.guiLeft = (this.width - this.xSize) / 2;
        this.guiTop = (this.height - this.ySize) / 2;

        if (this.allRecipes.isEmpty()) {
            bindMachineContext();
            reloadRecipes();
        }

        this.searchBox = new EditBox(this.font, this.guiLeft + 28, this.guiTop + 111, 102, 12, Component.empty());
        this.searchBox.setMaxLength(32);
        this.searchBox.setResponder(this::onSearch);
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(0xFFFFFF);
        this.searchBox.setFocused(true);
        this.addRenderableWidget(this.searchBox);
    }
    
    private void resetPaging() {
        this.pageIndex = 0;
        this.pageCount = Math.max(0, (int) Math.ceil((this.filteredRecipes.size() - 40) / 8.0));
    }
    
    private void onSearch(String query) {
        filteredRecipes.clear();
        if (query.isEmpty()) {
            filteredRecipes.addAll(allRecipes);
        } else {
            String lowerQuery = query.toLowerCase(Locale.ROOT);
            for (RecipeEntry entry : allRecipes) {
                if (recipeSelectorEntryMatches(entry, lowerQuery)) {
                    filteredRecipes.add(entry);
                }
            }
        }
        resetPaging();
    }
    
    @Override
    public void render(@NotNull GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        GuiCompat.renderFlatBlurredBackground(this, guiGraphics, partialTick);
        drawGuiBackground(guiGraphics, mouseX, mouseY);
        GuiCompat.renderWidgetsOnly(this, guiGraphics, mouseX, mouseY, partialTick);
        renderRecipes(guiGraphics, mouseX, mouseY);
        renderTooltips(guiGraphics, mouseX, mouseY);
    }
    
    private void drawGuiBackground(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.blit(TEXTURE, this.guiLeft, this.guiTop, 0, 0, this.xSize, this.ySize);
        
        if (this.searchBox.isFocused()) {
            guiGraphics.blit(TEXTURE, this.guiLeft + 26, this.guiTop + 108, 0, 132, 106, 16);
        }
        
        // Ховер-эффекты для кнопок
        if (isHovering(mouseX, mouseY, 152, 18, 16, 16)) {
            guiGraphics.blit(TEXTURE, this.guiLeft + 152, this.guiTop + 18, 176, 0, 16, 16);
        }
        if (isHovering(mouseX, mouseY, 152, 36, 16, 16)) {
            guiGraphics.blit(TEXTURE, this.guiLeft + 152, this.guiTop + 36, 176, 16, 16, 16);
        }
        if (isHovering(mouseX, mouseY, 152, 90, 16, 16)) {
            guiGraphics.blit(TEXTURE, this.guiLeft + 152, this.guiTop + 90, 176, 32, 16, 16);
        }
        if (isHovering(mouseX, mouseY, 134, 108, 16, 16)) {
            guiGraphics.blit(TEXTURE, this.guiLeft + 134, this.guiTop + 108, 176, 48, 16, 16);
        }
        if (isHovering(mouseX, mouseY, 8, 108, 16, 16)) {
            guiGraphics.blit(TEXTURE, this.guiLeft + 8, this.guiTop + 108, 176, 64, 16, 16);
        }
        
        // Рамка выбранного рецепта
        for (int i = pageIndex * 8; i < pageIndex * 8 + 40; i++) {
            if (i >= filteredRecipes.size()) break;
            int ind = i - pageIndex * 8;
            RecipeEntry entry = filteredRecipes.get(i);
            if (entry.id.equals(this.selectedRecipe)) {
                guiGraphics.blit(TEXTURE, this.guiLeft + 7 + 18 * (ind % 8),
                        this.guiTop + 17 + 18 * (ind / 8), 192, 0, 18, 18);
            }
        }
    }
    
    private void renderRecipes(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        for (int i = pageIndex * 8; i < pageIndex * 8 + 40; i++) {
            if (i >= filteredRecipes.size()) break;
            int ind = i - pageIndex * 8;
            int col = ind % 8;
            int row = ind / 8;
            int x = this.guiLeft + 8 + 18 * col;
            int y = this.guiTop + 18 + 18 * row;
            RecipeEntry entry = filteredRecipes.get(i);
            renderRecipeIcon(guiGraphics, entry.recipe, entry.icon, x, y);
        }
        
        if (this.selectedRecipe != null) {
            for (RecipeEntry entry : filteredRecipes) {
                if (entry.id.equals(this.selectedRecipe)) {
                    renderRecipeIcon(guiGraphics, entry.recipe, entry.icon, this.guiLeft + 152, this.guiTop + 72);
                    break;
                }
            }
        }
    }
    
    private void renderTooltips(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        // Тултипы для рецептов в сетке
        for (int i = pageIndex * 8; i < pageIndex * 8 + 40; i++) {
            if (i >= this.filteredRecipes.size()) break;
            int ind = i - pageIndex * 8;
            int ix = 7 + 18 * (ind % 8);
            int iy = 17 + 18 * (ind / 8);
            
            if (isHovering(mouseX, mouseY, ix, iy, 18, 18)) {
                RecipeEntry entry = filteredRecipes.get(i);
                List<Component> tooltip = buildTooltip(entry.recipe, entry.icon, entry.id);
                
                com.hbm_m.inventory.gui.element.GUIElements.drawHoveringTextRecipe(guiGraphics, this.font, tooltip, mouseX, mouseY);
                return;
            }
        }
        
        // Тултип для выбранного рецепта
        if (isHovering(mouseX, mouseY, 151, 71, 18, 18) && this.selectedRecipe != null) {
            RecipeEntry entry = filteredRecipes.stream().filter(e -> e.id.equals(this.selectedRecipe)).findFirst().orElse(null);
            if (entry != null) {
                List<Component> tooltip = buildTooltip(entry.recipe, entry.icon, entry.id);
                com.hbm_m.inventory.gui.element.GUIElements.drawHoveringTextRecipe(guiGraphics, this.font, tooltip, mouseX, mouseY);
            }
            return;
        }
        
        if (isHovering(mouseX, mouseY, 152, 90, 16, 16)) {
            guiGraphics.renderTooltip(this.font, Component.literal("Close").withStyle(ChatFormatting.YELLOW),
                    mouseX, mouseY);
        }
        if (isHovering(mouseX, mouseY, 134, 108, 16, 16)) {
            guiGraphics.renderTooltip(this.font, Component.literal("Clear search").withStyle(ChatFormatting.YELLOW),
                    mouseX, mouseY);
        }
        if (isHovering(mouseX, mouseY, 8, 108, 16, 16)) {
            guiGraphics.renderTooltip(this.font, Component.literal("Press ENTER to toggle focus").withStyle(ChatFormatting.ITALIC),
                    mouseX, mouseY);
        }
    }
    
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isHovering((int)mouseX, (int)mouseY, 152, 18, 16, 16)) {
            playClickSound();
            if (this.pageIndex > 0) this.pageIndex--;
            return true;
        }
        
        if (isHovering((int)mouseX, (int)mouseY, 152, 36, 16, 16)) {
            playClickSound();
            if (this.pageIndex < this.pageCount) this.pageIndex++;
            return true;
        }
        
        if (isHovering((int)mouseX, (int)mouseY, 134, 108, 16, 16)) {
            this.searchBox.setValue("");
            this.onSearch("");
            this.searchBox.setFocused(true);
            return true;
        }
        
        for (int i = pageIndex * 8; i < pageIndex * 8 + 40; i++) {
            if (i >= this.filteredRecipes.size()) break;
            int ind = i - pageIndex * 8;
            int ix = 7 + 18 * (ind % 8);
            int iy = 17 + 18 * (ind / 8);
            if (isHovering((int)mouseX, (int)mouseY, ix, iy, 18, 18)) {
                RecipeEntry entry = filteredRecipes.get(i);
                if (!entry.id.equals(selectedRecipe)) {
                    this.selectedRecipe = entry.id;
                } else {
                    this.selectedRecipe = null;
                }
                playClickSound();
                return true;
            }
        }
        
        if (isHovering((int)mouseX, (int)mouseY, 151, 71, 18, 18)) {
            if (this.selectedRecipe != null) {
                this.selectedRecipe = null;
                playClickSound();
                return true;
            }
        }
        
        if (isHovering((int)mouseX, (int)mouseY, 152, 90, 16, 16)) {
            applySelection();
            return true;
        }
        
        return super.mouseClicked(mouseX, mouseY, button);
    }
    
    //? if < 1.21.1 {
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        if (delta > 0 && pageIndex > 0) {
            pageIndex--;
        } else if (delta < 0 && pageIndex < pageCount) {
            pageIndex++;
        }
        return true;
    }
    //?} else {
    /*// 1.21.1: mouseScrolled получил 4-й параметр (horizontal scroll) — передаём 0.0.
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double delta = scrollY;
        if (delta > 0 && pageIndex > 0) {
            pageIndex--;
        } else if (delta < 0 && pageIndex < pageCount) {
            pageIndex++;
        }
        return true;
    }
    *///?}
    
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257) {
            this.searchBox.setFocused(!this.searchBox.isFocused());
            return true;
        }
        
        if (keyCode == 265) pageIndex--;
        if (keyCode == 264) pageIndex++;
        if (keyCode == 266) pageIndex -= 5;
        if (keyCode == 267) pageIndex += 5;
        if (keyCode == 268) pageIndex = 0;
        if (keyCode == 269) pageIndex = pageCount;
        pageIndex = Math.max(0, Math.min(pageIndex, pageCount));
        
        if (keyCode == 256) {
            applySelection();
            return true;
        }
        
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
    
    private void applySelection() {
        if (assembler != null) {
            ModPacketHandler.sendToServer(ModPacketHandler.SET_ASSEMBLER_RECIPE,
                new SetAssemblerRecipeC2SPacket(machinePos, selectedRecipe));
        } else if (chemicalPlant != null || purex != null || supercomputer != null || rockMill != null || precass != null || chemFactory != null || assemFactory != null) {
            ModPacketHandler.sendToServer(ModPacketHandler.SET_CHEM_RECIPE,
                new SetChemPlantRecipeC2SPacket(machinePos, selectedRecipe, moduleIndex));
        } else if (crucible != null) {
            // Порт receiveControl: "null" или строка-id рецепта
            SetCrucibleRecipeC2SPacket.sendToServer(machinePos,
                selectedRecipe == null ? "null" : selectedRecipe.toString());
        } else if (fusionTorus != null) {
            ModPacketHandler.sendToServer(ModPacketHandler.SET_FUSION_RECIPE,
                new SetFusionRecipeC2SPacket(machinePos, selectedRecipe));
        } else if (plasmaForge != null) {
            ModPacketHandler.sendToServer(ModPacketHandler.SET_PLASMA_FORGE_RECIPE,
                new SetPlasmaForgeRecipeC2SPacket(machinePos, selectedRecipe));
        }
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parentScreen);
        }
    }
    
    @Override
    public void onClose() {
        applySelection();
    }
    
    @Override
    public boolean isPauseScreen() {
        return false;
    }
    
    private boolean isHovering(int mouseX, int mouseY, int x, int y, int width, int height) {
        return mouseX >= guiLeft + x && mouseX < guiLeft + x + width &&
                mouseY >= guiTop + y && mouseY < guiTop + y + height;
    }
    
    private void playClickSound() {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(
                    net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                            net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    @Override
    public void tick() {
        super.tick();
        
        // Проверяем изменение папки blueprint на клиенте (и у ассемблера, и у химзавода, и у фабрики)
        if (this.minecraft != null && this.minecraft.level != null) {
            bindMachineContext();
            ItemStack currentFolder = ItemStack.EMPTY;
            if (assembler != null) {
                currentFolder = assembler.getBlueprintFolder();
            } else if (chemicalPlant != null) {
                currentFolder = chemicalPlant.getBlueprintFolder();
            } else if (supercomputer != null) {
                currentFolder = supercomputer.getBlueprintFolder();
            } else if (rockMill != null) {
                currentFolder = rockMill.getBlueprintFolder();
            } else if (purex != null) {
                currentFolder = purex.getBlueprintFolder();
            } else if (precass != null) {
                currentFolder = precass.getBlueprintFolder();
            } else if (chemFactory != null) {
                currentFolder = chemFactory.getBlueprintFolder(moduleIndex);
            } else if (assemFactory != null) {
                currentFolder = assemFactory.getBlueprintFolder(moduleIndex);
            }

            if (!ItemStack.matches(lastFolderStack, currentFolder)) {
                this.lastFolderStack = currentFolder.copy();
                reloadRecipes();
            }
        }
    }

    private void reloadRecipes() {
        this.allRecipes.clear();
        this.filteredRecipes.clear();
        
        if (this.minecraft != null && this.minecraft.level != null) {
            bindMachineContext();

            if (assembler != null) {
                List<AssemblerRecipe> available = assembler.getAvailableRecipes();
                List<RecipeEntry> poolRecipes = new ArrayList<>();
                List<RecipeEntry> baseRecipes = new ArrayList<>();

                for (AssemblerRecipe recipe : available) {
                    ItemStack icon = recipe.getResultItem(this.minecraft.level.registryAccess());
                    RecipeEntry entry = new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), AssemblerRecipe.Type.INSTANCE, recipe), icon, recipe);
                    if (recipe.getBlueprintPool() != null && !recipe.getBlueprintPool().isEmpty()) {
                        poolRecipes.add(entry);
                    } else {
                        baseRecipes.add(entry);
                    }
                }

                allRecipes.addAll(poolRecipes);
                allRecipes.addAll(baseRecipes);
            } else if (chemicalPlant != null) {
                List<ChemicalPlantRecipe> available = chemicalPlant.getAvailableRecipes();
                for (ChemicalPlantRecipe recipe : available) {
                    ItemStack icon = chemicalIcon(recipe);
                    allRecipes.add(new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), ChemicalPlantRecipe.Type.INSTANCE, recipe), icon, recipe));
                }
            } else if (assemFactory != null) {
                List<RecipeEntry> poolRecipes = new ArrayList<>();
                List<RecipeEntry> baseRecipes = new ArrayList<>();
                for (AssemblerRecipe recipe : assemFactory.getAvailableRecipes(moduleIndex)) {
                    ItemStack icon = recipe.getResultItem(this.minecraft.level.registryAccess());
                    RecipeEntry entry = new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), AssemblerRecipe.Type.INSTANCE, recipe), icon, recipe);
                    if (recipe.getBlueprintPool() != null && !recipe.getBlueprintPool().isEmpty()) poolRecipes.add(entry);
                    else baseRecipes.add(entry);
                }
                allRecipes.addAll(poolRecipes);
                allRecipes.addAll(baseRecipes);
            } else if (chemFactory != null) {
                for (ChemicalPlantRecipe recipe : chemFactory.getAvailableRecipes(moduleIndex)) {
                    ItemStack icon = chemicalIcon(recipe);
                    allRecipes.add(new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), ChemicalPlantRecipe.Type.INSTANCE, recipe), icon, recipe));
                }
            } else if (crucible != null) {
                // Рецепты сплавов тигля: иконка = предмет первого выхода (как getIcon() в оригинале)
                for (MoltenAlloyRecipe recipe : RecipeHooks.getAllRecipes(this.minecraft.level, MoltenAlloyRecipe.Type.INSTANCE)) {
                    ItemStack icon = crucibleRecipeIcon(recipe);
                    ResourceLocation id = RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), MoltenAlloyRecipe.Type.INSTANCE, recipe);
                    allRecipes.add(new RecipeEntry(id, icon, recipe));
                }
            } else if (precass != null) {
                for (com.hbm_m.recipe.PrecAssRecipe recipe : precass.getAvailableRecipes()) {
                    ItemStack icon = recipe.getResultItemSafe();
                    if (icon.isEmpty()) icon = new ItemStack(com.hbm_m.item.ModItems.TEMPLATE_FOLDER.get());
                    allRecipes.add(new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), com.hbm_m.recipe.PrecAssRecipe.Type.INSTANCE, recipe), icon, recipe));
                }
            } else if (rockMill != null) {
                for (com.hbm_m.recipe.RockMillRecipe recipe : rockMill.getAvailableRecipes()) {
                    ItemStack icon = recipe.getResultItem(this.minecraft.level.registryAccess());
                    if (icon.isEmpty()) icon = new ItemStack(com.hbm_m.item.ModItems.TEMPLATE_FOLDER.get());
                    allRecipes.add(new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), com.hbm_m.recipe.RockMillRecipe.Type.INSTANCE, recipe), icon, recipe));
                }
            } else if (supercomputer != null) {
                for (com.hbm_m.recipe.SuperComputerRecipe recipe : supercomputer.getAvailableRecipes()) {
                    ItemStack icon = recipe.getResultItem(this.minecraft.level.registryAccess());
                    if (icon.isEmpty()) icon = new ItemStack(com.hbm_m.item.ModItems.TEMPLATE_FOLDER.get());
                    allRecipes.add(new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), com.hbm_m.recipe.SuperComputerRecipe.Type.INSTANCE, recipe), icon, recipe));
                }
            } else if (purex != null) {
                for (com.hbm_m.recipe.PurexRecipe recipe : purex.getAvailableRecipes()) {
                    ItemStack icon = recipe.getResultItem(this.minecraft.level.registryAccess());
                    if (icon.isEmpty()) icon = new ItemStack(com.hbm_m.item.ModItems.TEMPLATE_FOLDER.get());
                    allRecipes.add(new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), com.hbm_m.recipe.PurexRecipe.Type.INSTANCE, recipe), icon, recipe));
                }
            } else if (fusionTorus != null) {
                for (FusionRecipe recipe : FusionTorusBlockEntity.getAllRecipes(this.minecraft.level)) {
                    ItemStack icon = recipe.getResultItem(this.minecraft.level.registryAccess());
                    if (icon.isEmpty()) icon = new ItemStack(com.hbm_m.item.ModItems.TEMPLATE_FOLDER.get());
                    allRecipes.add(new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), FusionRecipe.Type.INSTANCE, recipe), icon, recipe));
                }
            } else if (plasmaForge != null) {
                for (PlasmaForgeRecipe recipe : FusionPlasmaForgeBlockEntity.getAllRecipes(this.minecraft.level)) {
                    ItemStack icon = recipe.getResultItem(this.minecraft.level.registryAccess());
                    if (icon.isEmpty()) icon = new ItemStack(com.hbm_m.item.ModItems.TEMPLATE_FOLDER.get());
                    allRecipes.add(new RecipeEntry(RecipeHooks.recipeId(this.minecraft.level.getRecipeManager(), PlasmaForgeRecipe.Type.INSTANCE, recipe), icon, recipe));
                }
            }

            if (this.searchBox != null && !this.searchBox.getValue().isEmpty()) {
                onSearch(this.searchBox.getValue());
            } else {
                this.filteredRecipes.addAll(this.allRecipes);
            }

            resetPaging();
        }
    }

    private void bindMachineContext() {
        if (this.minecraft == null || this.minecraft.level == null) return;
        BlockEntity be = this.minecraft.level.getBlockEntity(this.machinePos);
        this.purex = be instanceof com.hbm_m.blockentity.machines.MachinePUREXBlockEntity p ? p : null;
        this.supercomputer = be instanceof com.hbm_m.blockentity.machines.MachineSuperComputerBlockEntity sc ? sc : null;
        this.rockMill = be instanceof com.hbm_m.blockentity.machines.MachineRockMillBlockEntity rm ? rm : null;
        this.precass = be instanceof com.hbm_m.blockentity.machines.MachinePrecAssBlockEntity pa ? pa : null;
        this.chemFactory = be instanceof com.hbm_m.blockentity.machines.MachineChemicalFactoryBlockEntity cf ? cf : null;
        this.assemFactory = be instanceof com.hbm_m.blockentity.machines.MachineAssemblyFactoryBlockEntity af ? af : null;
        this.crucible = be instanceof MachineCrucibleBlockEntity cr ? cr : null;
        if (be instanceof MachineAdvancedAssemblerBlockEntity a) {
            this.assembler = a;
            this.chemicalPlant = null;
            this.fusionTorus = null;
            this.plasmaForge = null;
        } else if (be instanceof MachineChemicalPlantBlockEntity c) {
            this.assembler = null;
            this.chemicalPlant = c;
            this.fusionTorus = null;
            this.plasmaForge = null;
        } else if (be instanceof FusionTorusBlockEntity t) {
            this.assembler = null;
            this.chemicalPlant = null;
            this.fusionTorus = t;
            this.plasmaForge = null;
        } else if (be instanceof FusionPlasmaForgeBlockEntity f) {
            this.assembler = null;
            this.chemicalPlant = null;
            this.fusionTorus = null;
            this.plasmaForge = f;
        } else {
            this.assembler = null;
            this.chemicalPlant = null;
            this.fusionTorus = null;
            this.plasmaForge = null;
        }
    }

    /** Иконка рецепта сплава — предмет первого выхода (отливка или слиток), либо папка шаблонов. */
    public static ItemStack crucibleRecipeIcon(MoltenAlloyRecipe recipe) {
        ResourceLocation id = recipe.getRecipeId();
        if (id != null) {
            String path = id.getPath();
            if (path.endsWith("hematite")) return new ItemStack(com.hbm_m.block.ModBlocks.STONE_RESOURCE_HEMATITE.get());
            if (path.endsWith("malachite")) return new ItemStack(com.hbm_m.block.ModBlocks.STONE_RESOURCE_MALACHITE.get());
        }

        for (MaterialStack out : recipe.getOutputs()) {
            if (out.type == com.hbm_m.inventory.material.MaterialType.SLAG) continue;
            ModMaterials mat = ModMaterials.byId(out.type.name);
            if (mat != null) {
                Item ingot = ModMaterialItems.item(mat, MaterialShape.INGOT);
                if (ingot != null) return new ItemStack(ingot);
                if (mat == ModMaterials.IRON) return new ItemStack(net.minecraft.world.item.Items.IRON_INGOT);
                if (mat == ModMaterials.GOLD) return new ItemStack(net.minecraft.world.item.Items.GOLD_INGOT);
                if (mat == ModMaterials.COPPER) return new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT);
            }
            ItemStack plate = out.type.getCastPlate(1);
            if (plate != null && !plate.isEmpty()) return plate;
        }
        return new ItemStack(com.hbm_m.item.ModItems.TEMPLATE_FOLDER.get());
    }

    /** Человекочитаемое имя рецепта — по иконке (порт getIcon().getDisplayName). */
    public static Component recipeName(MoltenAlloyRecipe recipe) {
        return crucibleRecipeIcon(recipe).getHoverName();
    }

    /** Порт GenericRecipe.print: строки входов/выходов для тултипа. */
    public static void recipePrint(MoltenAlloyRecipe recipe, List<Component> tooltip) {
        appendCrucibleTooltip(recipe, tooltip);
    }

    /** Локализованное имя материала — предмет-слиток, иначе ключ material.hbm_m.* (все значения реестра). */
    public static Component materialNameOf(MaterialStack stack) {
        ModMaterials mat = ModMaterials.byId(stack.type.name);
        if (mat != null) {
            Item item = ModMaterialItems.item(mat, MaterialShape.INGOT);
            if (item == null) item = ModMaterialItems.item(mat, MaterialShape.POWDER);
            if (item != null) return item.getName(ItemStack.EMPTY);
        }
        return Component.translatable("material.hbm_m." + stack.type.name);
    }

    /** Заголовок тултипа: локализованное имя рецепта (оригинал "crucible.<name>"), фоллбек — иконка. */
    private static Component recipeHeader(RecipeEntry entry) {
        if (entry.recipe instanceof ChemicalPlantRecipe && entry.id != null
                && entry.id.getNamespace().equals(RefStrings.MODID) && entry.id.getPath().startsWith("chemplant/")) {
            String key = "chem." + entry.id.getPath().substring("chemplant/".length());
            if (com.hbm_m.client.GuiCompat.hasTranslation(key)) return Component.translatable(key);
        }
        if (entry.id != null && entry.id.getPath().startsWith("molten_alloy/")) {
            String key = "crucible." + entry.id.getPath().substring("molten_alloy/".length());
            if (com.hbm_m.client.GuiCompat.hasTranslation(key)) {
                return Component.translatable(key).withStyle(ChatFormatting.YELLOW);
            }
        }
        return recipeName(entry.recipe, entry.icon);
    }

    /** Порт CrucibleRecipe.print: header (shift → internal), duration, входы/выходы (shift → mB). */
    private static void appendCrucibleTooltip(MoltenAlloyRecipe recipe, List<Component> tooltip) {
        boolean shift = net.minecraft.client.gui.screens.Screen.hasShiftDown();
        if (shift) {
            tooltip.add(Component.literal("Internal: " + recipe.getRecipeId().getPath())
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.translatable("gui.recipe.duration").append(": ")
                .append(Component.literal(String.format(Locale.ROOT, "%.2fs", recipe.getFrequency() / 20.0)))
                .withStyle(ChatFormatting.RED));

        tooltip.add(Component.translatable("gui.recipe.input").withStyle(ChatFormatting.BOLD));
        for (MaterialStack in : recipe.getInputs()) {
            tooltip.add(materialNameOf(in).copy().withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                    .append(com.hbm_m.item.material.ScrapItem.formatAmount(in.amount, shift)));
        }
        tooltip.add(Component.translatable("gui.recipe.output").withStyle(ChatFormatting.BOLD));
        for (MaterialStack out : recipe.getOutputs()) {
            tooltip.add(materialNameOf(out).copy().withStyle(ChatFormatting.GRAY)
                    .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                    .append(com.hbm_m.item.material.ScrapItem.formatAmount(out.amount, shift)));
        }
    }

    /** Строит полный тултип рецепта (заголовок + параметры/входы/выходы) для экранов машин. */
    public static List<Component> buildTooltip(@Nullable net.minecraft.world.item.crafting.Recipe<?> recipe,
                                             ItemStack icon, @Nullable ResourceLocation recipeId) {
        List<Component> tooltip = new ArrayList<>();
        Component title = !icon.isEmpty() ? recipeHeader(new RecipeEntry(recipeId, icon, recipe))
                : Component.literal(recipeId != null ? recipeId.getPath() : "Recipe");
        tooltip.add(title.copy().withStyle(ChatFormatting.YELLOW));
        if (recipe instanceof ChemicalPlantRecipe && recipeId != null && Screen.hasShiftDown()) {
            tooltip.add(Component.literal(recipeId.toString()).withStyle(ChatFormatting.DARK_GRAY));
        }
        appendRecipeTooltipLines(recipe, tooltip);
        return tooltip;
    }

    private static void appendRecipeTooltipLines(@Nullable net.minecraft.world.item.crafting.Recipe<?> recipe, List<Component> tooltip) {
        if (recipe == null) return;

        if (recipe instanceof MoltenAlloyRecipe moltenAlloy) {
            tooltip.add(Component.empty());
            appendCrucibleTooltip(moltenAlloy, tooltip);
            return;
        }
        if (recipe instanceof AssemblerRecipe assemblerRecipe) {
            String pool = assemblerRecipe.getBlueprintPool();
            if (pool != null && !pool.isEmpty()) {
                tooltip.add(Component.empty());
                tooltip.add(Component.translatable("gui.hbm_m.recipe_from_group")
                        .withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.literal("  " + pool)
                        .withStyle(ChatFormatting.GOLD));
            }

            tooltip.add(Component.empty());
            com.hbm_m.util.TemplateTooltipUtil.buildRecipeTooltip(assemblerRecipe, tooltip);
            return;
        }

        if (recipe instanceof com.hbm_m.recipe.PrecAssRecipe precRecipe) {
            GUIMachinePrecAss.appendRecipeLines(precRecipe, tooltip);
            return;
        }

        if (recipe instanceof com.hbm_m.recipe.RockMillRecipe rmRecipe) {
            String pool = rmRecipe.getBlueprintPool();
            if (pool != null && !pool.isEmpty()) {
                tooltip.add(Component.empty());
                tooltip.add(Component.translatable("gui.hbm_m.recipe_from_group").withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.literal("  " + pool).withStyle(ChatFormatting.GOLD));
            }
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("gui.recipe.duration").append(": ")
                    .append(Component.literal(String.format(java.util.Locale.ROOT, "%.1fs", rmRecipe.getDuration() / 20.0)))
                    .withStyle(ChatFormatting.RED));
            tooltip.add(Component.translatable("gui.recipe.consumption").append(": ")
                    .append(Component.literal(rmRecipe.getPowerConsumption() + "HE/t"))
                    .withStyle(ChatFormatting.RED));
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("gui.recipe.input").withStyle(ChatFormatting.BOLD));
            for (var in : rmRecipe.getItemInputs()) {
                ItemStack[] variants = in.ingredient().getItems();
                String name = variants.length == 0 ? "?" : variants[0].getHoverName().getString();
                tooltip.add(Component.literal("  " + in.count() + "x " + name).withStyle(ChatFormatting.GRAY));
            }
            for (var fin : rmRecipe.getFluidInputs()) {
                tooltip.add(Component.literal("  " + fin.amount() + "mB ").withStyle(ChatFormatting.BLUE)
                        .append(FluidLocalization.nameFromFluidId(fin.fluidId()).copy().withStyle(ChatFormatting.GRAY)));
            }
            tooltip.add(Component.translatable("gui.recipe.output").withStyle(ChatFormatting.BOLD));
            for (ItemStack out : rmRecipe.getItemOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getCount() + "x ").withStyle(ChatFormatting.GRAY).append(out.getHoverName()));
            }
            GUIMachineRockMill.addChanceLines(rmRecipe, tooltip);
            for (var out : rmRecipe.getFluidOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getAmount() + "mB ").withStyle(ChatFormatting.BLUE).append(FluidStackHooks.getName(out)));
            }
            return;
        }

        if (recipe instanceof com.hbm_m.recipe.SuperComputerRecipe scRecipe) {
            String pool = scRecipe.getBlueprintPool();
            if (pool != null && !pool.isEmpty()) {
                tooltip.add(Component.empty());
                tooltip.add(Component.translatable("gui.hbm_m.recipe_from_group").withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.literal("  " + pool).withStyle(ChatFormatting.GOLD));
            }
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("gui.recipe.duration").append(": ")
                    .append(Component.literal(String.format(java.util.Locale.ROOT, "%.1fs", scRecipe.getDuration() / 20.0)))
                    .withStyle(ChatFormatting.RED));
            tooltip.add(Component.translatable("gui.recipe.consumption").append(": ")
                    .append(Component.literal(scRecipe.getPowerConsumption() + "HE/t"))
                    .withStyle(ChatFormatting.RED));
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("gui.recipe.input").withStyle(ChatFormatting.BOLD));
            for (var in : scRecipe.getItemInputs()) {
                ItemStack[] variants = in.ingredient().getItems();
                String name = variants.length == 0 ? "?" : variants[0].getHoverName().getString();
                tooltip.add(Component.literal("  " + in.count() + "x " + name).withStyle(ChatFormatting.GRAY));
            }
            for (var fin : scRecipe.getFluidInputs()) {
                tooltip.add(Component.literal("  " + fin.amount() + "mB ").withStyle(ChatFormatting.BLUE)
                        .append(FluidLocalization.nameFromFluidId(fin.fluidId()).copy().withStyle(ChatFormatting.GRAY)));
            }
            tooltip.add(Component.translatable("gui.recipe.output").withStyle(ChatFormatting.BOLD));
            for (ItemStack out : scRecipe.getItemOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getCount() + "x ").withStyle(ChatFormatting.GRAY).append(out.getHoverName()));
            }
            GUIMachineSuperComputer.addChanceLines(scRecipe, tooltip);
            for (var out : scRecipe.getFluidOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getAmount() + "mB ").withStyle(ChatFormatting.BLUE).append(FluidStackHooks.getName(out)));
            }
            return;
        }

        if (recipe instanceof com.hbm_m.recipe.PurexRecipe purexRecipe) {
            String pool = purexRecipe.getBlueprintPool();
            if (pool != null && !pool.isEmpty()) {
                tooltip.add(Component.empty());
                tooltip.add(Component.translatable("gui.hbm_m.recipe_from_group").withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.literal("  " + pool).withStyle(ChatFormatting.GOLD));
            }
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("gui.recipe.duration").append(": ")
                    .append(Component.literal(String.format(java.util.Locale.ROOT, "%.1fs", purexRecipe.getDuration() / 20.0)))
                    .withStyle(ChatFormatting.RED));
            tooltip.add(Component.translatable("gui.recipe.consumption").append(": ")
                    .append(Component.literal(purexRecipe.getPowerConsumption() + "HE/t"))
                    .withStyle(ChatFormatting.RED));
            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("gui.recipe.input").withStyle(ChatFormatting.BOLD));
            for (var in : purexRecipe.getItemInputs()) {
                ItemStack[] variants = in.ingredient().getItems();
                String name = variants.length == 0 ? "?" : variants[0].getHoverName().getString();
                tooltip.add(Component.literal("  " + in.count() + "x " + name).withStyle(ChatFormatting.GRAY));
            }
            for (var fin : purexRecipe.getFluidInputs()) {
                tooltip.add(Component.literal("  " + fin.amount() + "mB ").withStyle(ChatFormatting.BLUE)
                        .append(FluidLocalization.nameFromFluidId(fin.fluidId()).copy().withStyle(ChatFormatting.GRAY)));
            }
            tooltip.add(Component.translatable("gui.recipe.output").withStyle(ChatFormatting.BOLD));
            for (ItemStack out : purexRecipe.getItemOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getCount() + "x ").withStyle(ChatFormatting.GRAY).append(out.getHoverName()));
            }
            for (var out : purexRecipe.getFluidOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getAmount() + "mB ").withStyle(ChatFormatting.BLUE).append(FluidStackHooks.getName(out)));
            }
            return;
        }

        if (recipe instanceof ChemicalPlantRecipe chemicalRecipe) {
            String pool = chemicalRecipe.getBlueprintPool();
            if (pool != null && !pool.isEmpty()) {
                tooltip.add(Component.empty());
                tooltip.add(Component.translatable("gui.hbm_m.recipe_from_group")
                        .withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.literal("  " + pool)
                        .withStyle(ChatFormatting.GOLD));
            }

            tooltip.add(Component.empty());
            if (chemicalRecipe.getDuration() > 0) {
                tooltip.add(Component.translatable("gui.recipe.duration").append(": ")
                        .append(chemicalRecipe.getDuration() / 20D + "s").withStyle(ChatFormatting.RED));
            }
            if (chemicalRecipe.getPowerConsumption() > 0) {
                tooltip.add(Component.translatable("gui.recipe.consumption").append(": ")
                        .append(com.hbm_m.util.EnergyFormatter.format(chemicalRecipe.getPowerConsumption()) + "HE/t")
                        .withStyle(ChatFormatting.RED));
            }

            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("gui.recipe.input").withStyle(ChatFormatting.BOLD));
            for (var in : chemicalRecipe.getItemInputs()) {
                ItemStack[] variants = in.ingredient().getItems();
                String name = variants.length == 0 ? "?" : variants[(int) (System.currentTimeMillis() / 1000 % variants.length)].getHoverName().getString();
                tooltip.add(Component.literal("  " + in.count() + "x " + name).withStyle(ChatFormatting.GRAY));
            }
            for (int fi = 0; fi < chemicalRecipe.getFluidInputs().size(); fi++) {
                var fin = chemicalRecipe.getFluidInputs().get(fi);
                var line = Component.literal("  " + fin.getAmount() + "mB ").withStyle(ChatFormatting.BLUE)
                        .append(ItemFluidTank.fluidName(fin.getFluid()));
                // Original GenericRecipe.input(): " at <rot>N PU" bei Druckeingaengen
                int pressure = chemicalRecipe.getFluidInputPressure(fi);
                if (pressure != 0) line.append(Component.literal(" ").append(Component.translatable("gui.recipe.atPressure")).append(" ").withStyle(ChatFormatting.BLUE))
                        .append(Component.literal(pressure + " PU").withStyle(ChatFormatting.RED));
                tooltip.add(line);
            }

            tooltip.add(Component.translatable("gui.recipe.output").withStyle(ChatFormatting.BOLD));
            for (ItemStack out : chemicalRecipe.getItemOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getCount() + "x ").withStyle(ChatFormatting.GRAY)
                        .append(out.getHoverName()));
            }
            for (var out : chemicalRecipe.getFluidOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getAmount() + "mB ").withStyle(ChatFormatting.BLUE)
                        .append(ItemFluidTank.fluidName(out.getFluid())));
            }
            return;
        }

        if (recipe instanceof PlasmaForgeRecipe plasmaRecipe) {
            String pool = plasmaRecipe.getBlueprintPool();
            if (pool != null && !pool.isEmpty()) {
                tooltip.add(Component.empty());
                tooltip.add(Component.translatable("gui.hbm_m.recipe_from_group").withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.literal("  " + pool).withStyle(ChatFormatting.GOLD));
            }
            tooltip.add(Component.empty());
            if (plasmaRecipe.getDuration() > 0) {
                tooltip.add(Component.translatable("gui.recipe.duration").append(": ")
                        .append(Component.literal(String.format(java.util.Locale.ROOT, "%.1fs", plasmaRecipe.getDuration() / 20.0)))
                        .withStyle(ChatFormatting.RED));
            }
            if (plasmaRecipe.getPower() > 0) {
                tooltip.add(Component.translatable("gui.recipe.consumption").append(": ")
                        .append(Component.literal(com.hbm_m.util.EnergyFormatter.format(plasmaRecipe.getPower()) + "HE/t"))
                        .withStyle(ChatFormatting.RED));
            }
            tooltip.add(Component.translatable("gui.recipe.plasmaIn").append(": ")
                    .append(Component.literal(com.hbm_m.util.EnergyFormatter.format(plasmaRecipe.getIgnitionTemp()) + "TU/t"))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));

            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("gui.recipe.input").withStyle(ChatFormatting.BOLD));
            for (var in : plasmaRecipe.getItemInputs()) {
                ItemStack[] variants = in.ingredient().getItems();
                String name = variants.length == 0 ? "?" : variants[0].getHoverName().getString();
                tooltip.add(Component.literal("  " + in.count() + "x " + name).withStyle(ChatFormatting.GRAY));
            }
            for (var fin : plasmaRecipe.getFluidInputs()) {
                tooltip.add(Component.literal("  " + fin.getAmount() + "mB ").withStyle(ChatFormatting.BLUE)
                        .append(FluidLocalization.nameFromFluidId(BuiltInRegistries.FLUID.getKey(fin.getFluid())).copy().withStyle(ChatFormatting.GRAY)));
            }

            tooltip.add(Component.translatable("gui.recipe.output").withStyle(ChatFormatting.BOLD));
            ItemStack outItem = plasmaRecipe.getOutput();
            if (!outItem.isEmpty()) {
                tooltip.add(Component.literal("  " + outItem.getCount() + "x ").withStyle(ChatFormatting.GRAY)
                        .append(outItem.getHoverName()));
            }
            for (var out : plasmaRecipe.getFluidOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getAmount() + "mB ").withStyle(ChatFormatting.BLUE)
                        .append(FluidStackHooks.getName(out)));
            }
            return;
        }

        if (recipe instanceof FusionRecipe fusionRecipe) {
            tooltip.add(Component.empty());
            if (fusionRecipe.getDuration() > 0) {
                tooltip.add(Component.translatable("gui.recipe.duration").append(": ")
                        .append(Component.literal(String.format(java.util.Locale.ROOT, "%.1fs", fusionRecipe.getDuration() / 20.0)))
                        .withStyle(ChatFormatting.RED));
            }
            if (fusionRecipe.getPower() > 0) {
                tooltip.add(Component.translatable("gui.recipe.consumption").append(": ")
                        .append(Component.literal(com.hbm_m.util.EnergyFormatter.format(fusionRecipe.getPower()) + "HE/t"))
                        .withStyle(ChatFormatting.RED));
            }
            tooltip.add(Component.translatable("gui.recipe.fusionIn").append(": ")
                    .append(Component.literal(com.hbm_m.util.EnergyFormatter.format(fusionRecipe.getIgnitionTemp()) + "KyU/t"))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.add(Component.translatable("gui.recipe.fusionOut").append(": ")
                    .append(Component.literal(com.hbm_m.util.EnergyFormatter.format(fusionRecipe.getOutputTemp()) + "TU/t"))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));
            tooltip.add(Component.translatable("gui.recipe.fusionFlux").append(": ")
                    .append(Component.literal(((int) (fusionRecipe.getNeutronFlux() * 10)) / 10D + " flux/t"))
                    .withStyle(ChatFormatting.LIGHT_PURPLE));

            tooltip.add(Component.empty());
            tooltip.add(Component.translatable("gui.recipe.input").withStyle(ChatFormatting.BOLD));
            for (var fin : fusionRecipe.getFluidInputs()) {
                tooltip.add(Component.literal("  " + fin.getAmount() + "mB ").withStyle(ChatFormatting.BLUE)
                        .append(FluidLocalization.nameFromFluidId(BuiltInRegistries.FLUID.getKey(fin.getFluid())).copy().withStyle(ChatFormatting.GRAY)));
            }

            tooltip.add(Component.translatable("gui.recipe.output").withStyle(ChatFormatting.BOLD));
            for (ItemStack out : fusionRecipe.getItemOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getCount() + "x ").withStyle(ChatFormatting.GRAY)
                        .append(out.getHoverName()));
            }
            for (var out : fusionRecipe.getFluidOutputs()) {
                if (out.isEmpty()) continue;
                tooltip.add(Component.literal("  " + out.getAmount() + "mB ").withStyle(ChatFormatting.BLUE)
                        .append(FluidStackHooks.getName(out)));
            }
        }
    }
}
