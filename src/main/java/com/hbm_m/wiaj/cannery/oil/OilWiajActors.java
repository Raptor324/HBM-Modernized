package com.hbm_m.wiaj.cannery.oil;

import com.hbm_m.platform.RenderHooks;
import com.hbm_m.util.BobMathUtil;
import com.hbm_m.wiaj.GuiWorldInAJar;
import com.hbm_m.wiaj.VirtualWorld;
import com.hbm_m.wiaj.WiajScene;
import com.hbm_m.wiaj.actor.ActorBase;
import com.hbm_m.wiaj.actor.ITileActorRenderer;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import dev.architectury.registry.registries.RegistrySupplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Specialized WIAJ actors for the oil & petrochemistry demos:
 * 1) ActorOilMachine     - an oil machine drawn by its BlockEntity renderer, or by its baked
 *                          block model when it has none (model-shaped multiblocks); scalable
 * 2) ActorFluidFlow      - colored pulses running along a duct run
 * 3) ActorWorldHighlight - pulsing 3D translucent highlight box (optional X-ray)
 * 4) ActorOilFlowchart   - 2D card: title, optional item icons, text lines
 */
public final class OilWiajActors {

	/** BEs live at this X offset so nothing in the jar world ever sits at their position. */
	public static final int GUI_POS_OFFSET = 30_000_000;

	private OilWiajActors() { }

	private static final class OilOverlayRenderTypes extends RenderStateShard {
		private OilOverlayRenderTypes() { super("oil_overlay", () -> {}, () -> {}); }

		static final RenderType XRAY_QUADS = RenderType.create(
				"oil_wiaj_xray_quads",
				DefaultVertexFormat.POSITION_COLOR,
				VertexFormat.Mode.QUADS,
				256, false, true,
				RenderType.CompositeState.builder()
						.setShaderState(POSITION_COLOR_SHADER)
						.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
						.setDepthTestState(NO_DEPTH_TEST)
						.setWriteMaskState(COLOR_WRITE)
						.setCullState(NO_CULL)
						.createCompositeState(false));

		static final RenderType DEPTH_QUADS = RenderType.create(
				"oil_wiaj_depth_quads",
				DefaultVertexFormat.POSITION_COLOR,
				VertexFormat.Mode.QUADS,
				256, false, true,
				RenderType.CompositeState.builder()
						.setShaderState(POSITION_COLOR_SHADER)
						.setTransparencyState(TRANSLUCENT_TRANSPARENCY)
						.setWriteMaskState(COLOR_WRITE)
						.setCullState(NO_CULL)
						.createCompositeState(false));
	}

	// =========================================================================
	// 1) ActorOilMachine
	// =========================================================================
	public static class ActorOilMachine implements ITileActorRenderer, com.hbm_m.wiaj.actor.IWiajMachineInfo {

		private final RegistrySupplier<Block> block;
		private final RegistrySupplier<? extends BlockEntityType<?>> type;
		private final BlockState explicitState;
		private final boolean requiresSupport;
		private BlockState state;
		private BlockEntity fakeBe;
		private int lastDirOrdinal = Integer.MIN_VALUE;

		public ActorOilMachine(RegistrySupplier<Block> block, RegistrySupplier<? extends BlockEntityType<?>> type) {
			this.block = block;
			this.type = type;
			this.explicitState = null;
			this.requiresSupport = true;
		}

		public ActorOilMachine(BlockState explicitState, boolean requiresSupport) {
			this.block = null;
			this.type = null;
			this.explicitState = explicitState;
			this.requiresSupport = requiresSupport;
		}

		@Override
		public boolean requiresGroundSupport() {
			return requiresSupport;
		}

		/** The machine's block state for a facing, without touching the render-only fake BlockEntity. */
		@Override
		public BlockState machineState(Direction facing) {
			return OilWiajHelpers.facing(explicitState != null ? explicitState.getBlock() : block.get(), facing);
		}

