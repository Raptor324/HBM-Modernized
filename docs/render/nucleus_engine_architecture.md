# Nucleus Render Engine — Architecture & Pipeline Reference

> **Interactive Diagrams:** Open [`diagrams/index.html`](diagrams/index.html) in any browser to step through all 9 subsystems interactively (`Play / Pause / Next / Prev`), or view the static PNGs embedded in each section below.

---

## 1. Overview & Mental Model

Vanilla Minecraft renders `BlockEntity` models in **immediate mode**: every frame, the CPU walks every visible machine, pushes `PoseStack` matrices, transforms quads on the CPU, and submits separate draw calls. At 500+ animated industrial machines, CPU dispatch and driver overhead collapse frame rates.

**Nucleus** replaces that loop with three core ideas:
1. **Retained Mode (`RetainedInstanceGraph`)**: Each machine part allocates a persistent **128-byte** GPU instance slot keyed by `BlockPos`. Static or frozen machines cost **zero** CPU rebuilds and **zero** PCIe uploads.
2. **GPU-Driven Instancing & MDI (`MdiBatchCoordinator`)**: On OpenGL 4.3+ (Tier 1), all machine geometry lives in one shared `MdiGeometryAtlas`. A compute shader (`nucleus_cull.comp`) performs frustum, subpixel, and Hi-Z occlusion culling, then draws the entire fleet in **one** `glMultiDrawElementsIndirect` call.
3. **Pack-Agnostic Compute Bake (`NucleusGpuBaker`)**: When Iris or Oculus shaderpacks are active, `bake_expand.comp` expands 128-byte instance records (including GPU parametric joints) into standard **48-byte Iris vertices** and draws them through the shaderpack's own native `gbuffers` / `shadow` program via `glMultiDrawElementsIndirectCount`.

![Nucleus Full Render Pipeline](diagrams/png/en/01-full-pipeline-overview.png)
*Interactive version: [`01-full-pipeline-overview.html`](diagrams/en/01-full-pipeline-overview.html)*

---

## 2. Anatomy of a Single Frame

One client render frame maps to one `AFTER_BLOCK_ENTITIES` present pass (hooked in `ClientModEvents` on `RenderLevelStageEvent`, skipped during Simulated diagram captures via `DiagramRenderCompat.isRenderingDiagram()`):

1. **Shadow Pass (Iris/Oculus, before main pass)**: `MixinIrisShadowRenderer` marks shadow pass active. `NucleusDispatcherBypass` routes machines into `IrisShadowBatchCollector` (or reuses main-pass anchor-space prebakes via `POOL_SHADOW_SHARED`). Before `copyPreTranslucentDepth`, `flushGlobalShadowBatch()` draws all opaque machine shadows.
2. **`AFTER_ENTITIES` (Pre-BER Collection)**:
   - `FrameViewState` captures the camera rotation/bob basis and checks for **256-block anchor drift**.
   - `InstancedRenderFrame.onBeforeBlockEntities()` drains `LightSampleCache` dirty sections and `RetainedInstanceGraph.handoffQueue` (up to 64 tasks/frame).
   - `NucleusDispatcherBypass.collectMain()` walks `ChunkBucket`s and collects visible machines before vanilla's BER loop runs.
3. **`AFTER_BLOCK_ENTITIES` (Main Present)**:
   - `MachineRenderRegistry.flushAll()` streams dirty instance spans to MDI or Iris Compute Bake.
   - `NucleusGpuBaker.presentMainBatch()` (Iris) or `MdiBatchCoordinator.endFrame()` (Vanilla Hi-Z + `NucleusGpuCuller` + MDI) draws all **opaque** machines.
   - `MachineRenderRegistry.flushAllFading()` draws **Phase 2 fading** machines (back-to-front sorted) strictly *after* opaque MDI so translucent geometry never depth-rejects opaque machines.
   - `PersistentUploadStaging.endFrame()` inserts GPU fences; `MdiRenderFrameGate.advanceAfterPresent()` increments `frameSerial`.
4. **`AFTER_WEATHER`**: `RawDhDepthCopy` (`dh_depth_blit.fsh`) blits Distant Horizons `DEPTH32F` into the active depth buffer so far missiles and NT particles occlude behind LODs.
5. **`AFTER_LEVEL`**: `ShaderBindResync.forceIrisDepthColorEnabled()`, debug culled overlay, and `IrisRenderBatch.closePersistentIfActive()`.

