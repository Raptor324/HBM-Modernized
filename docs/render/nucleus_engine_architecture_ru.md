# Рендер-движок Nucleus — Архитектура и полный конвейер

> **Интерактивные схемы:** Откройте [`diagrams/index.html`](diagrams/index.html) в браузере, чтобы пошагово разбирать каждую подсистему (`Play / Pause / Next / Prev`), или смотрите статичные PNG-схемы в каждом разделе ниже.

---

## 1. Общая картина: зачем нужен Nucleus

Ванильный Minecraft рендерит `BlockEntity` в **немедленном режиме (immediate mode)**: каждый кадр CPU обходит все видимые машины, крутит матрицы `PoseStack`, трансформирует квады на CPU и отправляет отдельные draw-вызовы. Когда на базе стоит 500+ анимированных машин, CPU и драйвер OpenGL захлёбываются.

**Nucleus** решает это тремя фундаментальными идеями:
1. **Retained Mode (`RetainedInstanceGraph`)**: каждая деталь машины получает постоянный **128-байтный** слот инстанса на GPU, привязанный к `BlockPos`. Если машина не двигается и не меняет свет, она тратит **0** пересчётов на CPU и **0** байт загрузки по PCIe.
2. **GPU-Driven Instancing и MDI (`MdiBatchCoordinator`)**: на OpenGL 4.3+ (Tier 1) вся геометрия машин лежит в одном общем атласе `MdiGeometryAtlas`. Вычислительный шейдер (`nucleus_cull.comp`) сам отсекает невидимые машины по фрустуму, размеру в пикселях и пирамиде глубин Hi-Z, а затем рисует весь флот **одним** вызовом `glMultiDrawElementsIndirect`.
3. **GPU Compute Bake для шейдерпаков (`NucleusGpuBaker`)**: когда включены Iris или Oculus, `bake_expand.comp` разворачивает 128-байтные записи инстансов (включая GPU-параметрические суставы) в стандартные **48-байтные вершины Iris** и рисует их нативным шейдером самого шейдерпака (`gbuffers` / `shadow`) через `glMultiDrawElementsIndirectCount`.

![Общий конвейер рендеринга Nucleus](diagrams/png/ru/01-full-pipeline-overview.png)
*Интерактивная версия: [`01-full-pipeline-overview.html`](diagrams/ru/01-full-pipeline-overview.html)*

---

## 2. Анатомия одного кадра

Один клиентский кадр соответствует одному проходу `AFTER_BLOCK_ENTITIES` (хуки в `ClientModEvents` на `RenderLevelStageEvent`; пропускаются при снятии диаграмм через `DiagramRenderCompat.isRenderingDiagram()`):

1. **Shadow Pass (Iris/Oculus, до основного прохода)**: `MixinIrisShadowRenderer` помечает активный проход теней. `NucleusDispatcherBypass` собирает машины в `IrisShadowBatchCollector` (или переиспользует prebake основного прохода через `POOL_SHADOW_SHARED`). Перед `copyPreTranslucentDepth` вызывается `flushGlobalShadowBatch()`.
2. **`AFTER_ENTITIES` (сбор до BER)**:
   - `FrameViewState` фиксирует базис камеры и проверяет **сдвиг якоря на 256 блоков**.
   - `InstancedRenderFrame.onBeforeBlockEntities()` сбрасывает очередь грязных секций света (`LightSampleCache`) и асинхронную очередь `RetainedInstanceGraph.handoffQueue` (до 64 задач/кадр).
   - `NucleusDispatcherBypass.collectMain()` обходит `ChunkBucket` и собирает видимые машины до запуска ванильного цикла BER.
