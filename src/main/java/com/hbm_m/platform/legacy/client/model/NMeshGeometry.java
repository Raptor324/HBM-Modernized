package com.hbm_m.platform.legacy.client.model;

import java.util.Map;

import org.joml.Vector3f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;

import com.hbm_m.client.model.nmesh.NMeshData;
import com.hbm_m.client.model.nmesh.NMeshLoader;
import com.hbm_m.main.MainRegistry;
import com.mojang.blaze3d.platform.Transparency;
import com.mojang.math.Transformation;

import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextMap;
import net.neoforged.neoforge.client.model.ExtendedUnbakedGeometry;
import net.neoforged.neoforge.client.model.NeoForgeModelProperties;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;

/**
 * [26.x] NMesh-Geometrie für das neue Modellsystem (UnbakedGeometry → QuadCollection).
 *
 * <p>Ersetzt auf 26.x die alten {@code IGeometryLoader}/{@code BakedModel}-Loader. Gebacken wird
 * immer die ganze {@link NMeshData} (optional gefiltert über {@code parts} bzw. NeoForge
 * {@code visibility}); bewegliche Teile zeichnet Nucleus weiterhin per BER/VBO, die zugehörigen
 * Blöcke sind auf 26.x {@code RenderShape.INVISIBLE}, d. h. das Chunk-Mesh enthält sie nicht.
 * Die Quad-Semantik folgt {@code NMeshPartBakedModel#buildQuadsIfNeeded} (Forge ObjModel):
 * Kd als Vertexfarbe, Ka als Fake-Lightmap bei {@code emissive_ambient}, Richtung aus der Normalen
 * von Vertex 0, Auto-Culling nur für Flächen exakt auf der Blockgrenze.
 */
public final class NMeshGeometry implements ExtendedUnbakedGeometry {

    public record Settings(Identifier model, boolean flipV, boolean shadeQuads, boolean automaticCulling,
                           boolean emissiveAmbient, int tintIndex, @Nullable Identifier textureOverride,
                           java.util.@Nullable List<String> parts) {}

    /** Mehrere Meshes als ein Modell (Maschinen, deren Bauteile je eine eigene Datei haben). */
    public record Composite(java.util.List<NMeshGeometry> meshes) implements ExtendedUnbakedGeometry {
        @Override
        public QuadCollection bake(TextureSlots slots, ModelBaker baker, ModelState state, ModelDebugName debugName,
                                   ContextMap props) {
            QuadCollection.Builder out = new QuadCollection.Builder();
            for (NMeshGeometry mesh : meshes) out.addAll(mesh.bake(slots, baker, state, debugName, props));
            return out.build();
        }
    }

    private final Settings settings;

    public NMeshGeometry(Settings settings) {
        this.settings = settings;
    }

