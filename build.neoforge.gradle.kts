plugins {
	id("mod-platform")
	id("net.neoforged.moddev")
}

platform {
	loader = "neoforge"
	dependencies {
		required("minecraft") {
			forgeVersionRange = "[${prop("deps.minecraft")}]"
		}
		required("neoforge") {
			forgeVersionRange = "[1,)"
		}
		required("architectury") {
			slug("architectury-api")
			forgeVersionRange = "[${prop("deps.architectury")},)"
		}
		// Create — опциональная совместимость (рендер блоков на поездах + двери на контрапшенах).
		// Зеркало optional-зависимости из src/main/resources/META-INF/mods.toml.
		optional("create") {
			slug("create")
			forgeVersionRange = "[6.0.0,6.1.0)"
		}
	}
}

neoForge {
	version = property("deps.neoforge") as String
	accessTransformers.from(rootProject.file("src/main/resources/aw/${stonecutter.current.version}.cfg"))
	// 26.x: entfernte Vanilla-Methoden (z. B. Block#onRemove) als Interface-Default zurückholen,
	// siehe com.hbm_m.platform.legacy.LegacyBlockRemoval.
	val interfaceData = rootProject.file("src/main/resources/aw/${stonecutter.current.version}.interfaces.json")
	if (interfaceData.exists()) interfaceInjectionData.from(interfaceData)
	validateAccessTransformers = true

	if (hasProperty("deps.parchment")) parchment {
		val (mc, ver) = (property("deps.parchment") as String).split(':')
		mappingsVersion = ver
		minecraftVersion = mc
	}

	runs {
		register("client") {
			client()
			val bench = project.findProperty("mk5Client")?.toString()
			val glSmokeDir = project.findProperty("glSmokeTest")?.toString()
			if (glSmokeDir != null) {
				jvmArguments.addAll(
					"-Dhbm.glSmokeTest=true",
					"-Dhbm.glSmokeTestDir=$glSmokeDir",
					"-Dhbm.glSmokeTestProfile=${project.findProperty("glSmokeProfile")?.toString() ?: "default"}"
				)
			}
			gameDirectory = file(if (bench == null) "run/" else "build/mk5-client")
			val zgen = bench != null && providers.environmentVariable("MK5_GC").orNull == "zgen"
			if (bench != null) {
				if (zgen) {
					jvmArguments.addAll("-XX:+UseZGC", "-XX:+ZGenerational")
				}
				if (providers.environmentVariable("MK5_RESERVE").orNull == "20") {
					jvmArguments.add("-XX:G1ReservePercent=20")
				}
				if (providers.environmentVariable("MK5_SECTORS").orNull == "1") {
					jvmArguments.add("-Dhbm.mk5SectorReads=true")
				}
				jvmArguments.addAll("-Dhbm.mk5Client=$bench", "-Xlog:gc:file=gc.log:uptime")
				if (providers.environmentVariable("MK5_SURFACE").orNull == "0") jvmArguments.add("-Dhbm.mk5Surface=false")
				if (providers.environmentVariable("MK5_VERIFY_FLOOR").orNull == "1") jvmArguments.add("-Dhbm.verifyFloor=true")
				if (project.hasProperty("mk5Jfr") && !project.hasProperty("mk5Trace")) {
					jvmArguments.add("-Dhbm.mk5StageJfr=true")
					jvmArguments.add("-XX:StartFlightRecording=filename=client.jfr,settings=profile,maxsize=256m,dumponexit=true")
				}
				if (project.hasProperty("mk5Live")) {
					jvmArguments.add("-Dhbm.craterAuto=true")
					if (project.hasProperty("mk5DH")) jvmArguments.add("-javaagent:${rootProject.file("build/mk5-trace/hbm-crater-profiler.jar")}")
				}
				if (project.hasProperty("mk5Trace")) {
					val dir = rootProject.file("build/mk5-trace")
					jvmArguments.addAll("-javaagent:$dir/agent.jar=$dir/sink.jar",
						"-XX:StartFlightRecording=filename=client.jfr,settings=profile,maxsize=192m,dumponexit=true")
				}
				if (bench != "warm") programArgument("--quickPlaySingleplayer=MK5Bench")
			}
			ideName = "NeoForge Client (${stonecutter.current.version})"
			programArgument("--username=Dev")
			// UTF-8 для логов + ASCII-локаль (иначе log4j пишет даты «сен.» в
			// платформенной Cp1251 — debug.log открывается как ломаный UTF-8).
			// AllowEnhancedClassRedefinition: DCEVM в JetBrains Runtime — hot swap
			// новых методов/полей, не только тел методов. См. тот же флаг в forge-конфиге.
			jvmArguments.addAll("-Xmx6G", "-Xms4G", "-XX:+UnlockDiagnosticVMOptions", "-XX:+DebugNonSafepoints",
				"-XX:+IgnoreUnrecognizedVMOptions",
				if (zgen) "-XX:-AllowEnhancedClassRedefinition" else "-XX:+AllowEnhancedClassRedefinition",
				"-Dfile.encoding=UTF-8", "-Dconsole.encoding=UTF-8",
				"-Duser.language=en", "-Duser.country=US")
		}
		register("server") {
			server()
			gameDirectory = file("runServer/")
			ideName = "NeoForge Server (${stonecutter.current.version})"
			jvmArguments.addAll("-Xmx4G", "-Xms2G", "-Dfile.encoding=UTF-8",
				"-Duser.language=en", "-Duser.country=US")
		}
		// GameTest-сервер: headless-прогон всех @GameTest без GUI.
		// NeoForge 1.21.1 НЕ поддерживает аргумент CLI --gametest (это Forge-only).
		// Вместо этого пропатченный Main.main() читает СИСТЕМНОЕ СВОЙСТВО JVM
		// "neoforge.gameTestServer" и при true запускает GameTestServer.create(...)
		// "neoforge.enableGameTest" дополнительно активирует регистрацию тестов в dev-среде.
		// Шаблоны (empty3x3x3/empty5x5x5) — ванильные; RegisterGameTestsEvent регистрирует
		// классы test-методов (тесты берутся из GameTestRegistry.getAllTestFunctions()).
		// Запуск: ./gradlew :1.21.1-neoforge:runGameTestServer
		register("gameTestServer") {
			// 26.x: Main startet keinen GameTest-Server mehr über die Systemeigenschaft;
			// NeoForge 26 hat dafür den eigenen Starttyp gameTestServer (fml.startup.GameTestServer).
			if (stonecutter.eval(stonecutter.current.version, ">=26.1")) type.set("gameTestServer") else server()
			// Выделенный gameDir: мир "Test Level" (flat) пересоздаётся каждый прогон —
			// идентичные условия арен на forge и neoforge (см. комментарий в build.forge.gradle.kts).
			gameDirectory = file("runGameTest/")
			ideName = "NeoForge GameTest (${stonecutter.active?.version})"
			systemProperty("neoforge.gameTestServer", "true")
			systemProperty("neoforge.enableGameTest", "true")
			val craterProfile = project.findProperty("gameTestNamespace") == "mk5_profile"
			if (craterProfile) {
				// The NeoForge namespace filter does not exclude vanilla data-driven tests.
				if (stonecutter.eval(stonecutter.current.version, ">=26.1")) programArgument("--tests=mk5_profile:*")
				providers.systemProperty("hbm.mk5W1").orNull?.let { systemProperty("hbm.mk5W1", it) }
				providers.systemProperty("hbm.mk5WarmCap").orNull?.let { systemProperty("hbm.mk5WarmCap", it) }
				if (project.hasProperty("mk5Slice")) systemProperty("hbm.mk5Slice", "true")
				if (project.hasProperty("mk5Smoke")) systemProperty("hbm.mk5Smoke", "true")
				if (project.hasProperty("w1Probe")) systemProperty("hbm.w1Probe", "true")
				systemProperty("hbm.nukeProfileSeed", project.findProperty("nukeSeed")?.toString() ?: "427132820924048231")
				project.findProperty("nukeDumpMiB")?.let {
					systemProperty("hbm.nukeDumpMiB", it.toString())
					jvmArguments.add("-Xlog:safepoint:file=mk5-safepoint.log")
					jvmArguments.add("-XX:StartFlightRecording=settings=profile,maxsize=128m,dumponexit=true,filename=mk5-alloc.jfr")
				}
				jvmArguments.add("-Xlog:gc:file=mk5-gc.log")
			}
			jvmArguments.addAll(if (craterProfile) "-Xmx4G" else "-Xmx12G", "-Xms2G", "-Dfile.encoding=UTF-8",
				"-Duser.language=en", "-Duser.country=US",
				// Точечный прогон одного класса: все тесты зарегистрированы в неймспейс hbm_m,
				// а тяжёлый интеграционный турбины - в tf_integration (см. TurbofanIntegrationGameTest).
				// Оверрайд неймспейса: -PgameTestNamespace=mk5_profile (NukeProfileGameTest и др.)
				"-Dneoforge.enabledGameTestNamespaces=${project.findProperty("gameTestNamespace") ?: "hbm_m"}")
			// Оверрайды NukeProfileGameTest: -PnukeStrength=300 -PnukeBudget=15
			if (project.hasProperty("nukeStrength")) systemProperty("hbm.nukeProfileStrength", project.property("nukeStrength") as String)
			if (project.hasProperty("nukeBudget")) systemProperty("hbm.nukeProfileBudgetMinutes", project.property("nukeBudget") as String)
		}
	}

	mods {
		register(property("mod.id") as String) {
			sourceSet(sourceSets["main"])
		}
	}
	sourceSets["main"].resources.srcDir(rootProject.file("src/generated/resources"))
}