3. **`AFTER_BLOCK_ENTITIES` (основной вывод)**:
   - `MachineRenderRegistry.flushAll()` отправляет изменённые спаны в MDI или Iris Compute Bake.
   - `NucleusGpuBaker.presentMainBatch()` (Iris) или `MdiBatchCoordinator.endFrame()` (Vanilla Hi-Z + `NucleusGpuCuller` + MDI) рисуют все **непрозрачные** машины.
   - `MachineRenderRegistry.flushAllFading()` рисует **Phase 2 (затухающие вдали)** машины строго *после* непрозрачного MDI, чтобы полупрозрачность не перекрывала буфер глубины.
   - `PersistentUploadStaging.endFrame()` ставит GPU-фенсы; `MdiRenderFrameGate.advanceAfterPresent()` увеличивает `frameSerial`.
4. **`AFTER_WEATHER`**: `RawDhDepthCopy` (`dh_depth_blit.fsh`) переносит `DEPTH32F` из Distant Horizons в активный буфер глубины, чтобы далёкие ракеты и частицы корректно скрывались за LOD-ландшафтом.
5. **`AFTER_LEVEL`**: `ShaderBindResync.forceIrisDepthColorEnabled()`, отладочный оверлей отсечённых машин и закрытие `IrisRenderBatch`.

![Жизненный цикл одного кадра Nucleus](diagrams/png/ru/02-frame-lifecycle.png)
*Интерактивная версия: [`02-frame-lifecycle.html`](diagrams/ru/02-frame-lifecycle.html)*

---

## 3. Конвейер ассетов: `.obj` → `.nmesh` v4 → `MdiGeometryAtlas`

### Компиляция при сборке (`NucleusMeshCompiler.kt`)
Во время Gradle `processResources` задача `compileNucleusMeshes` превращает все `assets/**/*.obj` + `.mtl` в бинарный формат **`.nmesh` v4** (Little-Endian, magic `0x4E4D5348`) и **исключает `**/*.obj` и `**/*.mtl`** из итогового jar:
- **Триангуляция**: ear-clipping в 2D-проекции по нормали Ньюэлла.
- **Сварка вершин (Welding)**: побитовая дедупликация по `(x, y, z, nx, ny, nz, u, v)`.
- **SoA-потоки**: `float32` позиции (`12 B`), `float32` UV (`8 B`), `snorm8x3` нормали (`3 B`) и дельта-сжатые индексы (`u8` / `u16` / `i32`). Предпросчитанные тангенты удалены в v4.

### Загрузка в рантайме и привязка моделей
- `NMeshLoader` подменяет `.obj` → `.nmesh` и кэширует `SoftReference<NMeshData>` (с резервной загрузкой `.obj` из ресурс-паков).
- `MachinePartsModelLoader` (`hbm_m:machine_parts_loader`) и `NMeshObjModelLoader` (`hbm_m:nmesh_obj`) создают `NMeshPartBakedModel` — **модель без предварительных `BakedQuad`**, которая строит квады лениво только для иконок в GUI или фоллбэков.
- `MachineRenderRegistry.bindBakedModels()` на `ModelEvent.ModifyBakingResult` выставляет `berWorld = true` (пустой чанк-меш) и применяет `spec.deriveItemParts()` (вырезая `"Frame"` из предметов).

### Формат вершин и хранение на GPU
`PartGeometry` упаковывает геометрию со шагом **28 байт** (`SingleMeshVboRenderer.MACHINE_PART_VERTEX_STRIDE_BYTES`):

| Location | Атрибут | Тип | Байт | Смещение |
|---|---|---|---|---|
| `0` | `Position` | `3 × GL_FLOAT` | 12 B | 0 |
| `1` | `Normal` | `3 × GL_BYTE` (norm) + 1 B pad | 4 B | 12 |
| `2` | `UV0` | `2 × GL_FLOAT` | 8 B | 16 |
| `3` | `BoneId` | `1 × GL_INT` (`glVertexAttribIPointer`) | 4 B | 24 |