		public CompoundTag tag(int x, int y, int z, Direction dir, float scale) {
			CompoundTag tag = new CompoundTag();
			tag.putDouble("x", x);
			tag.putDouble("y", y);
			tag.putDouble("z", z);
			tag.putInt("facing", dir.get3DDataValue());
			tag.putFloat("scale", scale);
			return tag;
		}

		@Override
		public void renderActor(GuiGraphics gui, VirtualWorld world, int ticks, float interp, CompoundTag data) {
			int x = (int) data.getDouble("x");
			int y = (int) data.getDouble("y");
			int z = (int) data.getDouble("z");
			int dirVal = data.contains("facing") ? data.getInt("facing") : Direction.NORTH.get3DDataValue();
			float scale = data.contains("scale") ? data.getFloat("scale") : 1.0F;

			if (this.fakeBe == null || this.lastDirOrdinal != dirVal) {
				this.lastDirOrdinal = dirVal;
				Block resolvedBlock = explicitState != null ? explicitState.getBlock() : block.get();
				this.state = OilWiajHelpers.facing(resolvedBlock, Direction.from3DDataValue(dirVal));
				BlockPos fakePos = new BlockPos(x + GUI_POS_OFFSET, y, z);
				if (type != null) {
					this.fakeBe = type.get().create(fakePos, state);
				} else if (resolvedBlock instanceof net.minecraft.world.level.block.EntityBlock eb) {
					this.fakeBe = eb.newBlockEntity(fakePos, state);
				}
			}

			PoseStack pose = gui.pose();
			pose.pushPose();
			pose.translate(x, y, z);
			if (scale != 1.0F) pose.scale(scale, scale, scale);

			BlockEntityRenderDispatcher dispatcher = Minecraft.getInstance().getBlockEntityRenderDispatcher();
			BlockEntityRenderer<BlockEntity> ber = this.fakeBe != null ? dispatcher.getRenderer(this.fakeBe) : null;
			if (ber != null) {
				// Undo GuiWorldInAJar's negative scale (-10,-10,-10) and Z-flattening (1,1,0.5) on the
				// normal matrix so view-space lighting on OBJ models does not invert when the camera rotates.
				// BlockEntity renderers only: the baked-model path below feeds tesselateWithAO, whose
				// scene block pass uses the untouched normal matrix.
				if (pose.last().normal().determinant() < 0.0F) {
					float invF = Mth.fastInvCubeRoot(2.0F);
					pose.last().normal().scaleLocal(-invF, -invF, -0.5F * invF);
				}
				ber.render(this.fakeBe, interp, pose, gui.bufferSource(),
						LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
			} else {
				// no BlockEntity renderer: the machine is its baked block model (derrick, refinery,
				// coker, flare stack, industrial boiler, hydrotreater) - draw it exactly like a world block
				GuiWorldInAJar.renderBlockModel(gui, world, this.state, new BlockPos(x, y, z), pose, RAND);
			}

			pose.popPose();
		}

		@Override
		public void updateActor(int ticks, CompoundTag data) { }
	}

	// =========================================================================
	// 2) ActorFluidFlow: pulses travelling along a duct run (block positions)
	// =========================================================================
	public static class ActorFluidFlow extends ActorBase {

		private final double[] cumulative;
		private final int[] xs, ys, zs;
		private final double totalLength;
		private final double speed;
		private final double spacing;
		private final int colorArgb;

		public ActorFluidFlow(int colorArgb, double speed, BlockPos... blocks) {
			this(colorArgb, speed, 1.5, blocks);
		}

		public ActorFluidFlow(int colorArgb, double speed, double spacing, BlockPos... blocks) {
			this.colorArgb = colorArgb;
			this.speed = speed;
			this.spacing = Math.max(0.75, spacing);
			this.xs = new int[blocks.length];
			this.ys = new int[blocks.length];
			this.zs = new int[blocks.length];
			this.cumulative = new double[blocks.length];
			double sum = 0.0;
			for (int i = 0; i < blocks.length; i++) {
				if (i > 0) {
					sum += Math.sqrt(blocks[i].distSqr(blocks[i - 1]));
				}
				xs[i] = blocks[i].getX();
				ys[i] = blocks[i].getY();
				zs[i] = blocks[i].getZ();
				cumulative[i] = sum;
			}
			this.totalLength = sum;
			data.putDouble("dist", 0.0);
			data.putDouble("prevDist", 0.0);
			data.putBoolean("visible", true);
		}