![Nucleus Frame Lifecycle](diagrams/png/en/02-frame-lifecycle.png)
*Interactive version: [`02-frame-lifecycle.html`](diagrams/en/02-frame-lifecycle.html)*

---

## 3. Asset Pipeline: `.obj` → `.nmesh` v4 → `MdiGeometryAtlas`

### Build-Time Compilation (`NucleusMeshCompiler.kt`)
During Gradle `processResources`, `compileNucleusMeshes` converts every `assets/**/*.obj` + `.mtl` into binary **`.nmesh` v4** (Little-Endian, magic `0x4E4D5348`) and **excludes `**/*.obj` and `**/*.mtl`** from the packaged jar:
- **Triangulation**: 2D-projected ear-clipping using Newell's area-weighted normal.
- **Welding**: Exact bit-level deduplication on `(x, y, z, nx, ny, nz, u, v)`.
- **SoA Streams**: `float32` positions (`12 B`), `float32` unflipped UVs (`8 B`), `snorm8x3` normals (`3 B`), and delta-encoded indices (`u8` / `u16` / `i32`). Precomputed tangents were removed in v4.

### Runtime Loading & Binding
- `NMeshLoader` remaps `.obj` → `.nmesh` and caches `SoftReference<NMeshData>` (with runtime `.obj` fallback for resourcepacks).
- `MachinePartsModelLoader` (`hbm_m:machine_parts_loader`) and `NMeshObjModelLoader` (`hbm_m:nmesh_obj`) wrap meshes in `NMeshPartBakedModel` — a **zero-upfront-quad** `BakedModel` that only materializes `BakedQuad`s lazily for GUI items or fallbacks.
- `MachineRenderRegistry.bindBakedModels()` runs on `ModelEvent.ModifyBakingResult`, sets `berWorld = true` (emptying the chunk mesh), and applies `spec.deriveItemParts()` (filtering out `"Frame"`).

### GPU Vertex Format & Storage
`PartGeometry` packs static/dynamic parts into a **28-byte** vertex stride (`SingleMeshVboRenderer.MACHINE_PART_VERTEX_STRIDE_BYTES`):

| Location | Attribute | Type | Bytes | Offset |
|---|---|---|---|---|
| `0` | `Position` | `3 × GL_FLOAT` | 12 B | 0 |
| `1` | `Normal` | `3 × GL_BYTE` (normalized) + 1 B pad | 4 B | 12 |
| `2` | `UV0` | `2 × GL_FLOAT` | 8 B | 16 |
| `3` | `BoneId` | `1 × GL_INT` (`glVertexAttribIPointer`) | 4 B | 24 |

- **Tier 1 (`MdiGeometryAtlas`)**: Single shared VAO, vertex VBO, and index EBO. Each part receives a `Slot(baseVertex, firstIndexBytes, indexCount)`. Pure Tier 1 parts allocate **zero** per-part GL buffers.
- **Tier 2 Fallback**: `InstancedStaticPartRenderer.ensureOwnGlObjects()` creates per-part VBO/EBOs lazily on first fallback.
- **Smooth Shading**: Setting `"smooth_shade": true` (with `"ao": false`) evaluates smooth directional weights per vertex, eliminating triangulation diagonals on curved meshes.

![Asset Pipeline: .obj to .nmesh v4 and MdiGeometryAtlas](diagrams/png/en/03-asset-nmesh-atlas.png)
*Interactive version: [`03-asset-nmesh-atlas.html`](diagrams/en/03-asset-nmesh-atlas.html)*

---

## 4. Declarative DSL, `MachineBer` & Kinematics

### Declarative DSL (`MachineRenderers` / `MachineSpecBuilder`)
Machines register their visual rig in one static `register()` call wired from `ClientSetup.registerRenderersCommon()`:
- **Parts**: `.part(name)`, `.staticPart(name, transform)`, `.conditionalPart(name, predicate)` (GPU-hidden via `FADE_MODE_INVISIBLE`), `.dynamicPart(...)`, and GPU-parametric parts (`.rotatingPart`, `.translatingPart`, `.jointChainPart`, `.turntableChainPart`, `.trackedChainPart`, `.spinningPart`).
- **Modifiers** (declared *before* the part, except `cullSweep` which follows the part): `.lightOverride`, `.uvRect`, `.tintOverride` (alpha = heat/emission), `.tintFalloff`, `.clipPlanes` (`DoorPartClipper` Sutherland-Hodgman pocket clipping), `.cullSweep(part, ...)` (static or per-BE `Function<T, float[]>` travel padding, e.g. `MachineRBMKColumnRenderer` dynamic `Cap` height).
- **Static Merging**: `MachineSpecBuilder.register()` automatically merges `>= 2` plain static parts into one draw call.