- **Tier 1 (`MdiGeometryAtlas`)**: единый общий VAO, VBO и EBO. Каждая деталь получает `Slot(baseVertex, firstIndexBytes, indexCount)`. На чистом Tier 1 отдельные GL-буферы на деталь **не создаются**.
- **Tier 2 Fallback**: `InstancedStaticPartRenderer.ensureOwnGlObjects()` создаёт VBO/EBO лениво только при первом падении в Tier 2.
- **Smooth Shading**: `"smooth_shade": true` (с `"ao": false`) считает плавное направленное освещение по вершинам, убирая диагонали триангуляции на изогнутых деталях.

![Конвейер ассетов: .obj в .nmesh v4 и MdiGeometryAtlas](diagrams/png/ru/03-asset-nmesh-atlas.png)
*Интерактивная версия: [`03-asset-nmesh-atlas.html`](diagrams/ru/03-asset-nmesh-atlas.html)*

---

## 4. Декларативный DSL, `MachineBer` и кинематика

### Декларативный DSL (`MachineRenderers` / `MachineSpecBuilder`)
Машины описываются в одном статическом вызове `register()`, подключаемом в `ClientSetup.registerRenderersCommon()`:
- **Детали**: `.part(name)`, `.staticPart(name, transform)`, `.conditionalPart(name, predicate)` (скрытие на GPU через `FADE_MODE_INVISIBLE`), `.dynamicPart(...)` и GPU-параметрические детали (`.rotatingPart`, `.translatingPart`, `.jointChainPart`, `.turntableChainPart`, `.trackedChainPart`, `.spinningPart`).
- **Модификаторы** (объявляются *до* детали, кроме `cullSweep`, который задаётся *после*): `.lightOverride`, `.uvRect`, `.tintOverride` (альфа = тепловое свечение), `.tintFalloff`, `.clipPlanes` (отсечение створок `DoorPartClipper`), `.cullSweep(part, ...)` (статический или per-BE `Function<T, float[]>` запас хода детали, например динамическая высота `Cap` в `MachineRBMKColumnRenderer`).
- **Слияние статики**: `MachineSpecBuilder.register()` автоматически объединяет `>= 2` простых статических деталей в один draw-вызов.

### `NucleusDispatcherBypass` и `MachineRenderState`
- **Обход диспетчера**: `MixinBlockEntityRenderDispatcher`, `SodiumWorldRendererMixin`, `EmbeddiumWorldRendererMixin` и `CaffeineSodiumWorldRendererMixin` отменяют ванильный/Sodium/Embeddium обход BER после того, как `NucleusDispatcherBypass.collectMain()` собрал кадр.
- **`MachineRenderState`** (хранится за O(1) в duck-полях `NucleusTrackedBlockEntity`):
  1. **Frozen Fast-Assert (`tryFastAssertRender`)**: если `epochStable()` истинно, проверяет кэшированные слоты за O(1) без обращений к картам и без пересборки; проверяет `slot == -2` (скрытые условные и далёкие анимированные детали) и `rends[i] != null` до разыменования.
  2. **In-Place Parametric Patch (`tryFastParametricRosterUpdate`)**: если изменились только параметры суставов, обновляет только 4 float в хвосте `AnimParams`.
  3. **Полный сбор (`collectRender`)**: использует `ThreadLocal<PartEnqueueRequest>` (исключает утечку состояния при исключениях).

### Кинематика: GPU-суставы против CPU `PartAnimator`
- **GPU-параметрика (`NucleusJointSpecs` + `HalfFloat`)**: глобальная 1D-текстура `RGBA32F` на юните 4 (`uJointSpecs`, 3 текселя на сустав + пул ключевых кадров). До 8 `binary16` (`HalfFloat`) параметров пакуются в `AnimParams` (attrib 15). Поддерживает FK-цепочки до 8 узлов и временные кривые.
- **CPU `PartAnimator` Fallback**: используется для отсекаемых дверей, нежёстких трансформаций или теневых проходов без GPU bake. `MachineBer` кэширует `animDelta` (`S^-1 * F`) между shadow и main проходами одного кадра.

