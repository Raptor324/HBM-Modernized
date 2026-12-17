package com.hbm_m.client.render;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GL44;
import org.lwjgl.opengl.GL45;
import org.lwjgl.system.MemoryUtil;

import com.hbm_m.main.MainRegistry;
import com.hbm_m.platform.RenderHooks;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;

/**
 * Lazy-built companion VBO+VAO that holds geometry in a vertex format compatible
 * with the {@code ExtendedShader} returned by Iris/Oculus for {@code ShaderKey.BLOCK_ENTITY}.
 * <p>
 * The data is produced by a {@link BufferBuilder} starting from
 * {@link DefaultVertexFormat#NEW_ENTITY}; when Iris is loaded its mixin extends
 * the format on the fly to {@code IrisVertexFormats.ENTITY} so that fields like
 * {@code midTexCoord}, {@code tangent}, {@code entityId}, {@code blockEntityId}
 * and {@code uv_mid_block} are populated automatically.
 * <p>
 * The companion mesh is built once per part on first request from the render
 * thread; if the build fails (e.g. Iris not loaded, build off-thread) the mesh
 * is marked failed and the calling code is expected to fall back to vanilla
 * paths.
 */

@OnlyIn(Dist.CLIENT)
public final class IrisCompanionMesh {

    /**
     * Linker-resolved locations forced by Oculus {@code ProgramCreator} for every
     * Iris pack program — independent of the element's index in
     * {@code IrisVertexFormats.ENTITY}.
     */
    private static final int IRIS_ATTRIB_ENTITY = 11;
    private static final int IRIS_ATTRIB_MID_TEX = 12;
    private static final int IRIS_ATTRIB_TANGENT = 13;

    @org.jetbrains.annotations.Nullable
    private final com.hbm_m.client.model.nmesh.NMeshPartBakedModel nmeshModel;
    private final List<BakedQuad> quads;
    private final boolean normalizeUv;
    private String debugName = "unknown";
    private int vaoId = -1;
    private int vboId = -1;
    private int eboId = -1;
    private int indexCount = 0;
    private int vertexCount = 0;
    // VRAM accounting: store sizes captured at each
    // allocation, so MeshRenderCache.irisCompanionVramBytes() can total the
    // per-part companion footprint for the F3 breakdown without GL queries.
    /** Companion VBO store bytes (set in ensureBuilt). */
    private long vboStoreBytes = 0L;
    /** Companion EBO store bytes (set in ensureBuilt). */
    private long eboStoreBytes = 0L;
    /** Lightmap VBO + staging stores (set in reallocateLightmapBuffers; includes the x4 ring on the persistent path). */
    private long lightmapStoreBytes = 0L;
    /** Base mesh indices (CPU copy of the EBO) - for GPU-bake instanced expansion. */
    private int[] baseIndices;
    /**
     * GL attribute location of the per-vertex lightmap (UV2) within this VAO.
     * Set during {@link #ensureBuilt()}; -1 when the format does not contain a
     * UV2 element.
     * <p>
     * By default the array for this attribute is <b>disabled</b> in the VAO so
     * callers can supply a per-draw constant via {@code glVertexAttribI2i(uv2Location, ...)}.
     * Callers that need a smooth per-vertex lighting gradient across the mesh
     * can instead flip to <i>per-vertex</i> mode via
     * {@link #activatePerVertexLightmap()} — that path binds an auxiliary VBO
     * ({@link #lightmapVboId}) to this attribute, whose contents are populated
     * per-instance by {@link #writeInstanceLightmap(int, float[])} using
     * precomputed trilinear weights ({@link #perVertexCornerWeights}).
     */
    private int uv2Location = -1;
    private int colorLocation = -1;
    private boolean built = false;
    private boolean failed = false;

    // ------------------------------------------------------------------------
    // Per-vertex trilinear lightmap path (used under Iris / Oculus).
    // ------------------------------------------------------------------------

    /**
     * Object-space AABB of the mesh, computed at build time from the raw quad
     * vertex positions. Used as the trilinear interpolation domain for
     * {@link #perVertexCornerWeights}.
     * <p>
     * Laid out as {@code [minX, minY, minZ, maxX, maxY, maxZ]}.
     */
    private final float[] objBbox = new float[6];

    // Reusable write array; grown on demand.
    private short[] lightmapTempArray = new short[0];

    /**
     * Per-vertex trilinear weights relative to the 8 corners of {@link #objBbox}.
     * Laid out as {@code [vertexCount * 8]}; for vertex {@code v}, indices
     * {@code v*8..v*8+7} are the weight contributions of corners 0..7, where
     * corner index encodes {@code bit 0 = x, bit 1 = y, bit 2 = z} with the
     * bit set meaning "take the max side". This matches
     * {@code LightSampleCache.sample8} and the non-instanced shader path.
     * <p>
     * Each vertex's 8 weights sum to 1, so the per-vertex UV2 computed as
     * {@code sum(weight[c] * cornerUV[c], c=0..7)} is a proper trilinear
     * interpolation at the vertex position. Precomputed once at build time;
     * per frame we only pay the 16 fused mul-adds per vertex per instance to
     * combine them with the instance's 8 corner UV2 samples.
     * <p>
     * {@code null} when the mesh has fewer than 4 vertices (nothing to weight)
     * or if {@link #ensureBuilt} has not run yet.
     */
    private float[] perVertexCornerWeights;
    private float[] weldedPositions;
    /**
     * GL buffer holding per-instance per-vertex UV2 values. Laid out as
     * {@code instanceSlots[maxInstanceSlots] × vertexCount × 2 × sizeof(USHORT)}
     * = {@code 4 bytes} per vertex per instance. On the persistent coherent
     * path (GL 4.4+) the store is ring-sized — {@code LIGHTMAP_RING_DEPTH}
     * generations × that layout — so each write pass lands in its own region
     * (audit G1); the non-persistent fallback keeps a single generation.
     * <p>
     * Bound to {@link #uv2Location} in the VAO after the first
     * {@link #activatePerVertexLightmap()} call. Per-draw the caller rebinds
     * the UV2 attribute pointer with a new byte offset ({@code slotIndex *
     * vertexCount * 4}, ring-scaled per generation on the persistent path) to
     * select which instance's UV2 data is read.
     * <p>
     * Sized dynamically by {@link #ensureLightmapCapacity(int)}; {@code -1}
     * when not yet allocated.
     */
    private int lightmapVboId = -1;

    /**
     * Native-order CPU scratch for {@link #lightmapVboId}; we write USHORT
     * pairs into it via {@link #writeInstanceLightmap} and flush to the GPU
     * with a single {@code glBufferSubData} call per frame to minimize driver
     * overhead. Sized to match {@link #lightmapVboId}.
     */
    private ByteBuffer lightmapCpuScratch;
    /** Persistent-mapped view of {@link #lightmapVboId} when available (GL 4.4+). */
    private ByteBuffer lightmapMapped;
    /** Short view of either {@link #lightmapMapped} or {@link #lightmapCpuScratch}. */
    private ShortBuffer lightmapShortView;
    /** True when {@link #lightmapMapped} is active and coherent. */
    private boolean lightmapPersistentMapped = false;
    /**
     * True when we wrote into the persistent mapped buffer this frame. Kept as
     * write-tracking state only (audit G2): a coherent persistent mapping needs
     * no barrier for the GPU to see client writes, so the flag has no consumer
     * on the persistent path anymore.
     */
    private boolean lightmapPersistentDirty = false;
    /**
     * True once {@code glBufferStorage} has created an immutable store for
     * {@link #lightmapVboId}. {@code glBufferData} is then illegal
     * (GL_INVALID_OPERATION) even if the persistent map failed — updates must
     * go through {@code glBufferSubData}/{@code glCopyBufferSubData}, which is
     * legal thanks to GL_DYNAMIC_STORAGE_BIT.
     */
    private boolean lightmapImmutableStore = false;

    // Optional staging upload path (Embeddium-style): write into a persistently-mapped staging buffer,
    // then glCopyBufferSubData into lightmapVboId. Guarded by a fence so we never overwrite the
    // staging source region before the driver has consumed it. If the fence hasn't signaled,
    // we transparently fall back to the classic CPU scratch + glBufferSubData path.
    private int lightmapStagingVboId = -1;
    private ByteBuffer lightmapStagingMapped;
    private ShortBuffer lightmapStagingShortView;
    private long lightmapStagingFence = 0L; // GLsync handle stored as long by LWJGL
    private boolean lightmapStagingAvailable = false;

    // ------------------------------------------------------------------------
    // Ring generations for the persistent coherent lightmap store (audit G1).
    // ------------------------------------------------------------------------
    //
    // A persistent COHERENT mapping makes client writes visible to vertex
    // fetch immediately, so overwriting a slot while an in-flight draw still
    // vertex-fetches those bytes tears the draw's lighting. A single store has
    // that window on every rewrite: an LRU-evicted slot can be a frame or two
    // old — inside typical driver queue latency (capacities run as low as
    // 1–32 slots). The ring gives each write pass its own generation region:
    // slot data for generation g lives at (g * capacity + slot) * 4 bytes per
    // vertex, and per-generation fences gate the reuse of the oldest region.
    //
    // Depth 4 in WRITE-PASS units covers 2 frames when a mesh is written in
    // both the shadow and the main pass, and up to 4 when only the main pass
    // writes. Correctness does not depend on the depth — before overwriting
    // any generation the fence poll below skips the write until the GPU has
    // drained it (never stalling the render thread: zero-timeout poll only).
    // Only the persistent path (GL 4.4+) uses the ring; the non-persistent
    // fallback (CPU scratch / staging + its own fence) keeps single-store
    // layout and behavior unchanged.
    private static final int LIGHTMAP_RING_DEPTH = 4; // power of two
    private static final int LIGHTMAP_RING_MASK = LIGHTMAP_RING_DEPTH - 1;
    /** Generation (0..DEPTH-1) the current write phase targets. */
    private int lightmapRingGen = LIGHTMAP_RING_DEPTH - 1;
    /**
     * Per-generation fence covering every draw that could still be reading
     * that generation's region. Created lazily at reuse-check time (stream
     * ordered after all prior submissions) and polled with a ZERO timeout —
     * an unsignaled fence skips that pass's writes instead of stalling.
     */
    private final long[] lightmapRingFences = new long[LIGHTMAP_RING_DEPTH];
    /**
     * True when draws were bound to a generation's region since its fence was
     * last armed — a fence must be (re)issued before that region is reused.
     */
    private final boolean[] lightmapRingFencePending = new boolean[LIGHTMAP_RING_DEPTH];
    /** True between the first write of a pass and the pass's activate call. */
    private boolean lightmapRingPhaseOpen = false;
    /** Fence verdict for the current write phase: false skips all its writes. */
    private boolean lightmapRingPhaseWritable = true;

    /**
     * Number of instance slots the current {@link #lightmapVboId} /
     * {@link #lightmapCpuScratch} can hold. Grown by
     * {@link #ensureLightmapCapacity(int)} as the peak instance count per
     * frame rises, and decayed back toward the recent peak after a sustained
     * lull ({@link #lightmapRecentPeakSlots}).
     */
    private int lightmapInstanceCapacity = 0;

    /**
     * Whether the VAO's UV2 attribute is currently bound to
     * {@link #lightmapVboId} (per-vertex mode) or disabled (per-draw constant
     * mode — the legacy {@code glVertexAttribI2i} path). Toggled by
     * {@link #activatePerVertexLightmap()} and {@link #restoreConstantLightmap()}.
     */
    private boolean perVertexLightmapActive = false;

    /**
     * Current byte offset into {@link #lightmapVboId} used by the VAO's UV2
     * attribute pointer. Cached so {@link #bindLightmapForInstance(int)} can
     * elide redundant {@code glVertexAttribIPointer} calls when adjacent
     * draws use the same instance slot (shouldn't happen in practice, but the
     * check is free and insures against bugs).
     */
    private int lightmapCurrentSlot = -1;

    // ------------------------------------------------------------------------
    // Slot allocator for per-vertex lightmaps (caches identical cornerUV16).
    // ------------------------------------------------------------------------

    /** Hash -> slot index mapping for recently used per-vertex lightmaps. */
    private final it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap lightmapKeyToSlot
            = new it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap();
    /** Reverse mapping slot -> hash key (0 when slot unused). */
    private long[] lightmapSlotKey = new long[0];
    /**
     * Per-slot monotonic stamp of when it was last (re)allocated. Eviction
     * picks the OLDEST slot (true LRU) instead of a blind round-robin cursor,
     * so a slot still likely in GPU flight on the coherent persistent-mapped
     * path is not reclaimed ahead of an older, long-idle one. (The remaining
     * cross-frame overwrite window on that path is closed by the ring + fence
     * gates — see the ring fields above.)
     */
    private long[] lightmapSlotLastUsed = new long[0];
    /**
     * Ring generation a slot's current content was written in (persistent
     * path only; sized to {@link #lightmapInstanceCapacity}). Draws must
     * vertex-fetch a slot at {@code (gen * capacity + slot)} so a skipped
     * (fence-gated) rewrite keeps serving the previous, still-coherent
     * generation's data instead of torn bytes.
     */
    private int[] lightmapSlotGen = new int[0];
    private long lightmapSlotAllocCounter = 0L;
    /** Next slot to evict when capacity is full. */
    private int lightmapEvictCursor = 0;
    /** Tracks dirty slot range for fallback upload path. */
    private int lightmapDirtyMinSlot = Integer.MAX_VALUE;
    private int lightmapDirtyMaxSlot = -1;