### `NucleusDispatcherBypass` & `MachineRenderState`
- **Bypass Mixins**: `MixinBlockEntityRenderDispatcher`, `SodiumWorldRendererMixin`, `EmbeddiumWorldRendererMixin`, and `CaffeineSodiumWorldRendererMixin` cancel vanilla/Sodium/Embeddium per-BE dispatch once `NucleusDispatcherBypass.collectMain()` has collected the frame.
- **`MachineRenderState`** (stored O(1) on `NucleusTrackedBlockEntity` duck fields):
  1. **Frozen Fast-Assert (`tryFastAssertRender`)**: If `epochStable()` holds, validates cached slots in O(1) with zero map lookups and zero rebuilds; checks `slot == -2` (distant/invisible conditional/animated parts) and `rends[i] != null` before dereferencing.
  2. **In-Place Parametric Patch (`tryFastParametricRosterUpdate`)**: If only joint parameters changed, patches the 4-float `AnimParams` tail directly in the native buffer.
  3. **Full Collect (`collectRender`)**: Uses `ThreadLocal<PartEnqueueRequest>` (eliminating static field leaks on exceptions).

### Kinematics: GPU Parametric Joints vs. CPU `PartAnimator`
- **GPU Parametric (`NucleusJointSpecs` + `HalfFloat`)**: Global 1D `RGBA32F` texture on sampler unit 4 (`uJointSpecs`, 3 texels/joint + keyframe pool). Up to 8 binary16 (`HalfFloat`) parameters pack into `AnimParams` (attrib 15). Supports up to 8-node FK chains and time-tracked curves.
- **CPU `PartAnimator` Fallback**: Used for clipped door pockets, non-rigid transforms, or shadow passes without GPU bake. `MachineBer` caches `animDelta` (`S^-1 * F`) between shadow and main passes of the same frame.

![MachineBer, Declarative DSL and Kinematics](diagrams/png/en/04-machineber-dsl-kinematics.png)
*Interactive version: [`04-machineber-dsl-kinematics.html`](diagrams/en/04-machineber-dsl-kinematics.html)*

---

## 5. Retained Scene Graph, Origin Rebasing & Exterior Lighting

- **`RetainedInstanceGraph`**: Coordinates persistent GPU lifetimes across frames via `NucleusDispatcherBypass`'s `ChunkBucket` spatial map, lock-free `handoffQueue` (64 tasks/frame), and a **128-frame ghost reconciliation sweep**. On block removal, `MachineSpec.freeMachineSlots(posKey)` frees all part slots.
- **`InstanceSlotAllocator`**: Pure-CPU `BitSet.nextClearBit(0)` allocator (lowest-free-slot reuse) with `highWaterMark` compaction and 64-bit `BlockPos` keying.
- **`DirtyMask`**: Granular 32-float record slices (`TRANSFORM`, `BOUNDS`, `LIGHT`, `UV`, `COLOR`, `GRAD`, `ANIM`, `ALL`).
- **`FrameViewState` (Origin Rebasing)**: Stores camera-independent, anchor-relative `float32` positions. When the camera drifts **> 256 blocks** from `anchorOrigin`, `rebaseAnchor(dx, dy, dz)` shifts all allocated native buffer positions in-place (`pos -= delta`) with **zero mesh re-baking**. Animation time is split into `uAnimTicks` + `uPartialTick` to prevent float32 judder on old worlds.
- **`LightSampleCache`**:
  - Probes **+0.1 blocks outward** from each of the 8 bounding-box corners into exterior air (`sample8`), preventing solid machine casings from collapsing block light to 0.
  - Uses a **5-step candidate relaxation** if an outward corner lands inside a solid wall/floor, plus a **non-darkening sky invariant**.
  - `MixinClientChunkCacheLight` queues dirty sections in O(1); `section2Machines` invalidates only affected machines.