repositories {
	mavenCentral()
	strictMaven("https://api.modrinth.com/maven", "maven.modrinth") { name = "Modrinth" }
	strictMaven("https://maven.architectury.dev/", "dev.architectury") { name = "Architectury" }
	maven("https://maven.parchmentmc.org") { name = "ParchmentMC" }
	maven("https://maven.createmod.net") { name = "CreateMod" }
	strictMaven("https://cursemaven.com", "curse.maven") { name = "CurseForge" }
	// Curios API (опционально): слот лица для противогазов. См. com.hbm_m.compat.curios.
	maven("https://maven.theillusivec4.top/") { name = "Illusive Soul Works" }
	maven("https://maven.caffeinemc.net/releases") { name = "CaffeineMC" }
	// Sable Companion (dev.ryanhcode) — API-типы для Sable-миксинов, compileOnly
	maven("https://maven.ryanhcode.dev/releases") { name = "RyanHCode" }
	strictMaven("https://thedarkcolour.github.io/KotlinForForge/", "thedarkcolour") { name = "Kotlin for Forge" }
}

dependencies {
	implementation(libs.moulberry.mixinconstraints)
	jarJar(libs.moulberry.mixinconstraints)

	// Architectury API — implementation + jarJar (встраивается в итоговый jar, как на Forge).
	implementation("dev.architectury:architectury-neoforge:${prop("deps.architectury")}")
	jarJar("dev.architectury:architectury-neoforge:${prop("deps.architectury")}")

	val mcVer = stonecutter.current.version
	// 26.x: Create/Flywheel/Sable/Distant Horizons gibt es (noch) nicht -> nur 1.21.1.
	val is1211 = mcVer == "1.21.1"
	if (is1211) {
		"compileOnly"("com.simibubi.create:create-$mcVer:${prop("deps.create")}:slim") {
			isTransitive = false
		}
		// Sable (экосистема Create Aeronautics): compileOnly только для валидации
		// строковых таргетов миксинов (@Mixin(targets = "...")) на этапе компиляции.
		// В рантайм не пакуется; в отсутствие Sable миксины просто не применяются.
		"compileOnly"("maven.modrinth:sable:2.0.6+mc1.21.1")
		// The modrinth artifact does not expose BoundingBox3ic - it lives in sable-companion,
		// which SubLevelAssembleExpansionMixin has to name in its handler signature.
		// compileOnly: nothing is packed into the mod.
		"compileOnly"("dev.ryanhcode.sable-companion:sable-companion-common-1.21.1:1.6.0") {
			isTransitive = false
		}

		// Рантайм-зависимости для ручного тестирования интеграции с Create
		// Aeronautics / Sable в runClient (только 1.21.1 - на других версиях
		// этих модов нет). Create 6.x тащит Flywheel/Ponder внутри себя (jarJar).
		// noClientMods (runData / gameTestServer) их выключает: на геймтест-сервере
		// Sable в отсутствие игроков всё равно тикает свою физику и зависает
		// навечно в нативном степе Rapier (SubLevelPhysicsSystem.tickPipelinePhysics
		// -> Rapier3D.step, CPU 100% на Server thread, см. thread dump 2026-10-01).
		if (!project.hasProperty("noClientMods") || (project.hasProperty("mk5Client") && project.hasProperty("mk5Sable"))) {
			"runtimeOnly"("maven.modrinth:create:6.0.10+mc1.21.1")
			"runtimeOnly"("maven.modrinth:sable:2.0.6+mc1.21.1")
			"runtimeOnly"("maven.modrinth:create-aeronautics:1.3.3+mc1.21.1") // bundled: simulated + offroad внутри
		}
		// В NeoForge артефакт называется flywheel-neoforge-api
		"compileOnly"("dev.engine-room.flywheel:flywheel-neoforge-api-$mcVer:${prop("deps.flywheel")}")
		// Distant Horizons: compileOnly для официального API (см. DhRenderBridge).
		// Класс моста грузится только при установленном DH.
		"compileOnly"("maven.modrinth:distanthorizons:3.5.0-1.21.1")
		if (!project.hasProperty("noClientMods") || project.hasProperty("mk5DH")) {
			"runtimeOnly"("maven.modrinth:distanthorizons:3.5.0-1.21.1")
		}
	}

	"compileOnly"("maven.modrinth:u6dRKJwZ:${prop("deps.jei")}")
	"runtimeOnly"("maven.modrinth:u6dRKJwZ:${prop("deps.jei")}")
	// JEI 31.x (MC 26) braucht zur Laufzeit die Bibliothek MezzConfig (Modrinth 7tEfOcA7).
	if (!is1211) {
		"runtimeOnly"("maven.modrinth:7tEfOcA7:${prop("deps.mezz_config")}")
	}

	// Jade (WAILA fork): плагин com.hbm_m.compat.jade (см. комментарий в build.forge.gradle.kts).
	// Классы плагина грузит только сканер @WailaPlugin самого Jade — без Jade в рантайме
	// они никогда не загружаются, поэтому compileOnly-зависимость в прод безопасна.
	if (is1211) {
		"compileOnly"("maven.modrinth:jade:15.10.6+neoforge")
		"runtimeOnly"("maven.modrinth:jade:15.10.6+neoforge")
	} else {
		"compileOnly"("maven.modrinth:jade:26.3.5+neoforge")
	}

	// Curios (опционально): API для компиляции, сам мод — в рантайм для тестов.
	if (is1211) {
		"compileOnly"("top.theillusivec4.curios:curios-neoforge:9.5.1+1.21.1:api")
		"runtimeOnly"("top.theillusivec4.curios:curios-neoforge:9.5.1+1.21.1")
		"compileOnly"("maven.modrinth:superb-warfare:izD7dnxq") // 0.8.9.2-hotfix (1.21.1 NeoForge)
		if (!project.hasProperty("noClientMods") || project.findProperty("gameTestNamespace") == "sbw_trace") {
			"runtimeOnly"("maven.modrinth:superb-warfare:izD7dnxq")
			"runtimeOnly"("thedarkcolour:kotlinforforge-neoforge:5.10.0")
		}
		"runtimeOnly"("curse.maven:screenshot-to-clipboard-326950:5593116") // screenshot-to-clipboard-neoforge-1.0.10
		"runtimeOnly"("maven.modrinth:l6YH9Als:v5qtqRQi") // spark
		"runtimeOnly"("maven.modrinth:1bokaNcj:JXvcT1hp") // xaeros minimap
		"runtimeOnly"("maven.modrinth:NcUtCpym:fOv9QzLO") // xaeros world map
	}
}