		@Override
		public void updateActor(WiajScene scene) {
			data.putDouble("prevDist", data.getDouble("dist"));
			if (!data.getBoolean("paused")) {
				data.putDouble("dist", data.getDouble("dist") + speed);
			}
		}

		@Override
		public void drawForegroundComponent(GuiGraphics gui, int w, int h, int ticks, float interp) { }

		@Override
		public void drawBackgroundComponent(GuiGraphics gui, VirtualWorld world, int ticks, float interp) {
			if (!data.getBoolean("visible") || totalLength <= 1e-4 || xs.length < 2) return;
			double travel = BobMathUtil.interp(data.getDouble("prevDist"), data.getDouble("dist"), interp);

			float a = ((colorArgb >> 24) & 0xFF) / 255.0F;
			float r = ((colorArgb >> 16) & 0xFF) / 255.0F;
			float g = ((colorArgb >> 8) & 0xFF) / 255.0F;
			float b = (colorArgb & 0xFF) / 255.0F;
			float half = 0.36F;

			// pulses at travel - k*spacing for every k; keep those inside the run
			long firstK = Math.max(0L, (long) Math.floor((travel - totalLength) / spacing) - 1L);
			for (long k = firstK; ; k++) {
				double d = travel - k * spacing;
				if (d < 0.0) break;
				if (d > totalLength) continue;
				double[] pos = sample(d);
				// fade in at the source, out at the sink
				float fade = Mth.clamp((float) Math.min(d, totalLength - d) * 2.0F, 0.0F, 1.0F);
				drawColoredBox(gui, pos[0], pos[1], pos[2], half, half, half, r, g, b, a * fade, false);
			}
		}

		private double[] sample(double d) {
			int i = 1;
			while (i < cumulative.length - 1 && cumulative[i] < d) i++;
			double seg = cumulative[i] - cumulative[i - 1];
			double t = seg > 1e-5 ? Mth.clamp((d - cumulative[i - 1]) / seg, 0.0, 1.0) : 0.0;
			return new double[] {
					xs[i - 1] + (xs[i] - xs[i - 1]) * t + 0.5,
					ys[i - 1] + (ys[i] - ys[i - 1]) * t + 0.5,
					zs[i - 1] + (zs[i] - zs[i - 1]) * t + 0.5 };
		}
	}

	// =========================================================================
	// 3) ActorWorldHighlight
	// =========================================================================
	public static class ActorWorldHighlight extends ActorBase {

		public ActorWorldHighlight(double minX, double minY, double minZ,
				double maxX, double maxY, double maxZ, int argb) {
			data.putDouble("minX", minX);
			data.putDouble("minY", minY);
			data.putDouble("minZ", minZ);
			data.putDouble("maxX", maxX);
			data.putDouble("maxY", maxY);
			data.putDouble("maxZ", maxZ);
			data.putInt("color", argb);
			data.putBoolean("xray", false);
		}

		public ActorWorldHighlight xray() {
			data.putBoolean("xray", true);
			return this;
		}

		@Override
		public void drawForegroundComponent(GuiGraphics gui, int w, int h, int ticks, float interp) { }

		@Override
		public void updateActor(WiajScene scene) { }