    @Override
    public QuadCollection bake(TextureSlots slots, ModelBaker baker, ModelState state, ModelDebugName debugName,
                               ContextMap props) {
        NMeshData mesh = NMeshLoader.load(settings.model());
        if (mesh == null) mesh = fromDae(settings.model(), settings.flipV());
        if (mesh == null) {
            MainRegistry.LOGGER.error("[26.x] NMesh-Modell {} nicht gefunden ({})", settings.model(), debugName.debugName());
            return QuadCollection.EMPTY;
        }
        Transformation root = props.getOrDefault(NeoForgeModelProperties.TRANSFORM, Transformation.IDENTITY);
        // Wie die alten Loader des Mods: Drehung und Skalierung aus der JSON um die Blockmitte. NeoForges Hilfsfunktion
        // dreht um die Blockecke, damit rutschten gedrehte Modelle (Schienen, Mehrfachbombe) um bis zu einen Block weg.
        Transformation t = root.isIdentity() ? state.transformation() : state.transformation().compose(root);
        boolean hasTransform = !t.isIdentity();
        Transformation tc = hasTransform ? t.blockCenterToCorner() : t;
        Map<String, Boolean> visibility = props.getOrDefault(NeoForgeModelProperties.PART_VISIBILITY, Map.of());

        QuadCollection.Builder out = new QuadCollection.Builder();
        Vector4f pos = new Vector4f();
        Vector3f nrm = new Vector3f();
        float[] tx = new float[4], ty = new float[4], tz = new float[4];
        float[] nx = new float[4], ny = new float[4], nz = new float[4];

        for (NMeshData.SubMesh sm : mesh.subMeshes()) {
            String rootName = !sm.objectName.isEmpty() ? sm.objectName : (!sm.groupName.isEmpty() ? sm.groupName : "default");
            if (!visibility.getOrDefault(rootName, true)) continue;
            if (settings.parts() != null && !settings.parts().isEmpty()
                    && settings.parts().stream().noneMatch(sm::matchesPart)) continue;

            Material.Baked material = resolveMaterial(slots, baker, debugName, sm);
            Transparency transparency = material.forceTranslucent() ? Transparency.TRANSLUCENT : material.sprite().transparency();

            int fakeLight = 0;
            Direction shadeOverride = settings.shadeQuads() ? null : Direction.UP;
            if (settings.emissiveAmbient()) {
                fakeLight = (int) ((sm.kaR + sm.kaG + sm.kaB) * 15 / 3.0f);
                shadeOverride = fakeLight == 0 && settings.shadeQuads() ? null : Direction.UP;
            }

            for (int i = 0, n = sm.indexCount(); i + 2 < n; i += 3) {
                int[] tri = { sm.index(i), sm.index(i + 1), sm.index(i + 2), sm.index(i + 2) };
                QuadBakingVertexConsumer qb = new QuadBakingVertexConsumer();
                qb.setSprite(material, transparency);
                qb.setTintIndex(settings.tintIndex());
                qb.setLightEmission(fakeLight);
                qb.setShadeOverride(shadeOverride);
                for (int c = 0; c < 4; c++) {
                    int b = tri[c];
                    pos.set(sm.posX(b), sm.posY(b), sm.posZ(b), 1f);
                    nrm.set(sm.normX(b), sm.normY(b), sm.normZ(b));
                    if (hasTransform) {
                        tc.transformPosition(pos);
                        tc.transformNormal(nrm);
                    }
                    tx[c] = pos.x; ty[c] = pos.y; tz[c] = pos.z;
                    nx[c] = nrm.x; ny[c] = nrm.y; nz[c] = nrm.z;
                    if (c == 0) qb.setDirection(Direction.getApproximateNearest(nrm.x, nrm.y, nrm.z));
                    float u = sm.u(b);
                    float vv = settings.flipV() ? 1f - sm.v(b) : sm.v(b);
                    qb.addVertex(pos.x, pos.y, pos.z);
                    qb.setColor(sm.kdR * 255f > 255f ? 255 : (int) (sm.kdR * 255f + .5f),
                            sm.kdG * 255f > 255f ? 255 : (int) (sm.kdG * 255f + .5f),
                            sm.kdB * 255f > 255f ? 255 : (int) (sm.kdB * 255f + .5f), 255);
                    qb.setUv(material.sprite().getU(u), material.sprite().getV(vv));
                    qb.setNormal(nrm.x, nrm.y, nrm.z);
                }
                var quad = qb.bakeQuad(baker.interner());
                Direction cull = settings.automaticCulling() ? cullFace(tx, ty, tz, nx, ny, nz) : null;
                if (cull == null) out.addUnculledFace(quad);
                else out.addCulledFace(cull, quad);
            }
        }
        return out.build();
    }

    /**
     * Ersatz für Modelle, die es nur als COLLADA (.dae) gibt (z. B. transition_seal): Szene bei t = 0
     * des ersten Clips abflachen, ein Teilnetz pro Knoten. V wird so abgelegt, dass das Ergebnis dem
     * alten {@code DaeQuadBaker} (v = 1 - uv) entspricht.
     */
    private static @Nullable NMeshData fromDae(Identifier model, boolean flipV) {
        com.hbm_m.client.loader.dae.DaeModel dae;
        try {
            dae = com.hbm_m.client.loader.dae.DaeModel.load(model);
        } catch (RuntimeException e) {
            return null;
        }
        com.hbm_m.client.loader.dae.DaeAnimation clip = dae.animations.isEmpty() ? null : dae.animations.values().iterator().next();
        java.util.List<NMeshData.SubMesh> subs = new java.util.ArrayList<>();
        for (com.hbm_m.client.loader.dae.DaeNode node : dae.sceneRoots) collectDae(node, new org.joml.Matrix4f(), clip, flipV, subs);
        return subs.isEmpty() ? null : new NMeshData(model, subs);
    }