tasks.named("createMinecraftArtifacts") {
	dependsOn(tasks.named("stonecutterGenerate"))
}

// Compat-Code für Mods ohne 26.x-Version (Create, Sable, Distant Horizons, Curios).
// Die Fassaden (CreateCompat, SableCompat, DhCompat, CuriosCompat) bleiben drin und
// verzweigen per //? if <26.1 nicht mehr in diese Klassen.
val mc26CompatExcludes = listOf(
	"com/hbm_m/client/compat/create/**",
	"com/hbm_m/client/compat/dh/DhRenderBridge.java",
	"com/hbm_m/client/compat/dh/DhMultiblockChunkHook.java",
	"com/hbm_m/client/compat/dh/DhTerrainHeightBridge.java",
	"com/hbm_m/compat/create/CreateDoorRegistrar.java",
	"com/hbm_m/compat/create/HbmDoor*.java",
	"com/hbm_m/compat/create/HbmMultiblockMovementChecks.java",
	"com/hbm_m/compat/curios/CuriosAccess.java",
	"com/hbm_m/compat/curios/CuriosForgeEvents.java",
	"com/hbm_m/compat/curios/CuriosNeoForgeEvents.java",
	"com/hbm_m/compat/curios/GasMaskCurio.java",
	"com/hbm_m/mixin/compat/**",
	"com/hbm_m/mixin/client/SuperGlueSelectionOutlineMixin.java",
	// LightTexture gibt es in 26.x nicht mehr (Lightmap: LightmapRenderStateExtractor/Pipeline); Wärmebild-Gamma TODO.
	"com/hbm_m/mixin/client/LightTextureMixin.java",
	// Akimbo-Armhaltung/linke Hand: Ziele (PlayerModel#setupAnim, ItemInHandLayer#render) sind in 26.x
	// Render-State-basiert. TODO(26.x): auf PlayerModel#setupAnim(AvatarRenderState)/ItemInHandLayer#submit umstellen.
	"com/hbm_m/mixin/client/MixinPlayerModel.java",
	"com/hbm_m/mixin/client/MixinItemInHandLayer.java",
	// Ziele gibt es in 26.x nicht mehr (Dimensions-Effekte, ItemInHandRenderer, PlayerRenderer, VertexBuffer, ChunkSerializer).
	"com/hbm_m/mixin/client/DimensionSpecialEffectsImpactMixin.java",
	"com/hbm_m/mixin/client/LevelRendererImpactMixin.java",
	"com/hbm_m/mixin/client/MixinItemInHandRenderer.java",
	"com/hbm_m/mixin/client/MixinPlayerRendererHide.java",
	"com/hbm_m/mixin/client/VertexBufferMixin.java",
	"com/hbm_m/mixin/ChunkMapSaveMixin.java",
	// BlockEntityRenderDispatcher#render(BE, pt, PoseStack, MultiBufferSource) gibt es in 26.x nicht mehr
	// (tryExtractRenderState + submit(state, PoseStack, SubmitNodeCollector, CameraRenderState)).
	// TODO(26.x): Nucleus-Dispatcher-Bypass auf submit/tryExtractRenderState portieren.
	"com/hbm_m/mixin/client/MixinBlockEntityRenderDispatcher.java",
	// ChunkMap#getChunks entfernt; ImpactWorldHandler nutzt in 26.x direkt das public Feld visibleChunkMap.
	"com/hbm_m/mixin/ChunkMapAccessor.java",
	// Himmels-/Wolkenfarben (getSkyDarken/getStarBrightness/getSkyColor/getCloudColor) laufen in 26.x ueber
	// Environment-Attribute statt ClientLevel. TODO(26.x): Impact-Himmelsverdunkelung darauf portieren.
	"com/hbm_m/mixin/client/ClientLevelImpactMixin.java",
	// Ziele sind in 26.x nur noch Legacy-Platzhalter (platform/legacy ItemRenderer/ShaderInstance), nicht die
	// echten Vanilla-Klassen. TODO(26.x): Template-Vorschau bzw. Shader-Zugriff auf die neue Render-API portieren.
	"com/hbm_m/mixin/client/MixinItemRendererTemplatePreview.java",
	"com/hbm_m/mixin/client/ShaderInstanceAccessor.java",
	// Zielt auf BlockState#onRemove (gibt es in 26.x nicht); der Contraption-Schutz ist ohne Create/Sable
	// ohnehin unnötig. TODO(26.x): clearAllBlockEntities-Snapshot (CME-Schutz) separat nachziehen.
	"com/hbm_m/mixin/LevelChunkSilentRemovalMixin.java",
	"com/hbm_m/mixin/ImpactConfiguredFeatureMixin.java",
	// Wärmebild-Vollshader: alte PostChain/RenderTarget-API; Platzhalter platform/legacy/client/HbmThermalHandler.
	"com/hbm_m/powerarmor/overlay/HbmThermalHandler.java",
	// Modellsystem „nur NMesh" (26.x): die alten IGeometryLoader/BakedModel-Klassen entfallen,
	// alle hbm_m-Loader-IDs laufen über platform/legacy/client/model/NMeshModelLoader26.
	// Nur die Loader selbst; der DAE-Parser (client/loader/dae) ist weitgehend reines Java und wird von den
	// Tür-Renderern direkt genutzt.
	"com/hbm_m/client/loader/*.java",
	// Ausnahme: ConnectedDeco-/Reeds-/Tilted-/BoxDuctBakedModel bleiben drin; sie laufen über die
	// BakedModelWrapper/ModelData-Brücken und LegacyModelMap als DynamicBlockStateModel.
	"com/hbm_m/client/model/AbstractMultipartBakedModel.java",
	"com/hbm_m/client/model/BatteryPackBakedModel.java",
	"com/hbm_m/client/model/BoxCableBakedModel.java",
	"com/hbm_m/client/model/ConfiguredMultipartBakedModel.java",
	"com/hbm_m/client/model/DaeBakedModel.java",
	"com/hbm_m/client/model/DoorBakedModel.java",
	"com/hbm_m/client/model/MissileBakedModel.java",
	"com/hbm_m/client/model/SoyuzRocketBakedModel.java",
	"com/hbm_m/client/model/TemplateBakedModel.java",
	"com/hbm_m/client/model/TestBakedModel.java",
	"com/hbm_m/client/model/MeteorSwordGlintModel.java",
	"com/hbm_m/client/render/weapon/WeaponMultipartBakedModel.java",
	"com/hbm_m/item/hazmat/render/HazmatArmorModelLoader.java",
	"com/hbm_m/powerarmor/render/*ArmorModelLoader.java",
	"com/hbm_m/powerarmor/render/*BakedModel.java",
	"com/hbm_m/item/hazmat/render/*BakedModel.java",
	"com/hbm_m/client/compat/itemtransformhelper/**",
	// Jade für 26.x hat eine neue Plugin-API (FluidView/registerFluidStorage/usePickedResult) -> später portieren.
	"com/hbm_m/compat/jade/**",
	// Roh-OpenGL-Pässe auf entfernten APIs (VertexBuffer, EntityRenderDispatcher#render) -> platform/legacy RawGlStubs26.
	"com/hbm_m/client/render/shader/RawThermalVision.java",
	"com/hbm_m/client/render/shader/HeadlampMobLayer.java",
	"com/hbm_m/client/render/shader/NukeCloudMask.java",
	// SuperbWarfare (BRDM-2) gibt es für 26.x nicht -> platform/legacy/SbwStubs26, SbwCompat#isLoaded() ist dort false.
	// BrdmRainRoof, Brdm2Skin und SbwCompat kommen ohne SBW-Klassen aus und bleiben drin.
	"com/hbm_m/client/compat/sbw/Brdm2*.java",
	"com/hbm_m/client/compat/sbw/SbwClientRegistrar.java",
	"com/hbm_m/compat/sbw/Brdm2Entity.java",
	"com/hbm_m/compat/sbw/BrdmFuelRegistry.java",
	"com/hbm_m/compat/sbw/SbwBulletCompat.java",
    "com/hbm_m/compat/sbw/SbwTrace.java",
    "com/hbm_m/mixin/MixinSbwCrew.java",
    "com/hbm_m/mixin/MixinSbwMotion.java",
    "com/hbm_m/mixin/client/MixinSbwWreck.java",
    "com/hbm_m/test/BrdmBallisticsGameTest.java",
	"com/hbm_m/compat/sbw/SbwEntityRegistrar.java",
	"com/hbm_m/mixin/client/MixinSbwVehicleHudOverlay.java",
	// Nur für die BRDM-2: Kabinenklang (SoundEngine#play/tickNonPaused sind in 26.x anders) und Todesbildschirm-Titel.
	"com/hbm_m/client/sound/VehicleCabinSoundEngine.java",
	"com/hbm_m/mixin/client/ChannelAccessor.java",
	"com/hbm_m/mixin/client/ChannelDestroyMixin.java",
	"com/hbm_m/mixin/client/SoundEngineMixin.java",
	"com/hbm_m/mixin/client/DeathScreenMixin.java",
	"com/hbm_m/mixin/client/ScreenTitleAccessor.java",
	// F9-Diagnose: RenderTarget#_blitToScreen und Window#updateDisplay gibt es in 26.x nicht. Die Aufnahme endet dort
	// beim nächsten NucleusFrameCapture#onFrameStart.
	"com/hbm_m/mixin/client/RenderTargetBlitCaptureMixin.java",
	"com/hbm_m/mixin/client/WindowSwapCaptureMixin.java",
)
val isMc26 = stonecutter.eval(stonecutter.current.version, ">=26.1")