		@Override
		public void drawBackgroundComponent(GuiGraphics gui, VirtualWorld world, int ticks, float interp) {
			int col = data.getInt("color");
			float a = ((col >> 24) & 0xFF) / 255.0F * (0.65F + 0.35F * Mth.sin((ticks + interp) * 0.25F));
			float r = ((col >> 16) & 0xFF) / 255.0F;
			float g = ((col >> 8) & 0xFF) / 255.0F;
			float b = (col & 0xFF) / 255.0F;

			double cx = (data.getDouble("minX") + data.getDouble("maxX")) * 0.5;
			double cy = (data.getDouble("minY") + data.getDouble("maxY")) * 0.5;
			double cz = (data.getDouble("minZ") + data.getDouble("maxZ")) * 0.5;
			float sx = (float) (data.getDouble("maxX") - data.getDouble("minX")) * 0.5F + 0.02F;
			float sy = (float) (data.getDouble("maxY") - data.getDouble("minY")) * 0.5F + 0.02F;
			float sz = (float) (data.getDouble("maxZ") - data.getDouble("minZ")) * 0.5F + 0.02F;

			drawColoredBox(gui, cx, cy, cz, sx, sy, sz, r, g, b, a, data.getBoolean("xray"));
		}
	}

	// =========================================================================
	// 4) ActorOilFlowchart: title + item icons + text lines
	// =========================================================================
	public static class ActorOilFlowchart extends ActorBase implements com.hbm_m.wiaj.actor.IWiajUiPanel {

		private final int offsetX, offsetY;
		private final int borderColor;
		private final String titleKey;
		private final String[] lines;
		private final ItemStack[] icons;
		private com.hbm_m.wiaj.actor.ActorFancyPanel.ScreenAnchor anchor = com.hbm_m.wiaj.actor.ActorFancyPanel.ScreenAnchor.CENTER_OFFSET;
		private int maxLineWidth = 175;

		/** {@code titleKey}/{@code lines} entries starting with {@code cannery.} are translated. */
		public ActorOilFlowchart(int offsetX, int offsetY, int borderColor, ItemStack[] icons,
				String titleKey, String... lines) {
			this.offsetX = offsetX;
			this.offsetY = offsetY;
			this.borderColor = borderColor;
			this.icons = icons == null ? new ItemStack[0] : icons;
			this.titleKey = titleKey;
			this.lines = lines;
		}

		public ActorOilFlowchart setScreenAnchor(com.hbm_m.wiaj.actor.ActorFancyPanel.ScreenAnchor anchor) {
			this.anchor = anchor != null ? anchor : com.hbm_m.wiaj.actor.ActorFancyPanel.ScreenAnchor.CENTER_OFFSET;
			return this;
		}

		@Override
		public java.util.List<String> getRenderedStrings() {
			java.util.List<String> out = new java.util.ArrayList<>();
			out.add(resolve(titleKey));
			for (String l : lines) out.add(resolve(l));
			return out;
		}

		private java.util.List<String> wrapLines(Font font) {
			java.util.List<String> out = new java.util.ArrayList<>();
			for (String raw : lines) {
				String s = resolve(raw);
				if (font == null || font.width(s) <= maxLineWidth) {
					out.add(s);
					continue;
				}
				StringBuilder cur = new StringBuilder();
				for (String word : s.split(" ")) {
					String cand = cur.isEmpty() ? word : cur + " " + word;
					if (font.width(cand) > maxLineWidth && !cur.isEmpty()) {
						out.add(cur.toString());
						cur = new StringBuilder(word);
					} else {
						cur = new StringBuilder(cand);
					}
				}
				if (!cur.isEmpty()) out.add(cur.toString());
			}
			return out;
		}

		private int[] computeLayout(int w, int h, Font font) {
			String title = resolve(titleKey);
			java.util.List<String> wrapped = wrapLines(font);
			int maxW = font != null ? font.width(title) : title.length() * 6;
			for (String s : wrapped) {
				maxW = Math.max(maxW, font != null ? font.width(s) : s.length() * 6);
			}
			int iconRow = icons.length * 20;
			maxW = Math.max(maxW, iconRow);
			int boxW = maxW + 16;
			int boxH = 22 + (icons.length > 0 ? 20 : 0) + wrapped.size() * 12;
			int bx, by;
			if (anchor == com.hbm_m.wiaj.actor.ActorFancyPanel.ScreenAnchor.MIDDLE_RIGHT) {
				bx = w + offsetX - boxW;
				by = h / 2 + offsetY - boxH / 2;
			} else {
				bx = w / 2 + offsetX - boxW / 2;
				by = h / 2 + offsetY - boxH / 2;
			}
			return new int[] { bx, by, boxW, boxH };
		}