    private static void collectDae(com.hbm_m.client.loader.dae.DaeNode node, org.joml.Matrix4f parent,
                                   com.hbm_m.client.loader.dae.@Nullable DaeAnimation clip, boolean flipV,
                                   java.util.List<NMeshData.SubMesh> out) {
        org.joml.Matrix4f m = new org.joml.Matrix4f(parent).mul(node.localMatrix(0F, clip));
        com.hbm_m.client.loader.dae.DaeMesh mesh = node.mesh;
        if (mesh != null && mesh.positions != null && !mesh.tris.isEmpty()) {
            float[] p = mesh.positions;
            float[] n = mesh.normals == null || mesh.normals.length == 0
                    ? com.hbm_m.client.loader.dae.DaeModel.computeNormals(mesh) : mesh.normals;
            float[] uv = mesh.uvs;
            java.util.List<int[]> tris = new java.util.ArrayList<>();
            for (int[] t : mesh.tris) if (t.length >= 9) tris.add(t);
            float[] positions = new float[tris.size() * 3 * 3];
            int[] normals = new int[tris.size() * 3];
            float[] uvs = new float[tris.size() * 3 * 2];
            int[] idx = new int[tris.size() * 3];
            float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, minZ = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE, maxZ = -Float.MAX_VALUE;
            Vector4f pos = new Vector4f();
            Vector3f nrm = new Vector3f();
            int vi = 0;
            for (int[] t : tris) {
                for (int c = 0; c < 3; c++) {
                    int pi = t[c * 3] * 3, ni = t[c * 3 + 1] * 3, ui = t[c * 3 + 2] * 2;
                    if (pi >= 0 && pi + 2 < p.length) m.transform(p[pi], p[pi + 1], p[pi + 2], 1F, pos);
                    else pos.set(0, 0, 0, 1);
                    if (ni >= 0 && ni + 2 < n.length) nrm.set(n[ni], n[ni + 1], n[ni + 2]); else nrm.set(0, 1, 0);
                    m.transformDirection(nrm);
                    if (nrm.lengthSquared() > 1.0E-8F) nrm.normalize();
                    float u = uv != null && ui >= 0 && ui + 1 < uv.length ? uv[ui] : 0F;
                    float v = uv != null && ui >= 0 && ui + 1 < uv.length ? uv[ui + 1] : 0F;
                    positions[vi * 3] = pos.x; positions[vi * 3 + 1] = pos.y; positions[vi * 3 + 2] = pos.z;
                    normals[vi] = NMeshData.SubMesh.packNormal(nrm.x, nrm.y, nrm.z);
                    uvs[vi * 2] = u;
                    uvs[vi * 2 + 1] = flipV ? v : 1F - v;
                    minX = Math.min(minX, pos.x); minY = Math.min(minY, pos.y); minZ = Math.min(minZ, pos.z);
                    maxX = Math.max(maxX, pos.x); maxY = Math.max(maxY, pos.y); maxZ = Math.max(maxZ, pos.z);
                    idx[vi] = vi;
                    vi++;
                }
            }
            out.add(new NMeshData.SubMesh(node.name, "", "default", "", 1F, 1F, 1F, 0F, 0F, 0F,
                    minX, minY, minZ, maxX, maxY, maxZ, vi, positions, normals, uvs, null, idx));
        }
        for (com.hbm_m.client.loader.dae.DaeNode child : node.children) collectDae(child, m, clip, flipV, out);
    }

    /** Gleiche Auflösung wie der alte Loader: Override, {@code #ref}, direkter Pfad, Materialname, Standard-Slots. */
    private Material.Baked resolveMaterial(TextureSlots slots, ModelBaker baker, ModelDebugName name, NMeshData.SubMesh sm) {
        var materials = baker.materials();
        if (settings.textureOverride() != null) {
            return materials.get(new Material(settings.textureOverride()), name);
        }
        String mapKd = sm.mapKdTexture;
        if (!mapKd.isEmpty() && mapKd.charAt(0) == '#') {
            String ref = mapKd.substring(1);
            if (slots.getMaterial(ref) != null) return materials.resolveSlot(slots, ref, name);
        } else if (!mapKd.isEmpty()) {
            Identifier tex = Identifier.tryParse(mapKd);
            if (tex != null) return materials.get(new Material(tex), name);
        }
        for (String key : new String[] { sm.materialName, sm.objectName, sm.groupName, "default", "surface", "texture" }) {
            if (!key.isEmpty() && slots.getMaterial(key) != null) return materials.resolveSlot(slots, key, name);
        }
        return materials.resolveSlot(slots, "particle", name);
    }

    private static @Nullable Direction cullFace(float[] x, float[] y, float[] z, float[] nx, float[] ny, float[] nz) {
        if (eq4(x, 0f) && nx[0] < 0) return Direction.WEST;
        if (eq4(x, 1f) && nx[0] > 0) return Direction.EAST;
        if (eq4(z, 0f) && nz[0] < 0) return Direction.NORTH;
        if (eq4(z, 1f) && nz[0] > 0) return Direction.SOUTH;
        if (eq4(y, 0f) && ny[0] < 0) return Direction.DOWN;
        if (eq4(y, 1f) && ny[0] > 0) return Direction.UP;
        return null;
    }

    private static boolean eq4(float[] v, float p) {
        return Math.abs(v[0] - p) < 1e-5f && Math.abs(v[1] - p) < 1e-5f && Math.abs(v[2] - p) < 1e-5f && Math.abs(v[3] - p) < 1e-5f;
    }
}