sourceSets {
	main {
		java {
			exclude("com/hbm_m/datagen/**")
			if (isMc26) mc26CompatExcludes.forEach { exclude(it) }
			// Ersatz für die in NeoForge 26.x entfernten Handler-APIs (items/fluids.capability/energy).
			else exclude("com/hbm_m/platform/legacy/**")
		}
		// Hand-authored 26.x overrides.
		if (isMc26) resources.srcDir(rootProject.file("src/mc26/resources"))
	}
}

// Ausgeschlossene Mixins auch aus der Mixin-Config entfernen (sonst "mixin class not found").
// Dazu die 26.x-Brücken-Mixins (mixins.hbm_m.mc26.json) als zweite [[mixins]]-Config anmelden.
if (!isMc26) tasks.named<ProcessResources>("processResources") {
	exclude("mixins.hbm_m.mc26.json", "aw/*.interfaces.json")
}
if (isMc26) {
	val converters = listOf("items", "worldgen").map { kind ->
		tasks.register<GenerateMc26Resources>("generateMc26" + kind.replaceFirstChar { it.uppercase() }) {
			dependsOn(":1.20.1-forge:verifySharedData")
			sources.set(rootProject.layout.projectDirectory.dir("src"))
			items.set(kind == "items")
			output.set(layout.buildDirectory.dir("generated/mc26/$kind"))
			inputsJson.from(rootProject.fileTree("src") {
				if (kind == "items") {
					include("generated/resources/assets/hbm_m/lang/en_us.json")
					for (dir in listOf("main", "generated")) {
						include("$dir/resources/assets/hbm_m/models/item/*.json", "$dir/resources/assets/hbm_m/models/block/*.json")
					}
				} else {
					include("generated/resources/data/hbm_m/worldgen/**", "generated/resources/data/hbm_m/forge/biome_modifier/**",
						"main/resources/data/hbm_m/worldgen/biome/**", "main/resources/data/hbm_m/worldgen/processor_list/**")
				}
			})
		}
	}
	tasks.register("generateMc26Resources") { dependsOn(converters) }
}
if (isMc26) tasks.named<ProcessResources>("processResources") {
	// FletchingTable baut mixins.hbm_m.json aus der KSP-Liste aller @Mixin-Klassen neu auf. KSP sieht die
	// sourceSets-Excludes nicht -> ausgeschlossene Mixins landen wieder in der Config ("mixin ... was not found").
	// Darum nach dem Kopieren alle Einträge entfernen, deren Quelle in mc26CompatExcludes steht.
	val excludedMixinPatterns = mc26CompatExcludes
		.filter { it.startsWith("com/hbm_m/") && "mixin/" in it }
		.map { pattern ->
			Regex(pattern.split("**").joinToString(".*") { part ->
				part.split("*").joinToString("[^/]*") { Regex.escape(it) }
			} + if (pattern.endsWith(".java")) "" else ".*")
		}
	doLast {
		val toml = File(destinationDir, "META-INF/neoforge.mods.toml")
		// 26.x: "logoFile" ist deprecated (Warnscreen beim Laden) -> quadratisches Icon als "iconFile".
		// 1.20.1/1.21.1 kennen nur "logoFile", darum die Umbenennung nur im 26er-Output.
		if (toml.exists()) {
			toml.writeText(toml.readText().replace("logoFile=", "iconFile="))
		}
		if (toml.exists() && !toml.readText().contains("mixins.hbm_m.mc26.json")) {
			toml.appendText("\n[[mixins]]\nconfig = \"mixins.hbm_m.mc26.json\"\n")
		}

		for (configName in listOf("mixins.hbm_m.json", "mixins.hbm_m.visual.json")) {
			val mixinConfig = File(destinationDir, configName)
			if (!mixinConfig.exists()) continue
			@Suppress("UNCHECKED_CAST")
			val json = groovy.json.JsonSlurper().parse(mixinConfig) as MutableMap<String, Any?>
			val pkg = json["package"] as? String ?: "com.hbm_m.mixin"
			fun isExcluded(entry: String): Boolean {
				// Voll qualifizierte Einträge (z. B. com.hbm_m.platform.legacy.mixin.*) hängt FletchingTable aus
				// fremden Paketen an; Mixin würde sie relativ zu "package" auflösen -> immer falsch. Die Legacy-Mixins
				// sind bereits in mixins.hbm_m.mc26.json (eigenes package) registriert.
				if (entry.startsWith("com.")) return true
				val fqcn = "$pkg.$entry"
				val path = fqcn.replace('.', '/') + ".java"
				return excludedMixinPatterns.any { it.matches(path) }
			}
			val removed = sortedSetOf<String>()
			for (key in listOf("mixins", "client", "server")) {
				val list = json[key] as? List<*> ?: continue
				val kept = list.filterIsInstance<String>().filterNot { isExcluded(it).also { ex -> if (ex) removed += it } }.distinct()
				json[key] = kept
			}
			if (removed.isNotEmpty()) {
				mixinConfig.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(json)))
				logger.lifecycle("[mc26] Removed ${removed.size} excluded mixins from $configName")
			}
		}
	}
	filesMatching("mixins.hbm_m.json") {
		filter { line ->
			if (line.contains("\"compat.create.") || line.contains("\"compat.sable.")
				|| line.contains("\"client.SuperGlueSelectionOutlineMixin\"")
				|| line.contains("\"client.LightTextureMixin\"")
				|| line.contains("\"client.MixinPlayerModel\"") || line.contains("\"client.MixinItemInHandLayer\"")
				|| line.contains("\"client.DimensionSpecialEffectsImpactMixin\"") || line.contains("\"client.LevelRendererImpactMixin\"")
				|| line.contains("\"client.MixinItemInHandRenderer\"") || line.contains("\"client.MixinPlayerRendererHide\"")
				|| line.contains("\"client.VertexBufferMixin\"") || line.contains("\"ChunkMapSaveMixin\"")
				|| line.contains("\"LevelChunkSilentRemovalMixin\"") || line.contains("\"ImpactConfiguredFeatureMixin\"")) "" else line
		}
	}
}