		@Override
		public int[] computeScreenRect(int screenW, int screenH) {
			int[] l = computeLayout(screenW, screenH, com.hbm_m.wiaj.actor.WiajFonts.font());
			return new int[] { l[0] - 1, l[1] - 1, l[0] + l[2] + 1, l[1] + l[3] + 1 };
		}

		@Override
		public void drawBackgroundComponent(GuiGraphics gui, VirtualWorld world, int ticks, float interp) { }

		@Override
		public void updateActor(WiajScene scene) { }

		private String resolve(String s) {
			return s.startsWith("cannery.") ? OilWiajHelpers.tr(s) : s;
		}

		@Override
		public void drawForegroundComponent(GuiGraphics gui, int w, int h, int ticks, float interp) {
			Font font = com.hbm_m.wiaj.actor.WiajFonts.font();
			String title = resolve(titleKey);
			java.util.List<String> wrapped = wrapLines(font);
			int iconRow = icons.length * 20;
			int[] l = computeLayout(w, h, font);
			int bx = l[0], by = l[1], boxW = l[2], boxH = l[3];

			gui.fill(bx - 1, by - 1, bx + boxW + 1, by + boxH + 1, borderColor);
			gui.fill(bx, by, bx + boxW, by + boxH, 0xEB1A1D22);
			gui.drawString(font, title, bx + 8, by + 6, borderColor, false);
			gui.fill(bx + 6, by + 16, bx + boxW - 6, by + 17, 0xFF3A3F47);

			int rowY = by + 21;
			if (icons.length > 0) {
				int ix = bx + boxW / 2 - iconRow / 2 + 2;
				for (ItemStack stack : icons) {
					if (!stack.isEmpty()) {
						gui.renderItem(stack, ix, rowY);
						gui.renderItemDecorations(font, stack, ix, rowY);
					}
					ix += 20;
				}
				gui.flush();
				rowY += 20;
			}

			for (String line : wrapped) {
				gui.drawString(font, line, bx + 8, rowY, 0xFFEAEAEA, false);
				rowY += 12;
			}
		}
	}

	private static final net.minecraft.util.RandomSource RAND = net.minecraft.util.RandomSource.create();

	private static void drawColoredBox(GuiGraphics gui, double cx, double cy, double cz,
			float sx, float sy, float sz, float r, float g, float b, float a, boolean xray) {
		PoseStack pose = gui.pose();
		pose.pushPose();
		pose.translate(cx, cy, cz);
		var mat = pose.last().pose();
		VertexConsumer vc = gui.bufferSource().getBuffer(
				xray ? OilOverlayRenderTypes.XRAY_QUADS : OilOverlayRenderTypes.DEPTH_QUADS);

		float x0 = -sx, x1 = sx, y0 = -sy, y1 = sy, z0 = -sz, z1 = sz;
		quad(vc, mat, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
		quad(vc, mat, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a);
		quad(vc, mat, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, a);
		quad(vc, mat, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
		quad(vc, mat, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a);
		quad(vc, mat, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, a);
		pose.popPose();
	}

	private static void quad(VertexConsumer vc, org.joml.Matrix4f m,
			float x1, float y1, float z1, float x2, float y2, float z2,
			float x3, float y3, float z3, float x4, float y4, float z4,
			float r, float g, float b, float a) {
		RenderHooks.vertexColor(vc, m, x1, y1, z1, r, g, b, a);
		RenderHooks.vertexColor(vc, m, x2, y2, z2, r, g, b, a);
		RenderHooks.vertexColor(vc, m, x3, y3, z3, r, g, b, a);
		RenderHooks.vertexColor(vc, m, x4, y4, z4, r, g, b, a);
	}
}
