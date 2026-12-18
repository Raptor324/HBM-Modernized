package com.hbm_m.compat.jei;

import java.util.ArrayList;
import java.util.List;

import com.hbm_m.block.ModBlocks;
import com.hbm_m.blockentity.machines.MachineIntakeBlockEntity;
import com.hbm_m.blockentity.machines.MachinePunchLaserBlockEntity;
import com.hbm_m.inventory.fluid.ModFluids;
import com.hbm_m.lib.RefStrings;
import com.hbm_m.platform.recipe.RecipeHooks;
import com.hbm_m.recipe.PressRecipe;
import com.hbm_m.recipe.RadGenRecipe;

import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeRegistration;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Дополнительные простые JEI-категории для машин, не имеющих выделенных классов категорий
 * (остальные машины зарегистрированы в {@link HbmJeiPlugin} или {@link NeiPortJeiCategories}).
 */
public final class JeiExtraCategories {

    private JeiExtraCategories() {}

    public static final RecipeType<RadGenRecipe> RADGEN =
            RecipeType.create(RefStrings.MODID, "radgen", RadGenRecipe.class);

    /** PL-5000: Pressen-Rezepte, dazu je Teil Stickstoff und CO2. */
    public static final RecipeType<PressRecipe> PUNCH_LASER =
            RecipeType.create(RefStrings.MODID, "punch_laser", PressRecipe.class);

    /** Lufteinlass: Strom -> Druckluft. Kein Datenrezept, sonst findet man die Druckluftquelle in JEI nicht. */
    public record IntakeEntry() {}

    public static final RecipeType<IntakeEntry> INTAKE =
            RecipeType.create(RefStrings.MODID, "intake", IntakeEntry.class);

    private static ItemStack machine(net.minecraft.world.level.block.Block block) {
        return new ItemStack(block);
    }

    private static List<ItemStack> items(ItemStack... stacks) {
        List<ItemStack> list = new ArrayList<>(stacks.length);
        for (ItemStack stack : stacks) {
            if (stack != null && !stack.isEmpty()) list.add(stack);
        }
        return list;
    }

    public static List<IRecipeCategory<?>> create(IGuiHelper helper) {
        List<IRecipeCategory<?>> out = new ArrayList<>();

        out.add(new JeiSimpleMachineCategory<>(helper, RADGEN, "block.hbm_m.machine_radgen",
                machine(ModBlocks.MACHINE_RADGEN.get()), new JeiMachineView<RadGenRecipe>() {
            @Override public List<ItemInput> itemInputs(RadGenRecipe r) {
                return List.of(new ItemInput(r.getInput(), 1));
            }
            @Override public List<ItemStack> itemOutputs(RadGenRecipe r) { return items(r.getOutput()); }
            @Override public List<Component> notes(RadGenRecipe r) {
                return List.of(Component.literal(r.getPower() + " HE/t, " + r.getDuration() + " t"));
            }
        }).withNotes(1));

        out.add(new JeiSimpleMachineCategory<>(helper, PUNCH_LASER, "block.hbm_m.punch_laser",
                machine(ModBlocks.PUNCH_LASER.get()), new JeiMachineView<PressRecipe>() {
            @Override public List<ItemInput> itemInputs(PressRecipe r) {
                var ing = r.getIngredients();
                return List.of(new ItemInput(ing.get(0), 1), new ItemInput(ing.get(1), 1));
            }
            @Override public List<FluidAmount> fluidInputs(PressRecipe r) {
                return List.of(
                        new FluidAmount(ModFluids.NITROGEN.getSource(), MachinePunchLaserBlockEntity.N2_PER_OP),
                        new FluidAmount(ModFluids.CARBONDIOXIDE.getSource(), MachinePunchLaserBlockEntity.CO2_PER_OP));
            }
            @Override public List<ItemStack> itemOutputs(PressRecipe r) { return items(r.getResultItemSafe()); }
            @Override public List<Component> notes(PressRecipe r) {
                return List.of(
                        Component.literal(MachinePunchLaserBlockEntity.BASE_CONSUMPTION + " HE/t, "
                                + MachinePunchLaserBlockEntity.BASE_DURATION + " t"),
                        Component.translatable("gui.hbm_m.punch_laser.stamp"));
            }
        }).withNotes(2));

        out.add(new JeiSimpleMachineCategory<>(helper, INTAKE, "block.hbm_m.intake",
                machine(ModBlocks.INTAKE.get()), new JeiMachineView<IntakeEntry>() {
            @Override public List<FluidAmount> fluidOutputs(IntakeEntry r) {
                return List.of(new FluidAmount(ModFluids.AIR.getSource(), MachineIntakeBlockEntity.TANK_CAPACITY));
            }
            @Override public List<Component> notes(IntakeEntry r) {
                return List.of(Component.literal(MachineIntakeBlockEntity.MAX_POWER / 20 + " HE/t, 1 t"));
            }
        }).withNotes(1));

        return out;
    }

    public static void registerRecipes(IRecipeRegistration registration, Level level) {
        registration.addRecipes(RADGEN, RecipeHooks.getAllRecipes(level, RadGenRecipe.Type.INSTANCE));
        registration.addRecipes(PUNCH_LASER, RecipeHooks.getAllRecipes(level, PressRecipe.Type.INSTANCE).stream()
                .filter(r -> r.getIngredients().size() >= 2).toList());
        registration.addRecipes(INTAKE, List.of(new IntakeEntry()));
    }

    public static void registerCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(machine(ModBlocks.MACHINE_RADGEN.get()), RADGEN);
        registration.addRecipeCatalyst(machine(ModBlocks.PUNCH_LASER.get()), PUNCH_LASER);
        registration.addRecipeCatalyst(machine(ModBlocks.INTAKE.get()), INTAKE);
    }
}
