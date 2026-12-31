package com.hbm_m.platform.legacy.client.particle;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * [26.x] Reimplementation of {@code TextureSheetParticle}/{@code SingleQuadParticle} from 1.21.1.
 *
 * <p>26.x renders quad particles via {@code SingleQuadParticle#extract} into a
 * {@code QuadParticleRenderState}, which only supports camera-aligned quads. However, many HBM particles
 * draw custom geometry (stretched contrails, virtual camera positions, additive
 * sheets). This class therefore keeps the legacy immediate-mode {@link #render} and goes into
 * {@link LegacyParticleGroup}, which records vertices per {@link ParticleRenderType} and submits them as
 * custom geometry.
 *
 * <p>Stonecutter redirects the {@code net.minecraft.client.particle.TextureSheetParticle} import to this
 * class (rule {@code mc26_particles}). Fields and methods retain the legacy names.
 */
public abstract class TextureSheetParticle extends Particle {

	protected float quadSize;
	protected float rCol = 1.0F;
	protected float gCol = 1.0F;
	protected float bCol = 1.0F;
	protected float alpha = 1.0F;
	protected float roll;
	protected float oRoll;
	protected TextureAtlasSprite sprite;

	protected TextureSheetParticle(ClientLevel level, double x, double y, double z) {
		super(level, x, y, z);
		this.quadSize = 0.1F * (this.random.nextFloat() * 0.5F + 0.5F) * 2.0F;
	}

	protected TextureSheetParticle(ClientLevel level, double x, double y, double z,
			double xSpeed, double ySpeed, double zSpeed) {
		super(level, x, y, z, xSpeed, ySpeed, zSpeed);
		this.quadSize = 0.1F * (this.random.nextFloat() * 0.5F + 0.5F) * 2.0F;
	}

	/** Render type in the legacy sense: determines pipeline/blending in {@link LegacyParticleGroup}. */
	public abstract ParticleRenderType getRenderType();

	@Override
	public final net.minecraft.client.particle.ParticleRenderType getGroup() {
		return LegacyParticleGroup.RENDER_TYPE;
	}

	// ----- Sprite -----

	protected void setSprite(TextureAtlasSprite sprite) {
		this.sprite = sprite;
	}

	public void pickSprite(SpriteSet sprites) {
		this.setSprite(sprites.get(this.random));
	}

	public void setSpriteFromAge(SpriteSet sprites) {
		if (!this.removed) {
			this.setSprite(sprites.get(this.age, this.lifetime));
		}
	}

	protected float getU0() {
		return this.sprite == null ? 0.0F : this.sprite.getU0();
	}

	protected float getU1() {
		return this.sprite == null ? 1.0F : this.sprite.getU1();
	}

	protected float getV0() {
		return this.sprite == null ? 0.0F : this.sprite.getV0();
	}

	protected float getV1() {
		return this.sprite == null ? 1.0F : this.sprite.getV1();
	}

	// ----- Color / Size / Light -----

	public float getQuadSize(float partialTick) {
		return this.quadSize;
	}

	@Override
	public Particle scale(float scale) {
		this.quadSize *= scale;
		return super.scale(scale);
	}

	public void setColor(float r, float g, float b) {
		this.rCol = r;
		this.gCol = g;
		this.bCol = b;
	}

	protected void setAlpha(float alpha) {
		this.alpha = alpha;
	}

	/** Old name of {@code Particle#getLightCoords}. */
	protected int getLightColor(float partialTick) {
		return this.getLightCoords(partialTick);
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return super.getLightCoords(partialTick);
	}

	/** NeoForge 1.21.1: bounding box for frustum culling. */
	public AABB getRenderBoundingBox(float partialTick) {
		return this.getBoundingBox().inflate(1.0);
	}

	// ----- Rendering (like SingleQuadParticle in 1.21.1, billboarded to camera) -----

	public void render(VertexConsumer buffer, Camera camera, float partialTick) {
		Quaternionf rotation = new Quaternionf(camera.rotation());
		if (this.roll != 0.0F) {
			rotation.rotateZ(Mth.lerp(partialTick, this.oRoll, this.roll));
		}
		this.renderRotatedQuad(buffer, camera, rotation, partialTick);
	}

	protected void renderRotatedQuad(VertexConsumer buffer, Camera camera, Quaternionf rotation, float partialTick) {
		Vec3 cam = camera.position();
		float x = (float) (Mth.lerp(partialTick, this.xo, this.x) - cam.x());
		float y = (float) (Mth.lerp(partialTick, this.yo, this.y) - cam.y());
		float z = (float) (Mth.lerp(partialTick, this.zo, this.z) - cam.z());
		this.renderRotatedQuad(buffer, rotation, x, y, z, partialTick);
	}

	protected void renderRotatedQuad(VertexConsumer buffer, Quaternionf rotation, float x, float y, float z, float partialTick) {
		float size = this.getQuadSize(partialTick);
		float u0 = this.getU0();
		float u1 = this.getU1();
		float v0 = this.getV0();
		float v1 = this.getV1();
		int light = this.getLightColor(partialTick);
		this.renderVertex(buffer, rotation, x, y, z, 1.0F, -1.0F, size, u1, v1, light);
		this.renderVertex(buffer, rotation, x, y, z, 1.0F, 1.0F, size, u1, v0, light);
		this.renderVertex(buffer, rotation, x, y, z, -1.0F, 1.0F, size, u0, v0, light);
		this.renderVertex(buffer, rotation, x, y, z, -1.0F, -1.0F, size, u0, v1, light);
	}

	private void renderVertex(VertexConsumer buffer, Quaternionf rotation, float x, float y, float z,
			float xOffset, float yOffset, float size, float u, float v, int light) {
		Vector3f pos = new Vector3f(xOffset, yOffset, 0.0F).rotate(rotation).mul(size).add(x, y, z);
		buffer.addVertex(pos.x(), pos.y(), pos.z())
				.setUv(u, v)
				.setColor(this.rCol, this.gCol, this.bCol, this.alpha)
				.setLight(light);
	}
}
