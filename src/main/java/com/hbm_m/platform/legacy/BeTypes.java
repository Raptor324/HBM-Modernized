package com.hbm_m.platform.legacy;

import java.util.Set;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * [26.x] Replacement for {@code BlockEntityType.Builder} (removed in 1.21.2). Keeps the call chain
 * {@code of(factory, blocks...).build(null)} from ModBlockEntities unchanged; Stonecutter
 * redirects {@code BlockEntityType.Builder.of(} here (rule {@code mc26_be_builder}).
 */
public final class BeTypes {

    private BeTypes() {}

    public static <T extends BlockEntity> Builder<T> of(BlockEntityType.BlockEntitySupplier<? extends T> factory, Block... blocks) {
        return new Builder<>(factory, blocks);
    }

    public static final class Builder<T extends BlockEntity> {
        private final BlockEntityType.BlockEntitySupplier<? extends T> factory;
        private final Block[] blocks;

        private Builder(BlockEntityType.BlockEntitySupplier<? extends T> factory, Block[] blocks) {
            this.factory = factory;
            this.blocks = blocks;
        }

        /** The argument (formerly the DataFixer type) is ignored. */
        public BlockEntityType<T> build(Object ignoredDataType) {
            // Set.copyOf instead of Set.of: the old builder tolerated duplicate blocks
            // (e.g. red_cable_box), whereas Set.of throws on duplicates.
            return new BlockEntityType<>(factory, Set.copyOf(java.util.Arrays.asList(blocks)));
        }
    }
}