    private static VertexFormat cachedIrisFormat = null;
    private static Map<String, Integer> cachedElementOffsets = null;
    private static Map<String, VertexFormatElement> cachedElementByName = null;
    private static int cachedStride = 0;

    /**
     * Cached actual {@link VertexFormat} the buffer was built with - usually
     * {@code IrisVertexFormats.ENTITY} when Iris is loaded, or plain
     * {@link DefaultVertexFormat#NEW_ENTITY} otherwise. Held so
     * {@link #prepareForShader(int)} can look up per-element offsets and bind
     * VBO data at linker-resolved locations.
     */
    private VertexFormat actualFormat;
    /**
     * Byte offset within one vertex of each named element in {@link #actualFormat},
     * keyed by the element's name in the format's element-mapping (e.g.
     * {@code "iris_Entity"}, {@code "mc_midTexCoord"}, {@code "at_tangent"}).
     */
    private final Map<String, Integer> elementOffsets = new HashMap<>();
    /**
     * Reverse lookup from element name to {@link VertexFormatElement} so
     * {@link #prepareForShader(int)} can read the element's GL type and
     * component count without re-iterating the format.
     */
    private final Map<String, VertexFormatElement> elementByName = new HashMap<>();

    /**
     * Small ring buffer of recently-bound shader program IDs. {@link #prepareForShader(int)}
     * skips its (relatively expensive) work whenever the requested program is
     * present in this set - the VAO retains the attribute pointers we set the
     * first time around.
     * <p>
     * <b>Why a ring buffer instead of a single int.</b> When Iris is enabled with
     * shadow casting, every render frame walks our companion mesh through TWO
     * different programs: the {@code SHADOW_*} variant during the shadow pass and
     * the {@code BLOCK_ENTITY} variant during the main pass. A single-slot cache
     * would miss on every other call (shadow → main → shadow → main) and re-do
     * the GLSL attribute resolution + VBO pointer rebinds each time, which the
     * profiler showed accounting for ~5.92% of frame time. A 4-slot ring buffer
     * gives us room for shadow + main + a couple of extras (HAND, ENTITIES_CUTOUT
     * fallbacks) without ever evicting the two we hit every frame.
     * <p>
     * On F3+T the Iris pipeline is rebuilt and {@code ExtendedShader} is given
     * fresh program IDs, which invalidates these slots automatically; on the next
     * draw we re-resolve the linker locations against the new program.
     */
    private static final int CACHED_PROGRAM_SLOTS = 4;
    private final int[] cachedProgramIds = new int[CACHED_PROGRAM_SLOTS];
    private int nextCacheSlot = 0;
    /**
     * Pipeline generation that {@link #cachedProgramIds} was populated under.
     * GL drivers recycle deleted program IDs on pipeline rebuild, so a cached
     * integer ID by itself is not a safe key - after an Iris pack swap or
     * settings-apply the new program can reuse an ID we previously linked,
     * and our ring-buffer hit wrongly skips {@link #bindIrisAttribute}
     * re-resolving against the new program's linker layout. We pair each ID
     * with the {@link com.hbm_m.client.render.shader.IrisExtendedShaderAccess#getPipelineGeneration()
     * pipeline generation}; when the generation moves the entire ring buffer
     * is considered stale and gets wiped.
     */
    private long cachedProgramPipelineGeneration = -1L;

    /**
     * Set when {@link #primeIrisExtendedVertexAttributes(int)} baked iris_Entity /
     * mc_midTexCoord / at_tangent into this VAO at build time. Draw paths then
     * skip {@code glEnableVertexAttribArray} entirely (the source of
     * {@code Array object is not active} spam when Embeddium leaves VAO 0 bound
     * between our bind check and the enable call).
     */
    private boolean irisExtendedAttrsPrimedInVao = false;

    {
        for (int i = 0; i < CACHED_PROGRAM_SLOTS; i++) cachedProgramIds[i] = -1;
    }

    public IrisCompanionMesh(List<BakedQuad> quads) {
        this(null, quads, false);
    }

    public IrisCompanionMesh(@org.jetbrains.annotations.Nullable com.hbm_m.client.model.nmesh.NMeshPartBakedModel nmeshModel,
                             @org.jetbrains.annotations.Nullable List<BakedQuad> fallbackQuads) {
        this(nmeshModel, fallbackQuads, false);
    }

    public IrisCompanionMesh(@org.jetbrains.annotations.Nullable com.hbm_m.client.model.nmesh.NMeshPartBakedModel nmeshModel,
                             @org.jetbrains.annotations.Nullable List<BakedQuad> fallbackQuads,
                             boolean normalizeUv) {
        this.nmeshModel = nmeshModel;
        this.quads = fallbackQuads != null ? fallbackQuads : List.of();
        this.normalizeUv = normalizeUv;
    }

    public String getDebugName() {
        return debugName;
    }

    public void setDebugName(String debugName) {
        this.debugName = (debugName != null && !debugName.isEmpty()) ? debugName : "unknown";
    }

    /**
     * Attempts to build the companion mesh. Must be called on the render thread.
     * Returns {@code true} on success, {@code false} if a previous build failed
     * or this build attempt failed.
     */
    public boolean ensureBuilt() {
        if (built) return true;
        if (failed) return false;
        if ((quads == null || quads.isEmpty()) && (nmeshModel == null || nmeshModel.isEmpty())) {
            failed = true;
            return false;
        }
        if (!RenderSystem.isOnRenderThread()) {
            return false;
        }

        int previousVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);

        try (var scratch = new RenderHooks.MeshScratch()) {
            if (nmeshModel != null && !nmeshModel.isEmpty()) {
                if (buildFromNMesh()) {
                    return true;
                }
                if (quads == null || quads.isEmpty()) {
                    failed = true;
                    return false;
                }
            }
            // First pass: compute the mesh's object-space AABB so we can bake
            // per-vertex trilinear weights relative to it. Done before feeding
            // quads into the BufferBuilder because BufferBuilder.putBulkData
            // hides the raw vertex positions behind format conversion; the
            // bbox must be derived from the unmodified BakedQuad data.
            computeObjBboxAndWeights();

            // Begin with NEW_ENTITY; Iris mixin extends to IrisVertexFormats.ENTITY when loaded.
            BufferBuilder builder = scratch.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY, quads.size() * 256);

            PoseStack.Pose neutralPose = new PoseStack().last();
            // Bake max sky+block light into UV2 so shader packs that read the
            // lightmap (BSL, Photon, Sildurs, ...) don't render the geometry as
            // pitch black at runtime. The companion VBO is shared between every
            // instance of this part, so we cannot vary the lightmap per machine
            // position without uploading per-instance attributes that the pack
            // shader can read - for now treat machines as fully lit, which
            // approximates the brightness of the baked-model path closely enough.
            final int fullBrightLight = LightTexture.pack(15, 15);
            for (BakedQuad quad : quads) {
                RenderHooks.putBulkData(builder, neutralPose, quad, 
                        1.0F, 1.0F, 1.0F, 1.0F, 
                        fullBrightLight, OverlayTexture.NO_OVERLAY, false);
            }

            //? if < 1.21.1 {
            BufferBuilder.RenderedBuffer rendered = builder.end();
            BufferBuilder.DrawState drawState = rendered.drawState();
            VertexFormat actualFormat = drawState.format();
            this.actualFormat = actualFormat;
            ByteBuffer vertexBytes = rendered.vertexBuffer();
            this.vertexCount = drawState.vertexCount();
            //?} else {
            /*var rendered = builder.buildOrThrow();
            var drawState = rendered.drawState();
            VertexFormat actualFormat = drawState.format();
            this.actualFormat = actualFormat;
            ByteBuffer vertexBytes = rendered.vertexBuffer();
            this.vertexCount = drawState.vertexCount();
            *///?}

            recordFormatElements(actualFormat);

            this.vaoId = GL30.glGenVertexArrays();
            this.vboId = GL15.glGenBuffers();
            if (vaoId == 0 || vboId == 0) {
                throw new IllegalStateException("Failed to generate companion VAO/VBO");
            }
            com.hbm_m.client.render.debug.GlDebugMarkers.labelVao(this.vaoId, "IrisComp_" + debugName + "_VAO");
            com.hbm_m.client.render.debug.GlDebugMarkers.labelBuffer(this.vboId, "IrisComp_" + debugName + "_VBO");

            int stride = RenderHooks.getVertexSize(actualFormat);
            int normalOff = elementOffsets.getOrDefault("normal", 32);
            int rawVertCount = this.vertexCount;
            int quadCount = rawVertCount / 4;
            int tableSize = Integer.highestOneBit(Math.max(16, rawVertCount * 2) - 1) << 1;
            int tableMask = tableSize - 1;
            int[] hashTable = new int[tableSize];
            java.util.Arrays.fill(hashTable, -1);
            int[] vertRemap = new int[rawVertCount];
            int[] uniqueRawIdx = new int[rawVertCount];
            int uniqueCount = 0;
            long srcBaseAddr = MemoryUtil.memAddress(vertexBytes);

            for (int v = 0; v < rawVertCount; v++) {
                long vAddr = srcBaseAddr + (long) v * stride;
                // Hash Position (words 0..2), Color (word 3), UV0 (words 4..5), and Normal (3 bytes @ normalOff),
                // ignoring the uninitialized padding byte and per-quad midTexCoord average so shared vertices
                // across adjacent triangles weld together identically to PartGeometry.
                int w0 = MemoryUtil.memGetInt(vAddr);
                int w1 = MemoryUtil.memGetInt(vAddr + 4L);
                int w2 = MemoryUtil.memGetInt(vAddr + 8L);
                int w3 = MemoryUtil.memGetInt(vAddr + 12L);
                int w4 = MemoryUtil.memGetInt(vAddr + 16L);
                int w5 = MemoryUtil.memGetInt(vAddr + 20L);
                int nxyz = MemoryUtil.memGetInt(vAddr + normalOff) & 0x00FFFFFF;

                int h = w0 * 31 + w1;
                h = h * 31 + w2;
                h = h * 31 + w3;
                h = h * 31 + w4;
                h = h * 31 + w5;
                h = h * 31 + nxyz;
                h ^= (h >>> 16);

                int slot = h & tableMask;
                int found = -1;
                while (true) {
                    int cand = hashTable[slot];
                    if (cand < 0) {
                        found = uniqueCount++;
                        uniqueRawIdx[found] = v;
                        hashTable[slot] = found;
                        break;
                    }
                    long candAddr = srcBaseAddr + (long) uniqueRawIdx[cand] * stride;
                    if (MemoryUtil.memGetInt(candAddr) == w0
                            && MemoryUtil.memGetInt(candAddr + 4L) == w1
                            && MemoryUtil.memGetInt(candAddr + 8L) == w2
                            && MemoryUtil.memGetInt(candAddr + 12L) == w3
                            && MemoryUtil.memGetInt(candAddr + 16L) == w4
                            && MemoryUtil.memGetInt(candAddr + 20L) == w5
                            && (MemoryUtil.memGetInt(candAddr + normalOff) & 0x00FFFFFF) == nxyz) {
                        found = cand;
                        break;
                    }
                    slot = (slot + 1) & tableMask;
                }
                vertRemap[v] = found;
            }

            int[] tempIndices = new int[quadCount * 6];
            int validIdxCount = 0;
            for (int q = 0, base = 0; q < quadCount; q++, base += 4) {
                int i0 = vertRemap[base];
                int i1 = vertRemap[base + 1];
                int i2 = vertRemap[base + 2];
                int i3 = vertRemap[base + 3];
                if (i0 != i1 && i1 != i2 && i2 != i0) {
                    tempIndices[validIdxCount++] = i0;
                    tempIndices[validIdxCount++] = i1;
                    tempIndices[validIdxCount++] = i2;
                }
                if (i2 != i3 && i3 != i0 && i0 != i2) {
                    tempIndices[validIdxCount++] = i2;
                    tempIndices[validIdxCount++] = i3;
                    tempIndices[validIdxCount++] = i0;
                }
            }
            int[] indices = java.util.Arrays.copyOf(tempIndices, validIdxCount);
            this.vertexCount = uniqueCount;
            this.weldedPositions = new float[uniqueCount * 3];