![Retained Scene Graph, Origin Rebasing and Light Sampling](diagrams/png/en/05-retained-graph-lighting.png)
*Interactive version: [`05-retained-graph-lighting.html`](diagrams/en/05-retained-graph-lighting.html)*

---

## 6. Hardware Tiers, 128-Byte Instance Record, Uploads & MDI

### `HardwareTierManager` & Degradation Chain
`HardwareTierManager.probe()` checks 6 mandatory GL 4.3+ capabilities (Compute, SSBO, MDI, Base Instance, Image Load/Store, Tex Storage), blacklists macOS (4.1 cap) and legacy Intel iGPUs, and supports runtime fail-safe `triggerRuntimeDegradation()`:
`Tier 1 MDI` → `Tier 2 Instanced (GL 3.2)` → `Per-BE VBO (SingleMeshVboRenderer)` → `Immediate (putBulkData)`.

### 128-Byte (32-Float) Per-Instance GPU Record (`InstancedStaticPartRenderer`)
| Loc | Name | Float Off | Type | Purpose |
|---|---|---|---|---|
| `4` | `InstPos` | `0..2` | `3×GL_FLOAT` | Anchor-relative world position |
| `5` | `InstRot` | `3..4` | `4×GL_SHORT` (norm) | Packed `snorm16` quaternion |
| `6` | `InstBboxMin` | `5..7` | `3×GL_FLOAT` | Tight per-part `objBbox` min (+ `cullSweep`; `lightBbox` fallback only if empty) |
| `7` | `InstBboxSize` | `8..11` | `4×GL_FLOAT` | `xyz` extent; `w` = fade mode (`-1` invisible) |
| `8..11` | `InstLightC01..67` | `12..15` | `4×GL_UNSIGNED_BYTE` | 8 corners × 2 `u8` (`* 240` in VSH) |
| `12` | `InstUvRect` | `16..19` | `4×GL_FLOAT` | `(u0, v0, du, dv)` |
| `13` | `InstColor` | `20..23` | `4×GL_FLOAT` | RGBA tint (`a` = heat/emission) |
| `14` | `GradParams` | `24..27` | `4×GL_FLOAT` | Gradient axis/range + `jointIndex` (`.w`) |
| `15` | `AnimParams` | `28..31` | `4×GL_FLOAT` | 8× `HalfFloat` binary16 joint params |

### Span-Diff Upload & MDI Submission
- **`GpuSpanUploader.diffUpload`**: Compares `instanceBuffer` vs `vboShadow` word-by-word (`memGetInt`), coalescing gaps `<= 8 floats` (buffer orphaning is forbidden). Routes to:
  1. `ComputeScatterUploader` (`upload_scatter.comp`, `>= 16` spans, non-Intel)
  2. `PersistentUploadStaging` (32 MiB coherent GL 4.4 ring + `glCopyBufferSubData`)
  3. Direct `glBufferSubData`
- **`MdiBatchCoordinator`**: Maintains stable atlas windows, builds 32-byte `DrawElementsIndirectCommand`s, and issues one `glMultiDrawElementsIndirect` with screen-door dither fade.
- **`RenderStateGuard` & `GlVaoSafety`**: Snapshots live GL state and restores via `RenderSystem` (calling `BufferUploader.invalidate()` when binding VAO 0).

![Hardware Tiers, 128 B Record, Uploads and MDI](diagrams/png/en/06-tiers-upload-mdi.png)
*Interactive version: [`06-tiers-upload-mdi.html`](diagrams/en/06-tiers-upload-mdi.html)*

---

## 7. Culling, Hi-Z Depth Pyramid & Distant Horizons