![MachineBer, декларативный DSL и кинематика](diagrams/png/ru/04-machineber-dsl-kinematics.png)
*Интерактивная версия: [`04-machineber-dsl-kinematics.html`](diagrams/ru/04-machineber-dsl-kinematics.html)*

---

## 5. Retained Scene Graph, сдвиг якоря и внешний свет

- **`RetainedInstanceGraph`**: управляет временем жизни инстансов через `ChunkBucket`, lock-free очередь `handoffQueue` (64 задачи/кадр) и **очистку «призраков» каждые 128 кадров**. При удалении блока `MachineSpec.freeMachineSlots(posKey)` освобождает все слоты его деталей.
- **`InstanceSlotAllocator`**: чистый CPU-аллокатор на `BitSet.nextClearBit(0)` (переиспользование наименьшего свободного индекса) с компактификацией `highWaterMark` и 64-битным ключом `BlockPos`.
- **`DirtyMask`**: гранулярные срезы 32-float записи (`TRANSFORM`, `BOUNDS`, `LIGHT`, `UV`, `COLOR`, `GRAD`, `ANIM`, `ALL`).
- **`FrameViewState` (Origin Rebasing)**: хранит координаты относительно якоря `anchorOrigin`. Когда камера отходит дальше **256 блоков**, `rebaseAnchor(dx, dy, dz)` сдвигает позиции прямо в нативном буфере (`pos -= delta`) без пересборки мешей. Время анимации разделено на `uAnimTicks` + `uPartialTick` для защиты от дрожания `float32`.
- **`LightSampleCache`**:
  - Зондирует **+0.1 блока наружу** от каждого из 8 углов AABB (`sample8`), чтобы непрозрачные корпуса машин не обнуляли свет факелов.
  - При попадании в твёрдый блок выполняет **5-шаговую релаксацию** в соседний воздух и соблюдает инвариант незатемнения неба.
  - `MixinClientChunkCacheLight` помечает грязные секции за O(1); `section2Machines` сбрасывает кэш только у затронутых машин.

![Retained Scene Graph, сдвиг якоря и сэмплинг света](diagrams/png/ru/05-retained-graph-lighting.png)
*Интерактивная версия: [`05-retained-graph-lighting.html`](diagrams/ru/05-retained-graph-lighting.html)*

---

## 6. Уровни железа, 128-байтная запись, загрузка и MDI

### `HardwareTierManager` и цепочка деградации
`HardwareTierManager.probe()` проверяет 6 обязательных возможностей GL 4.3+ (Compute, SSBO, MDI, Base Instance, Image Load/Store, Tex Storage), отправляет в чёрный список macOS (лимит 4.1) и старые Intel iGPU, а при ошибках в рантайме вызывает `triggerRuntimeDegradation()`:
`Tier 1 MDI` → `Tier 2 Instanced (GL 3.2)` → `Per-BE VBO (SingleMeshVboRenderer)` → `Immediate (putBulkData)`.

### 128-байтная (32-float) запись инстанса (`InstancedStaticPartRenderer`)
| Loc | Имя | Float | Тип | Назначение |
|---|---|---|---|---|
| `4` | `InstPos` | `0..2` | `3×GL_FLOAT` | Позиция относительно якоря |
| `5` | `InstRot` | `3..4` | `4×GL_SHORT` (norm) | Упакованный `snorm16` кватернион |
| `6` | `InstBboxMin` | `5..7` | `3×GL_FLOAT` | Плотный `objBbox` детали (+ `cullSweep`; `lightBbox` только если пуст) |
| `7` | `InstBboxSize` | `8..11` | `4×GL_FLOAT` | `xyz` размер; `w` = режим затухания (`-1` скрыт) |
| `8..11` | `InstLightC01..67` | `12..15` | `4×GL_UNSIGNED_BYTE` | 8 углов × 2 `u8` (`* 240` в VSH) |
| `12` | `InstUvRect` | `16..19` | `4×GL_FLOAT` | `(u0, v0, du, dv)` |
| `13` | `InstColor` | `20..23` | `4×GL_FLOAT` | RGBA оттенок (`a` = тепловое свечение) |
| `14` | `GradParams` | `24..27` | `4×GL_FLOAT` | Ось/диапазон градиента + `jointIndex` (`.w`) |
| `15` | `AnimParams` | `28..31` | `4×GL_FLOAT` | 8× `HalfFloat` binary16 параметров суставов |