            ByteBuffer weldedBuf = MemoryUtil.memAlloc(uniqueCount * stride);
            try {
                long dstBaseAddr = MemoryUtil.memAddress(weldedBuf);
                for (int u = 0; u < uniqueCount; u++) {
                    long sAddr = srcBaseAddr + (long) uniqueRawIdx[u] * stride;
                    MemoryUtil.memCopy(sAddr, dstBaseAddr + (long) u * stride, stride);
                    this.weldedPositions[u * 3]     = MemoryUtil.memGetFloat(sAddr);
                    this.weldedPositions[u * 3 + 1] = MemoryUtil.memGetFloat(sAddr + 4L);
                    this.weldedPositions[u * 3 + 2] = MemoryUtil.memGetFloat(sAddr + 8L);
                }
                weldedBuf.position(0).limit(uniqueCount * stride);

                GlStateManager._glBindVertexArray(vaoId);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vboId);
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, weldedBuf, GL15.GL_STATIC_DRAW);
                this.vboStoreBytes = weldedBuf.remaining();
            } finally {
                MemoryUtil.memFree(weldedBuf);
            }

            this.eboId = GL15.glGenBuffers();
            com.hbm_m.client.render.debug.GlDebugMarkers.labelBuffer(this.eboId, "IrisComp_" + debugName + "_EBO");
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, eboId);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, GL15.GL_STATIC_DRAW);
            this.indexCount = indices.length;
            this.eboStoreBytes = (long) indices.length * 4L;
            this.baseIndices = indices;

            setupVaoAttributes(actualFormat, stride);

            //? if < 1.21.1 {
            rendered.release();
            //?} else {
            /*rendered.close();
            *///?}
            
            built = true;
            MainRegistry.LOGGER.debug(
                "IrisCompanionMesh: built {} quads, format stride {} bytes, {} attribute(s)",
                quadCount, stride, RenderHooks.getElements(actualFormat).size());
            return true;
        } catch (Exception t) {
            MainRegistry.LOGGER.warn("IrisCompanionMesh: build failed ({}); will fall back to vanilla path",
                t.getMessage());
            failed = true;
            destroy();
            return false;
        } finally {
            GlStateManager._glBindVertexArray(previousVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
        }
    }

    /**
     * Binds iris_Entity / mc_midTexCoord / at_tangent at the fixed Oculus
     * locations (11/12/13). Caller must already have {@link #vaoId} bound.
     */
    private void primeIrisExtendedVertexAttributes(int stride) {
        if (!elementOffsets.containsKey("iris_Entity")) {
            irisExtendedAttrsPrimedInVao = false;
            return;
        }
        int previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vboId);
            bindIrisVertexAttributeAtLocation(IRIS_ATTRIB_ENTITY, "iris_Entity", stride);
            bindIrisVertexAttributeAtLocation(IRIS_ATTRIB_MID_TEX, "mc_midTexCoord", stride);
            bindIrisVertexAttributeAtLocation(IRIS_ATTRIB_TANGENT, "at_tangent", stride);
            irisExtendedAttrsPrimedInVao = true;
        } finally {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
        }
    }

    private static synchronized void ensureIrisFormat() {
        if (cachedIrisFormat != null) return;
        try (var scratch = new RenderHooks.MeshScratch()) {
            BufferBuilder dummy = scratch.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.NEW_ENTITY, 256);
            //? if < 1.21.1 {
            for (int i = 0; i < 3; i++) {
                dummy.vertex(0, 0, 0).color(255, 255, 255, 255).uv(0, 0).overlayCoords(0, 10).uv2(0, 0).normal(0, 1, 0).endVertex();
            }
            BufferBuilder.RenderedBuffer rendered = dummy.end();
            VertexFormat actualFormat = rendered.drawState().format();
            rendered.release();
            //?} else {
            /*for (int i = 0; i < 3; i++) {
                dummy.addVertex(0, 0, 0).setColor(255, 255, 255, 255).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0).setNormal(0, 1, 0);
            }
            var rendered = dummy.buildOrThrow();
            VertexFormat actualFormat = rendered.drawState().format();
            rendered.close();
            *///?}

            Map<String, Integer> offsets = new HashMap<>();
            Map<String, VertexFormatElement> elements = new HashMap<>();
            parseFormatElements(actualFormat, offsets, elements);
            int stride = RenderHooks.getVertexSize(actualFormat);

            cachedIrisFormat = actualFormat;
            cachedElementOffsets = Map.copyOf(offsets);
            cachedElementByName = Map.copyOf(elements);
            cachedStride = stride;
        } catch (Throwable t) {
            MainRegistry.LOGGER.warn("IrisCompanionMesh: failed to initialize cached Iris format", t);
        }
    }

    private boolean buildFromNMesh() {
        if (nmeshModel == null || nmeshModel.isEmpty()) return false;
        try {
            ensureIrisFormat();
            if (cachedIrisFormat == null) {
                return false;
            }
            VertexFormat actualFormat = cachedIrisFormat;
            this.actualFormat = actualFormat;
            this.elementOffsets.clear();
            this.elementOffsets.putAll(cachedElementOffsets);
            this.elementByName.clear();
            this.elementByName.putAll(cachedElementByName);
            int stride = cachedStride;

            com.hbm_m.client.model.nmesh.NMeshPartBakedModel.DirectIrisCompanionData data =
                    nmeshModel.buildDirectIrisCompanionData(actualFormat, elementOffsets, stride, normalizeUv);
            if (data == null) {
                return false;
            }

            try {
                this.objBbox[0] = data.minX(); this.objBbox[1] = data.minY(); this.objBbox[2] = data.minZ();
                this.objBbox[3] = data.maxX(); this.objBbox[4] = data.maxY(); this.objBbox[5] = data.maxZ();
                this.vertexCount = data.vertexCount();
                this.indexCount = data.indices().length;
                this.baseIndices = data.indices();
                this.weldedPositions = data.weldedPositions();

                this.vaoId = GL30.glGenVertexArrays();
                this.vboId = GL15.glGenBuffers();
                if (vaoId == 0 || vboId == 0) {
                    throw new IllegalStateException("Failed to generate companion VAO/VBO");
                }
                com.hbm_m.client.render.debug.GlDebugMarkers.labelVao(this.vaoId, "IrisComp_" + debugName + "_VAO");
                com.hbm_m.client.render.debug.GlDebugMarkers.labelBuffer(this.vboId, "IrisComp_" + debugName + "_VBO");

                GlStateManager._glBindVertexArray(vaoId);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vboId);
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data.vertexBuffer(), GL15.GL_STATIC_DRAW);
                this.vboStoreBytes = data.vertexBuffer().remaining();

                this.eboId = GL15.glGenBuffers();
                com.hbm_m.client.render.debug.GlDebugMarkers.labelBuffer(this.eboId, "IrisComp_" + debugName + "_EBO");
                GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, eboId);
                GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, data.indices(), GL15.GL_STATIC_DRAW);
                this.eboStoreBytes = (long) data.indices().length * 4L;

                setupVaoAttributes(actualFormat, stride);

                built = true;
                MainRegistry.LOGGER.debug(
                    "IrisCompanionMesh: built direct NMesh '{}', {} verts, {} indices, format stride {} bytes",
                    debugName, vertexCount, indexCount, stride);
                return true;
            } finally {
                data.close();
            }
        } catch (Exception t) {
            MainRegistry.LOGGER.warn("IrisCompanionMesh: direct NMesh build failed ({}); trying fallback", t.getMessage());
            destroy();
            return false;
        }
    }

    private static void parseFormatElements(VertexFormat actualFormat,
                                            Map<String, Integer> offsets,
                                            Map<String, VertexFormatElement> byName) {
        offsets.clear();
        byName.clear();
        //? if < 1.21.1 {
        var elements = RenderHooks.getElements(actualFormat);
        var names = actualFormat.getElementAttributeNames();
        int runningOffset = 0;
        for (int i = 0; i < elements.size(); i++) {
            String name = names.get(i);
            VertexFormatElement el = elements.get(i);
            offsets.put(name, runningOffset);
            byName.put(name, el);
            var usage = RenderHooks.getUsage(el);
            if (usage == VertexFormatElement.Usage.POSITION) {
                offsets.put("position", runningOffset);
            } else if (usage == VertexFormatElement.Usage.COLOR) {
                offsets.put("color", runningOffset);
            } else if (usage == VertexFormatElement.Usage.NORMAL) {
                offsets.put("normal", runningOffset);
            } else if (usage == VertexFormatElement.Usage.UV) {
                offsets.put("uv" + RenderHooks.getIndex(el), runningOffset);
            }
            runningOffset += RenderHooks.getByteSize(el);
        }
        //?} else {
        /*var elements = RenderHooks.getElements(actualFormat);
        for (int i = 0; i < elements.size(); i++) {
            VertexFormatElement el = elements.get(i);
            String name = "unknown_" + i;
            var usage = RenderHooks.getUsage(el);
            int glType = RenderHooks.getGlType(el);
            int off = RenderHooks.getElementOffset(actualFormat, el);
            if (usage == VertexFormatElement.Usage.POSITION) {
                name = "position";
                offsets.put("position", off);
            } else if (usage == VertexFormatElement.Usage.COLOR) {
                name = "color";
                offsets.put("color", off);
            } else if (usage == VertexFormatElement.Usage.NORMAL) {
                name = "normal";
                offsets.put("normal", off);
            } else if (usage == VertexFormatElement.Usage.UV) {
                int uvIdx = RenderHooks.getIndex(el);
                if (uvIdx == 3) {
                    name = "iris_Entity";
                } else {
                    name = "uv" + uvIdx;
                }
                offsets.put("uv" + uvIdx, off);
            } else if (usage == VertexFormatElement.Usage.GENERIC
                    && glType == org.lwjgl.opengl.GL11.GL_FLOAT) {
                name = "mc_midTexCoord";
            } else if (usage == VertexFormatElement.Usage.GENERIC
                    && glType == org.lwjgl.opengl.GL11.GL_BYTE
                    && RenderHooks.getCount(el) == 4) {
                name = "at_tangent";
            } else if (usage == VertexFormatElement.Usage.GENERIC
                    && glType == org.lwjgl.opengl.GL11.GL_SHORT) {
                name = "mc_Entity";
            }
            offsets.put(name, off);
            byName.put(name, el);
        }
        *///?}
    }

    private void recordFormatElements(VertexFormat actualFormat) {
        parseFormatElements(actualFormat, this.elementOffsets, this.elementByName);
    }

    private void setupVaoAttributes(VertexFormat actualFormat, int stride) {
        int offset = 0;
        int detectedUv2Location = -1;
        int detectedColorLocation = -1;
        int elementCount = RenderHooks.getElements(actualFormat).size();
        for (int location = 0; location < elementCount; location++) {
            VertexFormatElement element = RenderHooks.getElements(actualFormat).get(location);
            //? if < 1.21.1 {
            if (RenderHooks.getUsage(element) == VertexFormatElement.Usage.PADDING) {
                offset += RenderHooks.getByteSize(element);
                continue;
            }
            //?}
            if (location > 5) {
                offset += RenderHooks.getByteSize(element);
                continue;
            }
            GL20.glEnableVertexAttribArray(location);
            int glType = RenderHooks.getGlType(element);
            int count = RenderHooks.getCount(element);
            if (isIntegerAttribute(element)) {
                GL30.glVertexAttribIPointer(location, count, glType, stride, offset);
            } else {
                boolean normalize = shouldNormalize(element);
                GL20.glVertexAttribPointer(location, count, glType, normalize, stride, offset);
            }
            if (RenderHooks.getUsage(element) == VertexFormatElement.Usage.UV && RenderHooks.getIndex(element) == 2) {
                detectedUv2Location = location;
            }
            if (RenderHooks.getUsage(element) == VertexFormatElement.Usage.COLOR) {
                detectedColorLocation = location;
            }
            offset += RenderHooks.getByteSize(element);
        }

        if (detectedUv2Location != -1) {
            GL20.glDisableVertexAttribArray(detectedUv2Location);
        }
        this.uv2Location = detectedUv2Location;
        // Keep vertex color attribute (location 1) enabled in the VAO:
        // disabling it causes shaderpacks to sample generic attribute 1 which defaults
        // to vec4(0.0, 0.0, 0.0, 1.0) (pure black) when no uniform/attrib is supplied,
        // turning all meshes black under Tier 2 / Iris companion render.
        this.colorLocation = detectedColorLocation;

        primeIrisExtendedVertexAttributes(stride);
    }

    /**
     * First pass over the raw {@link BakedQuad} vertex arrays: computes the
     * object-space AABB ({@link #objBbox}) and the per-vertex trilinear
     * weight table ({@link #perVertexCornerWeights}).
     * <p>
     * Vertex iteration order MUST match what {@link BufferBuilder#putBulkData}
     * later writes into the companion VBO — otherwise the GPU draws vertex
     * {@code v} with weight[v'] for some {@code v' != v} and the per-vertex
     * lightmap UV2 bleeds diagonally across the mesh. {@code putBulkData}
     * walks each quad's 4 vertices in index order 0..3, which matches our
     * {@code for (int i = 0; i < 4; i++)} loop below.
     * <p>
     * The BakedQuad vertex layout is Mojang's {@code DefaultVertexFormat.BLOCK}
     * (which is what the bakery produces regardless of the render type used
     * later) — stride 8 ints per vertex, positions at {@code raw[base+0..2]}
     * as {@link Float#intBitsToFloat} of the ints. Same layout as
     * {@code PartGeometry.buildVboDataFromQuads}.
     * <p>
     * Degenerate (zero-extent) axes are clamped to a tiny positive size so
     * the later {@code (pos - min) / size} divide returns a stable value
     * (0.5) instead of NaN — this happens for flat decorative panels that
     * have, say, zero thickness on the Y axis.
     */
    private void computeObjBboxAndWeights() {
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;

        int provisionalVertexCount = 0;
        for (BakedQuad quad : quads) {
            int[] raw = quad.getVertices();
            if (raw == null || raw.length < 32) continue;
            for (int i = 0; i < 4; i++) {
                int base = i * 8;
                float x = Float.intBitsToFloat(raw[base + 0]);
                float y = Float.intBitsToFloat(raw[base + 1]);
                float z = Float.intBitsToFloat(raw[base + 2]);
                if (x < minX) minX = x; if (x > maxX) maxX = x;
                if (y < minY) minY = y; if (y > maxY) maxY = y;
                if (z < minZ) minZ = z; if (z > maxZ) maxZ = z;
                provisionalVertexCount++;
            }
        }

        if (!Float.isFinite(minX) || provisionalVertexCount == 0) {
            objBbox[0] = objBbox[1] = objBbox[2] = 0f;
            objBbox[3] = objBbox[4] = objBbox[5] = 1f;
            perVertexCornerWeights = null;
            return;
        }

        objBbox[0] = minX; objBbox[1] = minY; objBbox[2] = minZ;
        objBbox[3] = maxX; objBbox[4] = maxY; objBbox[5] = maxZ;
        // perVertexCornerWeights is computed lazily in ensurePerVertexWeights() only
        // if a Tier-2/3 fallback path actually calls writeInstanceLightmap().
    }

    private float[] ensurePerVertexWeights() {
        if (perVertexCornerWeights != null) {
            return perVertexCornerWeights;
        }
        if (((quads == null || quads.isEmpty()) && nmeshModel == null) || vertexCount <= 0) {
            return null;
        }
        float minX = objBbox[0], minY = objBbox[1], minZ = objBbox[2];
        float maxX = objBbox[3], maxY = objBbox[4], maxZ = objBbox[5];
        float sx = Math.max(maxX - minX, 1e-4f);
        float sy = Math.max(maxY - minY, 1e-4f);
        float sz = Math.max(maxZ - minZ, 1e-4f);
        float invSx = 1f / sx, invSy = 1f / sy, invSz = 1f / sz;

        float[] weights = new float[vertexCount * 8];
        float[] posArr = this.weldedPositions;
        if (posArr != null && posArr.length >= vertexCount * 3) {
            for (int v = 0; v < vertexCount; v++) {
                int wBase = v * 8;
                float x = posArr[v * 3];
                float y = posArr[v * 3 + 1];
                float z = posArr[v * 3 + 2];
                float wx = Math.max(0f, Math.min(1f, (x - minX) * invSx));
                float wy = Math.max(0f, Math.min(1f, (y - minY) * invSy));
                float wz = Math.max(0f, Math.min(1f, (z - minZ) * invSz));
                float oneMinusWx = 1f - wx, oneMinusWy = 1f - wy, oneMinusWz = 1f - wz;

                float axy0 = oneMinusWx * oneMinusWy;
                float axy1 = wx * oneMinusWy;
                float axy2 = oneMinusWx * wy;
                float axy3 = wx * wy;
                weights[wBase + 0] = axy0 * oneMinusWz;
                weights[wBase + 1] = axy1 * oneMinusWz;
                weights[wBase + 2] = axy2 * oneMinusWz;
                weights[wBase + 3] = axy3 * oneMinusWz;
                weights[wBase + 4] = axy0 * wz;
                weights[wBase + 5] = axy1 * wz;
                weights[wBase + 6] = axy2 * wz;
                weights[wBase + 7] = axy3 * wz;
            }
        }
        perVertexCornerWeights = weights;
        return weights;
    }

    /**
     * @return {@code true} if per-vertex trilinear lighting is available for
     *         this mesh (UV2 attribute location known and vertices present).
     */
    public boolean supportsPerVertexLightmap() {
        return built && uv2Location != -1 && vertexCount > 0 && ((quads != null && !quads.isEmpty()) || nmeshModel != null);
    }

    /**
     * Ensures the auxiliary lightmap VBO + CPU scratch can hold at least
     * {@code requiredInstances} concurrent instance slots. Grows to the next
     * power-of-two; after a sustained lull the capacity decays back to the
     * next power-of-two of the recent peak. No-op if
     * already large enough.
     * <p>
     * Each slot holds {@code vertexCount} pairs of 16-bit lightmap values
     * (blockU, skyV) → {@code vertexCount * 4 bytes}. For a 2000-vertex part
     * with 64 slots that is {@code 512 KB} — comfortably small even summed
     * across every distinct multiblock part in the game.
     * <p>
     * Must be called on the render thread; allocates GL resources on first
     * use.
     */
    public void ensureLightmapCapacity(int requiredInstances) {
        if (!supportsPerVertexLightmap()) return;
        if (requiredInstances <= lightmapInstanceCapacity) {
            // Demand fits: track it and let the watermark decay after a
            // sustained lull. Triggering the shrink HERE (the demand site)
            // keeps it at the same point in the frame as growth: the realloc
            // clears perVertexLightmapActive, so the next
            // activatePerVertexLightmap() rebinds the UV2 pointer safely.
            noteLightmapDemand(requiredInstances);
            return;
        }

        // Grow geometrically so repeated small increments don't thrash the
        // driver's buffer allocator. The VRAM cost of over-allocating is tiny
        // relative to the allocation churn; the max realistic peak per
        // machine part is under a few hundred instances anyway.
        int newCapacity = Math.max(8, lightmapInstanceCapacity);
        while (newCapacity < requiredInstances) newCapacity <<= 1;
        reallocateLightmapBuffers(newCapacity);
        // Growth restarts the watermark tracking against the new capacity.
        lightmapRecentPeakSlots = 0;
        lightmapLowDemandFrames = 0;
    }

    /**
     * Watermark decay: without it the lightmap VBO
     * stays at the all-time peak instance count until teardown, even after
     * the machines that produced the peak have despawned. Growth resets both
     * trackers; while demand fits, {@link #noteLightmapDemand} tracks the
     * recent peak and counts consecutive low-demand frames.
     */
    private static final int LIGHTMAP_SHRINK_AFTER_FRAMES = 600;
    /** Highest {@code ensureLightmapCapacity} demand since the last (re)alloc, in slots. */
    private int lightmapRecentPeakSlots = 0;
    /** Consecutive low-demand frames (recent peak at most a quarter of capacity). */
    private int lightmapLowDemandFrames = 0;

    /**
     * Records a fitting demand observation and, after a sustained lull,
     * shrinks the buffer through the SAME realloc path as growth (unmap →
     * delete → recreate at the next power-of-two of the recent peak). The
     * hysteresis gate - the recent peak must sit at most a quarter of the
     * capacity - means the buffer only ever shrinks to a quarter of its
     * current size, so demand oscillating near the old peak can never
     * flip-flop the reallocation. The window is counted in frames, not
     * seconds: tick-independent.
     */
    private void noteLightmapDemand(int requiredInstances) {
        if (requiredInstances <= 0) {
            // Idle observation (zero demand - a baker-owned mesh that no longer
            // reaches the legacy path). Keep the same decay counter and, after a
            // sustained lull, free the lightmap buffers entirely: a shrunken
            // buffer would still hold VRAM for a mesh that never draws through
            // this path. Re-growth after release is the normal
            // ensureLightmapCapacity route (min 8 slots).
            if (lightmapInstanceCapacity <= 0) return;
            if (++lightmapLowDemandFrames < LIGHTMAP_SHRINK_AFTER_FRAMES) return;
            releaseLightmapBuffers();
            lightmapRecentPeakSlots = 0;
            lightmapLowDemandFrames = 0;
            return;
        }
        if (requiredInstances > lightmapRecentPeakSlots) {
            lightmapRecentPeakSlots = requiredInstances;
            lightmapLowDemandFrames = 0;
            return;
        }
        if (lightmapRecentPeakSlots * 4 > lightmapInstanceCapacity) {
            // Still near the recent peak - no decay window.
            lightmapLowDemandFrames = 0;
            return;
        }
        if (++lightmapLowDemandFrames < LIGHTMAP_SHRINK_AFTER_FRAMES) return;
        int newCapacity = 8;
        while (newCapacity < lightmapRecentPeakSlots) newCapacity <<= 1;
        reallocateLightmapBuffers(newCapacity);
        lightmapRecentPeakSlots = 0;
        lightmapLowDemandFrames = 0;
    }

    /**
     * Called by {@code NucleusGpuBaker.bakeEntry} after a successful MODE_MAIN
     * bake of this mesh. {@code flushBatchIris} returns right after the bake,
     * so the legacy {@link #ensureLightmapCapacity} path is bypassed - without
     * this hook the lightmap ring allocated by an earlier legacy fallback
     * would stay at its peak size until teardown (its low-demand counter would
     * freeze). Counts the same {@link #LIGHTMAP_SHRINK_AFTER_FRAMES} decay
     * window; frames that DO fall back to the legacy path observe real demand
     * and reset the counter as before. Renderers mixing single draws
     * ({@code drawSingleWithIrisExtended}) with bakes keep re-arming the
     * counter through those singles - harmless, the release just never fires
     * for genuinely mixed meshes.
     */
    public void noteBakeSuccess() {
        if (!supportsPerVertexLightmap()) return;
        noteLightmapDemand(0);
    }

    /**
     * (Re)creates the lightmap VBO at {@code newCapacity} slots: unmap →
     * delete → recreate, resetting the slot allocator and dirty tracking to
     * match. The old buffers are explicitly unmapped before deletion
     * (glDeleteBuffers on a persistently-mapped buffer is UB on Mesa/Intel),
     * the fence is deleted, and the CPU scratch freed - leak-free per the
     * audit.
     */
    private void reallocateLightmapBuffers(int newCapacity) {
        int perSlotBytes = vertexCount * 4;
        int totalBytes = newCapacity * perSlotBytes;
        // Persistent coherent store holds LIGHTMAP_RING_DEPTH generations of
        // the slot array (audit G1); the CPU scratch and the staging buffer
        // stay single-generation — only the mapped path is ring-layout.
        int ringTotalBytes = LIGHTMAP_RING_DEPTH * totalBytes;

        destroyLightmapBuffers();

        // 3. Generate a completely new VBO
        lightmapVboId = GL15.glGenBuffers();
        com.hbm_m.client.render.debug.GlDebugMarkers.labelBuffer(lightmapVboId, "IrisComp_" + debugName + "_Lightmap_VBO");
        if (lightmapVboId == 0) {
            lightmapVboId = -1;
            MainRegistry.LOGGER.warn("IrisCompanionMesh: failed to allocate lightmap VBO; falling back to constant UV2");
            return;
        }

        boolean canPersistentMap = false;
        try {
            var caps = GL.getCapabilities();
            canPersistentMap = caps != null && (caps.OpenGL44 || caps.GL_ARB_buffer_storage);
        } catch (Exception ignored) {
            canPersistentMap = false;
        }

        int previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapVboId);

            if (canPersistentMap) {
                try {
                    int storageFlags = GL44.GL_MAP_WRITE_BIT | GL44.GL_MAP_PERSISTENT_BIT
                            | GL44.GL_MAP_COHERENT_BIT | GL44.GL_DYNAMIC_STORAGE_BIT;
                    // Single entrypoint: caps.OpenGL44 and GL_ARB_buffer_storage expose the
                    // identical LWJGL function, so no branch is needed here.
                    GL44.glBufferStorage(GL15.GL_ARRAY_BUFFER, (long) ringTotalBytes, storageFlags);
                    // The store is immutable from here on: a later glBufferData would raise
                    // GL_INVALID_OPERATION, so the fallback below must skip it.
                    lightmapImmutableStore = true;
                    int mapFlags = GL44.GL_MAP_WRITE_BIT | GL44.GL_MAP_PERSISTENT_BIT | GL44.GL_MAP_COHERENT_BIT;
                    lightmapMapped = GL30.glMapBufferRange(GL15.GL_ARRAY_BUFFER, 0L, (long) ringTotalBytes, mapFlags, lightmapMapped);
                    if (lightmapMapped != null) {
                        lightmapMapped.order(ByteOrder.nativeOrder());
                        // Define the whole store up front (glBufferStorage content is
                        // undefined): a ring-frozen pass can draw a never-written
                        // slot for one pass, and (0,0) UV2 — dark — beats garbage.
                        // One memset per (re)alloc, never per frame.
                        MemoryUtil.memSet(MemoryUtil.memAddress(lightmapMapped), 0, (long) lightmapMapped.capacity());
                        lightmapShortView = lightmapMapped.asShortBuffer();
                        lightmapPersistentMapped = true;
                    }
                } catch (Exception t) {
                    // Fall back below.
                    lightmapMapped = null;
                    lightmapShortView = null;
                    lightmapPersistentMapped = false;
                    MainRegistry.LOGGER.debug("IrisCompanionMesh: persistent mapping unavailable, falling back ({})", t.toString());
                }
            }

            if (!lightmapPersistentMapped) {
                // Fallback: allocate CPU scratch and a classic DYNAMIC buffer. If the
                // immutable store above already exists (glBufferStorage succeeded but the
                // map failed) glBufferData is GL_INVALID_OPERATION — the store is already
                // allocated, so keep it; every used slot is (re)uploaded below via
                // glBufferSubData, which is legal thanks to GL_DYNAMIC_STORAGE_BIT.
                lightmapCpuScratch = MemoryUtil.memAlloc(totalBytes).order(ByteOrder.nativeOrder());
                lightmapShortView = lightmapCpuScratch.asShortBuffer();
                if (!lightmapImmutableStore) {
                    GL15.glBufferData(GL15.GL_ARRAY_BUFFER, (long) totalBytes, GL15.GL_DYNAMIC_DRAW);
                }
            }
        } finally {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
        }

        // Optional staging path: if buffer storage is available, try to allocate a persistently mapped
        // staging buffer with EXPLICIT_FLUSH. This can be used even when coherent mapping of the target
        // buffer failed (some drivers are picky about coherent).
        if (!lightmapPersistentMapped && canPersistentMap) {
            try {
                lightmapStagingVboId = GL15.glGenBuffers();
                com.hbm_m.client.render.debug.GlDebugMarkers.labelBuffer(lightmapStagingVboId, "IrisComp_" + debugName + "_LightmapStaging_VBO");
                if (lightmapStagingVboId != 0) {
                    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapStagingVboId);
                    int storageFlags = GL44.GL_MAP_WRITE_BIT | GL44.GL_MAP_PERSISTENT_BIT
                            | GL44.GL_DYNAMIC_STORAGE_BIT;
                    // No COHERENT here: we use explicit flush + fence.
                    GL44.glBufferStorage(GL15.GL_ARRAY_BUFFER, (long) totalBytes, storageFlags);
                    int mapFlags = GL44.GL_MAP_WRITE_BIT | GL44.GL_MAP_PERSISTENT_BIT | GL44.GL_MAP_FLUSH_EXPLICIT_BIT;
                    lightmapStagingMapped = GL30.glMapBufferRange(GL15.GL_ARRAY_BUFFER, 0L, (long) totalBytes, mapFlags, lightmapStagingMapped);
                    if (lightmapStagingMapped != null) {
                        lightmapStagingMapped.order(ByteOrder.nativeOrder());
                        lightmapStagingShortView = lightmapStagingMapped.asShortBuffer();
                        lightmapStagingAvailable = true;
                    }
                }
            } catch (Exception t) {
                // If staging allocation fails, just keep the normal fallback path.
                lightmapStagingMapped = null;
                lightmapStagingShortView = null;
                lightmapStagingAvailable = false;
                if (lightmapStagingVboId != -1) {
                    try { GL15.glDeleteBuffers(lightmapStagingVboId); } catch (Exception ignored) {}
                }
                lightmapStagingVboId = -1;
            } finally {
                // Restore bindings.
                try {
                    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
                    // Avoid querying GL_COPY_*_BUFFER_BINDING constants across LWJGL variants;
                    // unbind copy targets instead (safe and fast).
                    GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER, 0);
                    GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
                } catch (Exception ignored) {}
            }
        }

        lightmapInstanceCapacity = newCapacity;
        // VRAM accounting: the persistent/immutable store holds the ring layout
        // (DEPTH x capacity) even when the map failed; the plain fallback holds
        // a single generation; staging is single-generation when present.
        lightmapStoreBytes = 0L;
        if (lightmapVboId != -1) {
            lightmapStoreBytes = (lightmapPersistentMapped || lightmapImmutableStore)
                    ? ringTotalBytes : totalBytes;
        }
        if (lightmapStagingVboId != -1) {
            lightmapStoreBytes += totalBytes;
        }
        // Re-binding the UV2 pointer against the freshly re-sized VBO is the
        // caller's responsibility on the next activatePerVertexLightmap().
        // Invalidate our cached "active" state so the next activate call
        // actually issues the bind.
        perVertexLightmapActive = false;
        lightmapCurrentSlot = -1;

        // Reset slot allocator + dirty tracking to match the new capacity.
        lightmapKeyToSlot.clear();
        lightmapSlotKey = new long[newCapacity];
        lightmapSlotLastUsed = new long[newCapacity];
        lightmapSlotGen = new int[newCapacity];
        lightmapSlotAllocCounter = 0L;
        lightmapEvictCursor = 0;
        lightmapDirtyMinSlot = Integer.MAX_VALUE;
        lightmapDirtyMaxSlot = -1;

        // Reset the ring (audit G1): drop outstanding generation fences and
        // rewind so the first write phase lands in generation 0. A fresh
        // buffer has no in-flight readers, so the initial state is fence-free
        // and immediately writable.
        for (int i = 0; i < LIGHTMAP_RING_DEPTH; i++) {
            if (lightmapRingFences[i] != 0L) {
                try {
                    GL32.glDeleteSync(lightmapRingFences[i]);
                } catch (Exception ignored) {}
                lightmapRingFences[i] = 0L;
            }
            lightmapRingFencePending[i] = false;
        }
        lightmapRingGen = LIGHTMAP_RING_DEPTH - 1;
        lightmapRingPhaseOpen = false;
        lightmapRingPhaseWritable = true;
    }

    /**
     * Unmap + delete the lightmap VBO/staging pair and free the CPU scratch
     * (the tear-down half of {@link #reallocateLightmapBuffers}, shared with
     * {@link #releaseLightmapBuffers}). glDeleteBuffers on a
     * persistently-mapped buffer is UB on Mesa/Intel, so the mappings are
     * removed first.
     */
    private void destroyLightmapBuffers() {
        if (lightmapMapped != null && lightmapVboId != -1) {
            try {
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapVboId);
                GL15.glUnmapBuffer(GL15.GL_ARRAY_BUFFER);
            } catch (Exception ignored) {}
        }
        if (lightmapStagingMapped != null && lightmapStagingVboId != -1) {
            try {
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapStagingVboId);
                GL15.glUnmapBuffer(GL15.GL_ARRAY_BUFFER);
            } catch (Exception ignored) {}
        }
        if (lightmapVboId != -1) {
            GL15.glDeleteBuffers(lightmapVboId);
            lightmapVboId = -1;
        }
        if (lightmapStagingVboId != -1) {
            GL15.glDeleteBuffers(lightmapStagingVboId);
            lightmapStagingVboId = -1;
        }
        if (lightmapStagingFence != 0L) {
            try {
                GL32.glDeleteSync(lightmapStagingFence);
            } catch (Exception ignored) {}
            lightmapStagingFence = 0L;
        }

        // Clear all references to the old memory
        lightmapMapped = null;
        lightmapPersistentMapped = false;
        lightmapPersistentDirty = false;
        lightmapImmutableStore = false;
        lightmapShortView = null;

        lightmapStagingMapped = null;
        lightmapStagingShortView = null;
        lightmapStagingAvailable = false;

        if (lightmapCpuScratch != null) {
            MemoryUtil.memFree(lightmapCpuScratch);
            lightmapCpuScratch = null;
        }
    }

    /**
     * Idle release: frees the lightmap ring entirely (unlike the shrink path,
     * which always re-creates at >= 8 slots). Called from
     * {@link #noteLightmapDemand} after {@link #LIGHTMAP_SHRINK_AFTER_FRAMES}
     * consecutive zero-demand frames - a mesh owned by NucleusGpuBaker that
     * never falls back to the legacy path should not pin VRAM at its old peak.
     * All per-slot tracking is reset to the empty state; the next legacy
     * demand re-grows through the normal {@link #ensureLightmapCapacity}
     * route. VRAM accounting drops to zero with the buffers.
     */
    private void releaseLightmapBuffers() {
        destroyLightmapBuffers();
        lightmapInstanceCapacity = 0;
        lightmapStoreBytes = 0L;
        perVertexLightmapActive = false;
        lightmapCurrentSlot = -1;
        // Reset slot allocator + dirty tracking to the empty state (same fields
        // reallocateLightmapBuffers resets for its new capacity).
        lightmapKeyToSlot.clear();
        lightmapSlotKey = new long[0];
        lightmapSlotLastUsed = new long[0];
        lightmapSlotGen = new int[0];
        lightmapSlotAllocCounter = 0L;
        lightmapEvictCursor = 0;
        lightmapDirtyMinSlot = Integer.MAX_VALUE;
        lightmapDirtyMaxSlot = -1;
        // Drop outstanding ring fences and rewind so the first write phase after
        // a re-growth lands in generation 0 (same reasoning as the realloc tail).
        for (int i = 0; i < LIGHTMAP_RING_DEPTH; i++) {
            if (lightmapRingFences[i] != 0L) {
                try {
                    GL32.glDeleteSync(lightmapRingFences[i]);
                } catch (Exception ignored) {}
                lightmapRingFences[i] = 0L;
            }
            lightmapRingFencePending[i] = false;
        }
        lightmapRingGen = LIGHTMAP_RING_DEPTH - 1;
        lightmapRingPhaseOpen = false;
        lightmapRingPhaseWritable = true;
    }

    /**
     * Allocates or reuses a slot for the given lightmap key.
     * <p>
     * Ring gate (audit G1): when this pass's ring generation is frozen (the
     * generation fence has not signaled yet), a fresh allocation is returned
     * <b>unregistered</b> — bit 32 clear but the key is NOT stored. Callers
     * must treat the subsequent {@link #writeInstanceLightmap} as best-effort
     * (it is skipped internally) and re-request the key on a later pass; the
     * draw itself reads the slot's previous, still-coherent content.
     *
     * @return packed long: low 32 bits = slot, bit 32 = reused flag (1 means slot already contained key).
     */
    /** FNV-1a offset basis of the per-vertex lightmap key. */
    public static final long LIGHT_KEY_FNV_OFFSET = 1469598103934665603L;
    /** FNV-1a prime of the per-vertex lightmap key. */
    public static final long LIGHT_KEY_FNV_PRIME = 1099511628211L;

    /**
     * One FNV-1a combine step of the per-vertex lightmap key. Callers quantize
     * corner-light values into 16-bit words (their staging formats differ:
     * packed-u8 words in the instance buffer vs raw 0..240 floats) and feed
     * them here in order - the quantization stays caller-side, the hashing
     * contract is shared with {@link #allocLightmapSlot}.
     */
    public static long lightKeyStep(long key, int quantized) {
        return (key ^ (quantized & 0xFFFFL)) * LIGHT_KEY_FNV_PRIME;
    }

    public long allocLightmapSlot(long key) {
        if (!supportsPerVertexLightmap()) return 0L;
        if (key == 0L) key = 1L;
        int slot = lightmapKeyToSlot.getOrDefault(key, -1);
        if (slot >= 0 && slot < lightmapInstanceCapacity) {
            touchLightmapSlot(slot);
            return (((long) 1) << 32) | (slot & 0xFFFF_FFFFL);
        }
        // Allocate/evict.
        if (lightmapInstanceCapacity <= 0) return 0L;
        // LRU: reclaim the slot whose data was written longest ago. Evicting the
        // most-recently-written slot (the old round-robin behaviour once the
        // cursor wrapped) clobbered a region the GPU may still be reading on the
        // coherent persistent-mapped path.
        slot = pickLruLightmapSlot();
        // Registering key->slot BEFORE the write lands is only safe when this
        // pass's ring generation is writable: the key-cached callers skip the
        // write whenever alloc reports the slot as reused, so a registration
        // made in a frozen (fence-unsignaled) pass would strand the key —
        // every later pass would see reused=true, never retry the write, and
        // the draw would vertex-fetch stale/undefined bytes indefinitely.
        // Return the slot UNREGISTERED instead: the old key stays mapped and
        // consistent with the content this pass's draw reads, and the new key
        // is re-allocated (write retried) next pass. Deliberately no
        // touchLightmapSlot here — keeping this slot the oldest-stamped one
        // makes the retry land on the same slot.
        if (lightmapPersistentMapped && !beginLightmapWritePhase()) {
            return (slot & 0xFFFF_FFFFL);
        }
        long oldKey = (slot < lightmapSlotKey.length) ? lightmapSlotKey[slot] : 0L;
        if (oldKey != 0L) {
            lightmapKeyToSlot.remove(oldKey);
        }
        if (slot >= lightmapSlotKey.length) {
            int newLen = Math.max(lightmapInstanceCapacity, slot + 1);
            long[] grown = new long[newLen];
            System.arraycopy(lightmapSlotKey, 0, grown, 0, lightmapSlotKey.length);
            lightmapSlotKey = grown;
            long[] grownUsed = new long[newLen];
            System.arraycopy(lightmapSlotLastUsed, 0, grownUsed, 0, lightmapSlotLastUsed.length);
            lightmapSlotLastUsed = grownUsed;
            int[] grownGen = new int[newLen];
            System.arraycopy(lightmapSlotGen, 0, grownGen, 0, lightmapSlotGen.length);
            lightmapSlotGen = grownGen;
        }
        lightmapSlotKey[slot] = key;
        lightmapKeyToSlot.put(key, slot);
        touchLightmapSlot(slot);
        return (slot & 0xFFFF_FFFFL);
    }

    /** Marks {@code slot} as freshly written by bumping its LRU stamp. */
    private void touchLightmapSlot(int slot) {
        if (slot < 0) return;
        lightmapSlotAllocCounter++;
        if (slot < lightmapSlotLastUsed.length) {
            lightmapSlotLastUsed[slot] = lightmapSlotAllocCounter;
        }
    }

    /**
     * Picks the slot with the oldest {@link #lightmapSlotLastUsed} stamp
     * (least-recently used). Falls back to the round-robin cursor only when the
     * stamp array is not yet sized.
     */
    private int pickLruLightmapSlot() {
        int cap = lightmapInstanceCapacity;
        if (cap <= 0) return 0;
        // First pass: any never-touched slot (stamp 0) is free — take it.
        int len = Math.min(cap, lightmapSlotLastUsed.length);
        int best = -1;
        long bestStamp = Long.MAX_VALUE;
        for (int i = 0; i < len; i++) {
            long s = lightmapSlotLastUsed[i];
            if (s == 0L) return i;
            if (s < bestStamp) {
                bestStamp = s;
                best = i;
            }
        }
        if (best >= 0) return best;
        // No stamp tracking yet (array not sized) — fall back to cursor.
        int slot = lightmapEvictCursor++;
        if (lightmapEvictCursor >= cap) lightmapEvictCursor = 0;
        return slot;
    }

    /**
     * Allocates or reuses a slot for the given lightmap key. The key must be a stable hash
     * of the instance's quantized 8-corner UV2 (typically derived after round+clamp to 0..240).
     * <p>
     * Slot reuse is LRU-ish via simple eviction cursor; bounded by {@link #lightmapInstanceCapacity}.
     */
    public int getOrAllocateLightmapSlot(long key) {
        return (int) (allocLightmapSlot(key) & 0xFFFF_FFFFL);
    }

    // ------------------------------------------------------------------------
    // Ring generation management (audit G1) — persistent coherent path only.
    // ------------------------------------------------------------------------

    /**
     * Byte offset of a slot's UV2 data inside {@link #lightmapVboId}: plain
     * {@code slot * vertexCount * 4} on the single-store fallback path, ring
     * generation-scaled on the persistent coherent path so reads land exactly
     * where the slot's content was written. Shared by
     * {@link #activatePerVertexLightmap} and {@link #bindLightmapForInstance}.
     */
    private long lightmapSlotByteOffset(int slot) {
        long perSlotBytes = (long) vertexCount * 4L;
        if (lightmapPersistentMapped) {
            int gen = (slot < lightmapSlotGen.length) ? lightmapSlotGen[slot] : 0;
            return ((long) gen * lightmapInstanceCapacity + slot) * perSlotBytes;
        }
        return slot * perSlotBytes;
    }

    /**
     * Opens the per-pass ring write phase on the persistent path: the first
     * write after the previous pass's {@link #activatePerVertexLightmap()}
     * advances to the next ring generation and checks (zero-timeout fence
     * poll — never stalls the render thread) that the GPU has drained every
     * draw that could still be reading the region about to be overwritten.
     *
     * @return {@code false} when the previous generation's draws have not
     *         completed yet: the caller must skip its writes this pass. The
     *         draws then keep vertex-fetching the previous generation's
     *         coherent (if stale) content — one pass of stale light instead
     *         of torn bytes, retried next pass.
     */
    private boolean beginLightmapWritePhase() {
        if (lightmapRingPhaseOpen) return lightmapRingPhaseWritable;
        lightmapRingPhaseOpen = true;
        lightmapRingGen = (lightmapRingGen + 1) & LIGHTMAP_RING_MASK;
        lightmapRingPhaseWritable = lightmapRingGenerationReady(lightmapRingGen);
        return lightmapRingPhaseWritable;
    }

    /**
     * Verifies the given ring generation is safe to overwrite. Draws reading
     * it were all submitted in earlier passes (the render thread is strictly
     * sequential), so a fence issued HERE is stream-ordered after every one
     * of them. The fence is (re)armed whenever readers appeared since the
     * last check — a signaled old fence says nothing about newer draws — and
     * polled with a zero timeout: GL_TIMEOUT_EXPIRED keeps the generation
     * frozen; any other result (signaled, or a driver hiccup — same policy
     * as the staging fence) frees it.
     */
    private boolean lightmapRingGenerationReady(int gen) {
        if (lightmapRingFencePending[gen]) {
            if (lightmapRingFences[gen] != 0L) {
                try {
                    GL32.glDeleteSync(lightmapRingFences[gen]);
                } catch (Exception ignored) {}
            }
            lightmapRingFences[gen] = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
            lightmapRingFencePending[gen] = false;
        }
        long fence = lightmapRingFences[gen];
        if (fence == 0L) return true; // never drawn from — nothing in flight
        int wait = GL32.glClientWaitSync(fence, 0, 0L);
        if (wait == GL32.GL_TIMEOUT_EXPIRED) return false;
        try {
            GL32.glDeleteSync(fence);
        } catch (Exception ignored) {}
        lightmapRingFences[gen] = 0L;
        return true;
    }

    /**
     * Records that draws are about to vertex-fetch {@code slot}'s region, so
     * its generation gets a fence before the ring reuses it. Called wherever
     * the VAO's UV2 pointer is (re)pointed at a slot.
     */
    private void markRingGenerationRead(int slot) {
        if (!lightmapPersistentMapped) return;
        if (slot < 0 || slot >= lightmapSlotGen.length) return;
        lightmapRingFencePending[lightmapSlotGen[slot] & LIGHTMAP_RING_MASK] = true;
    }

    /** Marks a slot as dirty for the fallback upload path. */
    private void markSlotDirty(int slot) {
        if (lightmapPersistentMapped) {
            lightmapPersistentDirty = true;
            return;
        }
        if (slot < lightmapDirtyMinSlot) lightmapDirtyMinSlot = slot;
        if (slot > lightmapDirtyMaxSlot) lightmapDirtyMaxSlot = slot;
    }

    /**
     * Uploads all dirty slots to the GPU in one contiguous range, for the fallback (non-persistent) path.
     * No-op when persistent mapping is active.
     */
    public void uploadDirtySlotsIfNeeded() {
        if (!supportsPerVertexLightmap()) return;
        if (lightmapPersistentMapped) {
            // A coherent persistent mapping makes client writes visible to
            // subsequent vertex fetches with NO barrier — coherence keeps the
            // CPU view and the GPU's view in sync automatically.
            // GL_CLIENT_MAPPED_BUFFER_BARRIER_BIT is the wrong direction: it
            // orders SHADER writes for CLIENT reads, and nothing writes this
            // buffer from a shader. (Cross-frame overwrite hazards on this
            // store are handled by the ring + fence gates inside
            // writeInstanceLightmap — audit G1.)
            if (lightmapPersistentDirty) {
                lightmapPersistentDirty = false;
            }
            return;
        }
        if (lightmapVboId == -1 || lightmapCpuScratch == null) return;
        if (lightmapDirtyMaxSlot < lightmapDirtyMinSlot) return;

        int firstSlot = lightmapDirtyMinSlot;
        int lastSlot = lightmapDirtyMaxSlot;
        int slotCount = (lastSlot - firstSlot) + 1;
        uploadLightmapRange(firstSlot, slotCount);
        lightmapDirtyMinSlot = Integer.MAX_VALUE;
        lightmapDirtyMaxSlot = -1;
    }

    /**
     * Convenience for callers that wrote into a set of slots and need the GPU-visible contents before drawing.
     * (Persistent mapped path: no-op — coherent mapping, no barrier needed; fallback: upload dirty slots.)
     */
    public void finishLightmapWrites() {
        uploadDirtySlotsIfNeeded();
    }

    /**
     * Computes per-vertex UV2 (blockU, skyV) for the given instance slot by
     * trilinearly combining the 8 corner lightmap samples with the baked
     * {@link #perVertexCornerWeights}, and writes the result as USHORT pairs
     * at offset {@code slotIndex * vertexCount * 4} (ring-generation-scaled
     * on the persistent coherent path; into {@link #lightmapCpuScratch} on
     * the fallback path).
     * <p>
     * On the persistent path a fenced ring gates the write (audit G1): if the
     * GPU has not drained the previous generation's draws yet, the write is
     * skipped entirely this pass rather than overwriting bytes in flight —
     * the render thread is never stalled. Skipped writes are genuinely
     * retried: for key-cached callers the matching
     * {@link #allocLightmapSlot} freezes registrations in the same verdict,
     * so the key re-allocates and rewrites on a later pass (direct writers
     * such as the single-instance paths simply write every pass). The
     * fallback path uploads later in a batch via
     * {@link #uploadLightmapRange(int, int)} (one {@code glBufferSubData}
     * per pass is far cheaper than one per instance).
     *
     * @param slotIndex  0-based slot, must be {@code < lightmapInstanceCapacity}
     * @param corner16   16 floats laid out as
     *                   {@code [c0.blockU, c0.skyV, c1.blockU, c1.skyV, ..., c7.blockU, c7.skyV]};
     *                   exactly the format {@link LightSampleCache#getOrSample8}
     *                   produces, typically already on the 0..240 scale
     */
    public void writeInstanceLightmap(int slotIndex, float[] corner16) {
        if (!supportsPerVertexLightmap()) return;
        if (slotIndex < 0 || slotIndex >= lightmapInstanceCapacity) return;
        if (corner16 == null || corner16.length < 16) return;
        if (lightmapShortView == null) return;

        final float[] w = ensurePerVertexWeights();
        if (w == null) return;
        final ShortBuffer dst = lightmapShortView;

        int requiredLength = vertexCount * 2;
        if (lightmapTempArray.length < requiredLength) {
            lightmapTempArray = new short[requiredLength];
        }

        int shortOffset;
        if (lightmapPersistentMapped) {
            // Ring gate (audit G1): open this pass's write phase — advance to
            // the next ring generation and fence-check the region being
            // reused. On an unsignaled fence the write is SKIPPED (zero-
            // timeout poll, never a stall): this pass's draws keep reading
            // the previous generation's coherent content. The retry is
            // guaranteed at the allocation side — allocLightmapSlot refuses
            // to register keys under the same frozen verdict, so key-cached
            // callers re-alloc (and rewrite) on a later pass.
            if (!beginLightmapWritePhase()) return;
            if (slotIndex >= lightmapSlotGen.length) return; // defensive; realloc sizes this to capacity
            shortOffset = (lightmapRingGen * lightmapInstanceCapacity + slotIndex) * vertexCount * 2;
        } else {
            shortOffset = slotIndex * vertexCount * 2;
        }
        if (shortOffset < 0 || shortOffset + requiredLength > dst.capacity()) return;

        for (int v = 0; v < vertexCount; v++) {
            int wBase = v * 8;
            // Unroll the loop (your CPU will thank you)
            float blockU = w[wBase] * corner16[0] +
                           w[wBase + 1] * corner16[2] +
                           w[wBase + 2] * corner16[4] +
                           w[wBase + 3] * corner16[6] +
                           w[wBase + 4] * corner16[8] +
                           w[wBase + 5] * corner16[10] +
                           w[wBase + 6] * corner16[12] +
                           w[wBase + 7] * corner16[14];

            float skyV =   w[wBase] * corner16[1] +
                           w[wBase + 1] * corner16[3] +
                           w[wBase + 2] * corner16[5] +
                           w[wBase + 3] * corner16[7] +
                           w[wBase + 4] * corner16[9] +
                           w[wBase + 5] * corner16[11] +
                           w[wBase + 6] * corner16[13] +
                           w[wBase + 7] * corner16[15];

            // Fast rounding instead of Math.round()
            int bu = (int) (blockU + 0.5f);
            int sv = (int) (skyV + 0.5f);

            // Fast clamp
            bu = bu < 0 ? 0 : (bu > 240 ? 240 : bu);
            sv = sv < 0 ? 0 : (sv > 240 ? 240 : sv);

            lightmapTempArray[v * 2] = (short) bu;
            lightmapTempArray[v * 2 + 1] = (short) sv;
        }

        // Bulk writes into a DirectBuffer are a HUGE performance win
        int prevPos = dst.position();
        dst.position(shortOffset);
        dst.put(lightmapTempArray, 0, requiredLength);
        dst.position(prevPos);

        if (lightmapPersistentMapped) {
            // The content now lives in this pass's ring generation: track it
            // for the VAO pointer (lightmapSlotByteOffset) and force the next
            // bind of this slot to repoint — the old pointer targets a
            // different generation's bytes.
            lightmapSlotGen[slotIndex] = lightmapRingGen;
            if (lightmapCurrentSlot == slotIndex) lightmapCurrentSlot = -1;
        }

        markSlotDirty(slotIndex);
    }

    /**
     * Uploads the populated CPU-side lightmap data for instance slots
     * {@code [firstSlot, firstSlot + slotCount)} to the GPU.
     * <p>
     * Typically called once per batch flush after all {@link #writeInstanceLightmap}
     * calls for that batch are done — this collapses what would otherwise be
     * one {@code glBufferSubData} per instance into a single driver roundtrip.
     */
    public void uploadLightmapRange(int firstSlot, int slotCount) {
        if (!supportsPerVertexLightmap()) return;
        if (lightmapPersistentMapped) return;
        if (lightmapVboId == -1 || lightmapCpuScratch == null) return;
        if (slotCount <= 0) return;

        int perSlotBytes = vertexCount * 4;
        int byteOffset = firstSlot * perSlotBytes;
        int byteLen = slotCount * perSlotBytes;
        if (byteOffset < 0 || byteOffset + byteLen > lightmapCpuScratch.capacity()) return;

        // DSA fast path (GL 4.5 / ARB_direct_state_access): upload via named-buffer
        // calls without touching the GL_ARRAY_BUFFER binding at all — any glGet*
        // (including the binding query the legacy path needs) can force a pipeline
        // sync on threaded-dispatch drivers. Mac/old-GL keeps the classic
        // bind + glBufferSubData flow with the save/restore query.
        boolean dsaUpload;
        try {
            var caps = GL.getCapabilities();
            dsaUpload = caps != null && (caps.OpenGL45 || caps.GL_ARB_direct_state_access);
        } catch (Exception ignored) {
            dsaUpload = false;
        }

        // Carve a slice out of the CPU scratch so we only upload the dirty range.
        int previousArrayBuffer = dsaUpload ? 0 : GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            lightmapCpuScratch.position(byteOffset);
            lightmapCpuScratch.limit(byteOffset + byteLen);
            if (lightmapStagingAvailable && lightmapStagingVboId != -1 && lightmapStagingMapped != null) {
                // Non-blocking fence check: if the previous copy hasn't completed, fall back
                // to glBufferSubData so we never overwrite staging data that the driver may
                // still be reading from.
                boolean stagingSafe = true;
                if (lightmapStagingFence != 0L) {
                    int wait = GL32.glClientWaitSync(lightmapStagingFence, 0, 0L);
                    if (wait == GL32.GL_TIMEOUT_EXPIRED) {
                        stagingSafe = false;
                    } else {
                        try { GL32.glDeleteSync(lightmapStagingFence); } catch (Exception ignored) {}
                        lightmapStagingFence = 0L;
                    }
                }
                if (stagingSafe) {
                    // Copy CPU scratch -> staging mapped, flush explicit range, then copy into target VBO.
                    long dstOffset = (long) byteOffset;
                    // Bulk copy via ByteBuffer slice to avoid per-byte overhead.
                    ByteBuffer src = lightmapCpuScratch.duplicate();
                    src.position(byteOffset).limit(byteOffset + byteLen);
                    ByteBuffer dst = lightmapStagingMapped.duplicate();
                    dst.position(byteOffset).limit(byteOffset + byteLen);
                    dst.put(src);
                    try {
                        if (dsaUpload) {
                            // Named flush avoids binding the staging buffer to
                            // GL_ARRAY_BUFFER (whose external binding is not
                            // saved/restored on this path).
                            GL45.glFlushMappedNamedBufferRange(lightmapStagingVboId, dstOffset, (long) byteLen);
                        } else {
                            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapStagingVboId);
                            GL30.glFlushMappedBufferRange(GL15.GL_ARRAY_BUFFER, dstOffset, (long) byteLen);
                        }
                        GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER, lightmapStagingVboId);
                        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, lightmapVboId);
                        GL31.glCopyBufferSubData(GL31.GL_COPY_READ_BUFFER, GL31.GL_COPY_WRITE_BUFFER, dstOffset, dstOffset, (long) byteLen);
                        lightmapStagingFence = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
                    } finally {
                        GL15.glBindBuffer(GL31.GL_COPY_READ_BUFFER, 0);
                        GL15.glBindBuffer(GL31.GL_COPY_WRITE_BUFFER, 0);
                    }
                } else if (dsaUpload) {
                    GL45.glNamedBufferSubData(lightmapVboId, (long) byteOffset, lightmapCpuScratch);
                } else {
                    GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapVboId);
                    GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, byteOffset, lightmapCpuScratch);
                }
            } else if (dsaUpload) {
                GL45.glNamedBufferSubData(lightmapVboId, (long) byteOffset, lightmapCpuScratch);
            } else {
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapVboId);
                GL15.glBufferSubData(GL15.GL_ARRAY_BUFFER, byteOffset, lightmapCpuScratch);
            }
        } finally {
            lightmapCpuScratch.clear();
            if (!dsaUpload) {
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
            }
        }
    }

    /**
     * Switches this VAO's UV2 attribute to read from {@link #lightmapVboId}
     * (per-vertex mode) instead of returning the per-draw constant set via
     * {@code glVertexAttribI2i}. Idempotent — repeated calls after a no-op
     * return immediately.
     * <p>
     * The VAO state is persistent across frames, so we only need to do the
     * heavy {@code glEnableVertexAttribArray + glVertexAttribIPointer} dance
     * on the first call (or after an {@link #ensureLightmapCapacity} growth
     * invalidated the binding).
     * <p>
     * The caller MUST have this VAO bound (via {@link #getVaoId()}) before
     * invoking this method. On return, the UV2 attribute points at slot 0;
     * use {@link #bindLightmapForInstance(int)} to switch slots per draw.
     */
    public void activatePerVertexLightmap() {
        if (!supportsPerVertexLightmap()) return;
        if (lightmapVboId == -1) return;
        // Every caller runs this once per draw pass, right after the write
        // batch: close the ring write phase so the next writeInstanceLightmap
        // advances to a fresh ring generation — the draws that follow read
        // what was just written (audit G1).
        lightmapRingPhaseOpen = false;
        if (perVertexLightmapActive) return;
        if (!ensureCompanionVaoBound()) return;

        int previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapVboId);
            // Stride 4 bytes = 2 × USHORT. Pack shaders declare vaUV2 as
            // ivec2, so we go through the INTEGER pipeline (see the long
            // comment on isIntegerAttribute). Slot 0's real offset (ring-
            // scaled on the persistent path) — bindLightmapForInstance
            // repoints it per draw; slot 0 binds early-return against
            // lightmapCurrentSlot below, so this must already be exact.
            GL30.glVertexAttribIPointer(uv2Location, 2, GL11.GL_UNSIGNED_SHORT, 4, lightmapSlotByteOffset(0));
            GL20.glEnableVertexAttribArray(uv2Location);
        } finally {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
        }
        markRingGenerationRead(0);
        perVertexLightmapActive = true;
        lightmapCurrentSlot = 0;
    }

    /**
     * Repoints the VAO's UV2 attribute at the given instance slot within
     * {@link #lightmapVboId}. Must be called between
     * {@link #activatePerVertexLightmap()} and the per-instance
     * {@code glDrawElements}.
     * <p>
     * Skips the GL call when the slot matches the previous one (rare — only
     * happens if one part of the batch draws the same instance twice, e.g.
     * for shadow + main in the same batch, which our pipeline currently
     * splits into distinct passes).
     */
    public void bindLightmapForInstance(int slotIndex) {
        if (!perVertexLightmapActive) return;
        if (slotIndex == lightmapCurrentSlot) return;
        if (slotIndex < 0 || slotIndex >= lightmapInstanceCapacity) return;
        if (!ensureCompanionVaoBound()) return;

        // Ring-scaled on the persistent path: a slot's content lives in the
        // generation it was last written in (audit G1).
        long byteOffset = lightmapSlotByteOffset(slotIndex);
        markRingGenerationRead(slotIndex);

        int previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapVboId);
            GL30.glVertexAttribIPointer(uv2Location, 2, GL11.GL_UNSIGNED_SHORT, 4, byteOffset);
        } finally {
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
        }
        lightmapCurrentSlot = slotIndex;
    }

    /**
     * Reverts the VAO back to the per-draw constant UV2 mode (disabled
     * attribute array — callers supply the value via {@code glVertexAttribI2i}).
     * Paired with {@link #activatePerVertexLightmap()}. No-op if we were
     * never in per-vertex mode.
     * <p>
     * Rarely needed in practice — any code path that does per-vertex lighting
     * on one frame wants the same on every frame — but useful for debug
     * toggles and shader-pack hot-reload scenarios where we might need to
     * start clean.
     */
    public void restoreConstantLightmap() {
        if (!perVertexLightmapActive) return;
        if (ensureCompanionVaoBound() && uv2Location != -1) {
            GL20.glDisableVertexAttribArray(uv2Location);
        }
        perVertexLightmapActive = false;
        lightmapCurrentSlot = -1;
    }

    private static boolean shouldNormalize(VertexFormatElement element) {
        // Color (ubytes) and Normal (signed bytes) are conventionally normalized in
        // Mojang/Iris vertex formats; everything else (positions, ints, packed light) is not.
        return switch (RenderHooks.getUsage(element)) {
            case COLOR, NORMAL -> true;
            default -> false;
        };
    }

    /**
     * Whether this element should be bound through {@code glVertexAttribIPointer}
     * (integer attribute pipeline) instead of {@code glVertexAttribPointer}.
     * <p>
     * Mojang/Iris declare UV1 (overlay) and UV2 (lightmap) as {@code ivec2} in the
     * vertex shader and bind them via the integer pipeline. Float-converting them
     * yields a different "current value" bank than the shader reads from, which
     * silently breaks per-draw {@code glVertexAttrib*} overrides on these slots.
     */
    private static boolean isIntegerAttribute(VertexFormatElement element) {
        if (RenderHooks.getUsage(element) != VertexFormatElement.Usage.UV) return false;
        int idx = RenderHooks.getIndex(element);
        return idx == 1 || idx == 2;
    }

    /**
     * Resolves the GLSL-linker-assigned locations of the Iris-extended
     * attributes ({@code iris_Entity}, {@code mc_midTexCoord},
     * {@code at_tangent}) for the given program and binds our VBO data to
     * those locations on this VAO.
     * <p>
     * <b>Why this is needed.</b> Iris's transformers
     * ({@code EntityPatcher.patchEntityId}, {@code CommonTransformer.patchMultiTexCoord3})
     * inject these attributes into the GLSL <em>without</em>
     * {@code layout(location = N)} qualifiers, and {@code MixinShaderInstance}
     * only adds explicit {@code glBindAttribLocation} calls for the six core
     * Mojang attributes (Position/Color/UV0/UV1/UV2/Normal → 0..5). The linker
     * is therefore free to put {@code iris_Entity} at, say, location 6 while
     * Mojang's {@code VertexFormat.setupBufferState} would have bound the
     * {@code IrisVertexFormats.ENTITY} format's iris_Entity element (which
     * sits at list-index 7 in the format) to GL location 7. Whenever those
     * disagree, the shader reads garbage from a slot nothing ever bound -
     * which is exactly the broken-geometry symptom that appears intermittently
     * near torches and gets dramatically worse when redstone particles or
     * Embeddium chunk re-bakes pollute the global "current attribute value"
     * bank.
     * <p>
     * <b>The fix.</b> We query {@link GL20#glGetAttribLocation} per attribute
     * name to get the real linker-resolved location, then bind a VBO pointer
     * to the correct byte offset within our VBO using the appropriate
     * integer/float pipeline. Iris's {@code MixinBufferBuilder.iris$beforeNext}
     * already wrote correct per-vertex values for these attributes into our
     * VBO when we called {@link BufferBuilder#putBulkData}, so the shader now
     * reads real, stable data - completely immune to any global state
     * pollution from other rendering paths.
     * <p>
     * The caller MUST have this VAO bound (via {@link #getVaoId()}) before
     * invoking this method. The work is cached per program ID, so repeated
     * calls with the same shader are nearly free.
     */
    public void prepareForShader(int programId) {
        if (programId <= 0) return;
        if (actualFormat == null) return;
        if (!built || vaoId <= 0) return;

        long currentGen = com.hbm_m.client.render.shader.IrisExtendedShaderAccess.getPipelineGeneration();
        if (cachedProgramPipelineGeneration != currentGen) {
            for (int i = 0; i < CACHED_PROGRAM_SLOTS; i++) cachedProgramIds[i] = -1;
            nextCacheSlot = 0;
            cachedProgramPipelineGeneration = currentGen;
        }

        for (int i = 0; i < CACHED_PROGRAM_SLOTS; i++) {
            if (cachedProgramIds[i] == programId) return;
        }

        // Attrib pointers live in the VAO (primed at build). Only touch GL when
        // the mesh was built without Iris extended elements (rare fallback).
        if (!irisExtendedAttrsPrimedInVao) {
            if (!ensureCompanionVaoBound()) return;
            int previousArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            try {
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vboId);
                int stride = RenderHooks.getVertexSize(actualFormat);
                bindIrisAttribute(programId, "iris_Entity", stride);
                bindIrisAttribute(programId, "mc_midTexCoord", stride);
                bindIrisAttribute(programId, "at_tangent", stride);
            } finally {
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, previousArrayBuffer);
            }
        }

        cachedProgramIds[nextCacheSlot] = programId;
        nextCacheSlot = (nextCacheSlot + 1) % CACHED_PROGRAM_SLOTS;
    }

    /**
     * Looks up {@code attributeName}'s linker-assigned location in
     * {@code programId} and, if present in our format, binds a VBO pointer to
     * its byte offset using the correct integer-vs-float pipeline for the
     * element's GL type (USHORT-backed UV elements like {@code iris_Entity}
     * must use {@link GL30#glVertexAttribIPointer} so the {@code ivec3}
     * declaration in the shader reads from the integer attribute bank instead
     * of silently falling back to the float bank's current value).
     * <p>
     * Returns silently when either the shader does not declare the attribute
     * (linker returned -1, e.g. shader pack does not use it) or the format
     * does not contain that element (Iris not loaded, vanilla NEW_ENTITY).
     */
    /**
     * Core-profile GL stores vertex attrib enables/pointers in the bound VAO.
     * {@code glVertexAttrib*Pointer} / {@code glEnableVertexAttribArray} on
     * VAO 0 emit {@code GL_INVALID_OPERATION: Array object is not active} and
     * can break the next vanilla draw (first-person hand). Callers may skip
     * {@code glBindVertexArray} when a CPU-side cache says the VAO is already
     * bound; Embeddium/Iris can rebind in between, so we always verify the
     * actual GL binding here.
     */
    private boolean ensureCompanionVaoBound() {
        if (!built || vaoId <= 0) return false;
        // Unconditional bind without glGetInteger verification: glGet* in the hot loop
        // forces a CPU-GPU sync (~1.5% of the frame on the farm). Correctness is not
        // affected - the bind is always issued (the driver no-ops a matching VAO), and
        // the "Embeddium may have re-bound via a raw call" concern is covered by the
        // fact that we always send the bind instead of relying on a cache.
        GlStateManager._glBindVertexArray(vaoId);
        return true;
    }

    private void bindIrisAttribute(int programId, String attributeName, int stride) {
        if (!built || vaoId <= 0) return;
        if (!ensureCompanionVaoBound()) return;
        int location = GL20.glGetAttribLocation(programId, attributeName);
        if (location < 0) return;
        bindIrisVertexAttributeAtLocation(location, attributeName, stride);
    }

    /**
     * Configures one Iris-extended attribute on the <b>currently bound</b> VAO.
     * Used from {@link #primeIrisExtendedVertexAttributes(int)} (build time) and
     * from {@link #bindIrisAttribute} (non-standard packs fallback).
     */
    private void bindIrisVertexAttributeAtLocation(int location, String attributeName, int stride) {
        Integer offsetBoxed = elementOffsets.get(attributeName);
        VertexFormatElement element = elementByName.get(attributeName);
        if (offsetBoxed == null || element == null) return;
        int offset = offsetBoxed;
        int glType = RenderHooks.getGlType(element);
        int count = RenderHooks.getCount(element);
        if (isIntegerGlType(glType)) {
            GL30.glVertexAttribIPointer(location, count, glType, stride, offset);
        } else {
            boolean normalize = shouldNormalizeForLinkerBind(attributeName, element);
            GL20.glVertexAttribPointer(location, count, glType, normalize, stride, offset);
        }
        GL20.glEnableVertexAttribArray(location);
    }

    private static boolean isIntegerGlType(int glType) {
        return glType == GL11.GL_BYTE
            || glType == GL11.GL_UNSIGNED_BYTE
            || glType == GL11.GL_SHORT
            || glType == GL11.GL_UNSIGNED_SHORT
            || glType == GL11.GL_INT
            || glType == GL11.GL_UNSIGNED_INT;
    }

    /**
     * Tangent vectors packed as 4 signed bytes in the VBO are read by pack
     * shaders as {@code vec4} components in the [-1, +1] range, so they need
     * GL_TRUE for the normalize parameter when bound through the float
     * pipeline. {@code mc_midTexCoord} is already in the proper [0, 1] UV
     * range as a true float and must NOT be normalised.
     */
    private static boolean shouldNormalizeForLinkerBind(String attributeName, VertexFormatElement element) {
        if ("at_tangent".equals(attributeName)) return true;
        return RenderHooks.getUsage(element) == VertexFormatElement.Usage.NORMAL;
    }

    public boolean isBuilt() {
        return built;
    }

    public boolean isFailed() {
        return failed;
    }

    public int getVaoId() {
        return vaoId;
    }

    /** GL handle of the VBO this companion holds - used by debug logging. */
    public int getVboId() {
        return vboId;
    }

    public int getIndexCount() {
        return indexCount;
    }

    // -- GPU-bake access (NucleusGpuBaker) ------------------------------

    /** Mesh VBO in BLOCK format - bound as the SSBO input of the compute baker. */
    int getMeshVboId() {
        return vboId;
    }

    /** Mesh EBO - reused as the baker's index source. */
    int getMeshEboId() {
        return eboId;
    }

    int getMeshVertexCount() {
        return vertexCount;
    }

    int getMeshStrideBytes() {
        return actualFormat != null ? RenderHooks.getVertexSize(actualFormat) : 0;
    }

    /** Mesh format (for mirroring attributes into the bake VAO). */
    VertexFormat getMeshFormat() {
        return actualFormat;
    }

    /** Byte offset of a named attribute (iris_Entity/mc_midTexCoord/at_tangent), or -1. */
    int getMeshAttribByteOffset(String name) {
        Integer o = elementOffsets.get(name);
        return o != null ? o : -1;
    }

    /**
     * Named-attribute offset with a fallback: on 1.21.1 the name map may not
     * know the Iris names (dynamic element ids) - then a fallback is used
     * (usually the usage+type offset from {@link #getMeshOffset}).
     */
    int getMeshAttribByteOffsetOr(String name, int fallback) {
        Integer o = elementOffsets.get(name);
        return (o != null && o >= 0) ? o : fallback;
    }

    /** Format element of a named attribute (type/components for the bake VAO), or null. */
    VertexFormatElement getMeshAttribElement(String name) {
        return elementByName.get(name);
    }

    /** Mesh indices (base, without instance offsets) for CPU EBO expansion. */
    int[] getMeshIndices() {
        return baseIndices;
    }

    /** Byte offsets of BLOCK-format components for the compute shader. */
    int getMeshOffset(String usageName, int uvIndex) {
        if (actualFormat == null) return -1;
        Integer direct = switch (usageName) {
            case "position" -> elementOffsets.get("position");
            case "color" -> elementOffsets.get("color");
            case "normal" -> elementOffsets.get("normal");
            case "uv" -> elementOffsets.get("uv" + uvIndex);
            default -> null;
        };
        if (direct != null && direct >= 0) return direct;
        for (VertexFormatElement el : RenderHooks.getElements(actualFormat)) {
            var usage = RenderHooks.getUsage(el);
            boolean match = switch (usageName) {
                case "position" -> usage == VertexFormatElement.Usage.POSITION;
                case "color" -> usage == VertexFormatElement.Usage.COLOR;
                case "normal" -> usage == VertexFormatElement.Usage.NORMAL;
                case "uv" -> usage == VertexFormatElement.Usage.UV && RenderHooks.getIndex(el) == uvIndex;
                // Fallback resolution of Iris-generic attributes by usage+type (no
                // name map - on 1.21.1 element names are dynamic):
                // mc_midTexCoord = GENERIC FLOAT×2, at_tangent = GENERIC BYTE×4.
                case "genericFloat2" -> usage == VertexFormatElement.Usage.GENERIC
                        && RenderHooks.getGlType(el) == org.lwjgl.opengl.GL11.GL_FLOAT;
                case "genericByte4" -> usage == VertexFormatElement.Usage.GENERIC
                        && RenderHooks.getGlType(el) == org.lwjgl.opengl.GL11.GL_BYTE
                        && RenderHooks.getCount(el) == 4;
                default -> false;
            };
            if (match) {
                // Exact offset: on 1.21.1 paddings are not part of getElements() and
                // accumulation would undercount field offsets after a padding by 1 byte.
                return RenderHooks.getElementOffset(actualFormat, el);
            }
        }
        return -1;
    }

    /**
     * @return the GL attribute location for UV2 (lightmap) within this VAO, or
     *         {@code -1} if the format does not contain such an element.
     *         Use with {@code glVertexAttrib2f(getUv2Location(), blockU, skyV)}
     *         to override the lightmap on a per-draw basis.
     */
    public int getUv2Location() {
        return uv2Location;
    }

    /**
     * @return the linker-resolved COLOR attribute location of the last bound
     *         shader, or {@code -1}. Use with {@code glVertexAttrib4f(getColorLocation(), r, g, b, a)}
     *         to inject a per-draw tint (the per-vertex array is disabled in this VAO).
     */
    public int getColorLocation() {
        return colorLocation;
    }

    /**
     * Binds this mesh's VAO if it is not already active. Safe to call before
     * {@code glDrawElements} when Embeddium/Iris may have rebound VAO 0 between
     * setup and draw (instanced flush loop).
     */
    public void bindVaoIfNeeded() {
        if (!ensureCompanionVaoBound()) {
            MainRegistry.LOGGER.warn("IrisCompanionMesh: failed to bind VAO {}", vaoId);
        }
    }

    public int getVertexCount() {
        return vertexCount;
    }

    /**
     * Total GPU store bytes of this mesh: companion VBO + EBO + lightmap store
     * (ring-inclusive on the persistent path) + staging. Pure field math for
     * the F3 VRAM breakdown (MeshRenderCache.irisCompanionVramBytes) - no GL
     * queries. 0 before build / after destroy.
     */
    public long getVramBytes() {
        return vboStoreBytes + eboStoreBytes + lightmapStoreBytes;
    }

    public void destroy() {
        // Drop this mesh's shadow record (frees the
        // collector's native FloatBuffer + the BY_MESH strong ref) BEFORE the
        // GL deletes below, so a shadow flush later in the same frame can never
        // dereference a half-dead mesh. BY_MESH is render-thread state, so
        // off-thread callers route the hook the same way as the GL deletes
        // (same shape as InstancedStaticPartRenderer.cleanup).
        Runnable detachShadowRecord = () -> IrisShadowBatchCollector.onMeshDestroyed(this);
        if (RenderSystem.isOnRenderThread()) {
            detachShadowRecord.run();
        } else {
            RenderSystem.recordRenderCall(detachShadowRecord::run);
        }
        final int vboToDelete = this.vboId;
        final int eboToDelete = this.eboId;
        final int vaoToDelete = this.vaoId;
        final int lightmapVboToDelete = this.lightmapVboId;
        // Staging resources were previously NOT captured here, so every teardown
        // (F3+T reload, world unload, MeshRenderCache LRU eviction) leaked a GL
        // buffer + a GLsync fence + a persistently-mapped native ByteBuffer.
        final int lightmapStagingVboToDelete = this.lightmapStagingVboId;
        final long lightmapStagingFenceToDelete = this.lightmapStagingFence;
        // Ring generation fences (audit G1) — GLsync handles captured for the
        // render-thread deleter below.
        final long[] ringFencesToDelete = lightmapRingFences.clone();
        final ByteBuffer scratchToFree = this.lightmapCpuScratch;
        final ByteBuffer mappedToUnmap = this.lightmapMapped;
        final ByteBuffer stagingMappedToUnmap = this.lightmapStagingMapped;
        this.vboId = -1;
        this.eboId = -1;
        this.vaoId = -1;
        this.lightmapVboId = -1;
        this.lightmapStagingVboId = -1;
        this.lightmapStagingFence = 0L;
        this.lightmapCpuScratch = null;
        this.lightmapMapped = null;
        this.lightmapShortView = null;
        this.lightmapPersistentMapped = false;
        this.lightmapPersistentDirty = false;
        this.lightmapInstanceCapacity = 0;
        this.perVertexLightmapActive = false;
        this.lightmapCurrentSlot = -1;
        this.perVertexCornerWeights = null;
        this.lightmapStagingMapped = null;
        this.lightmapStagingShortView = null;
        this.lightmapStagingAvailable = false;
        for (int i = 0; i < LIGHTMAP_RING_DEPTH; i++) {
            this.lightmapRingFences[i] = 0L;
            this.lightmapRingFencePending[i] = false;
        }
        this.lightmapRingGen = LIGHTMAP_RING_DEPTH - 1;
        this.lightmapRingPhaseOpen = false;
        this.lightmapRingPhaseWritable = true;
        this.lightmapSlotGen = new int[0];
        this.vboStoreBytes = 0L;
        this.eboStoreBytes = 0L;
        this.lightmapStoreBytes = 0L;
        this.indexCount = 0;
        this.vertexCount = 0;
        this.built = false;
        this.irisExtendedAttrsPrimedInVao = false;

        Runnable deleter = () -> {
            try {
                if (vboToDelete != -1) GL15.glDeleteBuffers(vboToDelete);
                if (eboToDelete != -1) GL15.glDeleteBuffers(eboToDelete);
                // Persistent mappings MUST be explicitly unmapped before the
                // backing buffer is deleted — glDeleteBuffers on a persistently
                // mapped buffer is undefined behaviour on Mesa/Intel and leaks
                // the mapping on others.
                if (mappedToUnmap != null && lightmapVboToDelete != -1) {
                    try {
                        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapVboToDelete);
                        GL15.glUnmapBuffer(GL15.GL_ARRAY_BUFFER);
                    } catch (Exception ignored) {}
                }
                if (lightmapVboToDelete != -1) GL15.glDeleteBuffers(lightmapVboToDelete);
                if (stagingMappedToUnmap != null && lightmapStagingVboToDelete != -1) {
                    try {
                        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, lightmapStagingVboToDelete);
                        GL15.glUnmapBuffer(GL15.GL_ARRAY_BUFFER);
                    } catch (Exception ignored) {}
                }
                if (lightmapStagingVboToDelete != -1) GL15.glDeleteBuffers(lightmapStagingVboToDelete);
                if (lightmapStagingFenceToDelete != 0L) {
                    try {
                        GL32.glDeleteSync(lightmapStagingFenceToDelete);
                    } catch (Exception ignored) {}
                }
                for (long ringFence : ringFencesToDelete) {
                    if (ringFence != 0L) {
                        try {
                            GL32.glDeleteSync(ringFence);
                        } catch (Exception ignored) {}
                    }
                }
                if (vaoToDelete != -1) GL30.glDeleteVertexArrays(vaoToDelete);
            } catch (Exception t) {
                MainRegistry.LOGGER.error("IrisCompanionMesh: cleanup failed", t);
            }
        };
        if (RenderSystem.isOnRenderThread()) {
            deleter.run();
        } else {
            RenderSystem.recordRenderCall(deleter::run);
        }
        // CPU-side native memory must be freed regardless of thread; MemoryUtil
        // uses the off-heap malloc allocator which is thread-safe.
        if (scratchToFree != null) {
            MemoryUtil.memFree(scratchToFree);
        }
    }
}