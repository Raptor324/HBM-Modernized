package com.hbm_m.platform.legacy.mixin.client;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm_m.platform.legacy.client.LegacyEditBoxHooks;

import net.minecraft.client.gui.components.EditBox;

/**
 * [26.x] Eingabefilter für {@code EditBox} wie in 1.21.1: {@code setValue} mit abgelehntem Text wird verworfen,
 * {@code insertText} mit abgelehntem Ergebnis rückgängig gemacht (Text und Cursor).
 */
@Mixin(EditBox.class)
public abstract class EditBoxLegacyHooksMixin implements LegacyEditBoxHooks {

	@Unique
	private Predicate<String> hbm_m$filter;
	@Unique
	private String hbm_m$before;
	@Unique
	private int hbm_m$cursorBefore;

	@Shadow
	public abstract String getValue();

	@Shadow
	public abstract int getCursorPosition();

	@Shadow
	public abstract void setCursorPosition(int pos);

	@Override
	public void setFilter(Predicate<String> filter) {
		this.hbm_m$filter = filter;
	}

	@Inject(method = "setValue", at = @At("HEAD"), cancellable = true)
	private void hbm_m$filterSetValue(String text, CallbackInfo ci) {
		if (hbm_m$filter != null && hbm_m$before == null && !hbm_m$filter.test(text)) ci.cancel();
	}

	@Inject(method = "insertText", at = @At("HEAD"))
	private void hbm_m$rememberInsert(String text, CallbackInfo ci) {
		hbm_m$before = getValue();
		hbm_m$cursorBefore = getCursorPosition();
	}

	@Inject(method = "insertText", at = @At("TAIL"))
	private void hbm_m$filterInsert(String text, CallbackInfo ci) {
		String before = hbm_m$before;
		try {
			if (hbm_m$filter != null && before != null && !hbm_m$filter.test(getValue())) {
				((EditBox) (Object) this).setValue(before);
				setCursorPosition(hbm_m$cursorBefore);
			}
		} finally {
			hbm_m$before = null;
		}
	}
}
