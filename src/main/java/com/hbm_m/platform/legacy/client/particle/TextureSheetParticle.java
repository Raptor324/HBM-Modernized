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
 * [26.x] Nachbau von {@code TextureSheetParticle}/{@code SingleQuadParticle} aus 1.21.1.
 *
 * <p>26.x rendert Quad-Partikel über {@code SingleQuadParticle#extract} in einen
 * {@code QuadParticleRenderState}, der nur kamera-ausgerichtete Quadrate kennt. Viele HBM-Partikel
 * zeichnen aber eigene Geometrie (gestreckte Kondensstreifen, virtuelle Kamera-Positionen, additive
 * Sheets). Diese Klasse behält deshalb das alte Immediate-Mode-{@link #render} und landet in
 * {@link LegacyParticleGroup}, die die Vertices pro {@link ParticleRenderType} aufzeichnet und als
 * Custom-Geometry weitergibt.
 *
 * <p>Stonecutter biegt den Import {@code net.minecraft.client.particle.TextureSheetParticle} auf diese
 * Klasse um (Regel {@code mc26_particles}). Felder und Methoden tragen die alten Namen.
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

	/** Render-Typ im alten Sinn: bestimmt Pipeline/Blending in {@link LegacyParticleGroup}. */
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

	// ----- Farbe / Größe / Licht -----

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

	/** Alter Name von {@code Particle#getLightCoords}. */
	protected int getLightColor(float partialTick) {
		return this.getLightCoords(partialTick);
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return super.getLightCoords(partialTick);
	}

	/** NeoForge 1.21.1: Box für das Frustum-Culling. */
	public AABB getRenderBoundingBox(float partialTick) {
		return this.getBoundingBox().inflate(1.0);
	}

	// ----- Rendering (wie SingleQuadParticle in 1.21.1, Billboard zur Kamera) -----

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
