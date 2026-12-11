package com.hbm_m.test;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.RenderShape;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("hbm_m")
@PrefixGameTestTemplate(false)
public final class TmpShapeGameTest {
    @GameTest(template = "empty3x3x3", batch = "tmp_shape")
    public static void tmpShape(GameTestHelper h) {
        for (var b : net.minecraft.core.registries.BuiltInRegistries.BLOCK) {
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b);
            if (id.getNamespace().equals("hbm_m") && b instanceof net.minecraft.world.level.block.EntityBlock eb && b.defaultBlockState().getRenderShape() == RenderShape.MODEL) {
                var be = eb.newBlockEntity(net.minecraft.core.BlockPos.ZERO, b.defaultBlockState());
                System.out.println("TMPSHAPE " + id.getPath() + " " + (be == null ? null : net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()).getPath()));
            }
        }
        h.succeed();
    }
}
