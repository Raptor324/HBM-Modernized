package com.hbm_m.platform.legacy;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

/**
 * [26.x] Replacement for {@code InteractionResult-Holder}, {@code ItemInteraction-Result.sidedSuccess},
 * and {@code InteractionResult#sidedSuccess}, which were removed in 1.21.2+.
 *
 * <p>Calls are redirected by Stonecutter ({@code mc26_irh_*}/{@code mc26_ir_*} in
 * stonecutter.gradle.kts); the 1.20.1/1.21.1 source remains unchanged. The method names
 * {@code holder_*} are part of the reverse rule and must not be renamed.
 *
 * <p>Since 1.21.2, the call site no longer decides the side: {@code SUCCESS} makes the
 * client swing, while the server ignores the difference.
 */
@SuppressWarnings("unused")
public final class InteractionCompat {

    private InteractionCompat() {}

    public static InteractionResult sidedSuccess(boolean clientSide) {
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult itemSidedSuccess(boolean clientSide) {
        return InteractionResult.SUCCESS;
    }

    public static InteractionResult holder_pass(ItemStack stack) {
        return InteractionResult.PASS;
    }

    public static InteractionResult holder_fail(ItemStack stack) {
        return InteractionResult.FAIL;
    }

    public static InteractionResult holder_success(ItemStack stack) {
        return InteractionResult.SUCCESS.heldItemTransformedTo(stack);
    }

    public static InteractionResult holder_consume(ItemStack stack) {
        return InteractionResult.CONSUME.heldItemTransformedTo(stack);
    }

    public static InteractionResult holder_sidedSuccess(ItemStack stack, boolean clientSide) {
        return InteractionResult.SUCCESS.heldItemTransformedTo(stack);
    }

    // Same methods for fully qualified calls (dedicated reverse rule mc26_irh_call_fq).
    public static InteractionResult fq_holder_pass(ItemStack stack) { return holder_pass(stack); }
    public static InteractionResult fq_holder_fail(ItemStack stack) { return holder_fail(stack); }
    public static InteractionResult fq_holder_success(ItemStack stack) { return holder_success(stack); }
    public static InteractionResult fq_holder_consume(ItemStack stack) { return holder_consume(stack); }
    public static InteractionResult fq_holder_sidedSuccess(ItemStack stack, boolean clientSide) { return holder_sidedSuccess(stack, clientSide); }
}