// GameTest'ы нужны только в dev-ранах (gameTestServer работает из classes-директории,
// не из jar) — в продакшен-jar они не попадают.
tasks.named<Jar>("jar") {
	exclude("com/hbm_m/test/**")
}

tasks.withType<JavaCompile>().configureEach {
	// Keep this low: javac's diagnostics are sent back to the Gradle daemon as one
	// message. With 10k+ errors (26.x port) that message OOMs the daemon and the
	// build hangs forever in compileJava instead of failing.
	options.compilerArgs.addAll(listOf("-Xmaxerrs", "500"))
	options.encoding = "UTF-8"
	// The forked compiler worker defaults to -Xmx512m, which the mixin annotation
	// processor can exhaust on large merges (javac OOM "Java heap space").
	options.forkOptions.memoryMaximumSize = "3g"
}

// Portable Mesa3D launcher for strict OpenGL / legacy GPU / macOS-like testing.
// ModDevGradle's built-in `runClient` locks `javaLauncher` as final, so this task
// delegates to `prepareClientRun` and invokes the isolated Mesa JDK wrapper directly.
// Usage: ./gradlew :1.21.1-neoforge:runClientMesa [-PmesaProfile=gl46|gl41|gl32|llvmpipe|custom] [-PmesaJava=...]
tasks.register<Exec>("runClientMesa") {
	group = "hbm-dev"
	description = "Runs the NeoForge client via portable Mesa3D (profiles: gl46, gl41, gl32, llvmpipe, custom)"
	dependsOn("prepareClientRun", "classes")

	doFirst {
		fun invEnv(key: String): String? =
			providers.environmentVariable(key).orNull?.takeIf { it.isNotEmpty() }

		val mesaJavaPath = project.findProperty("mesaJava")?.toString()
			?: invEnv("MESA_JAVA_EXE")
			?: "C:\\Tools\\jdk21-mesa\\bin\\java.exe"
		val mesaJava = file(mesaJavaPath)
		if (!mesaJava.isFile) {
			throw GradleException(
				"Mesa JDK launcher not found at '${mesaJava.absolutePath}'. " +
					"Pass -PmesaJava=<path-to-java.exe> or set MESA_JAVA_EXE."
			)
		}

		val moddevDir = layout.buildDirectory.dir("moddev").get().asFile
		val vmArgsFile = File(moddevDir, "clientRunVmArgs.txt")
		val progArgsFile = File(moddevDir, "clientRunProgramArgs.txt")
		val legacyCpFile = File(moddevDir, "clientLegacyClasspath.txt")
		if (!vmArgsFile.isFile || !progArgsFile.isFile) {
			throw GradleException("ModDev run argfiles missing under '${moddevDir.absolutePath}'.")
		}

		val rawStonecutterRes = layout.buildDirectory.dir("stonecutter/main/resources").get().asFile.canonicalFile
		val cpEntries = LinkedHashSet<String>()
		for (f in sourceSets.main.get().runtimeClasspath.files) {
			if (!f.exists()) continue
			if (f.canonicalFile == rawStonecutterRes) continue
			cpEntries += f.absolutePath.replace('\\', '/')
		}
		if (legacyCpFile.isFile) {
			legacyCpFile.readLines()
				.map { it.trim() }
				.filter { it.isNotEmpty() && !it.startsWith("#") }
				.forEach { cpEntries += it.replace('\\', '/') }
		}
		val mesaCpFile = File(moddevDir, "mesaClientClasspath.txt")
		mesaCpFile.writeText("-cp\n\"${cpEntries.joinToString(File.pathSeparator)}\"\n")

		val modDirs = listOf(
			layout.buildDirectory.dir("resources/main").get().asFile,
			layout.buildDirectory.dir("generated/neoResources").get().asFile,
			layout.buildDirectory.dir("generated/nmesh").get().asFile,
			layout.buildDirectory.dir("classes/java/main").get().asFile,
		).filter { it.exists() }
		environment("MOD_CLASSES", modDirs.joinToString(File.pathSeparator) { "hbm_m%%${it.absolutePath}" })

		// Forward any Mesa overrides passed via IDEA Run Configuration / caller env
		// (a warm Gradle daemon does not automatically mirror client env into Exec).
		for (key in listOf(
			"GALLIUM_DRIVER",
			"MESA_GL_VERSION_OVERRIDE",
			"MESA_GLSL_VERSION_OVERRIDE",
			"MESA_EXTENSION_OVERRIDE",
			"MESA_LOADER_DRIVER_OVERRIDE",
			"LIBGL_ALWAYS_SOFTWARE",
		)) {
			invEnv(key)?.let { environment(key, it) }
		}

		fun setEnvDefault(key: String, value: String) {
			if (invEnv(key) == null) {
				environment(key, value)
			}
		}

		val legacyDisabledExt = "-GL_ARB_texture_barrier -GL_ARB_copy_image -GL_ARB_compute_shader " +
			"-GL_ARB_shader_storage_buffer_object -GL_ARB_multi_draw_indirect"
		when (val profile = (project.findProperty("mesaProfile")?.toString() ?: "gl46").lowercase()) {
			"gl46" -> setEnvDefault("GALLIUM_DRIVER", "zink")
			"gl41" -> {
				setEnvDefault("GALLIUM_DRIVER", "zink")
				setEnvDefault("MESA_GL_VERSION_OVERRIDE", "4.1")
				setEnvDefault("MESA_GLSL_VERSION_OVERRIDE", "410")
				setEnvDefault("MESA_EXTENSION_OVERRIDE", legacyDisabledExt)
			}
			"gl32" -> {
				setEnvDefault("GALLIUM_DRIVER", "zink")
				setEnvDefault("MESA_GL_VERSION_OVERRIDE", "3.2")
				setEnvDefault("MESA_GLSL_VERSION_OVERRIDE", "150")
				setEnvDefault("MESA_EXTENSION_OVERRIDE", legacyDisabledExt)
			}
			"llvmpipe" -> setEnvDefault("GALLIUM_DRIVER", "llvmpipe")
			"custom" -> Unit
			else -> throw GradleException("Unknown -PmesaProfile='$profile' (expected gl46, gl41, gl32, llvmpipe, custom)")
		}

		val runDir = file("run/").apply { mkdirs() }
		workingDir = runDir
		val cmd = mutableListOf(
			mesaJava.absolutePath,
			"@${mesaCpFile.absolutePath}",
			"@${vmArgsFile.absolutePath}",
			"@${progArgsFile.absolutePath}",
		)
		project.findProperty("mesaWidth")?.toString()?.let { cmd += listOf("--width", it) }
		project.findProperty("mesaHeight")?.toString()?.let { cmd += listOf("--height", it) }
		commandLine(cmd)
		logger.lifecycle("[runClientMesa] java=${mesaJava.absolutePath} driver=${environment["GALLIUM_DRIVER"]} gl=${environment["MESA_GL_VERSION_OVERRIDE"] ?: "native"}")
	}
}

stonecutter {
}