### Загрузка спанов и MDI
- **`GpuSpanUploader.diffUpload`**: пословно сравнивает `instanceBuffer` и `vboShadow` (`memGetInt`), склеивает разрывы `<= 8 float` (orphaning буфера запрещён). Каскад доставки:
  1. `ComputeScatterUploader` (`upload_scatter.comp`, `>= 16` спанов, не Intel)
  2. `PersistentUploadStaging` (32 МиБ coherent GL 4.4 кольцо + `glCopyBufferSubData`)
  3. Прямой `glBufferSubData`
- **`MdiBatchCoordinator`**: держит стабильные окна в атласе, собирает 32-байтные `DrawElementsIndirectCommand` и отправляет один `glMultiDrawElementsIndirect` с screen-door дизерингом.
- **`RenderStateGuard` и `GlVaoSafety`**: снимают снапшот GL-состояния и восстанавливают его через `RenderSystem` (с `BufferUploader.invalidate()` при сбросе VAO в 0).

![Уровни железа, 128 B запись, загрузка и MDI](diagrams/png/ru/06-tiers-upload-mdi.png)
*Интерактивная версия: [`06-tiers-upload-mdi.html`](diagrams/ru/06-tiers-upload-mdi.html)*

---

## 7. Куллинг, пирамида Hi-Z и Distant Horizons

- **`GpuCullCoverage.isActive()`**: GPU владеет видимостью при `OcclusionCullingMode.GPU`, Tier 1, `!Iris`, `!Shadow` и валидном буфере глубины. Под внешними шейдерами при `NucleusGpuBaker.isEnabled()` `MachineBer` также отключает CPU-фрустум и CPU subpixel culling, передавая отсечение в `bake_cull.comp`. Иначе работают `CpuFrustumCuller` (6 плоскостей Gribb-Hartmann) и `OcclusionCullingHelper` (100-шаговый DDA-реймарш по вокселям).
- **`HiZDepthPyramid`**: пирамида `GL_R32F`, собираемая 2-проходным SPD-даунсэмплом (`downsample_first.comp` использует точный целочисленный цикл `texelFetch` `[p0..p1]` для консервативного NPOT-сжатия; `downsample_second.comp` зажимает координаты `reduce_load_mip_0` в `[0, max(size - 1, 0)]`) с **sky-aware редукцией** (если хоть один сэмпл `>= 0.999999`, возвращается `1.0`, чтобы силуэты гор не отсекали машины).
- **Distant Horizons (`RawDhDepthCopy` / `dh_depth_blit.fsh`)**: в `AFTER_WEATHER` декодирует Reverse-Z `DEPTH32F` из DH 3.3.1+, отбрасывает небо (`d <= 0.5`) и записывает расширенную глубину.
- **`nucleus_cull.comp`**:
  1. Бинарным поиском находит `cmdIdx` по `gl_GlobalInvocationID.x`.
  2. Проверяет дистанцию, 6 плоскостей фрустума и субпиксельный размер (`0.75 / 1.35 px`).
  3. Проецирует 8 углов AABB через полную `uClipMat`, выбирает mip Hi-Z с бюджетом `span.x * span.y <= 48` и читает `uDepthPyramid` (юнит 10). Если высокий AABB (`worldHe.y > 1.25`) прошёл против не-неба (`occluderDepth < 0.999999`), выполняется **вертикальный split-тест из 2–4 сегментов** против ложных срабатываний на наклонных стенах.
  4. Выполняет **subgroup ballot compaction** (32-lane NVIDIA/Intel и 64-lane AMD Wave64) — один `atomicAdd` на подгруппу записывает плотный массив `OutInstances`.

