package com.hbm_m.wiaj.builder;

import com.hbm_m.wiaj.VirtualWorld;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Exact 3D-to-2D orthographic projection math matching {@code GuiWorldInAJar.setupRotation(PoseStack)}.
 * Used by both {@link WiajSceneBuilder} (auto-framing) and {@code WiajLayoutVerifier} (camera & UI occlusion checks).
 */
public final class WiajCameraMath {

	private WiajCameraMath() { }

	public record CameraFit(double offsetX, double offsetY, double offsetZ, double zoom) { }

	public static Matrix4f buildMatrix(VirtualWorld world, double yaw, double pitch,
			double offsetX, double offsetY, double offsetZ, double zoom, int screenW, int screenH) {
		Matrix4f m = new Matrix4f();
		m.translate(screenW / 2F, screenH / 2F, 400F);
		m.scale(-10F, -10F, -10F);
		m.scale(1F, 1F, 0.5F);
		m.scale((float) zoom, (float) zoom, (float) zoom);
		m.rotateX((float) Math.toRadians(pitch));
		m.rotateY((float) Math.toRadians(yaw));
		m.translate(world.sizeX / -2F, -world.sizeY / 2F, world.sizeZ / -2F);
		m.translate((float) offsetX, (float) offsetY, (float) offsetZ);
		return m;
	}

	public static double[] projectPoint(Matrix4f m, double wx, double wy, double wz) {
		Vector4f v = new Vector4f((float) wx, (float) wy, (float) wz, 1F);
		v.mul(m);
		return new double[] { v.x(), v.y(), v.z() };
	}

	/**
	 * Projects an axis-aligned 3D box {@code [minX..maxX] x [minY..maxY] x [minZ..maxZ]}
	 * onto screen coordinates, returning {@code [left, top, right, bottom]} in GUI pixels.
	 */
	public static int[] projectBox(double minX, double minY, double minZ,
			double maxX, double maxY, double maxZ,
			VirtualWorld world, double yaw, double pitch,
			double offsetX, double offsetY, double offsetZ, double zoom,
			int screenW, int screenH) {
		Matrix4f m = buildMatrix(world, yaw, pitch, offsetX, offsetY, offsetZ, zoom, screenW, screenH);
		double sMinX = Double.POSITIVE_INFINITY, sMinY = Double.POSITIVE_INFINITY;
		double sMaxX = Double.NEGATIVE_INFINITY, sMaxY = Double.NEGATIVE_INFINITY;
		for (int ix = 0; ix < 2; ix++) {
			double x = ix == 0 ? minX : maxX;
			for (int iy = 0; iy < 2; iy++) {
				double y = iy == 0 ? minY : maxY;
				for (int iz = 0; iz < 2; iz++) {
					double z = iz == 0 ? minZ : maxZ;
					double[] p = projectPoint(m, x, y, z);
					if (p[0] < sMinX) sMinX = p[0];
					if (p[0] > sMaxX) sMaxX = p[0];
					if (p[1] < sMinY) sMinY = p[1];
					if (p[1] > sMaxY) sMaxY = p[1];
				}
			}
		}
		return new int[] {
				(int) Math.floor(sMinX),
				(int) Math.floor(sMinY),
				(int) Math.ceil(sMaxX),
				(int) Math.ceil(sMaxY)
		};
	}

	/**
	 * Solves for {@code (offsetX, offsetY, offsetZ, zoom)} so the target 3D box fits comfortably
	 * inside {@code [safeLeft..safeRight] x [safeTop..safeBottom]} on a {@code screenW x screenH} viewport.
	 */
	public static CameraFit computeFraming(double minX, double minY, double minZ,
			double maxX, double maxY, double maxZ,
			VirtualWorld world, double yaw, double pitch,
			int screenW, int screenH,
			int safeLeft, int safeTop, int safeRight, int safeBottom,
			double maxZoom) {
		int[] unitBox = projectBox(minX, minY, minZ, maxX, maxY, maxZ,
				world, yaw, pitch, 0, 0, 0, 1.0, screenW, screenH);
		double spanX = Math.max(1.0, unitBox[2] - unitBox[0]);
		double spanY = Math.max(1.0, unitBox[3] - unitBox[1]);
		double safeW = Math.max(40.0, safeRight - safeLeft);
		double safeH = Math.max(40.0, safeBottom - safeTop);

		double zoom = Math.min(maxZoom, Math.min((safeW * 0.90) / spanX, (safeH * 0.90) / spanY));
		zoom = Math.max(0.25, zoom);

		// Center of the target box in world space
		double cx = (minX + maxX) * 0.5;
		double cy = (minY + maxY) * 0.5;
		double cz = (minZ + maxZ) * 0.5;

		// Where that center currently projects with offset=0, solved zoom
		Matrix4f m0 = buildMatrix(world, yaw, pitch, 0, 0, 0, zoom, screenW, screenH);
		double[] curScreen = projectPoint(m0, cx, cy, cz);

		double targetScreenX = (safeLeft + safeRight) * 0.5;
		double targetScreenY = (safeTop + safeBottom) * 0.5;

		// Screen delta in GUI pixels -> undo scale(-10 * zoom) -> undo rotateX(pitch) & rotateY(yaw)
		double dxScreen = targetScreenX - curScreen[0];
		double dyScreen = targetScreenY - curScreen[1];

		double vx = dxScreen / (-10.0 * zoom);
		double vy = dyScreen / (-10.0 * zoom);
		double vz = 0.0;

		// Inverse of (rotateX(pitch) * rotateY(yaw)) is rotateY(-yaw) * rotateX(-pitch)
		double pitchRad = Math.toRadians(-pitch);
		double yawRad = Math.toRadians(-yaw);

		double cosP = Math.cos(pitchRad), sinP = Math.sin(pitchRad);
		double y1 = vy * cosP - vz * sinP;
		double z1 = vy * sinP + vz * cosP;
		double x1 = vx;

		double cosY = Math.cos(yawRad), sinY = Math.sin(yawRad);
		double offX = x1 * cosY + z1 * sinY;
		double offY = y1;
		double offZ = -x1 * sinY + z1 * cosY;

		return new CameraFit(offX, offY, offZ, zoom);
	}
}