- **`GpuCullCoverage.isActive()`**: GPU owns visibility when `OcclusionCullingMode.GPU`, Tier 1, `!Iris`, `!Shadow`, and main depth > 0. Under external shaders with `NucleusGpuBaker.isEnabled()`, `MachineBer` also bypasses CPU frustum and CPU subpixel culling so `bake_cull.comp` owns visibility. Otherwise, `CpuFrustumCuller` (6-plane Gribb-Hartmann) + `OcclusionCullingHelper` (100-step DDA voxel ray-march) handle visibility on CPU.
- **`HiZDepthPyramid`**: `GL_R32F` mip chain built by a 2-stage FidelityFX SPD compute downsample (`downsample_first.comp` uses an exact integer `texelFetch` `[p0..p1]` loop for conservative NPOT downsampling; `downsample_second.comp` clamps each `reduce_load_mip_0` coordinate to `[0, max(size - 1, 0)]`). Uses **sky-aware max reduction** (if any sample `>= 0.999999`, returns `1.0` so terrain silhouettes never falsely occlude).
- **Distant Horizons (`RawDhDepthCopy` / `dh_depth_blit.fsh`)**: In `AFTER_WEATHER`, decodes DH 3.3.1+ Reverse-Z `DEPTH32F`, discards sky (`d <= 0.5`), and writes extended window depth.
- **`nucleus_cull.comp`**:
  1. Binary-searches `commands[].globalInstanceOffset` from `gl_GlobalInvocationID.x`.
  2. Tests fade/distance, 6-plane frustum, and analytic subpixel diameter (`0.75 / 1.35 px`).
  3. Projects 8 AABB corners via full `uClipMat`, picks the Hi-Z mip where `span.x * span.y <= 48`, and samples `uDepthPyramid` (unit 10). If a tall AABB (`worldHe.y > 1.25`) passes against a non-sky occluder (`occluderDepth < 0.999999`), runs a **2–4 segment vertical split fallback** to eliminate tilted-wall depth-gradient false positives.
  4. Uses **subgroup ballot compaction** (32-lane NVIDIA/Intel & 64-lane AMD Wave64) so only lane 0 executes `atomicAdd` per subgroup, writing compacted `OutInstances`.

![Culling, Hi-Z Depth Pyramid and Distant Horizons](diagrams/png/en/07-culling-hiz.png)
*Interactive version: [`07-culling-hiz.html`](diagrams/en/07-culling-hiz.html)*

---

## 8. Core Shaders, Iris/Oculus Interop & GPU Compute Bake

- **Vanilla Core Shaders (`block_lit_instanced.vsh`, `block_lit.fsh`)**: Unpacks `snorm16` quaternions, evaluates `uJointSpecs` (`RGBA32F` unit 4), performs 8-corner trilinear lightmap interpolation, applies heat/emissive glow gradients, directional block-face shading, and Jimenez dither fade.
- **Iris/Oculus Detection (`ShaderCompatibilityDetector` + `IrisPhaseGuard`)**: Polls `IrisApi.isShaderPackInUse()` once per frame and sets `WorldRenderingPhase.BLOCK_ENTITIES`.
- **GPU Compute Bake (`NucleusGpuBaker` — "Instancing Without Instancing")**:
  1. `BakeRecordDiffer`: Skips unchanged epochs; coalesces dirty spans; automatically flags active time-tracked joints every frame.
  2. `bake_expand.comp`: Uses 3D Y×Z workgroup tiling (`>65,535` instances), **evaluates GPU parametric joints (`uJointSpecs`) and 64-bone skeletal palettes**, and writes **48-byte Iris vertices** (`pos, color, uv0, uv2, normal, mc_midTexCoord, at_tangent, at_midBlock`) into `POOL_MAIN.outputSsbo` (shared with shadow via `POOL_SHADOW_SHARED` when eligible).
  3. `bake_cull.comp`: 3 passes (Pass 0 Frustum + config-gated Hi-Z with `texelFetch` mip budget `<= 48` & 2–4 segment vertical split fallback / swept-shadow → Pass 2 Indirect assemble → Pass 1 2D-tiled EBO build). `NucleusGpuBaker.cullEnabled()` honors `OcclusionCullingMode.GPU`.
  4. `PassPool` & `presentMainBatch()`: Draws all baked meshes in **one** `glMultiDrawElementsIndirectCount` under the shaderpack's native `ExtendedShader`, then restores `RenderSystem` projection/modelview matrices so first-person hands render correctly.
- **Iris Safety Helpers**: `IrisShadowDistortion` (classifies Photon/BSL shadow distortion for Tier 2 shadow instancing), `IrisShadowBeFunction121` (1.21.1+Sodium shadow BE proxy), `ShaderBindResync`, and `BakeVramPoolManager` (192 MB LRU budget + `maybeShrinkPool`).

![Core Shaders, Iris/Oculus Interop and GPU Compute Bake](diagrams/png/en/08-shaders-iris-compute-bake.png)
*Interactive version: [`08-shaders-iris-compute-bake.html`](diagrams/en/08-shaders-iris-compute-bake.html)*