![Куллинг, пирамида Hi-Z и Distant Horizons](diagrams/png/ru/07-culling-hiz.png)
*Интерактивная версия: [`07-culling-hiz.html`](diagrams/ru/07-culling-hiz.html)*

---

## 8. Core-шейдеры, Iris/Oculus и GPU Compute Bake

- **Ванильные Core-шейдеры (`block_lit_instanced.vsh`, `block_lit.fsh`)**: распаковка `snorm16` кватернионов, вычисление `uJointSpecs` (`RGBA32F` юнит 4), 8-угловая трилинейная интерполяция света, тепловое свечение, направленное освещение и дизеринг.
- **Детект Iris/Oculus (`ShaderCompatibilityDetector` + `IrisPhaseGuard`)**: опрашивает `IrisApi.isShaderPackInUse()` раз за кадр и выставляет фазу `WorldRenderingPhase.BLOCK_ENTITIES`.
- **GPU Compute Bake (`NucleusGpuBaker` — «инстансинг без инстансинга»)**:
  1. `BakeRecordDiffer`: пропускает неизменённые эпохи, склеивает грязные спаны и автоматически помечает активные tracked-суставы каждый кадр.
  2. `bake_expand.comp`: использует 3D-тайлинг Y×Z (`>65 535` инстансов), **вычисляет GPU-параметрические суставы (`uJointSpecs`) и 64-костный скиннинг**, и записывает **48-байтные вершины Iris** (`pos, color, uv0, uv2, normal, mc_midTexCoord, at_tangent, at_midBlock`) в `POOL_MAIN.outputSsbo` (шарится с теневым проходом через `POOL_SHADOW_SHARED`).
  3. `bake_cull.comp`: 3 прохода (Pass 0 Frustum + конфиг-зависимый Hi-Z с `texelFetch` бюджетом `<= 48` и 2–4× вертикальным split-тестом / swept-shadow → Pass 2 сборка indirect → Pass 1 2D-тайлинг EBO). `NucleusGpuBaker.cullEnabled()` учитывает `OcclusionCullingMode.GPU`.
  4. `PassPool` и `presentMainBatch()`: рисует все запечённые меши **одним** `glMultiDrawElementsIndirectCount` нативным `ExtendedShader` шейдерпака и восстанавливает матрицы `RenderSystem`, чтобы не ломались руки от первого лица.
- **Защитные механизмы Iris**: `IrisShadowDistortion` (распознаёт искажение теней Photon/BSL для Tier 2 shadow-инстансинга), `IrisShadowBeFunction121` (прокси для 1.21.1+Sodium), `ShaderBindResync` и `BakeVramPoolManager` (бюджет 192 МБ LRU + `maybeShrinkPool`).

![Core-шейдеры, Iris/Oculus и GPU Compute Bake](diagrams/png/ru/08-shaders-iris-compute-bake.png)
*Интерактивная версия: [`08-shaders-iris-compute-bake.html`](diagrams/ru/08-shaders-iris-compute-bake.html)*

---

## 9. Оружейный конвейер, профилирование и жизненный цикл кэшей