---

## 9. Weapon Pipeline, Diagnostics/Profiling & Cache Lifecycle

- **Weapon Pipeline**: `WeaponRenderRegistry` loads `.nmesh` parts, normalizes UVs to `[0,1]` for standalone weapon PNGs, and respects `ExternalGunRenderBridge` SPI. `WeaponJointRig` (12 core rigs) + `WeaponKinematics` evaluate CPU `PoseStack` animations across 6 weapon categories. `WeaponPartVboRenderer` batches consecutive parts sharing `GunGL` state using `weapon_lit` shaders (or `IrisCompanionMesh` under shaderpacks).
- **Observability & Profiling**:
  - `NucleusDebug`: F3 overlay with draw calls, culling telemetry, and a 20-cell VRAM bar.
  - `NucleusDebugCullOverlay` (`/nucleus` debug cull): SSBO binding `5` that renders 2D projected AABBs, per-target `objMinZ`/`hizMaxZ`/`diff`/`mip`, and full GPU `atomicAdd` `totalCulled`/`totalVisible` counters (`debugPad0`/`debugPad1`, uncapped by the 512-box draw limit).
  - `NucleusRenderProfiler` (`Ctrl+F9` / `/nucleus profile`): Zero-overhead when idle; streams per-frame JSONL + summary with **13 automated spike root-cause classifiers**.
  - `GpuTimerRing`: 6-frame non-blocking `GL_TIMESTAMP` ring across 14 `GpuScope`s (Iris-safe).
  - `NucleusFrameCapture` (`F9` / `Shift+F9` watchdog): Captures full GL vs Java state diffs and instance-buffer NaN/ghost checks.
  - `GlDebugMarkers` (`-Dhbm.glDebug=true`): Zero-overhead `KHR_debug` RenderDoc groups.
- **Cache Lifecycle (`RenderCacheManager`)**: On `RESOURCE_RELOAD` (F3+T / shaderpack toggle) or `SESSION_END` (world exit), executes a **7-step isolated teardown** on the render thread:
  1. `InstancedRenderFrame.clear` → 2. `MdiGeometryAtlas.resetForResourceLifecycle` → 3. `RetainedInstanceGraph.clear` → 4. `MachineRenderRegistry.clearAll` → 5. Registered `InvalidationHook`s → 6. Shared caches (`LightSampleCache`, `OcclusionCullingHelper`, `MeshRenderCache`) → 7. GPU compute/shader GL objects.

![Weapon Pipeline, Profiling and Cache Lifecycle](diagrams/png/en/09-weapons-debug-lifecycle.png)
*Interactive version: [`09-weapons-debug-lifecycle.html`](diagrams/en/09-weapons-debug-lifecycle.html)*

---

## 10. Quick Reference: Mixins, Config Flags & Known Limitations

- **Key Render Mixins**: `MixinBlockEntityRenderDispatcher`, `SodiumWorldRendererMixin`, `EmbeddiumWorldRendererMixin`, `CaffeineSodiumWorldRendererMixin`, `MixinBlockEntity`, `MixinLevelChunkSetBlockEntity`, `MixinBlockEntitySetRemoved`, `MixinClientLevelChunkLifecycle`, `MixinClientChunkCacheLight`, `MixinIrisShadowRenderer`, `MixinIrisRenderingPipelinePreComposite`.
- **Key JVM / Config Flags**: `-Dhbm.glDebug=true` (`KHR_debug` markers), `-Dhbm.frameCapture=true` (`F9` capture), `-Dhbm.gpuScatter=false` (disable compute scatter), `-Dhbm.parametricAnim=false` (force CPU `PartAnimator`), `-Dhbm.bakeCacheMB=N` (override 192 MB LRU bake budget).
- **Current Limitations**:
  - `MdiGeometryAtlas` / `PartGeometry` Javadocs still mention 36-byte vertex stride in a few places; actual stride is **28 bytes**.
  - `smooth_shade` is honored in `NMeshObjModelLoader` and `MachinePartsModelLoader` single-OBJ/group-spec paths, not `MultiObjGeometry`.
  - Multi-material sub-meshes with differing MTL `Kd`/`Ka` fall back to `BakedQuad`s because the 28-byte VBO has no per-vertex color attribute.