- **Оружейный конвейер**: `WeaponRenderRegistry` грузит `.nmesh`, нормализует UV в `[0,1]` для отдельных текстур оружия и учитывает SPI `ExternalGunRenderBridge`. `WeaponJointRig` (12 базовых ригов) + `WeaponKinematics` считают CPU `PoseStack` по 6 категориям анимаций. `WeaponPartVboRenderer` батчит детали с общим `GunGL`-состоянием через `weapon_lit` (или `IrisCompanionMesh` под шейдерпаками).
- **Диагностика и профилирование**:
  - `NucleusDebug`: оверлей F3 со счётчиками draw-вызовов, куллинга и 20-сегментной шкалой VRAM.
  - `NucleusDebugCullOverlay` (`/nucleus` дебаг куллинга): SSBO binding `5`, рисует 2D-проекции AABB, `objMinZ`/`hizMaxZ`/`diff`/`mip` цели и полные GPU `atomicAdd` счётчики `totalCulled`/`totalVisible` (`debugPad0`/`debugPad1`, без обрезки по лимиту 512 рамок).
  - `NucleusRenderProfiler` (`Ctrl+F9` / `/nucleus profile`): нулевой оверхед в простое; пишет JSONL + сводку с **13 автоматическими классификаторами спайков**.
  - `GpuTimerRing`: 6-кадровое неблокирующее кольцо `GL_TIMESTAMP` для 14 `GpuScope` (совместимо с Iris).
  - `NucleusFrameCapture` (`F9` / `Shift+F9` watchdog): снимает дифф физического GL и Java-состояния, проверяет буферы на NaN и призраки.
  - `GlDebugMarkers` (`-Dhbm.glDebug=true`): `KHR_debug` группы для RenderDoc.
- **Жизненный цикл кэшей (`RenderCacheManager`)**: при `RESOURCE_RELOAD` (F3+T / смена шейдерпака) или `SESSION_END` (выход из мира) выполняет **7-шаговую изолированную очистку** на рендер-потоке:
  1. `InstancedRenderFrame.clear` → 2. `MdiGeometryAtlas.resetForResourceLifecycle` → 3. `RetainedInstanceGraph.clear` → 4. `MachineRenderRegistry.clearAll` → 5. Зарегистрированные `InvalidationHook` → 6. Общие кэши (`LightSampleCache`, `OcclusionCullingHelper`, `MeshRenderCache`) → 7. GL-объекты compute/шейдеров.

![Оружейный конвейер, профилирование и RenderCacheManager](diagrams/png/ru/09-weapons-debug-lifecycle.png)
*Интерактивная версия: [`09-weapons-debug-lifecycle.html`](diagrams/ru/09-weapons-debug-lifecycle.html)*

---

## 10. Справочник: миксины, флаги и известные ограничения

- **Основные рендер-миксины**: `MixinBlockEntityRenderDispatcher`, `SodiumWorldRendererMixin`, `EmbeddiumWorldRendererMixin`, `CaffeineSodiumWorldRendererMixin`, `MixinBlockEntity`, `MixinLevelChunkSetBlockEntity`, `MixinBlockEntitySetRemoved`, `MixinClientLevelChunkLifecycle`, `MixinClientChunkCacheLight`, `MixinIrisShadowRenderer`, `MixinIrisRenderingPipelinePreComposite`.
- **Ключевые JVM-флаги**: `-Dhbm.glDebug=true` (`KHR_debug` маркеры), `-Dhbm.frameCapture=true` (`F9` захват кадра), `-Dhbm.gpuScatter=false` (отключить compute scatter), `-Dhbm.parametricAnim=false` (принудительный CPU `PartAnimator`), `-Dhbm.bakeCacheMB=N` (переопределить лимит 192 МБ LRU).
- **Текущие ограничения**:
  - В Javadoc `MdiGeometryAtlas` / `PartGeometry` местами ещё упоминается 36-байтный шаг вершин; реальный шаг в коде — **28 байт**.
  - `smooth_shade` поддерживается в `NMeshObjModelLoader` и single-OBJ/group-spec путях `MachinePartsModelLoader`, но не в `MultiObjGeometry`.
  - Мульти-материальные подмеши с разными MTL `Kd`/`Ka` откатываются на `BakedQuad`, так как 28-байтный VBO не хранит цвет на вершину.
