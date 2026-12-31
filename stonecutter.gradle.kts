plugins {
	alias(libs.plugins.stonecutter)
	alias(libs.plugins.dotenv)
	alias(libs.plugins.neoforged.moddev).apply(false)
	alias(libs.plugins.jsonlang.postprocess).apply(false)
	alias(libs.plugins.mod.publish.plugin).apply(false)
	alias(libs.plugins.kotlin.jvm).apply(false)
	alias(libs.plugins.devtools.ksp).apply(false)
	alias(libs.plugins.fletching.table).apply(false)
	alias(libs.plugins.legacyforge.moddev).apply(false)
}

stonecutter active file(".sc_active_version")

for (version in stonecutter.versions.map { it.version }.distinct()) tasks.register("publish$version") {
	group = "publishing"
	dependsOn(stonecutter.tasks.named("publishMods") { metadata.version == version })
}

stonecutter tasks {
	val ordering = versionComparator

	listOf("publishModrinth", "publishCurseforge").forEach { taskName ->
		gradle.allprojects {
			if (project.tasks.findByName(taskName) != null) {
				order(taskName, ordering)
			}
		}
	}
}

stonecutter parameters {
	constants.match(node.metadata.project.substringAfterLast('-'), "neoforge", "forge")
	filters.include("**/*.fsh", "**/*.vsh")
	swaps["mod_version"] = "\"" + property("mod.version") + "\";"
	swaps["mod_id"] = "\"" + property("mod.id") + "\";"
	swaps["mod_name"] = "\"" + property("mod.name") + "\";"
	swaps["mod_group"] = "\"" + property("mod.group") + "\";"
	swaps["minecraft"] = "\"" + node.metadata.version + "\";"
	constants["release"] = property("mod.id") != "modtemplate"

	val isNeoForge121 = current.project.endsWith("neoforge") && eval(current.version, ">=1.21.1")
	val is26 = current.project.endsWith("neoforge") && eval(current.version, ">=26.1")

	replacements.string(isNeoForge121, "!loader_packages") {
		replace("net.minecraftforge.api.distmarker.Dist", "net.neoforged.api.distmarker.Dist")
		replace("net.minecraftforge.api.distmarker.OnlyIn", "net.neoforged.api.distmarker.OnlyIn")
		replace("net.minecraftforge.client.extensions.common.IClientMobEffectExtensions", "net.neoforged.neoforge.client.extensions.common.IClientMobEffectExtensions")
		replace("net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions", "net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions")
		replace("net.minecraftforge.fml.loading.FMLEnvironment", "net.neoforged.fml.loading.FMLEnvironment")
		replace("net.minecraftforge.client.model.geometry.IGeometryBakingContext", "net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext")
		replace("net.minecraftforge.client.model.obj.ObjLoader", "net.neoforged.neoforge.client.model.obj.ObjLoader")
		replace("net.minecraftforge.client.model.obj.ObjModel", "net.neoforged.neoforge.client.model.obj.ObjModel")
		// model data / wrappers
		replace("net.minecraftforge.client.model.data.ModelData", "net.neoforged.neoforge.client.model.data.ModelData")
		replace("net.minecraftforge.client.model.data.ModelProperty", "net.neoforged.neoforge.client.model.data.ModelProperty")
		replace("net.minecraftforge.client.model.BakedModelWrapper", "net.neoforged.neoforge.client.model.BakedModelWrapper")
		replace("net.minecraftforge.client.ChunkRenderTypeSet", "net.neoforged.neoforge.client.ChunkRenderTypeSet")
		replace("net.minecraftforge.client.RenderTypeHelper", "net.neoforged.neoforge.client.RenderTypeHelper")
		replace("net.minecraftforge.client.model.geometry.IUnbakedGeometry", "net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry")
		replace("net.minecraftforge.client.model.geometry.IGeometryLoader", "net.neoforged.neoforge.client.model.geometry.IGeometryLoader")
		// fluids
		replace("net.minecraftforge.fluids.FluidStack", "net.neoforged.neoforge.fluids.FluidStack")
		if (!is26) replace("net.minecraftforge.fluids.capability.IFluidHandler", "net.neoforged.neoforge.fluids.capability.IFluidHandler")
		if (!is26) replace("net.minecraftforge.fluids.capability.FluidAction", "net.neoforged.neoforge.fluids.capability.FluidAction")
		if (!is26) replace("net.minecraftforge.fluids.capability.templates.FluidTank", "net.neoforged.neoforge.fluids.capability.templates.FluidTank")
		// items / energy
		if (!is26) replace("net.minecraftforge.items.IItemHandler", "net.neoforged.neoforge.items.IItemHandler")
		if (!is26) replace("net.minecraftforge.items.SlotItemHandler", "net.neoforged.neoforge.items.SlotItemHandler")
		if (!is26) replace("net.minecraftforge.energy.IEnergyStorage", "net.neoforged.neoforge.energy.IEnergyStorage")
		// gametest
		replace("net.minecraftforge.gametest.GameTestHolder", "net.neoforged.neoforge.gametest.GameTestHolder")
		replace("net.minecraftforge.gametest.PrefixGameTestTemplate", "net.neoforged.neoforge.gametest.PrefixGameTestTemplate")
		replace("net.minecraftforge.gametest.GameTest", "net.neoforged.neoforge.gametest.GameTest")
		// client events (same simple class names on both loaders)
		replace("net.minecraftforge.client.event.InputEvent", "net.neoforged.neoforge.client.event.InputEvent")
		replace("net.minecraftforge.client.event.RenderHandEvent", "net.neoforged.neoforge.client.event.RenderHandEvent")
		replace("net.minecraftforge.client.event.RenderLevelStageEvent", "net.neoforged.neoforge.client.event.RenderLevelStageEvent")
		replace("net.minecraftforge.event.BuildCreativeModeTabContentsEvent;", "net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;")
		// event bus (NeoForge moved the package, class names unchanged)
		replace("net.minecraftforge.eventbus.api.EventPriority", "net.neoforged.bus.api.EventPriority")
		replace("net.minecraftforge.eventbus.api.SubscribeEvent", "net.neoforged.bus.api.SubscribeEvent")
	}

	// ===== Minecraft 26.x (NeoForge 26.3) =====
	// Reine Umbenennungen ohne API-Änderung; alles Weitere läuft über //? if >=26.1 Blöcke.
	// ResourceLocation -> Identifier (gleiche Methoden: fromNamespaceAndPath, parse, withDefaultNamespace, ...)
	// Nur verlustfreie Regeln: Rückrichtung muss den alten Code exakt wiederherstellen ODER
	// das Vorwärts-Ergebnis muss auch auf 1.20.1/1.21.1 kompilieren (dann Rückrichtung "(?!)" = nie).
	replacements.string(is26, "!mc26_packages") {
		replace("net.minecraft.client.gui.GuiGraphics;", "net.minecraft.client.gui.GuiGraphicsExtractor;")
		replace("net.minecraft.client.renderer.block.model.BakedQuad;", "net.minecraft.client.resources.model.geometry.BakedQuad;")
		replace("net.minecraft.client.renderer.RenderType;", "net.minecraft.client.renderer.rendertype.RenderType;")
		replace("com.mojang.blaze3d.platform.GlStateManager;", "com.mojang.renderpearl.backend.opengl.GlStateManager;")
		replace("net.minecraft.world.level.block.state.properties.DirectionProperty;", "net.minecraft.world.level.block.state.properties.EnumProperty ;")
		replace("RenderShape.ENTITYBLOCK_ANIMATED", "RenderShape .INVISIBLE")
		replace(".noCollission()", ".noCollision()")
	}
	// NeoForge 26 hat IItemHandler/IFluidHandler/IEnergyStorage entfernt (Transfer API).
	// Der Mod nutzt intern weiter die alten Schnittstellen aus com.hbm_m.platform.legacy;
	// die Brücke zu ResourceHandler/EnergyHandler sitzt an den Capability-Registrierungen.
	replacements.string(is26, "!mc26_legacy_handlers") {
		replace("net.neoforged.neoforge.items.", "com.hbm_m.platform.legacy.items.")
		replace("net.neoforged.neoforge.fluids.capability.", "com.hbm_m.platform.legacy.fluids.capability.")
		replace("net.neoforged.neoforge.fluids.IFluidTank", "com.hbm_m.platform.legacy.fluids.IFluidTank")
		replace("net.neoforged.neoforge.fluids.FluidActionResult", "com.hbm_m.platform.legacy.fluids.FluidActionResult")
		replace("net.neoforged.neoforge.energy.", "com.hbm_m.platform.legacy.energy.")
	}
	// Mob-Renderer im alten LivingEntityRenderer-Stil -> platform/legacy/client/entity (LegacyMobRenderer & Co.).
	// Nur Klassen-Deklarationen und die Mob-spezifischen Typen; Spieler-/Rüstungs-Layer und Mixins bleiben unberührt.
	replacements.regex(is26, "!mc26_mob_renderer") {
		replace("""\bextends MobRenderer<""", """extends com.hbm_m.platform.legacy.client.entity.LegacyMobRenderer<""", """\bextends com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyMobRenderer<""", """extends MobRenderer<""")
		replace("""\bextends HumanoidMobRenderer<""", """extends com.hbm_m.platform.legacy.client.entity.LegacyHumanoidMobRenderer<""", """\bextends com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyHumanoidMobRenderer<""", """extends HumanoidMobRenderer<""")
		replace("""(\bclass \w+(?:<[^{]*?>)? )extends EntityModel<""", """$1extends com.hbm_m.platform.legacy.client.entity.LegacyEntityModel<""", """(\bclass \w+(?:<[^{]*?>)? )extends com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyEntityModel<""", """$1extends EntityModel<""")
		replace("""\bimport net\.minecraft\.client\.model\.AbstractZombieModel;""", """import com.hbm_m.platform.legacy.client.entity.LegacyZombieModel;""", """\bimport com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyZombieModel;""", """import net.minecraft.client.model.AbstractZombieModel;""")
		replace("""\bextends AbstractZombieModel<""","""extends com.hbm_m.platform.legacy.client.entity.LegacyZombieModel<""", """\bextends com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyZombieModel<""", """extends AbstractZombieModel<""")
		replace("""\bHumanoidModel<(EntityFBI|EntityDummy|EntityGhost)>""", """com.hbm_m.platform.legacy.client.entity.LegacyHumanoidModel<$1>""", """\bcom\.hbm_m\.platform\.legacy\.client\.entity\.LegacyHumanoidModel<(EntityFBI|EntityDummy|EntityGhost)>""", """HumanoidModel<$1>""")
		replace("""\bHumanoidModel<T> biped\(""", """com.hbm_m.platform.legacy.client.entity.LegacyHumanoidModel<T> biped(""", """\bcom\.hbm_m\.platform\.legacy\.client\.entity\.LegacyHumanoidModel<T> biped\(""", """HumanoidModel<T> biped(""")
		replace("""\bnew HumanoidModel<>\(LayerDefinition\b""", """new com.hbm_m.platform.legacy.client.entity.LegacyHumanoidModel<>(LayerDefinition""", """\bnew com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyHumanoidModel<>\(LayerDefinition\b""", """new HumanoidModel<>(LayerDefinition""")
		// Vanilla-Modelle hinter LegacyStateModel (Marker: Leerzeichen nach dem Komma nur bei Silverfish).
		replace("""\bSilverfishModel<(\w+)>""", """com.hbm_m.platform.legacy.client.entity.LegacyStateModel<$1, net.minecraft.client.renderer.entity.state.LivingEntityRenderState>""", """\bcom\.hbm_m\.platform\.legacy\.client\.entity\.LegacyStateModel<(\w+), net\.minecraft\.client\.renderer\.entity\.state\.LivingEntityRenderState>""", """SilverfishModel<$1>""")
		replace("""\bBlazeModel<(\w+)>""", """com.hbm_m.platform.legacy.client.entity.LegacyStateModel<$1,net.minecraft.client.renderer.entity.state.LivingEntityRenderState>""", """\bcom\.hbm_m\.platform\.legacy\.client\.entity\.LegacyStateModel<(\w+),net\.minecraft\.client\.renderer\.entity\.state\.LivingEntityRenderState>""", """BlazeModel<$1>""")
		replace("""\bnew (SilverfishModel|BlazeModel)<>\((\w+\.bakeLayer\([\w.]+\))\)""", """com.hbm_m.platform.legacy.client.entity.LegacyStateModel.of(new $1($2))""", """\bcom\.hbm_m\.platform\.legacy\.client\.entity\.LegacyStateModel\.of\(new (SilverfishModel|BlazeModel)\((\w+\.bakeLayer\([\w.]+\))\)\)""", """new $1<>($2)""")
		// Layer der Mob-Renderer (Glyphid-Befall, RAD-Beast-Maske, Blockspinne).
		replace("""\bextends RenderLayer<(?=T, ModelGlyphid<T>>|EntityRADBeast, )""", """extends com.hbm_m.platform.legacy.client.entity.LegacyRenderLayer<""", """\bextends com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyRenderLayer<""", """extends RenderLayer<""")
		replace("""\bRenderLayerParent<(?=T, ModelGlyphid<T>>|EntityRADBeast, )""", """com.hbm_m.platform.legacy.client.entity.LegacyRenderLayerParent<""", """\bcom\.hbm_m\.platform\.legacy\.client\.entity\.LegacyRenderLayerParent<""", """RenderLayerParent<""")
		replace("""\bnew RenderLayer<>\(this\)""", """new com.hbm_m.platform.legacy.client.entity.LegacyRenderLayer<>(this)""", """\bnew com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyRenderLayer<>\(this\)""", """new RenderLayer<>(this)""")
	}
	// Block-Farben: BlockColor(state, level, pos, tintIndex) -> LegacyBlockColors (pro Tint-Index eine BlockTintSource).
	replacements.regex(is26, "!mc26_block_colors") {
		replace("""\bnet\.minecraft\.client\.color\.block\.BlockColor\b(?!s)""", """com.hbm_m.platform.legacy.client.LegacyBlockColors.BlockColor""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyBlockColors\.BlockColor\b""", """net.minecraft.client.color.block.BlockColor""")
		replace("""(?<![\w.])ColorHandlerRegistry\.registerBlockColors\(""", """com.hbm_m.platform.legacy.client.LegacyBlockColors.registerBlockColors(""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyBlockColors\.registerBlockColors\(""", """ColorHandlerRegistry.registerBlockColors(""")
	}
	// Layer an Vanilla-Renderern (Power-Armor, OBJ-Rüstung, Zubehör, Gasmaske, Hazmat, Model-Man) -> LegacyLivingLayer;
	// Entity kommt über einen Render-State-Modifier. Raw-Typen, weil Spieler/Rüstungsständer verschiedene States haben.
	replacements.regex(is26, "!mc26_living_layer") {
		replace("""\bM extends HumanoidModel<T>>""", """M extends net.minecraft.client.model.HumanoidModel<?>>""", """\bM extends net\.minecraft\.client\.model\.HumanoidModel<\?>>""", """M extends HumanoidModel<T>>""")
		replace("""(?<!& ArmedModel> )\bextends RenderLayer<T, M>""", """extends com.hbm_m.platform.legacy.client.entity.LegacyLivingLayer<T, M>""", """\bextends com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyLivingLayer<T, M>""", """extends RenderLayer<T, M>""")
		replace("""\bextends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>""", """extends com.hbm_m.platform.legacy.client.entity.LegacyLivingLayer<AbstractClientPlayer, net.minecraft.client.model.player.PlayerModel>""", """\bextends com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyLivingLayer<AbstractClientPlayer, net\.minecraft\.client\.model\.player\.PlayerModel>""", """extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>""")
		replace("""\bRenderLayerParent<(?:T, M|AbstractClientPlayer, PlayerModel<AbstractClientPlayer>)>""", """net.minecraft.client.renderer.entity. RenderLayerParent""", """\bnet\.minecraft\.client\.renderer\.entity\. RenderLayerParent\b""", """RenderLayerParent<T, M>""")
		replace("""\bPlayerModel<AbstractClientPlayer>""", """PlayerModel """, """\bPlayerModel (?! )""", """PlayerModel<AbstractClientPlayer>""")
		replace("""\bPlayerModel<\?>""", """PlayerModel  """, """\bPlayerModel  """, """PlayerModel<?>""")
		// Umhang: Bewegungswerte liegen in 26.x auf player.avatarState(), renderCloak gibt es nicht mehr.
		replace("""\bplayer\.xCloakO \+ \(player\.xCloak - player\.xCloakO\) \* (\w+)""", """player.avatarState().getInterpolatedCloakX($1)""", """\bplayer\.avatarState\(\)\.getInterpolatedCloakX\((\w+)\)""", """player.xCloakO + (player.xCloak - player.xCloakO) * $1""")
		replace("""\bplayer\.yCloakO \+ \(player\.yCloak - player\.yCloakO\) \* (\w+)""", """player.avatarState().getInterpolatedCloakY($1)""", """\bplayer\.avatarState\(\)\.getInterpolatedCloakY\((\w+)\)""", """player.yCloakO + (player.yCloak - player.yCloakO) * $1""")
		replace("""\bplayer\.zCloakO \+ \(player\.zCloak - player\.zCloakO\) \* (\w+)""", """player.avatarState().getInterpolatedCloakZ($1)""", """\bplayer\.avatarState\(\)\.getInterpolatedCloakZ\((\w+)\)""", """player.zCloakO + (player.zCloak - player.zCloakO) * $1""")
		replace("""\bplayer\.oBob \+ \(player\.bob - player\.oBob\) \* (\w+)""", """player.avatarState().getInterpolatedBob($1)""", """\bplayer\.avatarState\(\)\.getInterpolatedBob\((\w+)\)""", """player.oBob + (player.bob - player.oBob) * $1""")
		replace("""\bplayer\.walkDistO \+ \(player\.walkDist - player\.walkDistO\) \* (\w+)""", """player.avatarState().getInterpolatedWalkDistance($1)""", """\bplayer\.avatarState\(\)\.getInterpolatedWalkDistance\((\w+)\)""", """player.walkDistO + (player.walkDist - player.walkDistO) * $1""")
		replace("""\bplayerModel\.renderCloak\(""", """com.hbm_m.platform.legacy.client.entity.LegacyCape.render(playerModel, """, """\bcom\.hbm_m\.platform\.legacy\.client\.entity\.LegacyCape\.render\(playerModel, """, """playerModel.renderCloak(""")
		// Model-Man: RenderPlayerEvent ist in 26.x state-basiert (Entity über LegacyLivingLayer.ENTITY).
		replace("""\bevent\.getEntity\(\) instanceof AbstractClientPlayer\b""", """event.getRenderState().getRenderData(com.hbm_m.platform.legacy.client.entity.LegacyLivingLayer.ENTITY) instanceof AbstractClientPlayer""", """\bevent\.getRenderState\(\)\.getRenderData\(com\.hbm_m\.platform\.legacy\.client\.entity\.LegacyLivingLayer\.ENTITY\) instanceof AbstractClientPlayer\b""", """event.getEntity() instanceof AbstractClientPlayer""")
		replace("""\bparts\(event\.getRenderer\(\)\.getModel\(\)\)""", """parts((net.minecraft.client.model.player.PlayerModel) event.getRenderer().getModel())""", """\bparts\(\(net\.minecraft\.client\.model\.player\.PlayerModel\) event\.getRenderer\(\)\.getModel\(\)\)""", """parts(event.getRenderer().getModel())""")
		replace("""\b((?:net\.minecraft\.client\.)?Minecraft\.getInstance\(\)|mc|minecraft)\.getModelManager\(\)(\s*)\.getMissingModel\(\)""", """com.hbm_m.platform.legacy.client.model.LegacyModelMap.missingModel($1)""", """\bcom\.hbm_m\.platform\.legacy\.client\.model\.LegacyModelMap\.missingModel\(([^()]*(?:\(\))?)\)""", """$1.getModelManager().getMissingModel()""")
		// Anbindung (EntityRenderersEvent.AddLayers): Skins heißen in 26.x PlayerModelType, Renderer AvatarRenderer.
		replace("""\bnet\.minecraft\.client\.resources\.PlayerSkin\.Model\b""", """net.minecraft.world.entity.player.PlayerModelType""", """\bnet\.minecraft\.world\.entity\.player\.PlayerModelType\b""", """net.minecraft.client.resources.PlayerSkin.Model""")
		replace("""\bevent\.getSkin\((skin\w*)\)""", """event.getPlayerRenderer($1)""", """\bevent\.getPlayerRenderer\((skin\w*)\)""", """event.getSkin($1)""")
		replace("""\bLivingEntityRenderer<\?, \?>""", """LivingEntityRenderer<?, ?, ?>""", """\bLivingEntityRenderer<\?, \?, \?>""", """LivingEntityRenderer<?, ?>""")
		replace("""\bimport net\.minecraft\.client\.renderer\.entity\.player\.PlayerRenderer;""", """import net.minecraft.client.renderer.entity.player.AvatarRenderer;""", """\bimport net\.minecraft\.client\.renderer\.entity\.player\.AvatarRenderer;""", """import net.minecraft.client.renderer.entity.player.PlayerRenderer;""")
	}
	// Block-Modell-Wrapper (verbundene Texturen, Schilf, Kippung, Kastenrohre): NeoForge-Modelldaten-Typen auf die
	// Brücken in platform/legacy/client/model; Forge- und NeoForge-Schreibweise (Reihenfolge der Regeln ist offen).
	replacements.regex(is26, "!mc26_model_data") {
		replace("""\bnet\.(?:minecraftforge|neoforged\.neoforge)\.client\.model\.data\.(ModelData|ModelProperty)\b""", """com.hbm_m.platform.legacy.client.model .$1""", """\bcom\.hbm_m\.platform\.legacy\.client\.model \.(ModelData|ModelProperty)\b""", """net.neoforged.neoforge.client.model.data.$1""")
		replace("""\bnet\.(?:minecraftforge|neoforged\.neoforge)\.client\.model\.BakedModelWrapper\b""", """com.hbm_m.platform.legacy.client.model .BakedModelWrapper""", """\bcom\.hbm_m\.platform\.legacy\.client\.model \.BakedModelWrapper\b""", """net.neoforged.neoforge.client.model.BakedModelWrapper""")
		replace("""\bnet\.(?:minecraftforge|neoforged\.neoforge)\.client\.ChunkRenderTypeSet\b""", """com.hbm_m.platform.legacy.client.model .ChunkRenderTypeSet""", """\bcom\.hbm_m\.platform\.legacy\.client\.model \.ChunkRenderTypeSet\b""", """net.neoforged.neoforge.client.ChunkRenderTypeSet""")
		replace("""\bnet\.minecraft\.client\.renderer\.block\.model\.ItemOverrides\b""", """com.hbm_m.platform.legacy.client.model .ItemOverrides""", """\bcom\.hbm_m\.platform\.legacy\.client\.model \.ItemOverrides\b""", """net.minecraft.client.renderer.block.model.ItemOverrides""")
	}
	// Atlanten hängen in 26.x am AtlasManager; FaceInfo.Constants -> Extent-Enum, VertexInfo ist ein Record.
	replacements.regex(is26, "!mc26_atlas_faceinfo") {
		// getAtlasOrThrow will die Atlas-Id (minecraft:blocks), nicht den Texturpfad textures/atlas/blocks.png.
		replace("""(?<=\.getAtlas\(|\.getAtlasOrThrow\()(?:net\.minecraft\.client\.renderer\.texture\.)?TextureAtlas\.LOCATION_BLOCKS(?=\))""", """net.minecraft.data.AtlasIds.BLOCKS""", """(?!)""", """$0""")
		replace("""\bgetModelManager\(\)(\s*)\.getAtlas\(""", """getAtlasManager()$1.getAtlasOrThrow(""", """\bgetAtlasManager\(\)(\s*)\.getAtlasOrThrow\(""", """getModelManager()$1.getAtlas(""")
		replace("""\bFaceInfo\.Constants\.(MIN|MAX)_([XYZ])\b""", """FaceInfo.Extent.$1_$2.ordinal()""", """\bFaceInfo\.Extent\.(MIN|MAX)_([XYZ])\.ordinal\(\)""", """FaceInfo.Constants.$1_$2""")
		replace("""\bvi\.([xyz])Face\b(?!\()""", """vi.$1Face().ordinal()""", """\bvi\.([xyz])Face\(\)\.ordinal\(\)""", """vi.$1Face""")
	}
	// ModifyBakingResult#getModels() / BlockModelShaper.stateToModelLocation -> LegacyModelMap (BlockState -> BlockStateModel).
	replacements.regex(is26, "!mc26_model_map") {
		replace("""\bevent\.getModels\(\)""", """com.hbm_m.platform.legacy.client.model.LegacyModelMap.of(event)""", """\bcom\.hbm_m\.platform\.legacy\.client\.model\.LegacyModelMap\.of\(event\)""", """event.getModels()""")
		replace("""\bnet\.minecraft\.client\.renderer\.block\.BlockModelShaper\.stateToModelLocation\(""", """com.hbm_m.platform.legacy.client.model.LegacyModelMap.stateToModelLocation(""", """\bcom\.hbm_m\.platform\.legacy\.client\.model\.LegacyModelMap\.stateToModelLocation\(""", """net.minecraft.client.renderer.block.BlockModelShaper.stateToModelLocation(""")
		replace("""\bModelEvent\.RegisterAdditional\b""", """ModelEvent.RegisterStandalone""", """\bModelEvent\.RegisterStandalone\b""", """ModelEvent.RegisterAdditional""")
		replace("""\bimport net\.neoforged\.neoforge\.client\.event\.RegisterClientReloadListenersEvent;""", """import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;""", """\bimport net\.neoforged\.neoforge\.client\.event\.AddClientReloadListenersEvent;""", """import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;""")
	}
	// Modellsystem „nur NMesh": BakedModel-Typen auf die Shims in platform/legacy/client/model,
	// Modell-Lookups auf NMeshPartRegistry (siehe docs/porting/26.3-neoforge-port.md).
	replacements.string(is26, "!mc26_bakedmodel") {
		replace("net.minecraft.client.resources.model.BakedModel", "com.hbm_m.platform.legacy.client.model .BakedModel")
		replace("com.hbm_m.client.model.ConfiguredMultipartBakedModel", "com.hbm_m.platform.legacy.client.model .ConfiguredMultipartBakedModel")
		replace("com.hbm_m.client.model.AbstractMultipartBakedModel", "com.hbm_m.platform.legacy.client.model .AbstractMultipartBakedModel")
		replace("com.hbm_m.client.model.MissileBakedModel", "com.hbm_m.platform.legacy.client.model .MissileBakedModel")
		replace("com.hbm_m.client.model.SoyuzRocketBakedModel", "com.hbm_m.platform.legacy.client.model .SoyuzRocketBakedModel")
		replace("com.hbm_m.client.model.DoorBakedModel", "com.hbm_m.platform.legacy.client.model .DoorBakedModel")
		replace("com.hbm_m.client.render.weapon.WeaponMultipartBakedModel", "com.hbm_m.platform.legacy.client.model .WeaponMultipartBakedModel")
		replace("net.minecraft.client.renderer.block.model.ItemTransforms;", "net.minecraft.client.resources.model.cuboid.ItemTransforms;")
		replace("net.minecraft.client.renderer.block.model.ItemTransform;", "net.minecraft.client.resources.model.cuboid.ItemTransform;")
		replace("Transformation.identity()", "Transformation.IDENTITY")
		replace("new BakedQuad(", "com.hbm_m.platform.legacy.client.model.LegacyQuads.of(")
		// VertexFormat/-Element liegen in 26.x in renderpearl.
		replace("com.mojang.blaze3d.vertex.VertexFormat;", "com.mojang.renderpearl.api.vertex.VertexFormat;")
		replace("com.mojang.blaze3d.vertex.VertexFormatElement;", "com.mojang.renderpearl.api.vertex.VertexFormatElement;")
		replace("com.mojang.blaze3d.vertex.VertexFormat.", "com.mojang.renderpearl.api.vertex.VertexFormat.")
		replace("Direction.getNearest(", "Direction.getApproximateNearest(")
		replace("import net.minecraft.client.resources.model.Material;", "import com.hbm_m.platform.legacy.client.model .Material;")
		replace("net.minecraft.client.resources.model.ModelResourceLocation", "com.hbm_m.platform.legacy.client.model .ModelResourceLocation")
		replace("com.hbm_m.client.compat.itemtransformhelper.ItemTransformHelperCompat", "com.hbm_m.platform.legacy.client.model .ItemTransformHelperCompat")
	}
	replacements.regex(is26, "!mc26_getblockmodel") {
		replace("""(?:Minecraft\.getInstance\(\)|this\.minecraft|minecraft|mc)\.getBlockRenderer\(\)\.getBlockModel\(""", """com.hbm_m.platform.legacy.client.model.NMeshPartRegistry.blockModel(""", """com\.hbm_m\.platform\.legacy\.client\.model\.NMeshPartRegistry\.blockModel\(""", """Minecraft.getInstance().getBlockRenderer().getBlockModel(""")
	}
	// Regex statt String: das optionale Paket-Präfix wird mitverbraucht (sonst entsteht
	// net.neoforged.neoforge.capabilities.com.hbm_m... bei voll qualifizierten Zugriffen).
	replacements.regex(is26, "!mc26_legacy_caps") {
		replace("""(?:\bnet\.neoforged\.neoforge\.capabilities\.)?\bCapabilities\.ItemHandler\.(BLOCK|ITEM|ENTITY)\b""", """com.hbm_m.platform.legacy.LegacyCaps.ITEM_HANDLER_$1""", """\bcom\.hbm_m\.platform\.legacy\.LegacyCaps\.ITEM_HANDLER_(BLOCK|ITEM|ENTITY)\b""", """Capabilities.ItemHandler.$1""")
		replace("""(?:\bnet\.neoforged\.neoforge\.capabilities\.)?\bCapabilities\.FluidHandler\.(BLOCK|ITEM)\b""", """com.hbm_m.platform.legacy.LegacyCaps.FLUID_HANDLER_$1""", """\bcom\.hbm_m\.platform\.legacy\.LegacyCaps\.FLUID_HANDLER_(BLOCK|ITEM)\b""", """Capabilities.FluidHandler.$1""")
		replace("""(?:\bnet\.neoforged\.neoforge\.capabilities\.)?\bCapabilities\.EnergyStorage\.(BLOCK|ITEM)\b""", """com.hbm_m.platform.legacy.LegacyCaps.ENERGY_$1""", """\bcom\.hbm_m\.platform\.legacy\.LegacyCaps\.ENERGY_(BLOCK|ITEM)\b""", """Capabilities.EnergyStorage.$1""")
	}
	// InteractionResultHolder / ItemInteractionResult (entfernt in 1.21.2) -> InteractionResult.
	replacements.regex(is26, "!mc26_irh_type") {
		replace("""(?<![\w.])InteractionResultHolder<ItemStack>""", """net.minecraft.world .InteractionResult""", """\bnet\.minecraft\.world \.InteractionResult\b""", """InteractionResultHolder<ItemStack>""")
	}
	replacements.regex(is26, "!mc26_irh_type_fq") {
		replace("""\bnet\.minecraft\.world\.InteractionResultHolder<(?:net\.minecraft\.world\.item\.)?ItemStack>""", """net.minecraft.world.  InteractionResult""", """\bnet\.minecraft\.world\.  InteractionResult\b""", """net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack>""")
	}
	replacements.regex(is26, "!mc26_irh_call") {
		replace("""(?<![\w.])InteractionResultHolder\.(pass|success|sidedSuccess|fail|consume)\(""", "com.hbm_m.platform.legacy.InteractionCompat.holder_$1(", """\bcom\.hbm_m\.platform\.legacy\.InteractionCompat\.holder_(\w+)\(""", "InteractionResultHolder.$1(")
	}
	replacements.regex(is26, "!mc26_irh_call_fq") {
		replace("""\bnet\.minecraft\.world\.InteractionResultHolder\.(pass|success|sidedSuccess|fail|consume)\(""", """com.hbm_m.platform.legacy.InteractionCompat.fq_holder_$1(""", """\bcom\.hbm_m\.platform\.legacy\.InteractionCompat\.fq_holder_(\w+)\(""", """net.minecraft.world.InteractionResultHolder.$1(""")
	}
	replacements.regex(is26, "!mc26_irh_bare") {
		replace("""(?<![\w.])InteractionResultHolder\b(?![<.])""", """net.minecraft .world.InteractionResult""", """\bnet\.minecraft \.world\.InteractionResult\b""", """InteractionResultHolder""")
	}
	replacements.regex(is26, "!mc26_irh_bare_fq") {
		replace("""\bnet\.minecraft\.world\.InteractionResultHolder\b(?![<.])""", """net.minecraft. world.InteractionResult""", """\bnet\.minecraft\. world\.InteractionResult\b""", """net.minecraft.world.InteractionResultHolder""")
	}
	replacements.regex(is26, "!mc26_ir_sided") {
		replace("""(?:\bnet\.minecraft\.world\.)?\bInteractionResult\.sidedSuccess\(""", "com.hbm_m.platform.legacy.InteractionCompat.sidedSuccess(", """\bcom\.hbm_m\.platform\.legacy\.InteractionCompat\.sidedSuccess\(""", "InteractionResult.sidedSuccess(")
	}
	replacements.regex(is26, "!mc26_iir_sided") {
		replace("""(?:\bnet\.minecraft\.world\.)?\bItemInteractionResult\.sidedSuccess\(""", "com.hbm_m.platform.legacy.InteractionCompat.itemSidedSuccess(", """\bcom\.hbm_m\.platform\.legacy\.InteractionCompat\.itemSidedSuccess\(""", "ItemInteractionResult.sidedSuccess(")
	}
	replacements.regex(is26, "!mc26_iir_const") {
		replace("""(?<![\w.])ItemInteractionResult\.(SUCCESS|CONSUME|FAIL)\b""", """net .minecraft.world.InteractionResult.$1""", """\bnet \.minecraft\.world\.InteractionResult\.(SUCCESS|CONSUME|FAIL)\b""", """ItemInteractionResult.$1""")
	}
	replacements.regex(is26, "!mc26_iir_const_fq") {
		replace("""\bnet\.minecraft\.world\.ItemInteractionResult\.(SUCCESS|CONSUME|FAIL)\b""", """net. minecraft.world.InteractionResult.$1""", """\bnet\. minecraft\.world\.InteractionResult\.(SUCCESS|CONSUME|FAIL)\b""", """net.minecraft.world.ItemInteractionResult.$1""")
	}
	replacements.regex(is26, "!mc26_iir_default") {
		replace("""(?<![\w.])ItemInteractionResult\.PASS_TO_DEFAULT_BLOCK_INTERACTION\b""", """net .minecraft.world.InteractionResult.TRY_WITH_EMPTY_HAND""", """\bnet \.minecraft\.world\.InteractionResult\.TRY_WITH_EMPTY_HAND\b""", """ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION""")
	}
	replacements.regex(is26, "!mc26_iir_default_fq") {
		replace("""\bnet\.minecraft\.world\.ItemInteractionResult\.PASS_TO_DEFAULT_BLOCK_INTERACTION\b""", """net. minecraft.world.InteractionResult.TRY_WITH_EMPTY_HAND""", """\bnet\. minecraft\.world\.InteractionResult\.TRY_WITH_EMPTY_HAND\b""", """net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION""")
	}
	replacements.regex(is26, "!mc26_iir_partial") {
		replace("""(?<![\w.])ItemInteractionResult\.CONSUME_PARTIAL\b""", """net.minecraft.world. InteractionResult.CONSUME""", """\bnet\.minecraft\.world\. InteractionResult\.CONSUME\b""", """ItemInteractionResult.CONSUME_PARTIAL""")
	}
	replacements.regex(is26, "!mc26_iir_skip") {
		replace("""(?<![\w.])ItemInteractionResult\.SKIP_DEFAULT_BLOCK_INTERACTION\b""", """net.minecraft.world. InteractionResult.PASS""", """\bnet\.minecraft\.world\. InteractionResult\.PASS\b""", """ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION""")
	}
	replacements.regex(is26, "!mc26_iir_type") {
		replace("""(?<![\w.])ItemInteractionResult\b(?!\.)""", """net .minecraft.world.InteractionResult""", """\bnet \.minecraft\.world\.InteractionResult\b(?!\.)""", """ItemInteractionResult""")
	}
	replacements.regex(is26, "!mc26_iir_type_fq") {
		replace("""\bnet\.minecraft\.world\.ItemInteractionResult\b(?!\.)""", """net. minecraft.world.InteractionResult""", """\bnet\. minecraft\.world\.InteractionResult\b(?!\.)""", """net.minecraft.world.ItemInteractionResult""")
	}
	// CompoundTag/ListTag-Getter liefern ab 1.21.5 Optional -> ...Or(key, default)-Varianten.
	replacements.regex(is26, "!mc26_nbt_int") {
		replace("""\.getInt\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getIntOr($1, 0)""", """\.getIntOr\(([^(),;]+), 0\)""", """.getInt($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_long") {
		// (?<!Long): java.lang.Long#getLong (System-Property-Lookup) ist kein NBT-Zugriff und hat in 26.x kein LongOr.
		replace("""(?<!Long)\.getLong\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getLongOr($1, 0L)""", """\.getLongOr\(([^(),;]+), 0L\)""", """.getLong($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_double") {
		replace("""\.getDouble\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getDoubleOr($1, 0.0D)""", """\.getDoubleOr\(([^(),;]+), 0\.0D\)""", """.getDouble($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_float") {
		replace("""\.getFloat\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getFloatOr($1, 0.0F)""", """\.getFloatOr\(([^(),;]+), 0\.0F\)""", """.getFloat($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_short") {
		replace("""\.getShort\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getShortOr($1, (short) 0)""", """\.getShortOr\(([^(),;]+), \(short\) 0\)""", """.getShort($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_byte") {
		replace("""\.getByte\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getByteOr($1, (byte) 0)""", """\.getByteOr\(([^(),;]+), \(byte\) 0\)""", """.getByte($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_boolean") {
		replace("""(?<!\bBoolean)\.getBoolean\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|(?:\w+\.)+[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getBooleanOr($1, false)""", """\.getBooleanOr\(([^(),;]+), false\)""", """.getBoolean($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_string") {
		replace("""\.getString\(([^(),;]+)\)""", """.getStringOr($1, "")""", """\.getStringOr\(([^(),;]+), ""\)""", """.getString($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_compound") {
		replace("""\.getCompound\(([^(),;]+)\)""", """.getCompoundOrEmpty($1)""", """\.getCompoundOrEmpty\(([^(),;]+)\)""", """.getCompound($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_list") {
		replace("""\.getList\(([^(),;]+),\s*([\w.]+)\)""", """.getListOrEmpty(com.hbm_m.platform.legacy.Nbt.k($1, $2))""", """\.getListOrEmpty\(com\.hbm_m\.platform\.legacy\.Nbt\.k\(([^(),;]+), ([\w.]+)\)\)""", """.getList($1, $2)""")
	}
	replacements.regex(is26, "!mc26_nbt_intarray") {
		replace("""\.getIntArray\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getIntArray($1).orElseGet(() -> new int[0])""", """\.getIntArray\(([^(),;]+)\)\.orElseGet\(\(\) -> new int\[0\]\)""", """.getIntArray($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_longarray") {
		replace("""\.getLongArray\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getLongArray($1).orElseGet(() -> new long[0])""", """\.getLongArray\(([^(),;]+)\)\.orElseGet\(\(\) -> new long\[0\]\)""", """.getLongArray($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_bytearray") {
		replace("""\.getByteArray\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey)\)""", """.getByteArray($1).orElseGet(() -> new byte[0])""", """\.getByteArray\(([^(),;]+)\)\.orElseGet\(\(\) -> new byte\[0\]\)""", """.getByteArray($1)""")
	}
	replacements.regex(is26, "!mc26_nbt_contains") {
		replace("""\.contains\(([^(),;"]*"[^"]*"[^(),;]*|[A-Z][A-Z0-9_]+(?:\s*\+[^(),;]+)?|\w+\.[A-Z][A-Z0-9_]+|key|name|tagName|nbtKey),\s*(Tag\.TAG_\w+|\d+)\)""", """.contains(com.hbm_m.platform.legacy.Nbt.k($1, $2))""", """\.contains\(com\.hbm_m\.platform\.legacy\.Nbt\.k\(([^(),;]+), (Tag\.TAG_\w+|\d+)\)\)""", """.contains($1, $2)""")
	}
	replacements.regex(is26, "!mc26_nbt_allkeys") {
		replace("""\.getAllKeys\(\)""", """.keySet( )""", """\.keySet\( \)""", """.getAllKeys()""")
	}
	// Block.codec()/simpleCodec und BlockEntityType.Builder gibt es in 26.x nicht mehr.
	replacements.regex(is26, "!mc26_simplecodec") {
		replace("""(?<![\w.])simpleCodec\(""", """com.hbm_m.platform.legacy.BlockCodecs.legacySimpleCodec(""", """\bcom\.hbm_m\.platform\.legacy\.BlockCodecs\.legacySimpleCodec\(""", """simpleCodec(""")
	}
	replacements.regex(is26, "!mc26_codec_override") {
		replace("""@Override(\s+(?:protected|public)\s+(?:com\.mojang\.serialization\.)?MapCodec<[^>]*>\s+codec\(\))""", """@SuppressWarnings("hbm_m:mc26codec")$1""", """@SuppressWarnings\("hbm_m:mc26codec"\)""", """@Override""")
	}
	replacements.regex(is26, "!mc26_be_builder") {
		replace("""\bBlockEntityType\.Builder\.of\(""", """com.hbm_m.platform.legacy.BeTypes.of(""", """\bcom\.hbm_m\.platform\.legacy\.BeTypes\.of\(""", """BlockEntityType.Builder.of(""")
	}
	replacements.regex(is26, "!mc26_be_builder_generic") {
		replace("""\bBlockEntityType\.Builder\.<([\w.]+)>of\(""", """com.hbm_m.platform.legacy.BeTypes.<$1>of(""", """\bcom\.hbm_m\.platform\.legacy\.BeTypes\.<([\w.]+)>of\(""", """BlockEntityType.Builder.<$1>of(""")
	}
	// RenderType-Fabriken liegen in 26.x in RenderTypes (Cull-Semantik von entityCutout ist vertauscht).
	replacements.regex(is26, "!mc26_rendertypes") {
		replace("""(?<![\w.])RenderType\.(entityTranslucent|entityTranslucentCull|entityTranslucentEmissive|eyes|lines|armorCutoutNoCull|lightning|translucentMovingBlock|entitySolid|text|debugQuads|energySwirl|entityShadow|leash|outline)\(""", """net.minecraft.client.renderer.rendertype.RenderTypes.$1(""", """\bnet\.minecraft\.client\.renderer\.rendertype\.RenderTypes\.(\w+)\(""", """RenderType.$1(""")
	}
	replacements.regex(is26, "!mc26_rt_cutout_cull") {
		replace("""(?<![\w.])RenderType\.entityCutout\(""", """net.minecraft.client.renderer.rendertype.RenderTypes .entityCutoutCull(""", """\bnet\.minecraft\.client\.renderer\.rendertype\.RenderTypes \.entityCutoutCull\(""", """RenderType.entityCutout(""")
	}
	replacements.regex(is26, "!mc26_rt_cutout_nocull") {
		replace("""(?:(?<![\w.])|\bnet\.minecraft\.client\.renderer\.(?:rendertype\.)?)RenderType\.entityCutoutNoCull\(""", """net.minecraft.client.renderer.rendertype.RenderTypes  .entityCutout(""", """\bnet\.minecraft\.client\.renderer\.rendertype\.RenderTypes  \.entityCutout\(""", """RenderType.entityCutoutNoCull(""")
	}
	// Client-Brücken: MultiBufferSource (entfernt) und Block-Entity-Renderer im alten Stil.
	replacements.string(is26, "!mc26_multibuffersource") {
		replace("net.minecraft.client.renderer.MultiBufferSource", "com.hbm_m.platform.legacy.client.MultiBufferSource")
	}
	replacements.regex(is26, "!mc26_ber") {
		replace("""(?<![\w.])BlockEntityRenderer<(\w+)>""", """com.hbm_m.platform.legacy.client.LegacyBer<$1>""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyBer<(\w+)>""", """BlockEntityRenderer<$1>""")
	}
	replacements.regex(is26, "!mc26_entity_renderer") {
		replace("""\bextends EntityRenderer<(\w+)>""", """extends com.hbm_m.platform.legacy.client.LegacyEntityRenderer<$1>""", """\bextends com\.hbm_m\.platform\.legacy\.client\.LegacyEntityRenderer<(\w+)>""", """extends EntityRenderer<$1>""")
	}
	// GuiGraphics-Aufrufe (1.21.1) -> GuiCompat (26.x), siehe com.hbm_m.platform.legacy.client.GuiCompat.
	replacements.regex(is26, "!mc26_gui_calls") {
		replace("""\b(guiGraphics|g|gui|graphics|gfx|pGuiGraphics)\.(blit|blitSprite|drawString|drawCenteredString|drawWordWrap|renderItem|renderFakeItem|renderItemDecorations|renderTooltip|renderComponentTooltip|hLine|vLine|renderOutline|setColor)\(""", """com.hbm_m.platform.legacy.client.GuiCompat.$2($1, """, """\bcom\.hbm_m\.platform\.legacy\.client\.GuiCompat\.(\w+)\((\w+), """, """$2.$1(""")
	}
	replacements.regex(is26, "!mc26_gui_noarg") {
		replace("""\b(guiGraphics|g|gui|graphics|gfx|pGuiGraphics)\.(pose|flush)\(\)""", """com.hbm_m.platform.legacy.client.GuiCompat.$2($1)""", """\bcom\.hbm_m\.platform\.legacy\.client\.GuiCompat\.(pose|flush)\((\w+)\)""", """$2.$1()""")
	}
	// Umbenannte Level/Player/Buffer-Methoden.
	replacements.string(is26, "!mc26_misc_renames") {
		replace(".readResourceLocation()", ".readIdentifier()")
		replace(".writeResourceLocation(", ".writeIdentifier(")
		replace(".getMinBuildHeight()", ".getMinY( )")
	}
	replacements.regex(is26, "!mc26_maxbuildheight") {
		replace("""\b((?:\w+\.)*\w+(?:\(\))?)\.getMaxBuildHeight\(\)""", """com.hbm_m.platform.legacy.LevelCompat.getMaxBuildHeight($1)""", """\bcom\.hbm_m\.platform\.legacy\.LevelCompat\.getMaxBuildHeight\(((?:\w+\.)*\w+(?:\(\))?)\)""", """$1.getMaxBuildHeight()""")
	}
	replacements.regex(is26, "!mc26_displayclientmessage") {
		replace("""\b((?:\w+(?:\(\))?\.)*\w+(?:\(\))?)\.displayClientMessage\(""", """com.hbm_m.platform.legacy.LevelCompat.displayClientMessage($1, """, """\bcom\.hbm_m\.platform\.legacy\.LevelCompat\.displayClientMessage\(((?:\w+(?:\(\))?\.)*\w+(?:\(\))?), """, """$1.displayClientMessage(""")
	}
	// RenderSystem-Immediate-State (1.21.1) -> LegacyRenderSystem (26.x). Nur Methoden, die es in 26.x nicht
	// (oder mit anderer Signatur) gibt; vorhandene wie isOnRenderThread bleiben bei RenderSystem.
	replacements.regex(is26, "!mc26_rendersystem_shader") {
		replace("""(?<![\w.])RenderSystem\.setShader\(GameRenderer::(\w+)\)""", """com.hbm_m.platform.legacy.client.LegacyRenderSystem.setVanillaShader("$1")""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem\.setVanillaShader\("(\w+)"\)""", """RenderSystem.setShader(GameRenderer::$1)""")
		// GameRenderer voll qualifiziert (Marker: Leerzeichen nach der Klammer).
		replace("""(?<![\w.])RenderSystem\.setShader\(net\.minecraft\.client\.renderer\.GameRenderer::(\w+)\)""", """com.hbm_m.platform.legacy.client.LegacyRenderSystem.setVanillaShader( "$1")""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem\.setVanillaShader\( "(\w+)"\)""", """RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::$1)""")
	}
	// Voll qualifiziert (com.mojang.blaze3d.systems.RenderSystem.setShader(GameRenderer::…)); Leerzeichen-Marker.
	replacements.regex(is26, "!mc26_rendersystem_shader_fq") {
		replace("""\bcom\.mojang\.blaze3d\.systems\.RenderSystem\.setShader\((?:net\.minecraft\.client\.renderer\.)?GameRenderer::(\w+)\)""", """com.hbm_m.platform.legacy.client.LegacyRenderSystem .setVanillaShader("$1")""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem \.setVanillaShader\("(\w+)"\)""", """com.mojang.blaze3d.systems.RenderSystem.setShader(GameRenderer::$1)""")
	}
	replacements.regex(is26, "!mc26_rendersystem_shader_other") {
		replace("""(?<![\w.])RenderSystem\.setShader\((?!(?:net\.minecraft\.client\.renderer\.)?GameRenderer::)""", """com.hbm_m.platform.legacy.client.LegacyRenderSystem.setShader(""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem\.setShader\(""", """RenderSystem.setShader(""")
	}
	replacements.regex(is26, "!mc26_rendersystem") {
		replace("""(?<![\w.])RenderSystem\.(setShaderColor|getShaderColor|setShaderTexture|getShaderTexture|getShader|enableBlend|disableBlend|defaultBlendFunc|blendFunc|blendFuncSeparate|blendEquation|enableDepthTest|disableDepthTest|depthMask|depthFunc|enableCull|disableCull|colorMask|enablePolygonOffset|disablePolygonOffset|polygonOffset|enableScissor|disableScissor|activeTexture|bindTexture|viewport|clear|getProjectionMatrix|setProjectionMatrix|getVertexSorting|getModelViewMatrix|applyModelViewMatrix|getInverseViewRotationMatrix|setTextureMatrix|resetTextureMatrix|getShaderFogStart|getShaderFogEnd|setShaderFogStart|setShaderFogEnd|getShaderFogColor|setShaderGameTime|recordRenderCall)\(""", """com.hbm_m.platform.legacy.client.LegacyRenderSystem.$1(""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem\.(setShaderColor|getShaderColor|setShaderTexture|getShaderTexture|getShader|enableBlend|disableBlend|defaultBlendFunc|blendFunc|blendFuncSeparate|blendEquation|enableDepthTest|disableDepthTest|depthMask|depthFunc|enableCull|disableCull|colorMask|enablePolygonOffset|disablePolygonOffset|polygonOffset|enableScissor|disableScissor|activeTexture|bindTexture|viewport|clear|getProjectionMatrix|setProjectionMatrix|getVertexSorting|getModelViewMatrix|applyModelViewMatrix|getInverseViewRotationMatrix|setTextureMatrix|resetTextureMatrix|getShaderFogStart|getShaderFogEnd|setShaderFogStart|setShaderFogEnd|getShaderFogColor|setShaderGameTime|recordRenderCall)\(""", """RenderSystem.$1(""")
	}
	replacements.regex(is26, "!mc26_rendersystem_fq") {
		replace("""\bcom\.mojang\.blaze3d\.systems\.RenderSystem\.(setShaderColor|getShaderColor|setShaderTexture|getShaderTexture|getShader|enableBlend|disableBlend|defaultBlendFunc|blendFunc|blendFuncSeparate|blendEquation|enableDepthTest|disableDepthTest|depthMask|depthFunc|enableCull|disableCull|colorMask|enablePolygonOffset|disablePolygonOffset|polygonOffset|enableScissor|disableScissor|activeTexture|bindTexture|viewport|clear|getProjectionMatrix|setProjectionMatrix|getVertexSorting|getModelViewMatrix|applyModelViewMatrix|getInverseViewRotationMatrix|setTextureMatrix|resetTextureMatrix|getShaderFogStart|getShaderFogEnd|setShaderFogStart|setShaderFogEnd|getShaderFogColor|setShaderGameTime|recordRenderCall)\(""", """com.hbm_m.platform.legacy.client.LegacyRenderSystem .$1(""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem \.(setShaderColor|getShaderColor|setShaderTexture|getShaderTexture|getShader|enableBlend|disableBlend|defaultBlendFunc|blendFunc|blendFuncSeparate|blendEquation|enableDepthTest|disableDepthTest|depthMask|depthFunc|enableCull|disableCull|colorMask|enablePolygonOffset|disablePolygonOffset|polygonOffset|enableScissor|disableScissor|activeTexture|bindTexture|viewport|clear|getProjectionMatrix|setProjectionMatrix|getVertexSorting|getModelViewMatrix|applyModelViewMatrix|getInverseViewRotationMatrix|setTextureMatrix|resetTextureMatrix|getShaderFogStart|getShaderFogEnd|setShaderFogStart|setShaderFogEnd|getShaderFogColor|setShaderGameTime|recordRenderCall)\(""", """com.mojang.blaze3d.systems.RenderSystem.$1(""")
	}
	replacements.regex(is26, "!mc26_blendfactors") {
		replace("""(?<![\w.])GlStateManager\.(SourceFactor|DestFactor)\b""", """com.hbm_m.platform.legacy.client.LegacyRenderSystem.$1""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem\.(SourceFactor|DestFactor)\b""", """GlStateManager.$1""")
	}
	// Forge-Paketnamen direkt auf die Legacy-Handler (die NeoForge-Umbenennung läuft erst danach).
	replacements.string(is26, "!mc26_legacy_handlers_forge") {
		replace("net.minecraftforge.items.", "com.hbm_m.platform.legacy.items .")
		replace("net.minecraftforge.fluids.capability.", "com.hbm_m.platform.legacy.fluids.capability .")
		replace("net.minecraftforge.fluids.FluidActionResult", "com.hbm_m.platform.legacy.fluids .FluidActionResult")
		replace("net.minecraftforge.energy.", "com.hbm_m.platform.legacy.energy .")
	}
	// LightTexture -> LightCoordsUtil, Kamera, PoseStack.mulPose(Quaternionf) -> rotate.
	replacements.string(is26, "!mc26_lightcoords_import") {
		replace("import net.minecraft.client.renderer.LightTexture;", "import net.minecraft.util.LightCoordsUtil ;")
	}
	replacements.regex(is26, "!mc26_lightcoords") {
		replace("""(?:(?<![\w.])|\bnet\.minecraft\.client\.renderer\.)LightTexture\.(FULL_BRIGHT|FULL_SKY|pack|sky|block)\b""", """net.minecraft.util.LightCoordsUtil.$1""", """\bnet\.minecraft\.util\.LightCoordsUtil\.(FULL_BRIGHT|FULL_SKY|pack|sky|block)\b""", """LightTexture.$1""")
	}
	replacements.regex(is26, "!mc26_camera_pos") {
		replace("""\.getMainCamera\(\)\.getPosition\(\)""", """.mainCamera().position()""", """\.mainCamera\(\)\.position\(\)""", """.getMainCamera().getPosition()""")
	}
	replacements.regex(is26, "!mc26_camera") {
		replace("""\.getMainCamera\(\)(?!\.getPosition\(\))""", """.mainCamera( )""", """\.mainCamera\( \)""", """.getMainCamera()""")
	}
	replacements.regex(is26, "!mc26_mulpose") {
		// Matrix-Variante (RenderHooks.mulPoseMatrix) zuerst: bleibt mulPose(Matrix4fc), Marker = Leerzeichen.
		replace("""\bposeStack\.mulPose\(matrix\);""", """poseStack.mulPose ((org.joml.Matrix4fc) matrix);""", """\bposeStack\.mulPose \(\(org\.joml\.Matrix4fc\) matrix\);""", """poseStack.mulPose(matrix);""")
		replace("""\.mulPose\(""", """.rotate (""", """\.rotate \(""", """.mulPose(""")
	}
	// Immediate-Mode: Tesselator/BufferUploader-Brücken, alte Vertex-Element-Typen, GUI-Puffer, putBulkData.
	replacements.regex(is26, "!mc26_immediate") {
		replace("""\bcom\.mojang\.blaze3d\.vertex\.(Tesselator|BufferUploader)\b""", """com.hbm_m.platform.legacy.client.render .$1""", """\bcom\.hbm_m\.platform\.legacy\.client\.render \.(Tesselator|BufferUploader)\b""", """com.mojang.blaze3d.vertex.$1""")
		replace("""\b(?:com\.mojang\.(?:blaze3d|renderpearl\.api)\.vertex\.)?VertexFormatElement\.(Type|Usage)\b""", """com.hbm_m.platform.legacy.client.render.LegacyVertexElements.$1""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.LegacyVertexElements\.(Type|Usage)\b""", """VertexFormatElement.$1""")
		replace("""\belement\.type\(\)\.glType\(\)""", """com.hbm_m.platform.legacy.client.render.LegacyVertexElements.glType(element)""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.LegacyVertexElements\.glType\(element\)""", """element.type().glType()""")
		replace("""\belement\.(count|usage|index|byteSize)\(\)""", """com.hbm_m.platform.legacy.client.render.LegacyVertexElements.$1(element)""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.LegacyVertexElements\.(count|usage|index|byteSize)\(element\)""", """element.$1()""")
		replace("""\bformat\.getOffset\(element\)""", """com.hbm_m.platform.legacy.client.render.LegacyVertexElements.offset(format, element)""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.LegacyVertexElements\.offset\(format, element\)""", """format.getOffset(element)""")
		replace("""\bnew com\.mojang\.(?:blaze3d|renderpearl\.api)\.vertex\.VertexFormatElement\(0, index, type, usage, count\)""", """com.hbm_m.platform.legacy.client.render.LegacyVertexElements.create(index, type, usage, count)""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.LegacyVertexElements\.create\(index, type, usage, count\)""", """new com.mojang.blaze3d.vertex.VertexFormatElement(0, index, type, usage, count)""")
		replace("""\bDefaultVertexFormat\.NEW_ENTITY\b""", """DefaultVertexFormat.ENTITY""", """\bDefaultVertexFormat\.ENTITY\b""", """DefaultVertexFormat.NEW_ENTITY""")
		replace("""\b(gui|guiGraphics|g)\.bufferSource\(\)""", """com.hbm_m.platform.legacy.client.LegacyClient.guiBufferSource($1)""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.guiBufferSource\((\w+)\)""", """$1.bufferSource()""")
		replace("""\b(consumer|vc)\.putBulkData\(""", """com.hbm_m.platform.legacy.client.LegacyClient.putBulkData($1, """, """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.putBulkData\((consumer|vc), """, """$1.putBulkData(""")
		replace("""\b(Minecraft\.getInstance\(\)|this\.minecraft|minecraft|mc)\.getTimer\(\)\.getGameTimeDeltaPartialTick\(""", """$1.getDeltaTracker().getGameTimeDeltaPartialTick(""", """\b(Minecraft\.getInstance\(\)|this\.minecraft|minecraft|mc)\.getDeltaTracker\(\)\.getGameTimeDeltaPartialTick\(""", """$1.getTimer().getGameTimeDeltaPartialTick(""")
	}
	// Screens: render/renderBg/mouseClicked(double,double,int)/... auf die 26.x-API abbilden.
	replacements.regex(is26, "!mc26_container_screen") {
		replace("""\bextends AbstractContainerScreen<""", """extends com.hbm_m.platform.legacy.client.LegacyContainerScreen<""", """\bextends com\.hbm_m\.platform\.legacy\.client\.LegacyContainerScreen<""", """extends AbstractContainerScreen<""")
	}
	replacements.regex(is26, "!mc26_screen") {
		replace("""\bextends Screen\b(?![\w.])""", """extends com.hbm_m.platform.legacy.client.LegacyScreen""", """\bextends com\.hbm_m\.platform\.legacy\.client\.LegacyScreen\b""", """extends Screen""")
	}
	replacements.regex(is26, "!mc26_entity_build") {
		replace("""\.build\(("[^"]*")\)""", """.build(com.hbm_m.platform.legacy.RegIds.entity($1))""", """\.build\(com\.hbm_m\.platform\.legacy\.RegIds\.entity\(("[^"]*")\)\)""", """.build($1)""")
	}
	// Registry.get(id) liefert ab 1.21.2 Optional<Reference>; getValue(id) ist das alte Verhalten.
	replacements.regex(is26, "!mc26_registry_getvalue") {
		replace("""\b(BuiltInRegistries\.\w+)\.get\(""", """$1.getValue (""", """\b(BuiltInRegistries\.\w+)\.getValue \(""", """$1.get(""")
	}
	replacements.regex(is26, "!mc26_level_random2") {
		replace("""(\.level\(\)|\.level|\bthis\.level|\b\w*[lL]evel\w*|\bworld\w*)\.random\b(?!\s*=)""", """$1.getRandom()""", """(?!)""", """$0""")
	}
	replacements.regex(is26, "!mc26_guigraphics") {
		replace("""\bGuiGraphics\b(?!Extractor)""", "GuiGraphicsExtractor", """\bGuiGraphicsExtractor\b""", "GuiGraphics")
	}
	replacements.regex(is26, "!mc26_dirprop_create") {
		replace("""\bDirectionProperty\.create\(("[^"]*")""", "EnumProperty.create($1, Direction.class", """\bEnumProperty\.create\(("[^"]*"), Direction\.class""", "DirectionProperty.create($1")
	}
	replacements.regex(is26, "!mc26_dirprop_type") {
		// Voll qualifiziert: Direction/EnumProperty sind nicht überall importiert (FACING-Felder).
		replace("""(?<!properties\.)\bDirectionProperty\b(?!\.create)""", "net.minecraft.world.level.block.state.properties.EnumProperty<net.minecraft.core.Direction>", """\bnet\.minecraft\.world\.level\.block\.state\.properties\.EnumProperty<net\.minecraft\.core\.Direction>""", "DirectionProperty")
	}
	// Level.isClientSide ist ab 26 privat; isClientSide() gibt es auch in 1.20.1/1.21.1.
	replacements.regex(is26, "!mc26_isclientside") {
		replace("""\.isClientSide\b(?!\s*\()""", ".isClientSide()", """(?!)""", "$0")
	}
	// Level.random ist ab 26 protected; getRandom() gibt es überall.
	replacements.regex(is26, "!mc26_levelrandom") {
		replace("""\b(level|world|worldObj|pLevel|serverLevel|lvl)\.random\b(?!\s*=)""", "$1.getRandom()", """(?!)""", "$0")
	}
	// ----- Runde 2026-11-27: weitere 1:1-Umbenennungen (Vanilla 1.21.2 … 26.3) -----
	// Architectury 22 hat MenuRegistry.registerScreenFactory entfernt -> RegisterMenuScreensEvent über ScreenFactories.
	replacements.string(is26, "!mc26_screen_factory") {
		replace("MenuRegistry.registerScreenFactory(", "com.hbm_m.platform.legacy.client.ScreenFactories.register(")
	}
	replacements.string(is26, "!mc26_moved_classes") {
		replace("import net.minecraft.world.level.GameRules;", "import net.minecraft.world.level.gamerules.GameRules;")
		replace("net.minecraft.world.entity.projectile.AbstractArrow", "net.minecraft.world.entity.projectile.arrow.AbstractArrow")
		replace("net.minecraft.world.entity.projectile.Arrow;", "net.minecraft.world.entity.projectile.arrow.Arrow;")
		replace("net.minecraft.world.entity.projectile.ThrowableItemProjectile", "net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile")
		replace("net.minecraft.world.entity.projectile.ThrownEgg", "net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg")
		replace("ChunkPos.asLong(", "ChunkPos.pack(")
		replace(".tell(new TickTask(", ".schedule(new TickTask(")
		replace(".tell(new net.minecraft.server.TickTask(", ".schedule(new net.minecraft.server.TickTask(")
		replace("getGameProfile().getName()", "getGameProfile().name()")
		replace("getGameProfile().getId()", "getGameProfile().id()")
		// ServerPlayer.level() liefert in 26.x ServerLevel; Marker = Leerzeichen.
		replace(".serverLevel()", ".level( )")
	}
	// MobEffects: Konstanten in 1.20.5/1.21.2 umbenannt.
	replacements.regex(is26, "!mc26_mobeffects") {
		replace("""(?<![\w.])MobEffects\.(MOVEMENT_SPEED|MOVEMENT_SLOWDOWN|DIG_SPEED|DIG_SLOWDOWN|DAMAGE_BOOST|HEAL|HARM|JUMP|CONFUSION|DAMAGE_RESISTANCE)\b""", """com.hbm_m.platform.legacy.MobEffectNames.$1""", """\bcom\.hbm_m\.platform\.legacy\.MobEffectNames\.(\w+)\b""", """MobEffects.$1""")
	}
	replacements.regex(is26, "!mc26_mobeffects_fq") {
		replace("""\bnet\.minecraft\.world\.effect\.MobEffects\.(MOVEMENT_SPEED|MOVEMENT_SLOWDOWN|DIG_SPEED|DIG_SLOWDOWN|DAMAGE_BOOST|HEAL|HARM|JUMP|CONFUSION|DAMAGE_RESISTANCE)\b""", """com.hbm_m.platform.legacy .MobEffectNames.$1""", """\bcom\.hbm_m\.platform\.legacy \.MobEffectNames\.(\w+)\b""", """net.minecraft.world.effect.MobEffects.$1""")
	}
	// Entity.moveTo -> snapTo (PathNavigation.moveTo bleibt).
	replacements.regex(is26, "!mc26_snapto") {
		replace("""(?<!getNavigation\(\)|navigation|Navigation)\.moveTo\(""", """.snapTo(""", """\.snapTo\(""", """.moveTo(""")
	}
	// Minecraft.setScreen/screen liegen in 26.x auf Gui.
	replacements.regex(is26, "!mc26_setscreen") {
		replace("""\b(Minecraft\.getInstance\(\)|minecraft|mc|client)\.setScreen\(""", """$1.gui.setScreen(""", """\.gui\.setScreen\(""", """.setScreen(""")
	}
	replacements.regex(is26, "!mc26_screen_field") {
		replace("""\b(Minecraft\.getInstance\(\)|minecraft|mc|client)\.screen\b(?!\s*=(?!=))(?!\()""", """$1.gui.screen()""", """\.gui\.screen\(\)""", """.screen""")
	}
	replacements.regex(is26, "!mc26_modifier_keys") {
		replace("""(?<![\w.])Screen\.has(Shift|Control|Alt)Down\(\)""", """net.minecraft.client.Minecraft.getInstance().has$1Down()""", """\bnet\.minecraft\.client\.Minecraft\.getInstance\(\)\.has(Shift|Control|Alt)Down\(\)""", """Screen.has$1Down()""")
	}
	replacements.regex(is26, "!mc26_modifier_keys_fq") {
		replace("""\bnet\.minecraft\.client\.gui\.screens\.Screen\.has(Shift|Control|Alt)Down\(\)""", """net.minecraft.client. Minecraft.getInstance().has$1Down()""", """\bnet\.minecraft\.client\. Minecraft\.getInstance\(\)\.has(Shift|Control|Alt)Down\(\)""", """net.minecraft.client.gui.screens.Screen.has$1Down()""")
	}
	// ResourceKey.location() -> identifier(); TagKey.location() bleibt.
	replacements.regex(is26, "!mc26_resourcekey_location") {
		replace("""\b(dimension\(\)|key\(\)|getKey\(\)|unwrapKey\(\)\.get\(\)|dim|k)\.location\(\)""", """$1.identifier()""", """\b(dimension\(\)|key\(\)|getKey\(\)|unwrapKey\(\)\.get\(\)|dim|k)\.identifier\(\)""", """$1.location()""")
	}
	replacements.regex(is26, "!mc26_camera_var_pos") {
		replace("""\b(camera|cam|getCamera\(\))\.getPosition\(\)""", """$1.position( )""", """\.position\( \)""", """.getPosition()""")
	}
	replacements.string(is26, "!mc26_spawn_reason") {
		replace("MobSpawnType", "EntitySpawnReason")
		replace("ClickType", "ContainerInput")
	}
	// Klassen, die in 26.x nur das Paket gewechselt haben (gleicher Name, eindeutiges Ziel).
	val mc26Moves = linkedMapOf(
		"net.minecraft.Util" to "net.minecraft.util.Util",
		"net.neoforged.neoforge.common.util.TriState" to "net.minecraft.util.TriState",
		"net.minecraft.client.ParticleStatus" to "net.minecraft.server.level.ParticleStatus",
		"net.minecraft.client.renderer.FogRenderer" to "net.minecraft.client.renderer.fog.FogRenderer",
		"net.minecraft.client.resources.model.ModelState" to "net.minecraft.client.renderer.block.dispatch.ModelState",
		"net.minecraft.world.level.BlockAndTintGetter" to "net.minecraft.client.renderer.block.BlockAndTintGetter",
		"com.mojang.blaze3d.platform.GlStateManager" to "com.mojang.renderpearl.backend.opengl.GlStateManager",
		"com.mojang.blaze3d.vertex.VertexFormatElement" to "com.mojang.renderpearl.api.vertex.VertexFormatElement",
		"net.minecraft.client.renderer.RenderType" to "net.minecraft.client.renderer.rendertype.RenderType",
		"net.minecraft.client.renderer.block.model.BakedQuad" to "net.minecraft.client.resources.model.geometry.BakedQuad",
		"net.minecraft.client.model.PlayerModel" to "net.minecraft.client.model.player.PlayerModel",
		"net.minecraft.client.model.SilverfishModel" to "net.minecraft.client.model.monster.silverfish.SilverfishModel",
		"net.minecraft.client.model.CreeperModel" to "net.minecraft.client.model.monster.creeper.CreeperModel",
		"net.minecraft.client.model.BlazeModel" to "net.minecraft.client.model.monster.blaze.BlazeModel",
		"net.minecraft.world.entity.monster.Zombie" to "net.minecraft.world.entity.monster.zombie.Zombie",
		"net.minecraft.world.entity.monster.Skeleton" to "net.minecraft.world.entity.monster.skeleton.Skeleton",
		"net.minecraft.world.entity.monster.AbstractSkeleton" to "net.minecraft.world.entity.monster.skeleton.AbstractSkeleton",
		"net.minecraft.world.entity.monster.WitherSkeleton" to "net.minecraft.world.entity.monster.skeleton.WitherSkeleton",
		"net.minecraft.world.entity.monster.CaveSpider" to "net.minecraft.world.entity.monster.spider.CaveSpider",
		"net.minecraft.world.entity.monster.Spider" to "net.minecraft.world.entity.monster.spider.Spider",
		"net.minecraft.world.entity.monster.Slime" to "net.minecraft.world.entity.monster.cubemob.Slime",
		"net.minecraft.world.entity.monster.MagmaCube" to "net.minecraft.world.entity.monster.cubemob.MagmaCube",
		"net.minecraft.world.entity.animal.Chicken" to "net.minecraft.world.entity.animal.chicken.Chicken",
		"net.minecraft.world.entity.animal.Ocelot" to "net.minecraft.world.entity.animal.feline.Ocelot",
		"net.minecraft.world.entity.animal.WaterAnimal" to "net.minecraft.world.entity.animal.fish.WaterAnimal",
		"net.minecraft.world.entity.animal.MushroomCow" to "net.minecraft.world.entity.animal.cow.MushroomCow",
		"net.minecraft.world.entity.animal.Cow" to "net.minecraft.world.entity.animal.cow.Cow",
		"net.minecraft.world.entity.animal.Sheep" to "net.minecraft.world.entity.animal.sheep.Sheep",
		"net.minecraft.world.entity.animal.Fox" to "net.minecraft.world.entity.animal.fox.Fox",
		"net.minecraft.world.entity.animal.AbstractGolem" to "net.minecraft.world.entity.animal.golem.AbstractGolem",
		"net.minecraft.world.entity.npc.Villager" to "net.minecraft.world.entity.npc.villager.Villager",
		"net.minecraft.world.entity.boss.EnderDragonPart" to "net.minecraft.world.entity.boss.enderdragon.EnderDragonPart",
		"net.minecraft.world.entity.vehicle.AbstractMinecart" to "net.minecraft.world.entity.vehicle.minecart.AbstractMinecart",
		"net.minecraft.world.entity.vehicle.AbstractMinecartContainer" to "net.minecraft.world.entity.vehicle.minecart.AbstractMinecartContainer",
		"net.minecraft.world.entity.vehicle.Boat" to "net.minecraft.world.entity.vehicle.boat.Boat",
		"net.minecraft.world.entity.animal.Cat" to "net.minecraft.world.entity.animal.feline.Cat",
	)
	mc26Moves.entries.forEachIndexed { i, (from, to) ->
		replacements.regex(is26, "!mc26_move_$i") {
			replace("""\b""" + Regex.escape(from) + """\b""", to, """\b""" + Regex.escape(to) + """\b""", from)
		}
	}
	replacements.string(is26, "!mc26_renames_2") {
		// NICHT registryOrThrow -> lookupOrThrow: der Quelltext nutzt lookupOrThrow schon (auf HolderLookup.Provider),
		// und die Rückrichtung würde es für 1.21.1 kaputt machen.
		replace(".setUnsaved(true)", ".markUnsaved()")
		replace("InputConstants.Type.KEYSYM", "InputConstants.Type.KEYBOARD")
		replace("RecipeIngredientRole.CATALYST", "RecipeIngredientRole.CRAFTING_STATION")
	}
	// Registry ist ab 1.21.2 selbst ein HolderLookup; Marker = Klammern.
	replacements.regex(is26, "!mc26_aslookup") {
		replace("""\b(BuiltInRegistries\.\w+)\.asLookup\(\)""", """($1)""", """(?<![\w.])\((BuiltInRegistries\.\w+)\)""", """$1.asLookup()""")
	}
	replacements.regex(is26, "!mc26_nbt_uuid") {
		replace("""\b(tag|nbt)\.(getUUID|hasUUID|putUUID)\(""", """com.hbm_m.platform.legacy.DataCompat.$2($1, """, """\bcom\.hbm_m\.platform\.legacy\.DataCompat\.(getUUID|hasUUID|putUUID)\((\w+), """, """$2.$1(""")
	}
	replacements.regex(is26, "!mc26_ingredient_items") {
		replace("""\b((?:\w+(?:\(\w*\)|\[\w+\])?\.)*(?:ingredient\(\)|ingredient|ing|getInput\(\)|getInputA\(\)|getInputB\(\)|outputIngredient))\.getItems\(\)""", """com.hbm_m.platform.legacy.DataCompat.getItems($1)""", """\bcom\.hbm_m\.platform\.legacy\.DataCompat\.getItems\(((?:\w+(?:\(\w*\)|\[\w+\])?\.)*\w+(?:\(\))?)\)""", """$1.getItems()""")
	}
	// Partikel im alten Immediate-Mode-Stil -> platform/legacy/client/particle (LegacyParticleGroup).
	// Nur Import-Zeilen: die Brücken selbst referenzieren die Vanilla-Typen voll qualifiziert.
	replacements.string(is26, "!mc26_particles") {
		replace("import net.minecraft.client.particle.TextureSheetParticle;", "import com.hbm_m.platform.legacy.client.particle.TextureSheetParticle;")
		replace("import net.minecraft.client.particle.ParticleRenderType;", "import com.hbm_m.platform.legacy.client.particle.ParticleRenderType;")
		replace("import net.minecraft.client.particle.ParticleProvider;", "import com.hbm_m.platform.legacy.client.particle.ParticleProvider;")
	}
	// Partikel-Helfer (ParticleEffectClient): setColor auf Vanilla-Particle; nur Aufrufe mit Float-Argumenten
	// (ParticleCoolingTower#setColor(int) bleibt unberührt).
	replacements.regex(is26, "!mc26_particle_setcolor") {
		replace("""\b(flash|fx|sec|p)\.setColor\((?=[^;]*F)""", """com.hbm_m.platform.legacy.client.particle.ParticleCompat.setColor($1, """, """\bcom\.hbm_m\.platform\.legacy\.client\.particle\.ParticleCompat\.setColor\((\w+), """, """$1.setColor(""")
	}
	replacements.string(is26, "!mc26_renames_3") {
		replace("LevelRenderer.getLightColor(", "net.minecraft.util.LightCoordsUtil.getLightCoords(")
		// Camera liefert in 26.x Vector3fc (unveränderlich); der alte Code erwartet eine Vector3f-Kopie.
		replace(".getUpVector()", ".upVector().get(new org.joml.Vector3f())")
		replace(".getLeftVector()", ".leftVector().get(new org.joml.Vector3f())")
		replace(".getLookVector()", ".forwardVector().get(new org.joml.Vector3f())")
		// ParticleStatus#getId gibt es nicht mehr; die Reihenfolge ALL/DECREASED/MINIMAL = 0/1/2 ist gleich.
		replace("particles().get().getId()", "particles().get().ordinal()")
	}
	// FastColor.ARGB32 -> ARGB (1.21.2).
	replacements.regex(is26, "!mc26_fastcolor_fq") {
		replace("""\bnet\.minecraft\.util\.FastColor\.ARGB32\.(\w+)\(""", """net.minecraft.util. ARGB.$1(""", """\bnet\.minecraft\.util\. ARGB\.(\w+)\(""", """net.minecraft.util.FastColor.ARGB32.$1(""")
	}
	replacements.regex(is26, "!mc26_fastcolor") {
		replace("""(?<![\w.])FastColor\.ARGB32\.(\w+)\(""", """net.minecraft.util.ARGB.$1(""", """\bnet\.minecraft\.util\.ARGB\.(\w+)\(""", """FastColor.ARGB32.$1(""")
	}
	replacements.string(is26, "!mc26_fastcolor_import") {
		replace("import net.minecraft.util.FastColor;", "import net.minecraft.util.ARGB;")
	}
	// Vanilla-EntityType-Konstanten liegen in 26.x in EntityTypes (EntityType.Builder & Co. bleiben).
	replacements.regex(is26, "!mc26_entitytypes") {
		replace("""(?<![\w.])EntityType\.([A-Z][A-Z0-9_]+)\b""", """net.minecraft.world.entity.EntityTypes.$1""", """\bnet\.minecraft\.world\.entity\.EntityTypes\.([A-Z][A-Z0-9_]+)\b""", """EntityType.$1""")
	}
	replacements.regex(is26, "!mc26_camera_rot") {
		// Getter heißen in 26.x xRot()/yRot() (klein); Marker: Leerzeichen in der Klammer.
		replace("""\b(camera|cam|mainCamera\( \)|getMainCamera\(\))\.getXRot\(\)""", """$1.xRot( )""", """\.xRot\( \)""", """.getXRot()""")
		replace("""\b(camera|cam|mainCamera\( \)|getMainCamera\(\))\.getYRot\(\)""", """$1.yRot( )""", """\.yRot\( \)""", """.getYRot()""")
	}
	// Farbige Blöcke/Items (WHITE_WOOL, RED_CONCRETE, ...) sind in 26.x ColorCollections (Blocks.WOOL.white()).
	val mc26DyeColors = linkedMapOf(
		"WHITE" to "white", "ORANGE" to "orange", "MAGENTA" to "magenta", "LIGHT_BLUE" to "lightBlue",
		"YELLOW" to "yellow", "LIME" to "lime", "PINK" to "pink", "GRAY" to "gray", "LIGHT_GRAY" to "lightGray",
		"CYAN" to "cyan", "PURPLE" to "purple", "BLUE" to "blue", "BROWN" to "brown", "GREEN" to "green",
		"RED" to "red", "BLACK" to "black",
	)
	val mc26ColorFamilies = linkedMapOf(
		"WOOL" to "WOOL", "TERRACOTTA" to "DYED_TERRACOTTA", "GLAZED_TERRACOTTA" to "GLAZED_TERRACOTTA",
		"CONCRETE" to "CONCRETE", "CONCRETE_POWDER" to "CONCRETE_POWDER", "STAINED_GLASS" to "STAINED_GLASS",
		"STAINED_GLASS_PANE" to "STAINED_GLASS_PANE", "CARPET" to "CARPET", "DYE" to "DYE",
	)
	for ((family, collection) in mc26ColorFamilies) for ((color, getter) in mc26DyeColors) {
		replacements.regex(is26, "!mc26_color_${family.lowercase()}_${color.lowercase()}") {
			replace("""\b(Blocks|Items)\.${color}_${family}\b""", """$1.$collection.$getter()""", """\b(Blocks|Items)\.$collection\.$getter\(\)""", """$1.${color}_${family}""")
		}
	}
	// Entity-Speicherdaten: die alten CompoundTag-Overrides hängen an LegacyEntitySaveData (Interface, public).
	// Marker = zwei Leerzeichen nach public.
	replacements.regex(is26, "!mc26_entity_savedata_public") {
		replace("""\bprotected void (read|add)AdditionalSaveData\(((?:@\w+ )*(?:net\.minecraft\.nbt\.)?CompoundTag) """, """public  void $1AdditionalSaveData($2 """, """\bpublic  void (read|add)AdditionalSaveData\(((?:@\w+ )*(?:net\.minecraft\.nbt\.)?CompoundTag) """, """protected void $1AdditionalSaveData($2 """)
	}
	// Block-Entity-Speicherdaten: alte (CompoundTag, Provider)-Overrides hängen an LegacyBlockEntitySaveData (public).
	replacements.regex(is26, "!mc26_be_savedata_public") {
		replace("""\bprotected void (save|load)Additional\(((?:@\w+ )*(?:net\.minecraft\.nbt\.)?CompoundTag \w+, (?:@\w+ )*(?:net\.minecraft\.core\.)?HolderLookup\.Provider) """, """public  void $1Additional($2 """, """\bpublic  void (save|load)Additional\(((?:@\w+ )*(?:net\.minecraft\.nbt\.)?CompoundTag \w+, (?:@\w+ )*(?:net\.minecraft\.core\.)?HolderLookup\.Provider) """, """protected void $1Additional($2 """)
	}
	// Worldgen: Feature<FC>/FeaturePlaceContext/NoneFeatureConfiguration -> platform/legacy/worldgen.
	replacements.string(is26, "!mc26_worldgen") {
		replace("import net.minecraft.world.level.levelgen.feature.Feature;", "import com.hbm_m.platform.legacy.worldgen.Feature;")
		replace("net.minecraft.world.level.levelgen.feature.FeaturePlaceContext", "com.hbm_m.platform.legacy.worldgen.FeaturePlaceContext")
		replace("net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration", "com.hbm_m.platform.legacy.worldgen.NoneFeatureConfiguration")
		replace("DeferredRegister<Feature<?>>", "com.hbm_m.platform.legacy.worldgen.FeatureRegister")
		replace("DeferredRegister.create(RefStrings.MODID, Registries.FEATURE)", "com.hbm_m.platform.legacy.worldgen.FeatureRegister.create(RefStrings.MODID, Registries.FEATURE)")
		replace("RegistrySupplier<Feature<", "java.util.function.Supplier<Feature<")
	}
	// Strukturprozessoren: abstrakte Klasse mit getType() -> Interface mit codec(); Register enthält MapCodecs.
	replacements.string(is26, "!mc26_processor") {
		replace("import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;", "import com.hbm_m.platform.legacy.worldgen.StructureProcessor;")
		replace("import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;", "import com.hbm_m.platform.legacy.worldgen.StructureProcessorType;")
		replace("DeferredRegister<StructureProcessorType<?>>", "com.hbm_m.platform.legacy.worldgen.ProcessorRegister")
		replace("DeferredRegister.create(RefStrings.MODID, Registries.STRUCTURE_PROCESSOR)", "com.hbm_m.platform.legacy.worldgen.ProcessorRegister.create(RefStrings.MODID, Registries.STRUCTURE_PROCESSOR)")
		replace("RegistrySupplier<StructureProcessorType<", "java.util.function.Supplier<StructureProcessorType<")
	}
	// Carver mit Block-Ausgabe gibt es nicht mehr; die MapGen-Generatoren laufen als Feature (LegacyMapGenCarver).
	replacements.string(is26, "!mc26_carver") {
		replace("net.minecraft.world.level.levelgen.carver.CarverConfiguration", "com.hbm_m.platform.legacy.worldgen.CarverConfiguration")
	}
	// ChunkPos ist ein Record: x/z nur noch als Accessor (Space-Marker für die Rückrichtung).
	replacements.regex(is26, "!mc26_chunkpos_xz") {
		replace("""\b(getPos|chunkPosition|chunkPos)\(\)\.([xz])\b(?!\s*\()""", """$1().$2( )""", """\b(getPos|chunkPosition|chunkPos)\(\)\.([xz])\( \)""", """$1().$2""")
	}
	// ChunkAccess#setBlockState(pos, state, boolean isMoving) -> (pos, state, int flags) (Marker: Leerzeichen).
	replacements.regex(is26, "!mc26_chunk_set_block") {
		replace("""\bchunk\.setBlockState\((\w+), (\w+), false\)""", """chunk.setBlockState($1, $2, 0 )""", """\bchunk\.setBlockState\((\w+), (\w+), 0 \)""", """chunk.setBlockState($1, $2, false)""")
	}
	// WorldData#worldGenOptions entfällt: die Weltgen-Einstellungen sind SavedData am Server.
	replacements.string(is26, "!mc26_worldgen_options") {
		replace(".getServer().getWorldData().worldGenOptions()", ".getServer().getWorldGenSettings().options()")
		replace("SharedConstants.getCurrentVersion().getDataVersion().getVersion()", "SharedConstants.getCurrentVersion().dataVersion().version()")
	}
	// BiomeSource#getNoiseBiome(…, Sampler) entfällt: GenerationContext#biomeResolver bzw. createUncachedResolver.
	replacements.regex(is26, "!mc26_climate_sampler") {
		replace("""\b(\w+)\.biomeSource\(\)\.getNoiseBiome\((QuartPos\.fromBlock\(\w+\), QuartPos\.fromBlock\(\w+\), QuartPos\.fromBlock\(\w+\)), \1\.randomState\(\)\.sampler\(\)\)""", """$1.biomeResolver().getNoiseBiome($2)""", """\b(\w+)\.biomeResolver\(\)\.getNoiseBiome\((QuartPos\.fromBlock\(\w+\), QuartPos\.fromBlock\(\w+\), QuartPos\.fromBlock\(\w+\))\)""", """$1.biomeSource().getNoiseBiome($2, $1.randomState().sampler())""")
		replace("""\.getBiomeSource\(\)\.getNoiseBiome\((QuartPos\.fromBlock\(\w+\), QuartPos\.fromBlock\(\w+\), QuartPos\.fromBlock\(\w+\)), randomState\.sampler\(\)\)""", """.getBiomeSource().createUncachedResolver(randomState).getNoiseBiome($1)""", """\.getBiomeSource\(\)\.createUncachedResolver\(randomState\)\.getNoiseBiome\((QuartPos\.fromBlock\(\w+\), QuartPos\.fromBlock\(\w+\), QuartPos\.fromBlock\(\w+\))\)""", """.getBiomeSource().getNoiseBiome($1, randomState.sampler())""")
	}
	// Entity#noCulling entfällt (Renderer fragt affectedByCulling), hurtMarked heißt needsSync.
	replacements.regex(is26, "!mc26_no_culling") {
		replace("""\b(\w+)\.noCulling\s*=\s*(true|false);""", """$1.hbm_mSetNoCulling($2);""", """\b(\w+)\.hbm_mSetNoCulling\((true|false)\);""", """$1.noCulling = $2;""")
	}
	replacements.regex(is26, "!mc26_hurt_marked") {
		replace("""\b(\w+)\.hurtMarked\s*=\s*true;""", """$1.needsSync  = true;""", """\b(\w+)\.needsSync  = true;""", """$1.hurtMarked = true;""")
	}
	// ----- Rendering: RenderType/CompositeState/RenderStateShard -> platform/legacy/client/render/RenderStateShard -----
	replacements.regex(is26, "!mc26_blendfactors_fq") {
		replace("""\bcom\.mojang\.(?:blaze3d\.platform|renderpearl\.backend\.opengl)\.GlStateManager\.(SourceFactor|DestFactor)\b""", """com.hbm_m.platform.legacy.client .LegacyRenderSystem.$1""", """\bcom\.hbm_m\.platform\.legacy\.client \.LegacyRenderSystem\.(SourceFactor|DestFactor)\b""", """com.mojang.blaze3d.platform.GlStateManager.$1""")
	}
	replacements.regex(is26, "!mc26_render_states_extends") {
		replace("""\bextends RenderType\b(?![\w.<])""", """extends com.hbm_m.platform.legacy.client.render.RenderStateShard""", """\bextends com\.hbm_m\.platform\.legacy\.client\.render\.RenderStateShard\b""", """extends RenderType""")
	}
	replacements.string(is26, "!mc26_render_states") {
		replace("RenderType.CompositeState", "com.hbm_m.platform.legacy.client.render.RenderStateShard.CompositeState")
		replace("net.minecraft.client.renderer.RenderStateShard", "com.hbm_m.platform.legacy.client.render.RenderStateShard")
	}
	replacements.regex(is26, "!mc26_render_states_shader") {
		replace("""\bnew (?:RenderStateShard\.)?ShaderStateShard\(GameRenderer::(\w+)\)""", """com.hbm_m.platform.legacy.client.render.RenderStateShard.ShaderStateShard.vanilla("$1")""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.RenderStateShard\.ShaderStateShard\.vanilla\("(\w+)"\)""", """new RenderStateShard.ShaderStateShard(GameRenderer::$1)""")
	}
	// Mod-Shader (Nucleus) über rohes OpenGL: platform/legacy/client/render/ShaderInstance + Uniform.
	replacements.string(is26, "!mc26_shader_instance") {
		replace("net.minecraft.client.renderer.ShaderInstance", "com.hbm_m.platform.legacy.client.render.ShaderInstance")
		replace("com.mojang.blaze3d.shaders.Uniform", "com.hbm_m.platform.legacy.client.render.Uniform")
	}
	// Item-Rendering: BEWLR + IClientItemExtensions#getCustomRenderer -> platform/legacy/client/item (SpecialModelRenderer).
	replacements.regex(is26, "!mc26_bewlr") {
		replace("""\bnet\.minecraft\.client\.renderer\.BlockEntityWithoutLevelRenderer\b""", """com.hbm_m.platform.legacy.client.item.BlockEntityWithoutLevelRenderer""", """\bcom\.hbm_m\.platform\.legacy\.client\.item\.BlockEntityWithoutLevelRenderer\b""", """net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer""")
	}
	replacements.regex(is26, "!mc26_client_item_extensions") {
		replace("""\bnet\.neoforged\.neoforge\.client\.extensions\.common\.IClientItemExtensions\b""", """com.hbm_m.platform.legacy.client.item.IClientItemExtensions""", """\bcom\.hbm_m\.platform\.legacy\.client\.item\.IClientItemExtensions\b""", """net.neoforged.neoforge.client.extensions.common.IClientItemExtensions""")
	}
	replacements.regex(is26, "!mc26_item_renderer") {
		replace("""\b((?:net\.minecraft\.client\.)?Minecraft\.getInstance\(\)|this\.minecraft|minecraft|mc|ctx|context)\.getItemRenderer\(\)""", """com.hbm_m.platform.legacy.client.item.ItemRenderer.INSTANCE""", """\bcom\.hbm_m\.platform\.legacy\.client\.item\.ItemRenderer\.INSTANCE""", """Minecraft.getInstance().getItemRenderer()""")
	}
	replacements.regex(is26, "!mc26_item_renderer_type") {
		replace("""\bnet\.minecraft\.client\.renderer\.entity\.ItemRenderer\b""", """com.hbm_m.platform.legacy.client.item.ItemRenderer""", """\bcom\.hbm_m\.platform\.legacy\.client\.item\.ItemRenderer\b(?!\.INSTANCE)""", """net.minecraft.client.renderer.entity.ItemRenderer""")
	}
	replacements.regex(is26, "!mc26_item_properties") {
		replace("""\bnet\.minecraft\.client\.renderer\.item\.ItemProperties\b""", """com.hbm_m.platform.legacy.client.item.ItemProperties""", """\bcom\.hbm_m\.platform\.legacy\.client\.item\.ItemProperties\b""", """net.minecraft.client.renderer.item.ItemProperties""")
	}
	replacements.regex(is26, "!mc26_item_colors") {
		replace("""(?<![\w.])ColorHandlerRegistry\.registerItemColors\(""", """com.hbm_m.platform.legacy.client.item.ItemColors.registerItemColors(""", """\bcom\.hbm_m\.platform\.legacy\.client\.item\.ItemColors\.registerItemColors\(""", """ColorHandlerRegistry.registerItemColors(""")
	}
	// Client-APIs, die verschoben/umgebaut wurden.
	replacements.regex(is26, "!mc26_main_render_target") {
		replace("""\b(Minecraft\.getInstance\(\)|this\.minecraft|minecraft|mc)\.getMainRenderTarget\(\)""", """$1.gameRenderer.mainRenderTarget( )""", """\.gameRenderer\.mainRenderTarget\( \)""", """.getMainRenderTarget()""")
	}
	replacements.regex(is26, "!mc26_render_buffers") {
		// Zuerst: renderBuffers().bufferSource() -> aufzeichnender Legacy-Puffer (gleiche Regel, damit die Reihenfolge feststeht).
		replace("""\b(Minecraft\.getInstance\(\)|this\.minecraft|minecraft|mc)\.renderBuffers\(\)\.bufferSource\(\)""", """com.hbm_m.platform.legacy.client.LegacyClient.bufferSource($1)""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.bufferSource\(([^()]*(?:\(\))?)\)""", """$1.renderBuffers().bufferSource()""")
		replace("""\b(Minecraft\.getInstance\(\)|this\.minecraft|minecraft|mc)\.renderBuffers\(\)""", """$1.gameRenderer.renderBuffers( )""", """\.gameRenderer\.renderBuffers\( \)""", """.renderBuffers()""")
	}
	replacements.regex(is26, "!mc26_texture_atlas") {
		// \s* erlaubt den Zeilenumbruch vor .getTextureAtlas( (Methodenketten).
		replace("""\b((?:net\.minecraft\.client\.)?Minecraft\.getInstance\(\)|this\.minecraft|minecraft|mc)\s*\.getTextureAtlas\(""", """com.hbm_m.platform.legacy.client.LegacyClient.getTextureAtlas(""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.getTextureAtlas\(""", """Minecraft.getInstance().getTextureAtlas(""")
	}
	// Roher GL-Code (Nucleus/Iris/Frame-Capture): Framebuffer-ID-Hook, typisierter Shader-Zugriff.
	replacements.regex(is26, "!mc26_raw_gl") {
		replace("""\.frameBufferId\b""", """.hbm_mFrameBufferId()""", """\.hbm_mFrameBufferId\(\)""", """.frameBufferId""")
		replace("""\bentityRenderDispatcher\.cameraOrientation\(\)""", """net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera( ).rotation()""", """\bnet\.minecraft\.client\.Minecraft\.getInstance\(\)\.gameRenderer\.mainCamera\( \)\.rotation\(\)""", """entityRenderDispatcher.cameraOrientation()""")
		replace("""\bnew ClickEvent\(ClickEvent\.Action\.OPEN_FILE, """, """new ClickEvent.OpenFile(""", """\bnew ClickEvent\.OpenFile\(""", """new ClickEvent(ClickEvent.Action.OPEN_FILE, """)
		replace("""\.apply\(leftHand, (ps|poseStack|pose)\)""", """.apply(leftHand, $1.last())""", """\.apply\(leftHand, (ps|poseStack|pose)\.last\(\)\)""", """.apply(leftHand, $1)""")
		replace("""\b(ShaderInstance \w+ = |\w+ = |\(ShaderInstance\) )(com\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem\s?)\.getShader\(\)""", """$1$2.getShaderInstance()""", """\b(ShaderInstance \w+ = |\w+ = |\(ShaderInstance\) )(com\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem\s?)\.getShaderInstance\(\)""", """$1$2.getShader()""")
	}
	// Restfehler Runde 14: GUI-Pose-Variablen, BER-Lookup-Cast, DynamicTexture-Label, GlStateManager._colorMask.
	replacements.regex(is26, "!mc26_misc14") {
		replace("""\bPoseStack (\w+) = com\.hbm_m\.platform\.legacy\.client\.GuiCompat\.pose\(""", """com.hbm_m.platform.legacy.client.GuiCompat.Pose $1 = com.hbm_m.platform.legacy.client.GuiCompat.pose(""", """\bcom\.hbm_m\.platform\.legacy\.client\.GuiCompat\.Pose (\w+) = com\.hbm_m\.platform\.legacy\.client\.GuiCompat\.pose\(""", """PoseStack $1 = com.hbm_m.platform.legacy.client.GuiCompat.pose(""")
		replace("""(\bcom\.hbm_m\.platform\.legacy\.client\.LegacyBer<(\w+)> \w+ = )(\w+\.getRenderer\()""", """$1(com.hbm_m.platform.legacy.client.LegacyBer<$2>) (Object) $3""", """(\bcom\.hbm_m\.platform\.legacy\.client\.LegacyBer<(\w+)> \w+ = )\(com\.hbm_m\.platform\.legacy\.client\.LegacyBer<\w+>\) \(Object\) (\w+\.getRenderer\()""", """$1$3""")
		replace("""\bnew DynamicTexture\(""", """new DynamicTexture(() -> "hbm_m_dynamic", """, """\bnew DynamicTexture\(\(\) -> "hbm_m_dynamic", """, """new DynamicTexture(""")
		replace("""\.isInstantenous\(\)""", """.isInstantaneous()""", """\.isInstantaneous\(\)""", """.isInstantenous()""")
		replace("""\bGlStateManager\._colorMask\(""", """com.hbm_m.platform.legacy.client.LegacyRenderSystem.colorMask(""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem\.colorMask\(""", """GlStateManager._colorMask(""")
	}
	// Restfehler Runde 13: hurt() als Bedingung, ListTag-Indexzugriffe, onDestroyedByPlayer(+Werkzeug), Staubpartikel, NBT-contains.
	// Leave super.hurt to mc26_hurt_super. hurtOrSimulate dispatches back to this.hurtServer.
	replacements.regex(is26, "!mc26_misc13") {
		replace("""(\bif \(!?|\breturn |[=&|] )(?!super\.hurt\()((?:\w+(?:\(\))?\.)*\w+(?:\(\))?)\.hurt\(""", """$1$2.hurtOrSimulate(""", """(\bif \(!?|\breturn |[=&|] )((?:\w+(?:\(\))?\.)*\w+(?:\(\))?)\.hurtOrSimulate\(""", """$1$2.hurt(""")
		// Nur NBT-Listen (pos/list/…Tag); z. B. fastutil-Listen („values") haben ein echtes getInt(int).
		replace("""\b(pos|list|\w+Tag)\.getInt\((\d+)\)""", """$1.getIntOr($2, 0)""", """\b(pos|list|\w+Tag)\.getIntOr\((\d+), 0\)""", """$1.getInt($2)""")
		replace("""\b(pos|list|\w+Tag)\.getDouble\((\d+)\)""", """$1.getDoubleOr($2, 0.0)""", """\b(pos|list|\w+Tag)\.getDoubleOr\((\d+), 0\.0\)""", """$1.getDouble($2)""")
		replace("""(\bboolean onDestroyedByPlayer\(BlockState \w+, Level \w+, BlockPos \w+, Player \w+, )""", """$1net.minecraft.world.item.ItemStack hbm_mTool, """, """(\bboolean onDestroyedByPlayer\(BlockState \w+, Level \w+, BlockPos \w+, Player \w+, )net\.minecraft\.world\.item\.ItemStack hbm_mTool, """, """$1""")
		replace("""\bsuper\.onDestroyedByPlayer\((\w+), (\w+), (\w+), (\w+), """, """super.onDestroyedByPlayer($1, $2, $3, $4, $4.getMainHandItem(), """, """\bsuper\.onDestroyedByPlayer\((\w+), (\w+), (\w+), (\w+), \w+\.getMainHandItem\(\), """, """super.onDestroyedByPlayer($1, $2, $3, $4, """)
		replace("""\b(?!super\b)(\w+)\.onDestroyedByPlayer\((\w+), (\w+), (\w+), """, """$1.onDestroyedByPlayer($2, $3, $4, $4.getMainHandItem(), """, """\b(?!super\b)(\w+)\.onDestroyedByPlayer\((\w+), (\w+), (\w+), \w+\.getMainHandItem\(\), """, """$1.onDestroyedByPlayer($2, $3, $4, """)
		replace("""\bnew (?:net\.minecraft\.core\.particles\.)?DustParticleOptions\(new (?:org\.joml\.)?Vector3f\(([^()]*)\), """, """new net.minecraft.core.particles.DustParticleOptions(net.minecraft.util.ARGB.colorFromFloat(1.0F, $1), """, """\bnew net\.minecraft\.core\.particles\.DustParticleOptions\(net\.minecraft\.util\.ARGB\.colorFromFloat\(1\.0F, ([^()]*)\), """, """new DustParticleOptions(new Vector3f($1), """)
		replace("""\.contains\(([^,()]+), (?:net\.minecraft\.nbt\.)?(?:CompoundTag|Tag)\.TAG_(\w+)\)""", """.contains( $1)""", """\.contains\( ([^,()]+)\)""", """.contains($1, net.minecraft.nbt.Tag.TAG_COMPOUND)""")
	}
	// Widgets (EditBox, Listen, Buttons): render(g, mx, my, pt) heißt in 26.x extractRenderState (Renderable).
	replacements.regex(is26, "!mc26_widget_render") {
		replace("""(?<![\w.])((?:this\.)?(?!super\b)[a-z]\w*(?:\[\w+\])?)\.render\((g|graphics|guiGraphics), (\w+), (\w+), (\w+)\)""", """$1.extractRenderState($2, $3, $4, $5)""", """(?<![\w.])((?:this\.)?(?!super\b)[a-z]\w*(?:\[\w+\])?)\.extractRenderState\((g|graphics|guiGraphics), (\w+), (\w+), (\w+)\)""", """$1.render($2, $3, $4, $5)""")
	}
	// Mixin-Ziele auf Screen#render(GuiGraphics,int,int,float): heißt in 26.x extractRenderState(GuiGraphicsExtractor,...)
	// (z. B. LoadingScreenTipMixin auf LevelLoadingScreen/ConnectScreen).
	replacements.regex(is26, "!mc26_mixin_screen_render") {
		replace("""method = "render\(Lnet/minecraft/client/gui/GuiGraphics(?:Extractor)?;IIF\)V"""", """method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"""", """method = "extractRenderState\(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF\)V"""", """method = "render(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"""")
		// GameRenderer#getNightVisionScale -> nightVisionScale (gleiche Signatur, statisch) - GameRendererMixin.
		replace("""method = "getNightVisionScale\(""", """method = "nightVisionScale(""", """method = "nightVisionScale\(""", """method = "getNightVisionScale(""")
		// Kamera-Zoom (getMaxZoom) wird in 26.x aus Camera#alignWithEntity statt #setup aufgerufen - CameraMixin.
		replace("""method = "setup", (at = @At\(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom)""", """method = "alignWithEntity", $1""", """method = "alignWithEntity", (at = @At\(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom)""", """method = "setup", $1""")
		// NeoForge 26.x: ClientPayloadHandler liegt jetzt in client.network (gleiche Methoden) - MixinClientPayloadHandlerMissingTile/Invoker.
		replace("""net\.neoforged\.neoforge\.network\.handlers\.ClientPayloadHandler""", """net.neoforged.neoforge.client.network.ClientPayloadHandler""", """net\.neoforged\.neoforge\.client\.network\.ClientPayloadHandler""", """net.neoforged.neoforge.network.handlers.ClientPayloadHandler""")
		replace("""Lnet/neoforged/neoforge/network/handlers/ClientPayloadHandler;""", """Lnet/neoforged/neoforge/client/network/ClientPayloadHandler;""", """Lnet/neoforged/neoforge/client/network/ClientPayloadHandler;""", """Lnet/neoforged/neoforge/network/handlers/ClientPayloadHandler;""")
	}
	// StructureProcessor#processBlock: 26.x übergibt statt (original, current) die Original-Position + current.
	// "original" wird aus Position und aktuellem Zustand nachgebaut (Original-Zustand gibt es nicht mehr; Näherung).
	replacements.regex(is26, "!mc26_process_block") {
		replace("""\bprocessBlock\(\s*LevelReader (\w+),\s*BlockPos (\w+),\s*BlockPos (\w+),\s*(?:StructureTemplate\.)?StructureBlockInfo (\w+),\s*(?:StructureTemplate\.)?StructureBlockInfo (\w+),\s*StructurePlaceSettings (\w+)\s*\)\s*\{""", """processBlock(LevelReader $1, BlockPos $2, BlockPos $3, BlockPos hbm_mOriginalPos, net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo $5, StructurePlaceSettings $6) { net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo $4 = new net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo(hbm_mOriginalPos, $5.state(), $5.nbt());""", """\bprocessBlock\(LevelReader (\w+), BlockPos (\w+), BlockPos (\w+), BlockPos hbm_mOriginalPos, net\.minecraft\.world\.level\.levelgen\.structure\.templatesystem\.StructureTemplate\.StructureBlockInfo (\w+), StructurePlaceSettings (\w+)\) \{ net\.minecraft\.world\.level\.levelgen\.structure\.templatesystem\.StructureTemplate\.StructureBlockInfo (\w+) = [^;]*;""", """processBlock(LevelReader $1, BlockPos $2, BlockPos $3, StructureTemplate.StructureBlockInfo $6, StructureTemplate.StructureBlockInfo $4, StructurePlaceSettings $5) {""")
	}
	// Restfehler Runde 11: MobEffect#applyEffectTick(+ServerLevel), entfallene Overrides (Minecart-Typ, Effekt-Icons).
	replacements.regex(is26, "!mc26_misc11") {
		replace("""\bboolean applyEffectTick\(((?:@NotNull )?LivingEntity \w+), int (\w+)\)""", """boolean applyEffectTick(net.minecraft.server.level.ServerLevel hbm_mLevel, $1, int $2)""", """\bboolean applyEffectTick\(net\.minecraft\.server\.level\.ServerLevel hbm_mLevel, ((?:@NotNull )?LivingEntity \w+), int (\w+)\)""", """boolean applyEffectTick($1, int $2)""")
		replace("""\bsuper\.applyEffectTick\((\w+), (\w+)\)""", """super.applyEffectTick(hbm_mLevel, $1, $2)""", """\bsuper\.applyEffectTick\(hbm_mLevel, (\w+), (\w+)\)""", """super.applyEffectTick($1, $2)""")
		// Rückgabetyp gleich mit: AbstractMinecart.Type gibt es in 26.x nicht (Wert nur noch informativ).
		replace("""@Override(\s+public (?:@NotNull )?)(?:AbstractMinecart\.)?Type( getMinecartType\(\))""", """@com.hbm_m.platform.legacy.LegacyOverride$1Object$2""", """@com\.hbm_m\.platform\.legacy\.LegacyOverride(\s+public (?:@NotNull )?)Object( getMinecartType\(\))""", """@Override$1Type$2""")
		replace("""@Override(\s+public boolean render(?:InventoryIcon|GuiIcon)\()""", """@com.hbm_m.platform.legacy.LegacyOverride$1""", """@com\.hbm_m\.platform\.legacy\.LegacyOverride(\s+public boolean render(?:InventoryIcon|GuiIcon)\()""", """@Override$1""")
	}
	// JEI 26: getBackground ist kein Override mehr und wird nicht mehr gezeichnet -> @Override weg, draw() zeichnet ihn selbst.
	replacements.regex(is26, "!mc26_jei") {
		replace("""@Override(\s+(?:@SuppressWarnings\("removal"\)\s+)?public IDrawable getBackground\(\))""", """@com.hbm_m.platform.legacy.LegacyOverride$1""", """@com\.hbm_m\.platform\.legacy\.LegacyOverride(\s+(?:@SuppressWarnings\("removal"\)\s+)?public IDrawable getBackground\(\))""", """@Override$1""")
		// Der Treffer umfasst den Parametertyp, deshalb benennt die Regel GuiGraphics selbst um (sonst überlappt sie mit
		// der GuiGraphics-Umbenennung, und der Typ bliebe stehen).
		replace("""(public void draw\([\w<>.]+ \w+,\s*IRecipeSlotsView \w+,\s*)GuiGraphics(?:Extractor)?( (\w+),\s*double \w+,\s*double \w+\)\s*\{)""", """$1GuiGraphicsExtractor$2 com.hbm_m.platform.legacy.jei.LegacyJei.drawBackground(this, $3);""", """\{ com\.hbm_m\.platform\.legacy\.jei\.LegacyJei\.drawBackground\(this, \w+\);""", """{""")
	}
	// Restfehler Runde 10: Block-Overrides mit neuer Signatur (Knochenmehl + BonemealSource, Explosionen auf ServerLevel,
	// getLightBlock -> getLightDampening ohne Level/Position).
	replacements.regex(is26, "!mc26_block_overrides") {
		replace("""\bboolean isValidBonemealTarget\(LevelReader (\w+), BlockPos (\w+), BlockState (\w+)(?:, boolean \w+)?\)""", """boolean isValidBonemealTarget(LevelReader $1, BlockPos $2, BlockState $3, net.minecraft.world.level.block.BonemealSource hbm_mSource)""", """\bboolean isValidBonemealTarget\(LevelReader (\w+), BlockPos (\w+), BlockState (\w+), net\.minecraft\.world\.level\.block\.BonemealSource hbm_mSource\)""", """boolean isValidBonemealTarget(LevelReader $1, BlockPos $2, BlockState $3)""")
		replace("""\bboolean isBonemealSuccess\(Level (\w+), RandomSource (\w+), BlockPos (\w+), BlockState (\w+)\)""", """boolean isBonemealSuccess(Level $1, RandomSource $2, BlockPos $3, BlockState $4, net.minecraft.world.level.block.BonemealSource hbm_mSource)""", """\bboolean isBonemealSuccess\(Level (\w+), RandomSource (\w+), BlockPos (\w+), BlockState (\w+), net\.minecraft\.world\.level\.block\.BonemealSource hbm_mSource\)""", """boolean isBonemealSuccess(Level $1, RandomSource $2, BlockPos $3, BlockState $4)""")
		replace("""\bvoid performBonemeal\(ServerLevel (\w+), RandomSource (\w+), BlockPos (\w+), BlockState (\w+)\)""", """void performBonemeal(ServerLevel $1, RandomSource $2, BlockPos $3, BlockState $4, net.minecraft.world.level.block.BonemealSource hbm_mSource)""", """\bvoid performBonemeal\(ServerLevel (\w+), RandomSource (\w+), BlockPos (\w+), BlockState (\w+), net\.minecraft\.world\.level\.block\.BonemealSource hbm_mSource\)""", """void performBonemeal(ServerLevel $1, RandomSource $2, BlockPos $3, BlockState $4)""")
		// Aufrufe (keine Deklarationen: dort steht der Rückgabetyp davor) bekommen BonemealSource.INTERACTION.
		replace("""(?<!boolean )\bisValidBonemealTarget\(((?:[^(),]|\([^()]*\))+, (?:[^(),]|\([^()]*\))+, (?:[^(),]|\([^()]*\))+)\)""", """isValidBonemealTarget($1, net.minecraft.world.level.block.BonemealSource.INTERACTION)""", """\bisValidBonemealTarget\(([^;]*?), net\.minecraft\.world\.level\.block\.BonemealSource\.INTERACTION\)""", """isValidBonemealTarget($1)""")
		replace("""(?<!boolean |void )\b(isBonemealSuccess|performBonemeal)\(((?:[^(),]|\([^()]*\))+, (?:[^(),]|\([^()]*\))+, (?:[^(),]|\([^()]*\))+, (?:[^(),]|\([^()]*\))+)\)""", """$1($2, net.minecraft.world.level.block.BonemealSource.INTERACTION)""", """\b(isBonemealSuccess|performBonemeal)\(([^;]*?), net\.minecraft\.world\.level\.block\.BonemealSource\.INTERACTION\)""", """$1($2)""")
		replace("""(\bvoid onBlockExploded\(BlockState \w+, )Level (\w+), """, """$1net.minecraft.server.level. ServerLevel $2, """, """(\bvoid onBlockExploded\(BlockState \w+, )net\.minecraft\.server\.level\. ServerLevel (\w+), """, """$1Level $2, """)
		replace("""\bvoid wasExploded\(Level (\w+), """, """void wasExploded(net.minecraft.server.level. ServerLevel $1, """, """\bvoid wasExploded\(net\.minecraft\.server\.level\. ServerLevel (\w+), """, """void wasExploded(Level $1, """)
		replace("""\bpublic int getLightBlock\(BlockState (\w+), BlockGetter (\w+), BlockPos (\w+)\) \{""", """protected int getLightDampening(BlockState $1) { net.minecraft.world.level.BlockGetter $2 = net.minecraft.world.level.EmptyBlockGetter.INSTANCE; net.minecraft.core.BlockPos $3 = net.minecraft.core.BlockPos.ZERO;""", """\bprotected int getLightDampening\(BlockState (\w+)\) \{ net\.minecraft\.world\.level\.BlockGetter (\w+) = net\.minecraft\.world\.level\.EmptyBlockGetter\.INSTANCE; net\.minecraft\.core\.BlockPos (\w+) = net\.minecraft\.core\.BlockPos\.ZERO;""", """public int getLightBlock(BlockState $1, BlockGetter $2, BlockPos $3) {""")
	}
	// Restfehler Runde 9: ResourceKey#identifier, Wasser/Regen, Spieler-Rechte, Profiler, TagParser, Unverwundbarkeit, Server.
	replacements.regex(is26, "!mc26_misc9") {
		replace("""\b(key|\w+Key|dimension\(\))\.location\(\)""", """$1.identifier()""", """\b(key|\w+Key|dimension\(\))\.identifier\(\)""", """$1.location()""")
		replace("""\.isInWaterRainOrBubble\(\)""", """.isInWaterOrRain( )""", """\.isInWaterOrRain\( \)""", """.isInWaterRainOrBubble()""")
		// (?<![\w.]) + optionales mc./minecraft.-Präfix: sonst wurde mc.player.hasPermissions(2) zu mc.com.hbm_m…
		replace("""(?<![\w.])((?:(?:mc|minecraft|Minecraft\.getInstance\(\))\.)?(?:player|serverPlayer|sp|p))\.hasPermissions\(([0-4]|(?:[A-Z]\w*\.)*[A-Z][A-Z0-9_]*)\)""", """com.hbm_m.platform.legacy.PermissionCompat.has($1, $2)""", """(?!)""", """$0""")
		replace("""(?<![\w.])this\.has(Shift|Control|Alt)Down\(\)""", """net.minecraft.client.Minecraft.getInstance().has$1Down()""", """(?!)""", """$0""")
		replace("""\b(level|world|this\.level\(\)|level\(\))\.getProfiler\(\)""", """net.minecraft.util.profiling. Profiler.get()""", """\bnet\.minecraft\.util\.profiling\. Profiler\.get\(\)""", """level.getProfiler()""")
		replace("""\bTagParser\.parseTag\(""", """TagParser.parseCompoundFully(""", """\bTagParser\.parseCompoundFully\(""", """TagParser.parseTag(""")
		replace("""\b(entity|item|this|e)\.setInvulnerable\(""", """$1.setPermanentlyInvulnerable(""", """\b(entity|item|this|e)\.setPermanentlyInvulnerable\(""", """$1.setInvulnerable(""")
		replace("""\b(player|serverPlayer|sp)\.getServer\(\)""", """$1.level() .getServer()""", """\b(player|serverPlayer|sp)\.level\(\) \.getServer\(\)""", """$1.getServer()""")
	}
	// Restfehler Runde 8: Uhrzeit, Sektionen, Explosion-Sicht, I18n, Log-Tag, Item-Beschreibung, Farbstoff.
	replacements.regex(is26, "!mc26_misc8") {
		replace("""\b(world|level|lvl|serverLevel|this\.level\(\)|level\(\))\.getDayTime\(\)""", """$1.getOverworldClockTime()""", """\b(world|level|lvl|serverLevel|this\.level\(\)|level\(\))\.getOverworldClockTime\(\)""", """$1.getDayTime()""")
		replace("""\.get(Min|Max)Section\(\)""", """.get$1SectionY()""", """\.get(Min|Max)SectionY\(\)""", """.get$1Section()""")
		replace("""(?:\bnet\.minecraft\.world\.level\.)?\bExplosion\.getSeenPercent\(""", """net.minecraft.world.level.ServerExplosion.getSeenPercent(""", """\bnet\.minecraft\.world\.level\.ServerExplosion\.getSeenPercent\(""", """Explosion.getSeenPercent(""")
		// Marker (Leerzeichen vor .has): der gemeinsame Code nutzt Language.getInstance().has( schon selbst; ohne Marker
		// würde die Rückrichtung ihn auf 1.21.1 zu I18n.exists machen.
		replace("""(?:\bnet\.minecraft\.client\.resources\.language\.)?\bI18n\.exists\(""", """net.minecraft.locale.Language.getInstance() .has(""", """\bnet\.minecraft\.locale\.Language\.getInstance\(\) \.has\(""", """I18n.exists(""")
		replace("""\bBlockTags\.LOGS_THAT_BURN\b""", """BlockTags .LOGS""", """\bBlockTags \.LOGS\b""", """BlockTags.LOGS_THAT_BURN""")
		// Über den Legacy-Hook getDescriptionId(ItemStack), damit Items mit eigener Stack-Beschreibung greifen.
		replace("""\b(stack|itemStack|heldStack|held|folderStack)\.getDescriptionId\(\)""", """$1.getItem().getDescriptionId($1)""", """\b(stack|itemStack|heldStack|held|folderStack)\.getItem\(\)\.getDescriptionId\(\1\)""", """$1.getDescriptionId()""")
		replace("""\bdye\.getDyeColor\(\)""", """new net.minecraft.world.item.ItemStack(dye).getOrDefault(net.minecraft.core.component.DataComponents.DYE, net.minecraft.world.item.DyeColor.WHITE)""", """\bnew net\.minecraft\.world\.item\.ItemStack\(dye\)\.getOrDefault\(net\.minecraft\.core\.component\.DataComponents\.DYE, net\.minecraft\.world\.item\.DyeColor\.WHITE\)""", """dye.getDyeColor()""")
	}
	// Restfehler Runde 7: PushReaction-Namen, hasImpulse -> needsSync, NativeImage#setPixelRGBA -> setPixelABGR.
	replacements.regex(is26, "!mc26_misc7") {
		replace("""\bPushReaction\.BLOCK\b""", """PushReaction.IMMOVEABLE""", """\bPushReaction\.IMMOVEABLE\b""", """PushReaction.BLOCK""")
		replace("""\bPushReaction\.DESTROY\b""", """PushReaction.POPPED""", """\bPushReaction\.POPPED\b""", """PushReaction.DESTROY""")
		replace("""\b(\w+)\.hasImpulse\b""", """$1.needsSync   """, """\b(\w+)\.needsSync   """, """$1.hasImpulse""")
		replace("""\b(\w+)\.setPixelRGBA\(""", """$1.setPixelABGR(""", """\b(\w+)\.setPixelABGR\(""", """$1.setPixelRGBA(""")
		// ShovelItem gibt es in 26.x nicht mehr (Werkzeug-Komponente); Prüfung über den Tag.
		replace("""\b(\w+)\.getItem\(\) instanceof ShovelItem\b""", """$1.is(net.minecraft.tags.ItemTags.SHOVELS)""", """\b(\w+)\.is\(net\.minecraft\.tags\.ItemTags\.SHOVELS\)""", """$1.getItem() instanceof ShovelItem""")
		replace("""\bimport net\.minecraft\.world\.item\.ShovelItem;""", """import net.minecraft.tags .ItemTags;""", """\bimport net\.minecraft\.tags \.ItemTags;""", """import net.minecraft.world.item.ShovelItem;""")
	}
	// Restfehler Runde 6: kill(ServerLevel), Holder-Sounds, getSkyDarken, InputConstants.isKeyDown(key), ThrowableItemProjectile.
	replacements.regex(is26, "!mc26_misc6") {
		replace("""(?<![\w.])((?:this\.)?)kill\(\);""", """if (this.level() instanceof net.minecraft.server.level.ServerLevel hbm_mKillLevel) $1kill(hbm_mKillLevel);""", """\bif \(this\.level\(\) instanceof net\.minecraft\.server\.level\.ServerLevel hbm_mKillLevel\) ((?:this\.)?)kill\(hbm_mKillLevel\);""", """$1kill();""")
		replace("""\bSoundEvents\.ITEM_BREAK\b(?!\.value\(\))""", """SoundEvents.ITEM_BREAK.value()""", """\bSoundEvents\.ITEM_BREAK\.value\(\)""", """SoundEvents.ITEM_BREAK""")
		replace("""\b(\w+)\.getSkyDarken\(([^()]+)\)""", """com.hbm_m.platform.legacy.LevelCompat.skyDarken($1, $2)""", """\bcom\.hbm_m\.platform\.legacy\.LevelCompat\.skyDarken\((\w+), ([^()]+)\)""", """$1.getSkyDarken($2)""")
		replace("""\bInputConstants\.isKeyDown\((?:[^,()]|\([^()]*\))+, """, """InputConstants.isKeyDown( """, """\bInputConstants\.isKeyDown\( """, """InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), """)
		replace("""\bsuper\((ModEntities\.(?!SHRAPNEL\b)\w+\.get\(\)), (thrower|shooter|owner), (level|world)\);""", """super($1, $2, $3, net.minecraft.world.item.ItemStack.EMPTY);""", """\bsuper\((ModEntities\.\w+\.get\(\)), (thrower|shooter|owner), (level|world), net\.minecraft\.world\.item\.ItemStack\.EMPTY\);""", """super($1, $2, $3);""")
	}
	// Restfehler Runde 5: KeyMapping-Kategorien, isViewBlocking (+AABB), FallingBlock#getDustColor, VertexConsumer#setLineWidth.
	replacements.regex(is26, "!mc26_misc5") {
		replace("""\bnew KeyMapping\(""", """com.hbm_m.platform.legacy.client.LegacyKeyMappings.create(""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyKeyMappings\.create\(""", """new KeyMapping(""")
		replace("""\.isViewBlocking\(\((\w+), (\w+), (\w+)\) ->""", """.isViewBlocking(($1, $2, $3, hbm_mBox) ->""", """\.isViewBlocking\(\((\w+), (\w+), (\w+), hbm_mBox\) ->""", """.isViewBlocking(($1, $2, $3) ->""")
		replace("""\bextends FallingBlock \{""", """extends FallingBlock { @Override public int getDustColor(net.minecraft.world.level.block.state.BlockState hbm_mState, net.minecraft.world.level.BlockGetter hbm_mLevel, net.minecraft.core.BlockPos hbm_mPos) { return -16777216; }""", """\bextends FallingBlock \{ @Override public int getDustColor\(net\.minecraft\.world\.level\.block\.state\.BlockState hbm_mState, net\.minecraft\.world\.level\.BlockGetter hbm_mLevel, net\.minecraft\.core\.BlockPos hbm_mPos\) \{ return -16777216; \}""", """extends FallingBlock {""")
		replace("""(\bimplements (?:com\.mojang\.blaze3d\.vertex\.)?VertexConsumer|\bnew (?:com\.mojang\.blaze3d\.vertex\.)?VertexConsumer\(\)) \{""", """$1 { @Override public com.mojang.blaze3d.vertex.VertexConsumer setLineWidth(float hbm_mLineWidth) { return this; }""", """(\bimplements (?:com\.mojang\.blaze3d\.vertex\.)?VertexConsumer|\bnew (?:com\.mojang\.blaze3d\.vertex\.)?VertexConsumer\(\)) \{ @Override public com\.mojang\.blaze3d\.vertex\.VertexConsumer setLineWidth\(float hbm_mLineWidth\) \{ return this; \}""", """$1 {""")
	}
	// options.graphicsMode() / GraphicsStatus -> Bridge-Enum über GraphicsPreset.
	replacements.regex(is26, "!mc26_graphics_status") {
		replace("""\bnet\.minecraft\.client\.GraphicsStatus\b""", """com.hbm_m.platform.legacy.client .GraphicsStatus""", """\bcom\.hbm_m\.platform\.legacy\.client \.GraphicsStatus\b""", """net.minecraft.client.GraphicsStatus""")
		replace("""\b(Minecraft\.getInstance\(\)|mc)\.options\.graphicsMode\(\)\.get\(\)""", """com.hbm_m.platform.legacy.client.GraphicsStatus.current($1)""", """\bcom\.hbm_m\.platform\.legacy\.client\.GraphicsStatus\.current\(([^()]*(?:\(\))?)\)""", """$1.options.graphicsMode().get()""")
	}
	// Entity-Overrides mit neuer Signatur; alte Parameter werden am Rumpfanfang aus den neuen abgeleitet (Marker hbm_m*).
	replacements.regex(is26, "!mc26_entity_overrides") {
		replace("""\bboolean causeFallDamage\(float (\w+), float (\w+), ((?:@NotNull )?DamageSource \w+)\) \{""", """boolean causeFallDamage(double hbm_mFall_$1, float $2, $3) { float $1 = (float) hbm_mFall_$1;""", """\bboolean causeFallDamage\(double hbm_mFall_(\w+), float (\w+), ((?:@NotNull )?DamageSource \w+)\) \{ float \w+ = \(float\) hbm_mFall_\w+;""", """boolean causeFallDamage(float $1, float $2, $3) {""")
		replace("""\bvoid lerpMotion\(double (\w+), double (\w+), double (\w+)\) \{""", """void lerpMotion(net.minecraft.world.phys.Vec3 hbm_mMotion) { double $1 = hbm_mMotion.x, $2 = hbm_mMotion.y, $3 = hbm_mMotion.z;""", """\bvoid lerpMotion\(net\.minecraft\.world\.phys\.Vec3 hbm_mMotion\) \{ double (\w+) = hbm_mMotion\.x, (\w+) = hbm_mMotion\.y, (\w+) = hbm_mMotion\.z;""", """void lerpMotion(double $1, double $2, double $3) {""")
		replace("""\bboolean doHurtTarget\(((?:@NotNull )?Entity \w+)\)""", """boolean doHurtTarget(net.minecraft.server.level.ServerLevel hbm_mLevel, $1)""", """\bboolean doHurtTarget\(net\.minecraft\.server\.level\.ServerLevel hbm_mLevel, ((?:@NotNull )?Entity \w+)\)""", """boolean doHurtTarget($1)""")
		replace("""\bsuper\.doHurtTarget\((\w+)\)""", """super.doHurtTarget(hbm_mLevel, $1)""", """\bsuper\.doHurtTarget\(hbm_mLevel, (\w+)\)""", """super.doHurtTarget($1)""")
		replace("""\bthis\.lerpMotion\((buf\.readDouble\(\)), (buf\.readDouble\(\)), (buf\.readDouble\(\))\)""", """this.lerpMotion(new net.minecraft.world.phys.Vec3($1, $2, $3))""", """\bthis\.lerpMotion\(new net\.minecraft\.world\.phys\.Vec3\((buf\.readDouble\(\)), (buf\.readDouble\(\)), (buf\.readDouble\(\))\)\)""", """this.lerpMotion($1, $2, $3)""")
		replace("""(?<![\w.])((?:this\.)?)doHurtTarget\((\w+)\);""", """$1doHurtTarget((net.minecraft.server.level.ServerLevel) this.level(), $2);""", """\b((?:this\.)?)doHurtTarget\(\(net\.minecraft\.server\.level\.ServerLevel\) this\.level\(\), (\w+)\);""", """$1doHurtTarget($2);""")
		replace("""\bboolean canBeCollidedWith\(\)""","""boolean canBeCollidedWith(net.minecraft.world.entity.Entity hbm_mOther)""", """\bboolean canBeCollidedWith\(net\.minecraft\.world\.entity\.Entity hbm_mOther\)""", """boolean canBeCollidedWith()""")
	}
	// Restfehler-Runde: Block-Renderer, Overlay-Setup, OSX-Flag, FQN-FMLEnvironment, modelManager.getMissingModel.
	replacements.regex(is26, "!mc26_block_renderer") {
		replace("""\b(?:(?:net\.minecraft\.client\.)?Minecraft\.getInstance\(\)|this\.minecraft|minecraft|mc)\.getBlockRenderer\(\)(?!\.getBlockModel\()""", """com.hbm_m.platform.legacy.client.render.BlockRenderDispatcher.INSTANCE""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.BlockRenderDispatcher\.INSTANCE\b""", """Minecraft.getInstance().getBlockRenderer()""")
		replace("""\b(?:context|ctx)\.getBlockRenderDispatcher\(\)""", """com.hbm_m.platform.legacy.client.render.BlockRenderDispatcher.INSTANCE """, """\bcom\.hbm_m\.platform\.legacy\.client\.render\.BlockRenderDispatcher\.INSTANCE """, """context.getBlockRenderDispatcher()""")
		replace("""\bnet\.minecraft\.client\.renderer\.block\.BlockRenderDispatcher\b""", """com.hbm_m.platform.legacy.client.render .BlockRenderDispatcher""", """\bcom\.hbm_m\.platform\.legacy\.client\.render \.BlockRenderDispatcher\b""", """net.minecraft.client.renderer.block.BlockRenderDispatcher""")
		replace("""\b((?:net\.minecraft\.client\.)?Minecraft\.getInstance\(\)|mc)\.gameRenderer\.overlayTexture\(\)\.(setupOverlayColor|teardownOverlayColor)\(\)""", """com.hbm_m.platform.legacy.client.LegacyClient.$2($1)""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.(setupOverlayColor|teardownOverlayColor)\(([^()]*(?:\(\))?)\)""", """$2.gameRenderer.overlayTexture().$1()""")
		replace("""\bMinecraft\.ON_OSX\b""", """(net.minecraft.util.Util.getPlatform() == net.minecraft.util.Util.OS.OSX)""", """\(net\.minecraft\.util\.Util\.getPlatform\(\) == net\.minecraft\.util\.Util\.OS\.OSX\)""", """Minecraft.ON_OSX""")
		replace("""\bnet\.(?:minecraftforge|neoforged)\.fml\.loading\.FMLEnvironment\.dist\b""", """net.neoforged.fml.loading.FMLEnvironment.getDist()""", """\bnet\.neoforged\.fml\.loading\.FMLEnvironment\.getDist\(\)""", """net.neoforged.fml.loading.FMLEnvironment.dist""")
		replace("""\bmodelManager\.getMissingModel\(\)""", """com.hbm_m.platform.legacy.client.model.LegacyModelMap.missingModelOf(modelManager)""", """\bcom\.hbm_m\.platform\.legacy\.client\.model\.LegacyModelMap\.missingModelOf\(modelManager\)""", """modelManager.getMissingModel()""")
	}
	replacements.regex(is26, "!mc26_lighting") {
		replace("""(?:(?<![\w.])|\bcom\.mojang\.blaze3d\.platform\.)Lighting\.(setupFor3DItems|setupForFlatItems|setupForEntityInInventory|setupLevel)\(\)""", """com.hbm_m.platform.legacy.client.LegacyClient.$1()""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.(setupFor3DItems|setupForFlatItems|setupForEntityInInventory|setupLevel)\(\)""", """Lighting.$1()""")
	}
	replacements.regex(is26, "!mc26_fml_dist") {
		replace("""\bFMLEnvironment\.dist\b""", """FMLEnvironment.getDist()""", """\bFMLEnvironment\.getDist\(\)""", """FMLEnvironment.dist""")
	}
	// Options.hideGui -> Hud#isHidden (nur Lesezugriffe im Quelltext).
	replacements.regex(is26, "!mc26_hide_gui") {
		replace("""\b(Minecraft\.getInstance\(\)|minecraft|mc)\.options\.hideGui\b""", """$1.gui.hud.isHidden()""", """\.gui\.hud\.isHidden\(\)""", """.options.hideGui""")
	}
	// NeoForge Gui.leftHeight/rightHeight liegen in 26.x auf Gui.hud.
	replacements.regex(is26, "!mc26_gui_height") {
		replace("""\bgui\.(leftHeight|rightHeight)\b""", """gui.hud.$1""", """\bgui\.hud\.(leftHeight|rightHeight)\b""", """gui.$1""")
	}
	// Inventory.armor -> LegacyInventoryHooks#hbm_mArmor (Rüstung liegt in 26.x in EntityEquipment).
	replacements.regex(is26, "!mc26_inventory_armor") {
		replace("""\b(getInventory\(\)|inv|inventory)\.armor\b""", """$1.hbm_mArmor()""", """\.hbm_mArmor\(\)""", """.armor""")
	}
	// Entity#isInvulnerableTo(DamageSource) gibt es in 26.x nur noch als isInvulnerableToBase (LivingEntity: +ServerLevel).
	replacements.regex(is26, "!mc26_invulnerable_to") {
		replace("""(?<![\w.])(?<!boolean )((?:this\.)?)isInvulnerableTo\((\w+)\)""", """$1isInvulnerableToBase($2)""", """\bisInvulnerableToBase\(""", """isInvulnerableTo(""")
	}
	// Registry#getHolderOrThrow -> HolderLookup#getOrThrow (Marker: Leerzeichen vor der Klammer).
	replacements.regex(is26, "!mc26_holder_or_throw") {
		replace("""\.getHolderOrThrow\(""", """.getOrThrow (""", """\.getOrThrow \(""", """.getHolderOrThrow(""")
		// Registry#getHolder(ResourceKey) -> get(ResourceKey) (Marker: zwei Leerzeichen).
		replace("""\.getHolder\(""", """.get  (""", """\.get  \(""", """.getHolder(""")
		replace("""\bResourceKey::location\b""", """ResourceKey::identifier""", """\bResourceKey::identifier\b""", """ResourceKey::location""")
	}
	// Font#drawInBatch (Welt-Text) -> LegacyFont (SubmitNodeCollector#submitText).
	replacements.regex(is26, "!mc26_draw_in_batch") {
		replace("""(?<![\w.])font\.drawInBatch\(""", """com.hbm_m.platform.legacy.client.LegacyFont.drawInBatch(font, """, """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyFont\.drawInBatch\(font, """, """font.drawInBatch(""")
	}
	// gameRenderer.lightTexture().turnOn/OffLightLayer() -> No-op (Lightmap kommt in 26.x aus der Pipeline).
	replacements.regex(is26, "!mc26_light_layer") {
		replace("""\b((?:net\.minecraft\.client\.)?Minecraft\.getInstance\(\)|mc)\.gameRenderer\.lightTexture\(\)\.(turnOnLightLayer|turnOffLightLayer)\(\)""", """com.hbm_m.platform.legacy.client.LegacyClient.$2($1)""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.(turnOnLightLayer|turnOffLightLayer)\(([^()]*(?:\(\))?)\)""", """$2.gameRenderer.lightTexture().$1()""")
	}
	// GameRules: Konstanten umbenannt, Abfrage nur noch auf dem ServerLevel (GameRuleCompat).
	replacements.regex(is26, "!mc26_game_rules") {
		replace("""\b((?:this\.)?level\(\)|world|level)\.getGameRules\(\)\.getBoolean\(""", """com.hbm_m.platform.legacy.GameRuleCompat.getBoolean($1, """, """\bcom\.hbm_m\.platform\.legacy\.GameRuleCompat\.getBoolean\(((?:this\.)?level\(\)|world|level), """, """$1.getGameRules().getBoolean(""")
		replace("""\bGameRules\.RULE_MOBGRIEFING\b""", """GameRules.MOB_GRIEFING""", """\bGameRules\.MOB_GRIEFING\b""", """GameRules.RULE_MOBGRIEFING""")
		replace("""\bGameRules\.RULE_DOMOBLOOT\b""", """GameRules.MOB_DROPS""", """\bGameRules\.MOB_DROPS\b""", """GameRules.RULE_DOMOBLOOT""")
		replace("""\bGameRules\.RULE_DAYLIGHT\b""", """GameRules.ADVANCE_TIME""", """\bGameRules\.ADVANCE_TIME\b""", """GameRules.RULE_DAYLIGHT""")
		replace("""\bGameRules\.RULE_WEATHER_CYCLE\b""", """GameRules.ADVANCE_WEATHER""", """\bGameRules\.ADVANCE_WEATHER\b""", """GameRules.RULE_WEATHER_CYCLE""")
		replace("""\bGameRules\.RULE_DOMOBSPAWNING\b""", """GameRules.SPAWN_MOBS""", """\bGameRules\.SPAWN_MOBS\b""", """GameRules.RULE_DOMOBSPAWNING""")
		replace("""\bGameRules\.RULE_DOFIRETICK\b""", """com.hbm_m.platform.legacy.GameRuleCompat.DO_FIRE_TICK""", """\bcom\.hbm_m\.platform\.legacy\.GameRuleCompat\.DO_FIRE_TICK\b""", """GameRules.RULE_DOFIRETICK""")
	}
	// Item#hurtEnemy ist in 26.x void -> alte boolean-Overrides als Hook (ItemLegacyHooksMixin ruft ihn auf).
	replacements.regex(is26, "!mc26_hurt_enemy") {
		replace("""\bboolean hurtEnemy\(""", """boolean hbm_mHurtEnemy(""", """\bboolean hbm_mHurtEnemy\(""", """boolean hurtEnemy(""")
	}
	// Entity#lerpTo gibt es in 26.x nicht mehr (InterpolationHandler) -> Hook in LegacyEntityHooks.
	replacements.regex(is26, "!mc26_lerp_to") {
		replace("""\bvoid lerpTo\(double\b""", """void hbm_mLerpTo(double""", """\bvoid hbm_mLerpTo\(double\b""", """void lerpTo(double""")
	}
	// Entity#interact(Player, InteractionHand) bekommt in 26.x die Trefferposition (Vec3) dazu.
	replacements.regex(is26, "!mc26_entity_interact") {
		replace("""(\bInteractionResult interact\((?:@NotNull )?(?:net\.minecraft\.world\.entity\.player\.)?Player \w+, (?:@NotNull )?(?:net\.minecraft\.world\.)?InteractionHand \w+)\)""", """$1, net.minecraft.world.phys.Vec3 hbm_mHitPos)""", """(\bInteractionResult interact\([^()]*InteractionHand \w+), net\.minecraft\.world\.phys\.Vec3 hbm_mHitPos\)""", """$1)""")
		replace("""\bsuper\.interact\((\w+), (\w+)\)""", """super.interact($1, $2, hbm_mHitPos)""", """\bsuper\.interact\((\w+), (\w+), hbm_mHitPos\)""", """super.interact($1, $2)""")
	}
	// CommandSourceStack#hasPermission(int) -> PermissionSet.
	replacements.regex(is26, "!mc26_has_permission") {
		// Stufe als Zahl oder als Konstante (DEFAULT_LEVEL, Commands.LEVEL_GAMEMASTERS …); kleingeschriebene Argumente
		// (z. B. IControlReceiver#hasPermission(player)) bleiben unberührt.
		replace("""(?<![\w.])(\w+)\.hasPermission\(([0-4]|(?:[A-Z]\w*\.)*[A-Z][A-Z0-9_]*)\)""","""com.hbm_m.platform.legacy.PermissionCompat.has($1, $2)""", """\bcom\.hbm_m\.platform\.legacy\.PermissionCompat\.has\((\w+), ([0-4]|(?:[A-Z]\w*\.)*[A-Z][A-Z0-9_]*)\)""", """$1.hasPermission($2)""")
	}
	replacements.regex(is26, "!mc26_registry_or_throw") {
		replace("""\bregistryAccess\(\)\.registryOrThrow\(""", """registryAccess().lookupOrThrow (""", """\bregistryAccess\(\)\.lookupOrThrow \(""", """registryAccess().registryOrThrow(""")
	}
	// Chunk-Layer-RenderTypes (in BERs als Puffer) -> Moving-Block-Typen.
	replacements.regex(is26, "!mc26_chunk_render_types") {
		replace("""(?<![\w.])RenderType\.(solid|cutout|cutoutMipped|translucent)\(\)""", """com.hbm_m.platform.legacy.client.render.LegacyRenderTypes.$1()""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.LegacyRenderTypes\.(solid|cutout|cutoutMipped|translucent)\(\)""", """RenderType.$1()""")
	}
	replacements.regex(is26, "!mc26_chunk_render_types_fq") {
		replace("""\bnet\.minecraft\.client\.renderer\.(?:rendertype\.)?RenderType\.(solid|cutout|cutoutMipped|translucent)\(\)""", """com.hbm_m.platform.legacy.client.render .LegacyRenderTypes.$1()""", """\bcom\.hbm_m\.platform\.legacy\.client\.render \.LegacyRenderTypes\.(solid|cutout|cutoutMipped|translucent)\(\)""", """net.minecraft.client.renderer.RenderType.$1()""")
	}
	// RenderLevelStageEvent ist in 26.x abstrakt (eine Unterklasse pro Stage) -> Brücke + LegacyStageDispatcher.
	replacements.string(is26, "!mc26_stage_event") {
		replace("import net.neoforged.neoforge.client.event.RenderLevelStageEvent;", "import com.hbm_m.platform.legacy.client.render.RenderLevelStageEvent;")
	}
	// Als Regex, nicht als String-Regel: eine String-Regel mit diesem Quelltext überlagert für 1.21.1 die
	// Forge->NeoForge-Umbenennung desselben Imports (Stonecutter wendet überlappende String-Regeln gemeinsam an).
	replacements.regex(is26, "!mc26_stage_event_forge") {
		replace("""\bimport net\.minecraftforge\.client\.event\.RenderLevelStageEvent;""", """import com.hbm_m.platform.legacy.client.render .RenderLevelStageEvent;""", """\bimport com\.hbm_m\.platform\.legacy\.client\.render \.RenderLevelStageEvent;""", """import net.minecraftforge.client.event.RenderLevelStageEvent;""")
	}
	replacements.regex(is26, "!mc26_stage_event_param") {
		replace("""\bnet\.(?:neoforged\.neoforge|minecraftforge)\.client\.event\.RenderLevelStageEvent(?=\.Stage\b| \w+\))""", """com.hbm_m.platform.legacy.client.render.RenderLevelStageEvent""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.RenderLevelStageEvent(?=\.Stage\b| \w+\))""", """net.neoforged.neoforge.client.event.RenderLevelStageEvent""")
	}
	replacements.regex(is26, "!mc26_stage_listener") {
		replace("""@(?:[\w.]+\.)?SubscribeEvent(\s*(?:\([^)]*\))?\s+public static void \w+\(\s*(?:[\w.]+\.)?RenderLevelStageEvent \w+\))""", """@com.hbm_m.platform.legacy.client.render.LegacyStageListener$1""", """@com\.hbm_m\.platform\.legacy\.client\.render\.LegacyStageListener""", """@SubscribeEvent""")
	}
	replacements.regex(is26, "!mc26_vertex_mode_fq") {
		replace("""\bcom\.mojang\.(?:blaze3d|renderpearl\.api)\.vertex\.VertexFormat\.Mode\b""", """com.hbm_m.platform.legacy.client.render .LegacyVertexMode""", """\bcom\.hbm_m\.platform\.legacy\.client\.render \.LegacyVertexMode\b""", """com.mojang.blaze3d.vertex.VertexFormat.Mode""")
	}
	replacements.regex(is26, "!mc26_vertex_mode") {
		replace("""(?<![\w.])VertexFormat\.Mode\b""", """com.hbm_m.platform.legacy.client.render.LegacyVertexMode""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.LegacyVertexMode\b""", """VertexFormat.Mode""")
	}
	// Widget-Eingaben mit alter Signatur (nicht super.*, das deckt LegacyScreen ab).
	replacements.regex(is26, "!mc26_widget_input") {
		replace("""(?<![\w.])((?:this\.)?(?!super\b)[a-z]\w*(?:\[\w+\])?)\.(keyPressed|keyReleased|charTyped|mouseClicked|mouseReleased)\((\w+), (\w+)((?:, \w+)?)\)""", """com.hbm_m.platform.legacy.client.InputCompat.$2($1, $3, $4$5)""", """\bcom\.hbm_m\.platform\.legacy\.client\.InputCompat\.(keyPressed|keyReleased|charTyped|mouseClicked|mouseReleased)\(((?:this\.)?\w+(?:\[\w+\])?), """, """$2.$1(""")
	}
	// Direction#getNormal heißt seit 1.21.2 getUnitVec3i (alle Aufrufe im Mod sind auf Direction).
	replacements.string(is26, "!mc26_direction_normal") {
		replace(".getNormal()", ".getUnitVec3i()")
	}
	// ChunkPos: einargumentige Konstruktoren entfallen, toLong heißt pack.
	replacements.regex(is26, "!mc26_chunkpos_ctor") {
		replace("""\bnew (?:net\.minecraft\.world\.level\.)?ChunkPos\(([^,()]*(?:\([^()]*\)[^,()]*)*)\)""", """com.hbm_m.platform.legacy.ChunkPosCompat.of($1)""", """\bcom\.hbm_m\.platform\.legacy\.ChunkPosCompat\.of\(""", """new ChunkPos(""")
	}
	replacements.regex(is26, "!mc26_chunkpos_tolong") {
		replace("""\.toLong\(\)""", """.pack( )""", """\.pack\( \)""", """.toLong()""")
	}
	replacements.string(is26, "!mc26_chunkpos_tolong_ref") {
		replace("ChunkPos::toLong", "ChunkPos::pack")
	}
	// Feld-Zugriffe, die in 26.x privat/geschützt sind.
	replacements.regex(is26, "!mc26_chunkpos_xz") {
		replace("""\b(getPos\(\)|getChunkPos\(\)|chunkPos|playerChunkPos|cpos)\.(x|z)\b(?![\w(])""", """$1.$2()""", """\b(getPos\(\)|getChunkPos\(\)|chunkPos|playerChunkPos|cpos)\.(x|z)\(\)""", """$1.$2""")
	}
	// Weitere ChunkPos-Variablennamen; Marker "x( )", damit die Rückrichtung echte x()-Aufrufe (Vec3) nicht trifft.
	replacements.regex(is26, "!mc26_chunkpos_xz2") {
		replace("""((?<![\w.])(?:pos|chunk|cp|pc|coord|coords|newCoord|startChunk|spawnChunk|playerChunk|minChunk|maxChunk|currentChunk)|(?<=\.)(?:getKey\(\)|chunkPosition\(\)))\.(x|z)\b(?![\w(])""", """$1.$2( )""", """((?<![\w.])(?:pos|chunk|cp|pc|coord|coords|newCoord|startChunk|spawnChunk|playerChunk|minChunk|maxChunk|currentChunk)|(?<=\.)(?:getKey\(\)|chunkPosition\(\)))\.(x|z)\( \)""", """$1.$2""")
	}
	replacements.regex(is26, "!mc26_level_random3") {
		replace("""\b(level\(\)|getLevel\(\)|serv|w)\.random\b(?!\s*=)""", """$1.getRandom()""", """(?!)""", """$0""")
	}
	replacements.regex(is26, "!mc26_inventory_items") {
		replace("""\b(getInventory\(\)|inv)\.items\b""", """$1.getNonEquipmentItems()""", """\b(getInventory\(\)|inv)\.getNonEquipmentItems\(\)""", """$1.items""")
	}
	replacements.regex(is26, "!mc26_inventory_selected") {
		replace("""\b(getInventory\(\)|inv)\.selected\b(?!\s*=[^=])""", """$1.getSelectedSlot()""", """\b(getInventory\(\)|inv)\.getSelectedSlot\(\)""", """$1.selected""")
	}
	replacements.regex(is26, "!mc26_invulnerable_set") {
		replace("""\b(\w+)\.invulnerableTime\s*=\s*([^;=][^;]*);""", """$1.setInvulnerableTime($2);""", """\b(\w+)\.setInvulnerableTime\(([^;]*)\);""", """$1.invulnerableTime = $2;""")
	}
	replacements.regex(is26, "!mc26_invulnerable_get") {
		replace("""\b(\w+)\.invulnerableTime\b(?!\s*=[^=])""", """$1.getInvulnerableTime()""", """\b(\w+)\.getInvulnerableTime\(\)""", """$1.invulnerableTime""")
	}
	// Direkte Entity-Unterklassen brauchen die neuen abstrakten Methoden (ValueInput/Output, hurtServer).
	replacements.regex(is26, "!mc26_legacy_entity") {
		// Zeilenende erlaubt: Stonecutter wendet Regex-Regeln zeilenweise an (Lookahead sieht die nächste Zeile nicht).
		replace("""\bextends Entity\b(?=\s*(?:\{|implements\b|//\?|$))""", """extends com.hbm_m.platform.legacy.LegacyEntity""", """\bextends com\.hbm_m\.platform\.legacy\.LegacyEntity\b""", """extends Entity""")
	}
	replacements.regex(is26, "!mc26_legacy_entity_fq") {
		replace("""\bextends net\.minecraft\.world\.entity\.Entity\b(?=\s*(?:\{|implements\b|//\?|$))""", """extends com.hbm_m.platform.legacy .LegacyEntity""", """\bextends com\.hbm_m\.platform\.legacy \.LegacyEntity\b""", """extends net.minecraft.world.entity.Entity""")
	}
	// Entity#hurt ist in 26.x final (void); überschrieben wird hurtServer(ServerLevel, DamageSource, float).
	// Der Level-Parameter heißt hbm_mLevel, damit super.hurt(...) im Rumpf mitgezogen werden kann.
	replacements.regex(is26, "!mc26_hurt_decl") {
		replace("""\bpublic boolean hurt\(((?:@NotNull )?(?:net\.minecraft\.world\.damagesource\.)?DamageSource) (\w+), float (\w+)\)""", """public boolean hurtServer(net.minecraft.server.level.ServerLevel hbm_mLevel, $1 $2, float $3)""", """\bpublic boolean hurtServer\(net\.minecraft\.server\.level\.ServerLevel hbm_mLevel, ([^,]+) (\w+), float (\w+)\)""", """public boolean hurt($1 $2, float $3)""")
	}
	replacements.regex(is26, "!mc26_hurt_super") {
		replace("""\bsuper\.hurt\(""", """super.hurtServer(hbm_mLevel, """, """\bsuper\.hurtServer\(hbm_mLevel, """, """super.hurt(""")
	}
	// Rezepte: RecipeSerializer ist in 26.x ein finaler Record (siehe PlatformRecipe/PlatformRecipeSerializer).
	replacements.regex(is26, "!mc26_recipe_serializer") {
		// Gruppe ((?:@NotNull )?) statt (@NotNull )?: eine nicht beteiligte Gruppe setzt Stonecutter als wörtliches "$1" ein.
		// Rückgabetyp Object: PlatformRecipe liefert einen PlatformRecipeSerializer, CustomRecipe einen Vanilla-Serializer.
		replace("""\bpublic ((?:@NotNull )?)(?:net\.minecraft\.world\.item\.crafting\.)?RecipeSerializer<\?> getSerializer\(\)""", """public $1Object getLegacySerializer()""", """\bpublic ((?:@NotNull )?)Object getLegacySerializer\(\)""", """public $1RecipeSerializer<?> getSerializer()""")
	}
	replacements.regex(is26, "!mc26_recipe_type") {
		replace("""\bpublic ((?:@NotNull )?)((?:net\.minecraft\.world\.item\.crafting\.)?)RecipeType<\?> getType\(\)""", """public $1$2RecipeType<?> getLegacyType()""", """\bpublic ((?:@NotNull )?)((?:net\.minecraft\.world\.item\.crafting\.)?)RecipeType<\?> getLegacyType\(\)""", """public $1$2RecipeType<?> getType()""")
	}
	// Rezeptzugriff: Level#getRecipeManager gibt es nicht mehr -> platform/legacy/recipe/RecipeManager (alte API).
	replacements.string(is26, "!mc26_recipe_manager_type") {
		replace("net.minecraft.world.item.crafting.RecipeManager", "com.hbm_m.platform.legacy.recipe.RecipeManager")
	}
	replacements.regex(is26, "!mc26_recipe_manager_of") {
		replace("""\b((?:\w+(?:\(\))?\.)*\w+(?:\(\))?)\.getRecipeManager\(\)""", """com.hbm_m.platform.legacy.recipe.RecipeManager.of($1)""", """\bcom\.hbm_m\.platform\.legacy\.recipe\.RecipeManager\.of\(((?:\w+(?:\(\))?\.)*\w+(?:\(\))?)\)""", """$1.getRecipeManager()""")
	}
	// Ingredient.of(TagKey/ItemStack/Stream<ItemStack>) und Ingredient.EMPTY gibt es nicht mehr -> IngredientCompat.
	replacements.regex(is26, "!mc26_ingredient_of") {
		replace("""(?<![\w.])Ingredient\.of\(""", """com.hbm_m.platform.legacy.IngredientCompat.of(""", """\bcom\.hbm_m\.platform\.legacy\.IngredientCompat\.of\(""", """Ingredient.of(""")
	}
	replacements.regex(is26, "!mc26_ingredient_of_fq") {
		replace("""\bnet\.minecraft\.world\.item\.crafting\.Ingredient\.of\(""", """com.hbm_m.platform.legacy.IngredientCompat .of(""", """\bcom\.hbm_m\.platform\.legacy\.IngredientCompat \.of\(""", """net.minecraft.world.item.crafting.Ingredient.of(""")
	}
	replacements.regex(is26, "!mc26_ingredient_empty") {
		replace("""(?<![\w.])Ingredient\.EMPTY\b""", """com.hbm_m.platform.legacy.IngredientCompat.EMPTY""", """\bcom\.hbm_m\.platform\.legacy\.IngredientCompat\.EMPTY\b""", """Ingredient.EMPTY""")
	}
	replacements.regex(is26, "!mc26_ingredient_empty_fq") {
		replace("""\bnet\.minecraft\.world\.item\.crafting\.Ingredient\.EMPTY\b""", """com.hbm_m.platform.legacy.IngredientCompat .EMPTY""", """\bcom\.hbm_m\.platform\.legacy\.IngredientCompat \.EMPTY\b""", """net.minecraft.world.item.crafting.Ingredient.EMPTY""")
	}
	// Eingabe/Fenster: GLFW gibt es nicht mehr (SDL3); Window#getWindow heißt handle.
	replacements.string(is26, "!mc26_glfw") {
		replace("import org.lwjgl.glfw.GLFW;", "import com.hbm_m.platform.legacy.client.GLFW;")
		replace("org.lwjgl.glfw.GLFW.", "com.hbm_m.platform.legacy.client.GLFW.")
		replace(".getWindow().getWindow()", ".getWindow().handle()")
	}
	// Mob#customServerAiStep bekommt in 26.x das ServerLevel (Muster wie mc26_hurt_*).
	replacements.regex(is26, "!mc26_server_ai_decl") {
		replace("""\bprotected void customServerAiStep\(\)""", """protected void customServerAiStep(net.minecraft.server.level.ServerLevel hbm_mLevel)""", """\bprotected void customServerAiStep\(net\.minecraft\.server\.level\.ServerLevel hbm_mLevel\)""", """protected void customServerAiStep()""")
	}
	replacements.regex(is26, "!mc26_server_ai_super") {
		replace("""\bsuper\.customServerAiStep\(\)""", """super.customServerAiStep(hbm_mLevel)""", """\bsuper\.customServerAiStep\(hbm_mLevel\)""", """super.customServerAiStep()""")
	}
	// EntityType#create(Level) braucht in 26.x einen EntitySpawnReason.
	replacements.regex(is26, "!mc26_entitytype_create") {
		// Lookbehind statt Präfix-Gruppe: der Präfix (EntityType.X) überlappt sonst mit der EntityTypes-Umbenennung.
		replace("""(?<=get\(\)|[A-Z0-9_]|\btype)\.create\((level|world|this\.level\(\)|level\(\)|serverLevel|lvl|sl|worldIn|pLevel|server|w|\w+\.level\(\)|\w+\.getLevel\(\))\)""", """.create($1, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED)""", """\.create\(([\w.()]+), net\.minecraft\.world\.entity\.EntitySpawnReason\.TRIGGERED\)""", """.create($1)""")
	}
	replacements.regex(is26, "!mc26_entitytypes_fq") {
		replace("""\bnet\.minecraft\.world\.entity\.EntityType\.([A-Z][A-Z0-9_]+)\b""", """net.minecraft.world.entity. EntityTypes.$1""", """\bnet\.minecraft\.world\.entity\. EntityTypes\.([A-Z][A-Z0-9_]+)\b""", """net.minecraft.world.entity.EntityType.$1""")
	}
	// ServerBossEvent bekommt in 26.x eine UUID als ersten Parameter.
	replacements.regex(is26, "!mc26_boss_event") {
		replace("""\bnew ((?:net\.minecraft\.server\.level\.)?)ServerBossEvent\(""", """new $1ServerBossEvent(java.util.UUID.randomUUID(), """, """\bnew ((?:net\.minecraft\.server\.level\.)?)ServerBossEvent\(java\.util\.UUID\.randomUUID\(\), """, """new $1ServerBossEvent(""")
	}
	// Rüstung: ArmorItem gibt es nicht mehr, ArmorMaterial ist ein Record im equipment-Paket.
	replacements.string(is26, "!mc26_armor") {
		replace("net.minecraft.world.item.ArmorItem", "com.hbm_m.platform.legacy.ArmorItem")
		replace("net.minecraft.world.item.ArmorMaterial", "net.minecraft.world.item.equipment.ArmorMaterial")
	}
	// Item#getDefaultAttributeModifiers() entfällt: die Standardwerte stehen in der Komponente des Items.
	// SoundEvent ist ein Record: getLocation() -> location().
	replacements.string(is26, "!mc26_armor_misc") {
		replace("super.getDefaultAttributeModifiers()", "this.components().getOrDefault(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY)")
		replace("soundEvent.getLocation()", "soundEvent.location()")
		replace(".isInWaterOrBubble()", ".isInWater( )")
	}
	// RenderSystem.getShader() als ShaderInstance (vor der Umbiegung auf LegacyRenderSystem; Marker: Leerzeichen).
	replacements.regex(is26, "!mc26_get_shader_instance") {
		replace("""\b(ShaderInstance \w+ = |previousShader = )(?:(?:com\.mojang\.blaze3d\.systems\.)?RenderSystem|com\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem ?)\.getShader\(\)""", """$1com.hbm_m.platform.legacy.client.LegacyRenderSystem .getShaderInstance( )""", """\b(ShaderInstance \w+ = |previousShader = )com\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem \.getShaderInstance\( \)""", """$1RenderSystem.getShader()""")
	}
	// ═════════ Restfehler-Durchgang (Runde 25) ═════════
	// Overrides von Methoden, die es in 26.x nicht mehr gibt (Signatur ohne Gegenstück, Verhalten entfällt) -> @LegacyOverride.
	replacements.regex(is26, "!mc26_gone_overrides") {
		val gone = listOf(
			"""EquipmentSlot getEquipmentSlot\(\)""", """boolean canConnectRedstone\(""", """float getRailMaxSpeed\(""",
			"""void onMinecartPass\(""", """void handleUpdateTag\(""", """void onDataPacket\(""", """void startOpen\(Player """,
			"""void stopOpen\(Player """, """void initializeClient\(@NotNull Consumer<IClientMobEffectExtensions>""",
			"""void activateMinecart\(int """, """Map<Player, Vec3> getHitPlayers\(""", """boolean isEnchantable\(""",
			"""void onCraftedBy\(ItemStack stack, Level """, """int getBurnTime\(ItemStack """, """int getEnchantmentValue\(\)""",
			"""boolean isValidRepairItem\(""", """float getShade\(""", """int getScrollbarPosition\(""",
			"""void renderListBackground\(""", """void renderListSeparators\(""")
		val sig = """((?:\s*@\w+(?:\("[^"]*"\))?)*\s+(?:public|protected) (?:@NotNull )?(?:${gone.joinToString("|")}))"""
		replace("""@Override$sig""", """@com.hbm_m.platform.legacy.LegacyOverride$1""", """@com\.hbm_m\.platform\.legacy\.LegacyOverride$sig""", """@Override$1""")
		// BlockEntity#getModelData liefert in 26.x NeoForges neues ModelData -> eigener Name für das alte.
		replace("""@Override(\s+)public ModelData getModelData\(\)""", """@com.hbm_m.platform.legacy.LegacyOverride$1public ModelData getLegacyModelData()""", """@com\.hbm_m\.platform\.legacy\.LegacyOverride(\s+)public ModelData getLegacyModelData\(\)""", """@Override$1public ModelData getModelData()""")
	}
	// Overrides mit 26er-Gegenstück: Signaturen umschreiben.
	replacements.regex(is26, "!mc26_changed_overrides") {
		replace("""\bpublic boolean isInvulnerableTo\(@NotNull DamageSource (\w+)\)""", """public boolean isInvulnerableTo(net.minecraft.server.level.ServerLevel hbm_mLevel, @NotNull DamageSource $1)""", """\bpublic boolean isInvulnerableTo\(net\.minecraft\.server\.level\.ServerLevel hbm_mLevel, @NotNull DamageSource (\w+)\)""", """public boolean isInvulnerableTo(@NotNull DamageSource $1)""")
		replace("""\bpublic void destroy\(@NotNull DamageSource (\w+)\)""", """public void destroy(net.minecraft.server.level.ServerLevel hbm_mLevel, @NotNull DamageSource $1)""", """\bpublic void destroy\(net\.minecraft\.server\.level\.ServerLevel hbm_mLevel, @NotNull DamageSource (\w+)\)""", """public void destroy(@NotNull DamageSource $1)""")
		replace("""\bsuper\.destroy\(source\);""", """super.destroy(hbm_mLevel, source);""", """\bsuper\.destroy\(hbm_mLevel, source\);""", """super.destroy(source);""")
		replace("""\bpublic void fillStackedContents\(StackedContents (\w+)\)""", """public void fillStackedContents(net.minecraft.world.entity.player.StackedItemContents $1)""", """\bpublic void fillStackedContents\(net\.minecraft\.world\.entity\.player\.StackedItemContents (\w+)\)""", """public void fillStackedContents(StackedContents $1)""")
		replace("""\bpublic int getMinBuildHeight\(\)""", """public int getMinY()""", """\bpublic int getMinY\(\)""", """public int getMinBuildHeight()""")
	}
	// Minecarts: Container-Konstruktor ohne Position, Typ als String.
	replacements.regex(is26, "!mc26_minecart") {
		replace("""\breturn Type\.(CHEST|RIDEABLE|TNT);""", """return "$1" ;""", """\breturn "(CHEST|RIDEABLE|TNT)" ;""", """return Type.$1;""")
		replace("""\bsuper\(type, x, y, z, world\);""", """super(type, world); this.setPos(x, y, z);""", """\bsuper\(type, world\); this\.setPos\(x, y, z\);""", """super(type, x, y, z, world);""")
	}
	replacements.string(is26, "!mc26_tooltip_component") {
		replace("implements ClientTooltipComponent {", "implements com.hbm_m.platform.legacy.client.LegacyClientTooltipComponent {")
	}
	// Sammelregeln für kleine API-Lücken -> platform/legacy/Compat26 (bzw. direkte 26er-Aufrufe).
	replacements.regex(is26, "!mc26_compat") {
		val c = "com.hbm_m.platform.legacy.Compat26"
		replace("""\bEntityType\.LIGHTNING_BOLT\b""", """net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT""", """\bnet\.minecraft\.world\.entity\.EntityTypes\.LIGHTNING_BOLT\b""", """EntityType.LIGHTNING_BOLT""")
		replace("""\b(\w+)\.walkDistO\b""", """$1.moveDist  """, """\b(\w+)\.moveDist  """, """$1.walkDistO""")
		replace("""\b(\w+)\.walkDist\b""", """$1.moveDist """, """\b(\w+)\.moveDist (?! )""", """$1.walkDist""")
		replace("""\b(entityplayer)\.o?[bB]ob\b""", """$c.bob($1)""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.bob\((\w+)\)""", """$1.bob""")
		replace("""\b(\w+)\.swinging = false;""", """$c.stopSwinging($1);""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.stopSwinging\((\w+)\);""", """$1.swinging = false;""")
		replace("""\bplayer\.getTags\(\)""", """player.entityTags( )""", """\bplayer\.entityTags\( \)""", """player.getTags()""")
		replace("""\.getLightBlock\((?:[^()]|\(\))*\)""", """.getLightDampening( )""", """\.getLightDampening\( \)""", """.getLightBlock(level, pos)""")
		replace("""\b(world|level)\.getMoonPhase\(\)""", """$c.moonPhase($1)""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.moonPhase\((\w+)\)""", """$1.getMoonPhase()""")
		replace("""\b((?:\w+\.)*\w+(?:\(\))?)\.dimensionType\(\)\.natural\(\)""", """$c.naturalDimension($1)""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.naturalDimension\(([\w.()]+)\)""", """$1.dimensionType().natural()""")
		replace("""\b((?:\w+\.)*\w+(?:\(\))?)\.dimensionType\(\)\.ultraWarm\(\)""", """$c.ultraWarm($1)""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.ultraWarm\(([\w.()]+)\)""", """$1.dimensionType().ultraWarm()""")
		replace("""\.placeItemBackInInventory\(((?:[^(),]|\([^()]*\))*)\)""", """.placeItemBackInInventory($1, net.minecraft.util.Prediction.PREDICTED)""", """\.placeItemBackInInventory\((.*?), net\.minecraft\.util\.Prediction\.PREDICTED\)""", """.placeItemBackInInventory($1)""")
		replace("""\.setNoRepair\(\)""", """.setNoCombineRepair()""", """\.setNoCombineRepair\(\)""", """.setNoRepair()""")
		replace("""\b(\w+)\.getCures\(\)\.clear\(\);""", """$c.clearCures($1);""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.clearCures\((\w+)\);""", """$1.getCures().clear();""")
		replace("""\bFogRenderer\.setupNoFog\(\)""", """$c.setupNoFog()""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.setupNoFog\(\)""", """FogRenderer.setupNoFog()""")
		replace("""\bAbstractFurnaceBlockEntity\.getFuel\(\)\.getOrDefault\(((?:[^(),]|\(\))*), 0\)""", """$c.fuelTime($1)""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.fuelTime\((.*?)\)""", """AbstractFurnaceBlockEntity.getFuel().getOrDefault($1, 0)""")
		replace("""\bAbstractFurnaceBlockEntity\.isFuel\(""", """$c.isFuel(""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.isFuel\(""", """AbstractFurnaceBlockEntity.isFuel(""")
		replace("""\btarget\.kill\(\);""", """target.kill((net.minecraft.server.level.ServerLevel) target.level());""", """\btarget\.kill\(\(net\.minecraft\.server\.level\.ServerLevel\) target\.level\(\)\);""", """target.kill();""")
	}
	// NBT-Zahlengetter mit zusammengesetzten Schlüsseln (Methodenaufrufe/Verkettung/Ternär) -> ...Or(key, 0).
	// Nur auf NBT-artigen Empfängern (fastutil-Maps haben ebenfalls getInt); Marker: Leerzeichen nach "Or(".
	replacements.regex(is26, "!mc26_nbt_getters_expr") {
		val recv = """(tag|nbt|StackNbt\.read\(\w+\)|\w+\.getCompoundOrEmpty\(\w+\))"""
		val arg = """((?:[^(),;]|\((?:[^()]|\([^()]*\))*\))*\((?:[^()]|\([^()]*\))*\)(?:[^(),;]|\((?:[^()]|\([^()]*\))*\))*|first \? \w+ : \w+|id)"""
		for ((type, def, defRe) in listOf(Triple("Int", "0", "0"), Triple("Double", "0.0D", """0\.0D"""), Triple("Float", "0.0F", """0\.0F"""), Triple("Byte", "(byte) 0", """\(byte\) 0"""))) {
			replace("""\b$recv\.get$type\($arg\)""", """$1.get${type}Or( $2, $def)""", """\b$recv\.get${type}Or\( (.*?), $defRe\)""", """$1.get$type($2)""")
		}
	}
	replacements.string(is26, "!mc26_highlight_event") {
		replace("net.neoforged.neoforge.client.event.RenderHighlightEvent", "com.hbm_m.platform.legacy.client.RenderHighlightEvent")
	}
	// Nebel: ViewportEvent.RenderFog ist in 26.x nicht mehr abbrechbar (Werte gelten direkt), FogShape entfällt.
	replacements.regex(is26, "!mc26_fog_event") {
		replace("""(event\.setFarPlaneDistance\([\w.]+\);)(\s+)event\.setCanceled\(true\);""", """$1$2event.setFarPlaneDistance(event.getFarPlaneDistance());""", """(event\.setFarPlaneDistance\([\w.]+\);)(\s+)event\.setFarPlaneDistance\(event\.getFarPlaneDistance\(\)\);""", """$1$2event.setCanceled(true);""")
		replace("""(\s+)// Original: GL_NV_fog_distance -> radialer Nebel(\s+)event\.setFogShape\(FogShape\.SPHERE\);(\s+)event\.setCanceled\(true\);""", """$1// Original: GL_NV_fog_distance -> radialer Nebel (26.x: kein FogShape mehr)""", """(?!)""", """$0""")
		replace("""\bimport com\.mojang\.blaze3d\.shaders\.FogShape;""", """import net.minecraft.client.renderer.fog.FogRenderer;""", """(?!)""", """$0""")
	}
	// Client-Events ohne 26er-Gegenstück (Tooltip-Rahmenfarbe, F3-Debugtext) -> Handler entfallen.
	replacements.regex(is26, "!mc26_gone_client_events") {
		replace("""(?s)@SubscribeEvent\s+public static void onTooltipColor\(net\.neoforged\.neoforge\.client\.event\.RenderTooltipEvent\.Color event\) \{.*?\r?\n    \}\r?\n""", "private static void onTooltipColor() { }\n", """(?!)""", """$0""")
		replace("""(?s)@SubscribeEvent\s+public static void onNucleusDebugText\(net\.neoforged\.neoforge\.client\.event\.CustomizeGuiOverlayEvent\.DebugText event\) \{.*?\r?\n    \}\r?\n""", "private static void onNucleusDebugText() { }\n", """(?!)""", """$0""")
	}
	// Chunk-Strahlung als Attachment: IAttachmentSerializer arbeitet in 26.x mit ValueInput/ValueOutput -> MapCodec über CompoundTag.
	replacements.regex(is26, "!mc26_chunk_radiation_attachment") {
		replace("""(?s)\.serialize\(new IAttachmentSerializer<CompoundTag, IChunkRadiation>\(\) \{.*?\r?\n            \}\)\.build\(\)""", """.serialize(CompoundTag.CODEC.fieldOf("data").xmap(hbm_mTag -> { ChunkRadiation hbm_mRad = new ChunkRadiation(); hbm_mRad.loadNBT(hbm_mTag); return (IChunkRadiation) hbm_mRad; }, hbm_mRad -> { CompoundTag hbm_mTag = new CompoundTag(); if (hbm_mRad instanceof ChunkRadiation hbm_mCr) return hbm_mCr.saveNBT(hbm_mTag); float hbm_mAmbient = hbm_mRad.getAmbientRadiation(); if (hbm_mAmbient > 1e-6F) hbm_mTag.putFloat(ChunkRadiation.NBT_KEY_AMBIENT, hbm_mAmbient); return hbm_mTag; })).build()""", """(?!)""", """$0""")
	}
	// BLOCK_ENTITY_DATA ist TypedEntityData statt CustomData -> Compat26.beData/setBlockEntityData.
	replacements.regex(is26, "!mc26_be_data") {
		replace("""\bnet\.minecraft\.world\.item\.component\.CustomData (\w+)(\s*)=(\s*)(\w+)\.get\(net\.minecraft\.core\.component\.DataComponents\.BLOCK_ENTITY_DATA\)""", """com.hbm_m.platform.legacy.Compat26.BeData $1$2=$3com.hbm_m.platform.legacy.Compat26.beData($4)""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.BeData (\w+)(\s*)=(\s*)com\.hbm_m\.platform\.legacy\.Compat26\.beData\((\w+)\)""", """net.minecraft.world.item.component.CustomData $1$2=$3$4.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA)""")
		replace("""\b(\w+)\.set\(net\.minecraft\.core\.component\.DataComponents\.BLOCK_ENTITY_DATA,\s*net\.minecraft\.world\.item\.component\.CustomData\.of\((\w+)\)\);""", """com.hbm_m.platform.legacy.Compat26.setBlockEntityData($1, $2);""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.setBlockEntityData\((\w+), (\w+)\);""", """$1.set(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA, net.minecraft.world.item.component.CustomData.of($2));""")
	}
	// Eindeutige Einzelaufrufe mit 26er-Gegenstück.
	replacements.string(is26, "!mc26_rest_strings") {
		replace("TntBlock.explode(world, pos);", "TntBlock.prime(world, pos);")
		replace("wasExploded(world, pos, null);", "wasExploded((net.minecraft.server.level.ServerLevel) world, pos, null);")
		replace("biome.coldEnoughToSnow(pos)", "biome.coldEnoughToSnow(pos, 63)")
		replace("valueTag.getAsString() : valueTag.toString()", "valueTag.asString().orElse(\"\") : valueTag.toString()")
		replace("import net.minecraft.world.level.block.DeadBushBlock;", "import net.minecraft.world.level.block.DryVegetationBlock;")
		replace("block instanceof DeadBushBlock", "block instanceof DryVegetationBlock")
		replace("net.minecraft.world.level.block.FarmBlock", "net.minecraft.world.level.block.FarmlandBlock")
		replace("player.teleportTo(destLevel, tx, ty, tz, entity.getYRot(), entity.getXRot());", "player.teleportTo(destLevel, tx, ty, tz, java.util.Set.of(), entity.getYRot(), entity.getXRot(), true);")
		replace("entity.teleportTo(destLevel, tx, ty, tz, java.util.Set.of(), entity.getYRot(), entity.getXRot());", "entity.teleportTo(destLevel, tx, ty, tz, java.util.Set.of(), entity.getYRot(), entity.getXRot(), true);")
		replace("nbt.getTagType(\"typeLoaded\") == CompoundTag.TAG_STRING", "nbt.get(\"typeLoaded\") instanceof net.minecraft.nbt.StringTag")
		replace("((net.minecraft.nbt.LongTag) list.get(i)).getAsLong()", "((net.minecraft.nbt.LongTag) list.get(i)).value()")
		replace("mc.particleEngine.destroy(pos, state);", "mc.level.addDestroyBlockEffect(pos, state);")
		replace("import net.minecraft.world.entity.monster.EnderMan;", "import net.minecraft.world.entity.monster.Enderman;")
		replace("instanceof EnderMan)", "instanceof Enderman)")
		replace("import net.minecraft.advancements.critereon.StatePropertiesPredicate;", "import net.minecraft.advancements.predicates.StatePropertiesPredicate;")
		replace("player.getAttackAnim(", "player.getSwingAnimation(")
		replace("living.randomTeleport(x, y, z, true);", "living.randomTeleport(x, y, z, true, net.minecraft.tags.BlockTags.AIR);")
		replace("this.attacker.isWithinRestriction(target.blockPosition())", "this.attacker.isWithinHome(target.blockPosition())")
		replace("rotate(new BlockPos(localDir.getNormal()), facing)", "rotate(BlockPos.ZERO.offset(localDir.getUnitVec3i()), facing)")
		replace("ChunkPos spawnChunk = new ChunkPos(BlockPos.containing(pose.x(), pose.y(), pose.z()));", "ChunkPos spawnChunk = ChunkPos.containing(BlockPos.containing(pose.x(), pose.y(), pose.z()));")
		replace("builder.getOptionalParameter(LootContextParams.TOOL);", "builder.getOptionalParameter(LootContextParams.TOOL) instanceof ItemStack hbm_mTool ? hbm_mTool : ItemStack.EMPTY;")
		replace("list.add(stack.saveOptional(registries));", "list.add(com.hbm_m.platform.StackNbt.save(stack, new net.minecraft.nbt.CompoundTag(), registries));")
		replace("Minecraft.useShaderTransparency()", "com.hbm_m.platform.legacy.Compat26.useShaderTransparency()")
		replace("living.invulnerableDuration / 2.0F", "com.hbm_m.platform.legacy.Compat26.invulnerableDuration(living) / 2.0F")
		// Jetpack: Equipable entfällt -> EQUIPPABLE-Komponente (Vanilla-use tauscht dann selbst in den Brustslot).
		replace("public abstract class JetpackBase extends ItemArmorMod implements Equipable {", "public abstract class JetpackBase extends ItemArmorMod {")
		replace("import net.minecraft.world.item.Equipable;", "import net.minecraft.world.item.Item ;")
		replace("super(properties.stacksTo(1), ArmorModificationHelper.plate_only,", "super(properties.stacksTo(1).equippable(net.minecraft.world.entity.EquipmentSlot.CHEST), ArmorModificationHelper.plate_only,")
		replace("return this.swapWithEquipmentSlot(this, level, player, hand);", "return super.use( level, player, hand);")
		replace("Util.getPlatform().openUri(", "com.mojang.blaze3d.Blaze3D.openUri(")
		replace("casing.getDescriptionId()", "casing.getItem().getDescriptionId()")
		replace("ClientboundGameEventPacket.ARROW_HIT_PLAYER", "ClientboundGameEventPacket.PLAY_ARROW_HIT_SOUND")
		replace("MobSpawnType.SPAWN_EGG", "net.minecraft.world.entity.EntitySpawnReason.SPAWN_ITEM_USE")
		replace("level.getBiome(top).value().getPrecipitationAt(top)", "level.getBiome(top).value().getPrecipitationAt(top, level.getSeaLevel())")
		replace("new net.minecraft.world.item.component.ResolvableProfile(p.getGameProfile())", "net.minecraft.world.item.component.ResolvableProfile.createResolved(p.getGameProfile())")
		replace("new ClientboundTeleportEntityPacket(e)", "ClientboundTeleportEntityPacket.teleport(e.getId(), net.minecraft.world.entity.PositionMoveRotation.of(e), java.util.Set.of(), e.onGround())")
		replace("var text = sign.getFrontText();", "var text = sign.getText(net.minecraft.world.level.block.entity.SignTextSlot.FRONT);")
		replace("net.minecraft.client.renderer.rendertype.RenderType.lines()", "net.minecraft.client.renderer.rendertype.RenderTypes.lines()")
		replace("import net.minecraft.world.item.AxeItem;", "import net.minecraft.world.item.Item  ;")
		replace("import net.minecraft.world.item.PickaxeItem;", "import net.minecraft.world.item.Item   ;")
		replace("item instanceof ArmorItem ||", "item instanceof com.hbm_m.platform.legacy.ArmorItem ||")
		replace("item instanceof DiggerItem || item instanceof SwordItem || item instanceof TieredItem", "item instanceof com.hbm_m.platform.legacy.DiggerItem || item instanceof com.hbm_m.platform.legacy.SwordItem || item instanceof com.hbm_m.platform.legacy.TieredItem")
		replace("ItemHooks.foodBuilder(2, 0.2f).fast(),", "ItemHooks.foodBuilder(2, 0.2f),")
		replace("protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {", "public VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos)  {")
		replace("this.playSound(SoundEvents.CHICKEN_STEP, 0.15F, 1.0F);", "this.playSound(SoundEvents.CHICKEN_STEP.value(), 0.15F, 1.0F);")
		replace("this.pigeon.playSound(SoundEvents.GENERIC_EAT,", "this.pigeon.playSound(SoundEvents.GENERIC_EAT.value(),")
		replace("if (train != null) return train.interact(player, hand);", "if (train != null) return train.interact(player, hand, player.position());")
		replace("ctx.getParamOrNull(LootContextParams.BLOCK_ENTITY)", "ctx.getOptional(LootContextParams.BLOCK_ENTITY)")
		replace("net.neoforged.fml.loading.FMLLoader.getLoadingModList()", "net.neoforged.fml.loading.LoadingModList.get()")
		replace("return net.minecraft.world.level.chunk.storage.ChunkSerializer.write(level, chunk);", "return net.minecraft.world.level.chunk.storage.SerializableChunkData.copyOf(level, chunk).write();")
		replace("@Mixin({LevelLoadingScreen.class, ReceivingLevelScreen.class, ConnectScreen.class})", "@Mixin({LevelLoadingScreen.class, ConnectScreen.class})")
		replace("import net.minecraft.client.gui.screens.ReceivingLevelScreen;", "import net.minecraft.client.gui.screens.ConnectScreen ;")
		// Explosionen: Explosion ist ein Interface, Implementierung ServerExplosion (ohne toBlow-Liste).
		replace("    public Explosion compat;", "    public net.minecraft.world.level.ServerExplosion compat;\n    /** 26.x: ServerExplosion führt keine toBlow-Liste mehr. */\n    public final java.util.List<BlockPos> compatToBlow = new java.util.ArrayList<>();")
		replace("this.compat = new Explosion(level, exploder, x, y, z, size, false, Explosion.BlockInteraction.KEEP) {", "this.compat = new net.minecraft.world.level.ServerExplosion((net.minecraft.server.level.ServerLevel) level, exploder, null, null, new Vec3(x, y, z), size, false, Explosion.BlockInteraction.KEEP) {")
		replace("this.compat.getToBlow().addAll(affectedBlocks);", "this.compatToBlow.addAll(affectedBlocks);")
		replace("explosion.compat.getToBlow().clear();", "explosion.compatToBlow.clear();")
		replace("explosion.size, explosion.compat.getToBlow()", "explosion.size, explosion.compatToBlow")
		replace("    private final Explosion vanilla;", "    private final net.minecraft.world.level.ServerExplosion vanilla;")
		replace("this.vanilla = new Explosion(world, exploder, x, y, z, strength, false, Explosion.BlockInteraction.DESTROY);", "this.vanilla = new net.minecraft.world.level.ServerExplosion((net.minecraft.server.level.ServerLevel) world, exploder, null, null, new Vec3(x, y, z), strength, false, Explosion.BlockInteraction.DESTROY);")
		replace("net.neoforged.neoforge.event.EventHooks.onExplosionDetonate(this.worldObj, this.vanilla, list, this.explosionSize);", "net.neoforged.neoforge.event.EventHooks.onExplosionDetonate(this.worldObj, this.vanilla, list, new java.util.ArrayList<>());")
		replace("state.onBlockExploded(this.worldObj, pos, this.vanilla);", "state.onBlockExploded((net.minecraft.server.level.ServerLevel) this.worldObj, pos, this.vanilla);")
		replace("state.onBlockExploded(level, pos, explosion.compat);", "state.onBlockExploded((net.minecraft.server.level.ServerLevel) level, pos, explosion.compat);")
		replace("server.getChunkSource().broadcast(e, ", "server.getChunkSource().sendToTrackingPlayers(e, ")
		replace("state.getValues().entrySet()", "com.hbm_m.platform.legacy.Compat26.valuesMap(state).entrySet()")
		replace("net.minecraft.world.entity.EntityType.byString(legacyName.toLowerCase())", "net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(net.minecraft.resources.Identifier.tryParse(legacyName.toLowerCase()))")
		replace("BuiltInRegistries.ITEM.getTag(tag)", "BuiltInRegistries.ITEM.get(tag)")
		replace(".getTag(TagKey.create(Registries.BLOCK, tagId))", ".get(TagKey.create(Registries.BLOCK, tagId))")
		replace("this.octaves[i].getValue(x * d3, z * d3)", "this.octaves[i].get(x * d3, z * d3)")
		replace("Entity.collideBoundingBox(null, pos, this.getBoundingBox(), this.level, List.of())", "Entity.collideBoundingBox((Entity) null, pos, this.getBoundingBox(), this.level, List.of())")
		replace("e -> !(e instanceof EntityCyberCrab || e instanceof Creeper)));", "(e, hbm_mLevel) -> !(e instanceof EntityCyberCrab || e instanceof Creeper)));")
		replace("level().getNearestPlayer(TargetingConditions.forCombat().range(range).ignoreLineOfSight(), this)", "level().getNearestPlayer(this, range)")
		replace("level().getNearestPlayer(TargetingConditions.forCombat().range(16).ignoreLineOfSight(), this)", "level().getNearestPlayer(this, 16)")
		// Distant Horizons gibt es für 26.x nicht (DhRenderBridge ausgeschlossen).
		replace("DhRenderBridge.isIrisLodOverrideActive()", "com.hbm_m.platform.legacy.Compat26.dhLodOverrideActive()")
		replace("com.hbm_m.client.compat.dh.DhRenderBridge.tryRegister();", "com.hbm_m.platform.legacy.Compat26.unavailable(\"distanthorizons\");")
		replace("Matrix4f base = gr.getProjectionMatrix(fovDeg);", "Matrix4f base = new Matrix4f(gr.gameRenderState().levelRenderState.cameraRenderState.projectionMatrix);")
		replace("hurtTick = cam.getPartialTickTime();", "hurtTick = com.hbm_m.platform.RenderHooks.getPartialTickRaw();")
		// Integrationen ohne 26.x-Fassung (Klassen für 26 ausgeschlossen).
		replace("CuriosNeoForgeEvents.init();", "com.hbm_m.platform.legacy.Compat26.unavailable(\"curios\");")
		replace("return CuriosAccess.getFaceMask(entity);", "return com.hbm_m.platform.legacy.Compat26.unavailableStack(\"curios\");")
		replace("CreateDoorRegistrar.register();", "com.hbm_m.platform.legacy.Compat26.unavailable(\"create\");")
		replace("HbmMultiblockMovementChecks.register();", "com.hbm_m.platform.legacy.Compat26.unavailable(\"create-movement\");")
		// Container-Speicherung mit CompoundTag + Registries (26.x: ValueInput/ValueOutput).
		replace("ContainerHelper.loadAllItems(nbt, slots, registries);", "com.hbm_m.platform.legacy.Compat26.loadAllItems(nbt, slots, registries);")
		replace("ContainerHelper.saveAllItems(nbt, slots, registries);", "com.hbm_m.platform.legacy.Compat26.saveAllItems(nbt, slots, registries);")
	}
	// Block#getDescriptionId/Item#getDescriptionId sind in 26.x final -> eigener Name (alte Übersetzungsschlüssel entfallen).
	replacements.regex(is26, "!mc26_description_id") {
		replace("""@Override(\s+)public ((?:@NotNull )?)String getDescriptionId\(\) \{""", """@com.hbm_m.platform.legacy.LegacyOverride$1public $2String hbm_mDescriptionId() {""", """@com\.hbm_m\.platform\.legacy\.LegacyOverride(\s+)public ((?:@NotNull )?)String hbm_mDescriptionId\(\) \{""", """@Override$1public $2String getDescriptionId() {""")
	}
	// BlockMetalFence: @SuppressWarnings("unchecked") + die codec-Regel ergäben zwei @SuppressWarnings.
	replacements.regex(is26, "!mc26_fence_codec") {
		replace("""@SuppressWarnings\("unchecked"\)(\s+)@Override(\s+public com\.mojang\.serialization\.MapCodec<FenceBlock> codec\(\))""", """@SuppressWarnings({"unchecked", "hbm_m:mc26codec"})$1$2""", """@SuppressWarnings\(\{"unchecked", "hbm_m:mc26codec"\}\)(\s+)(\s+public com\.mojang\.serialization\.MapCodec<FenceBlock> codec\(\))""", """@SuppressWarnings("unchecked")$1@Override$2""")
		replace("""(\s+)propertiesCodec\(\)(\s+\)\.apply\(instance, \(forcePost, properties\))""", """$1com.mojang.serialization.MapCodec.<net.minecraft.world.level.block.state.BlockBehaviour.Properties>unit(net.minecraft.world.level.block.state.BlockBehaviour.Properties::of).forGetter(hbm_mBlock -> hbm_mBlock.properties())$2""", """(\s+)com\.mojang\.serialization\.MapCodec\.<net\.minecraft\.world\.level\.block\.state\.BlockBehaviour\.Properties>unit\(net\.minecraft\.world\.level\.block\.state\.BlockBehaviour\.Properties::of\)\.forGetter\(hbm_mBlock -> hbm_mBlock\.properties\(\)\)(\s+\)\.apply\(instance, \(forcePost, properties\))""", """$1propertiesCodec()$2""")
	}
	replacements.regex(is26, "!mc26_rest_regex2") {
		// BlockEntityRenderer<X> ber = dispatcher.getRenderer(…) als Ganzes (überlappt sonst mit der LegacyBer-Regel).
		replace("""\bBlockEntityRenderer<(\w+)> (\w+) = (\w+)\.getRenderer\(""", """com.hbm_m.platform.legacy.client.LegacyBer<$1> $2 = (com.hbm_m.platform.legacy.client.LegacyBer<$1>) (Object) $3.getRenderer (""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyBer<(\w+)> (\w+) = \(com\.hbm_m\.platform\.legacy\.client\.LegacyBer<\w+>\) \(Object\) (\w+)\.getRenderer \(""", """BlockEntityRenderer<$1> $2 = $3.getRenderer(""")
		replace("""\.getValues\(\)\.isEmpty\(\)""", """.getProperties().isEmpty()""", """(?!)""", """$0""")
		replace("""\btext\.getMessage\((\d), false\)""", """text.getMessages(false).get($1)""", """\btext\.getMessages\(false\)\.get\((\d)\)""", """text.getMessage($1, false)""")
		replace("""\.dimension\(\)(\s*)\.location\(\)""", """.dimension()$1.identifier()""", """\.dimension\(\)(\s*)\.identifier\(\)""", """.dimension()$1.location()""")
		replace("""buf\.readCollection\(java\.util\.ArrayList::new, b -> b\.readBlockPos\(\)\)""", """com.hbm_m.platform.legacy.Compat26.readBlockPosList(buf)""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.readBlockPosList\(buf\)""", """buf.readCollection(java.util.ArrayList::new, b -> b.readBlockPos())""")
		replace("""buf\.writeCollection\((\w+),\s*\(b, pos\) -> b\.writeBlockPos\(pos\)\)""", """com.hbm_m.platform.legacy.Compat26.writeBlockPosList(buf, $1)""", """\bcom\.hbm_m\.platform\.legacy\.Compat26\.writeBlockPosList\(buf, (\w+)\)""", """buf.writeCollection($1, (b, pos) -> b.writeBlockPos(pos))""")
		replace("""(ModParticleTypes\.(?:RAD_FOG_PARTICLE|MISSILE_VAPOR_CONTRAIL)\.get\(\),\s+true,)(\s)""", """$1 true,$2""", """(?!)""", """$0""")
	}
	replacements.regex(is26, "!mc26_rest_regex") {
		replace("""(public WasteLeaves\(Properties properties\) \{\s+)super\(properties\);""", """$1super(net.minecraft.world.level.block.sounds.AmbientLeavesBlockSoundPlayer.noAmbientSound(), properties);""", """(public WasteLeaves\(Properties properties\) \{\s+)super\(net\.minecraft\.world\.level\.block\.sounds\.AmbientLeavesBlockSoundPlayer\.noAmbientSound\(\), properties\);""", """$1super(properties);""")
		replace("""\bnet\.minecraft\.world\.level\.block\.state\.properties\.DirectionProperty\b""", """net.minecraft.world.level.block.state.properties.EnumProperty<net.minecraft.core.Direction>""", """\bnet\.minecraft\.world\.level\.block\.state\.properties\.EnumProperty<net\.minecraft\.core\.Direction>""", """net.minecraft.world.level.block.state.properties.DirectionProperty""")
		replace("""\.withClickEvent\(new ClickEvent\(ClickEvent\.Action\.OPEN_URL, ([\w.]+)\)\)""", """.withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create($1)))""", """\.withClickEvent\(new ClickEvent\.OpenUrl\(java\.net\.URI\.create\(([\w.]+)\)\)\)""", """.withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_URL, $1))""")
		replace("""\b(?:net\.minecraft\.core\.)?Direction\.fromDelta\(([^;]*?)\);""", """net.minecraft.core.Direction.getNearest($1, net.minecraft.core.Direction.NORTH);""", """\bnet\.minecraft\.core\.Direction\.getNearest\(([^;]*?), net\.minecraft\.core\.Direction\.NORTH\);""", """net.minecraft.core.Direction.fromDelta($1);""")
	}
	// Runde 25, Teil 4: Einzelstellen (Quelltext-Form, damit keine andere Regel überlappt).
	replacements.string(is26, "!mc26_rest_strings4") {
		replace("RenderLivingEvent.Pre<?, ?>", "RenderLivingEvent.Pre<?, ?, ?>")
		replace("RenderLivingEvent.Post<?, ?>", "RenderLivingEvent.Post<?, ?, ?>")
		replace("BlockEntityRendererProvider<com.hbm_m.blockentity.network.PylonBaseBlockEntity> wireRenderer", "BlockEntityRendererProvider<com.hbm_m.blockentity.network.PylonBaseBlockEntity, com.hbm_m.platform.legacy.client.LegacyBer.State<com.hbm_m.blockentity.network.PylonBaseBlockEntity>> wireRenderer")
		replace("if (options.hideGui) {", "if (com.hbm_m.platform.legacy.Compat26.hideGui(options)) {")
		replace("public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {", "public boolean canDestroyBlock(net.minecraft.world.item.ItemStack hbm_mStack, BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.LivingEntity player) {")
		replace("public void playerDestroy(Level level, net.minecraft.world.entity.player.Player player, BlockPos pos, BlockState state,", "public void playerDestroy(net.minecraft.server.level.ServerLevel level, net.minecraft.server.level.ServerPlayer player, BlockPos pos, BlockState state,")
		replace("return ahead != null ? ahead.hurt(source, amount) : super.hurt(source, amount);", "return ahead != null ? ahead.hurtServer(hbm_mLevel, source, amount) : super.hurtServer(hbm_mLevel, source, amount);")
		replace("buffers.getBuffer(net.minecraft.client.renderer.RenderType.lines())", "buffers.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.lines())")
		replace("int next = r.getCompound(SHADOW).getInt(id);", "int next = r.getCompoundOrEmpty(SHADOW).getIntOr(id, 0);")
		replace("ctx.writeBuffer(ctx.variables.getString(line.substring(5)));", "ctx.writeBuffer(ctx.variables.getStringOr(line.substring(5), \"\"));")
		replace("Slot slot = container.getSlotUnderMouse();", "Slot slot = container.getHoveredSlot();")
		replace("Minecraft.getInstance().gameRenderer.itemInHandRenderer.itemUsed(net.minecraft.world.InteractionHand.MAIN_HAND);", "com.hbm_m.platform.legacy.Compat26.unavailable(\"itemInHandRenderer.itemUsed\");")
		replace("MAT_COPPER, BLOCK, Items.COPPER_BLOCK);", "MAT_COPPER, BLOCK, Items.COPPER_BLOCK.weathering().unaffected());")
		replace("attributes.bucketItemSupplier(bucket);", "attributes.bucketItemSupplier((java.util.function.Supplier) bucket);")
		replace("block.playerDestroy(world, player, pos, state, be, toolCopy);", "block.playerDestroy((net.minecraft.server.level.ServerLevel) world, player, pos, state, be, toolCopy);")
		replace("fireBonemealEvent(player, world, pos, state, ItemStack.EMPTY)", "fireBonemealEvent(player, world, pos, state, net.minecraft.world.level.block.BonemealSource.INTERACTION, ItemStack.EMPTY)")
		replace("return new ShapedRecipe(\"\", CraftingBookCategory.MISC, new net.minecraft.world.item.crafting.ShapedRecipePattern(w, h, grid, java.util.Optional.empty()), stack);", "return new ShapedRecipe(new net.minecraft.world.item.crafting.Recipe.CommonInfo(true), new net.minecraft.world.item.crafting.CraftingRecipe.CraftingBookInfo(CraftingBookCategory.MISC, \"\"), new net.minecraft.world.item.crafting.ShapedRecipePattern(w, h, com.hbm_m.platform.legacy.IngredientCompat.optionalList(grid), java.util.Optional.empty()), net.minecraft.world.item.ItemStackTemplate.fromNonEmptyStack(stack));")
		replace("List<Ingredient.Value> values = new ArrayList<>();", "List<Object> values = new ArrayList<>();")
		replace("VertexSorting oldSorting = RenderSystem.getVertexSorting();", "Object oldSorting = com.hbm_m.platform.legacy.client.LegacyRenderSystem.getVertexSorting();")
		replace("Map.entry(\"spell\", ParticleTypes.EFFECT)", "Map.entry(\"spell\", net.minecraft.core.particles.SpellParticleOption.create(ParticleTypes.EFFECT, 0xFFFFFF, 1.0F))")
		replace("Map.entry(\"instantSpell\", ParticleTypes.INSTANT_EFFECT)", "Map.entry(\"instantSpell\", net.minecraft.core.particles.SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F))")
	}
	replacements.regex(is26, "!mc26_rest_regex4") {
		// Item#releaseUsing liefert in 26.x boolean: alter Körper als private Hilfsmethode.
		replace("""@Override(\s+)public void releaseUsing\(ItemStack (\w+), Level (\w+), LivingEntity (\w+), int (\w+)\) \{""", """@Override$1public boolean releaseUsing(ItemStack $2, Level $3, LivingEntity $4, int $5) { hbm_mReleaseUsing($2, $3, $4, $5); return true; }$1private void hbm_mReleaseUsing(ItemStack $2, Level $3, LivingEntity $4, int $5) {""", """@Override(\s+)public boolean releaseUsing\(ItemStack (\w+), Level (\w+), LivingEntity (\w+), int (\w+)\) \{ hbm_mReleaseUsing\(\w+, \w+, \w+, \w+\); return true; \}\s+private void hbm_mReleaseUsing\(ItemStack \w+, Level \w+, LivingEntity \w+, int \w+\) \{""", """@Override$1public void releaseUsing(ItemStack $2, Level $3, LivingEntity $4, int $5) {""")
		// Architectury BlockEvent.BREAK hat in 26.x keinen XP-Parameter mehr -> XP direkt an den Spieler.
		replace("""((?:net\.minecraft\.server\.level\.)?)ServerPlayer player,(\s*)dev\.architectury\.utils\.value\.IntValue (exp|xp)\) \{""", """$1ServerPlayer player)$2{ java.util.function.IntConsumer $3 = player::giveExperiencePoints;""", """((?:net\.minecraft\.server\.level\.)?)ServerPlayer player\)(\s*)\{ java\.util\.function\.IntConsumer (exp|xp) = player::giveExperiencePoints;""", """$1ServerPlayer player,$2dev.architectury.utils.value.IntValue $3) {""")
		replace("""(getEntityHitResult\(\s*entity\.level\(\), entity, eyePos, traceEnd, traceBox, e -> !e\.isSpectator\(\) && e\.isPickable\(\))\);""", """$1, 0.0F);""", """(getEntityHitResult\(\s*entity\.level\(\), entity, eyePos, traceEnd, traceBox, e -> !e\.isSpectator\(\) && e\.isPickable\(\)), 0\.0F\);""", """$1);""")
	}
	// Runde 25, Teil 5: Events, Projektile, Chunks, GUI-Listen.
	replacements.string(is26, "!mc26_rest_strings5") {
		replace("perChunk.put(new ChunkPos(entry.getLong(\"chunk\")), ", "perChunk.put(com.hbm_m.platform.legacy.ChunkPosCompat.of(entry.getLongOr(\"chunk\", 0L)), ")
		replace("level.getChunkSource().chunkMap.getChunks()", "level.getChunkSource().chunkMap.visibleChunkMap.values()")
		replace("this.checkInsideBlocks();", "this.applyEffectsFromBlocks();")
		replace("this.inTile.entityInside(level(), bp, this);", "this.inTile.entityInside(level(), bp, this, net.minecraft.world.entity.InsideBlockEffectApplier.NOOP, true);")
		replace("super(ModEntities.SHRAPNEL.get(), thrower, level);", "super(ModEntities.SHRAPNEL.get(), thrower.getX(), thrower.getEyeY() - 0.1F, thrower.getZ(), level); this.setOwner(thrower);")
		replace("super(type, living, world);", "super(type, living.getX(), living.getEyeY() - 0.1F, living.getZ(), world); this.setOwner(living);")
		replace("super(entityType, livingEntity, level);", "super(entityType, livingEntity, level, net.minecraft.world.item.ItemStack.EMPTY);")
		replace("super(ModEntities.SIEGE_LASER.get(), entity, world);", "super(ModEntities.SIEGE_LASER.get(), entity.getX(), entity.getEyeY() - 0.1F, entity.getZ(), world); this.setOwner(entity);")
		replace("public static void onBreak(BlockEvent.BreakEvent event) {", "public static void onBreak(net.neoforged.neoforge.event.level.block.BreakBlockEvent event) {")
		replace("import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;", "import net.neoforged.neoforge.event.entity.player.AnvilCraftEvent;")
		replace("public static void onAnvilRepair(AnvilRepairEvent event) {", "public static void onAnvilRepair(AnvilCraftEvent.Post event) {")
		replace("public static void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {", "public static void onRegisterReloadListeners(net.neoforged.neoforge.client.event.AddClientReloadListenersEvent event) {")
		replace("event.registerReloadListener(new QMAWLoader());", "event.addListener(net.minecraft.resources.Identifier.fromNamespaceAndPath(\"hbm_m\", \"qmaw\"), new QMAWLoader());")
		replace("net.minecraft.world.level.portal.DimensionTransition", "net.minecraft.world.level.portal.TeleportTransition")
		replace("player.changeDimension(new net.minecraft.world.level.portal.DimensionTransition(", "player.teleport(new net.minecraft.world.level.portal.TeleportTransition(")
		replace("ServerLevel.END_SPAWN_POINT.getBottomCenter()", "net.minecraft.world.phys.Vec3.atBottomCenterOf(ServerLevel.END_SPAWN_POINT)")
		replace("net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen<?> screen", "net.minecraft.client.gui.screens.Screen screen")
		replace("dev.architectury.registry.client.particle.forge.ParticleProviderRegistryImpl", "dev.architectury.registry.client.particle.neoforge.ParticleProviderRegistryImpl")
		replace("CustomRenderTypes.HIGHLIGHT_BOX_FILL.bufferSize()", "(1536 )")
		replace("pose.mulPose(new org.joml.Matrix4f().scaling(1.0F, -1.0F, 1.0F));", "pose.mulPose (new org.joml.Matrix4f().scaling(1.0F, -1.0F, 1.0F));")
		replace("this.renderBlurredBackground(partial);", "com.hbm_m.platform.legacy.Compat26.unavailable(\"menu-blur\");")
		replace("setScrollAmount(getScrollAmount());", "setScrollAmount(scrollAmount());")
		replace("poseStack.translate(centerX, centerY, 0);", "poseStack.translate(centerX, centerY);")
		replace("poseStack.translate(guiOffsetX, guiOffsetY, 0);", "poseStack.translate(guiOffsetX, guiOffsetY);")
		replace("poseStack.translate(-centerX, -centerY, 0);", "poseStack.translate(-centerX, -centerY);")
		replace("poseStack.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(shakeOffsetRoll * 0.2F));", "poseStack.rotate((float) Math.toRadians(shakeOffsetRoll * 0.2F));")
	}
	replacements.regex(is26, "!mc26_jar_screen_font") {
		// Screen#font ist in 26.x final: nur die Zuweisung in GuiWorldInAJar entfällt (eigene font-Felder wie in QComponentLink bleiben).
		replace("""\bthis\.font = Minecraft\.getInstance\(\)\.font;(?=\s+this\.jarScript\b)""", """java.util.Objects.requireNonNull(Minecraft.getInstance().font);""", """\bjava\.util\.Objects\.requireNonNull\(Minecraft\.getInstance\(\)\.font\);(?=\s+this\.jarScript\b)""", """this.font = Minecraft.getInstance().font;""")
	}
	replacements.regex(is26, "!mc26_rest_regex5") {
		// ChunkPos ist in 26.x ein Record (x()/z()).
		replace("""\b(o1|o2|cell)\.(x|z)\b(?!\()""", """$1.$2()""", """\b(o1|o2|cell)\.(x|z)\(\)""", """$1.$2""")
		// SectionSnapshot: der private PalettedContainer-Konstruktor ist weg -> einfache Kopie (Paletten-Reparatur entfällt).
		replace("""new PalettedContainer<>\(\s+Block\.BLOCK_STATE_REGISTRY,\s+PalettedContainer\.Strategy\.SECTION_STATES,\s+data\.configuration\(\),\s+data\.storage\(\)\.copy\(\),\s+entries\)""", """src.copy()""", """(?!)""", """$0""")
		replace("""(\s)com\.mojang\.blaze3d\.platform\.GlStateManager\._(disable|enable)Blend\(\);""", """$1com.mojang.renderpearl.backend.opengl.GlStateManager._$2Blend(0);""", """(\s)com\.mojang\.renderpearl\.backend\.opengl\.GlStateManager\._(disable|enable)Blend\(0\);""", """$1com.mojang.blaze3d.platform.GlStateManager._$2Blend();""")
		replace("""Minecraft\.getInstance\(\)\.getBlockEntityRenderDispatcher\(\)(\s+)\.renderItem\(be, poseStack, buffer, packedLight, packedOverlay\);""", """com.hbm_m.platform.legacy.client.LegacyBer.renderDirect(be, 0.0F,$1poseStack, buffer, packedLight, packedOverlay);""", """com\.hbm_m\.platform\.legacy\.client\.LegacyBer\.renderDirect\(be, 0\.0F,(\s+)poseStack, buffer, packedLight, packedOverlay\);""", """Minecraft.getInstance().getBlockEntityRenderDispatcher()$1.renderItem(be, poseStack, buffer, packedLight, packedOverlay);""")
		// Listeneinträge: render(g, index, top, left, width, height, mx, my, hovered, pt) -> extractContent(g, mx, my, hovered, pt).
		replace("""@Override(\s+)public void render\(GuiGraphics (\w+), int (\w+), int (\w+), int (\w+), int (\w+), int (\w+),(\s+)int (\w+), int (\w+), boolean (\w+), float (\w+)\) \{""", """@Override$1public void extractContent(GuiGraphicsExtractor $2, int $9, int $10, boolean $11, float $12) { int $3 = 0, $4 = this.getContentY(), $5 = this.getContentX(), $6 = this.getContentWidth(), $7 = this.getContentHeight();$8""", """@Override(\s+)public void extractContent\(GuiGraphicsExtractor (\w+), int (\w+), int (\w+), boolean (\w+), float (\w+)\) \{ int (\w+) = 0, (\w+) = this\.getContentY\(\), (\w+) = this\.getContentX\(\), (\w+) = this\.getContentWidth\(\), (\w+) = this\.getContentHeight\(\);(\s+)""", """@Override$1public void render(GuiGraphics $2, int $7, int $8, int $9, int $10, int $11,$12int $3, int $4, boolean $5, float $6) {""")
		// GUI-Pose ist in 26.x ein Matrix3x2fStack.
		replace("""(var poseStack = event\.getGuiGraphics\(\)\.pose\(\);\s+poseStack\.)(push|pop)Pose\(\);""", """$1$2Matrix();""", """(var poseStack = event\.getGuiGraphics\(\)\.pose\(\);\s+poseStack\.)(push|pop)Matrix\(\);""", """$1$2Pose();""")
		// WIAJ-Darsteller: Entity-Rendering in GUI läuft in 26.x über Render-States -> Spielerfigur entfällt vorerst.
		replace("""mc\.getEntityRenderDispatcher\(\)\.setRenderShadow\((false|oldShadow)\);""", """com.hbm_m.platform.legacy.Compat26.unavailable("renderShadow");""", """(?!)""", """$0""")
		replace("""(?s)mc\.getEntityRenderDispatcher\(\)\.render\(\s+player,.*?LightTexture\.FULL_BRIGHT\s+\);""", """com.hbm_m.platform.legacy.Compat26.unavailable("wiaj-actor-player");""", """(?!)""", """$0""")
		// WIAJ-RenderTypes über die RenderStateShard-Brücke.
		replace("""\bnet\.minecraft\.client\.renderer\.RenderType\.create\((\s+"wiaj_)""", """com.hbm_m.platform.legacy.client.render.RenderStateShard.create($1""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.RenderStateShard\.create\((\s+"wiaj_)""", """net.minecraft.client.renderer.RenderType.create($1""")
		replace("""\bnet\.minecraft\.client\.renderer\.RenderType\.CompositeState\.builder\(\)(\s+\.setLightmapState\(LIGHTMAP\))""", """com.hbm_m.platform.legacy.client.render.RenderStateShard.CompositeState.builder()$1""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.RenderStateShard\.CompositeState\.builder\(\)(\s+\.setLightmapState\(LIGHTMAP\))""", """net.minecraft.client.renderer.RenderType.CompositeState.builder()$1""")
	}
	// Runde 25, Teil 6: Netzwerk, Rezepte, Türen.
	replacements.regex(is26, "!mc26_raw_network") {
		// Architectury 26.x kennt nur noch CustomPacketPayload -> platform/legacy/RawNetwork verpackt die Bytes.
		replace("""\bNetworkManager\.(registerS2CPayloadType\(id\)|registerReceiver\((?=\s+NetworkManager\.Side)|sendToPlayer\(player, id, buf\)|sendToServer\(id, buf\))""", """com.hbm_m.platform.legacy.RawNetwork.$1""", """\bcom\.hbm_m\.platform\.legacy\.RawNetwork\.""", """NetworkManager.""")
		replace("""event\.getPlayerList\(\)\.broadcastAll\(new net\.minecraft\.network\.protocol\.game\.ClientboundUpdateRecipesPacket\(\s+event\.getPlayerList\(\)\.getServer\(\)\.getRecipeManager\(\)\.getRecipes\(\)\)\);""", """com.hbm_m.platform.legacy.Compat26.unavailable("recipe-broadcast");""", """(?!)""", """$0""")
	}
	replacements.string(is26, "!mc26_rest_strings6") {
		replace("all.add(new net.minecraft.world.item.crafting.RecipeHolder<>(ids.get(i), recipes.get(i)));", "all.add(new net.minecraft.world.item.crafting.RecipeHolder<>(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, ids.get(i)), recipes.get(i)));")
		replace("import com.hbm_m.client.compat.create.ContraptionDoorAnimCache;", "import com.hbm_m.platform.legacy.Compat26;")
		replace("float progress = ContraptionDoorAnimCache.chase(be, doorDecl.getOpenTime());", "float progress = be.getOpenProgress(partialTick);")
		replace("com.hbm_m.client.loader.RemappedPartModel", "com.hbm_m.platform.legacy.client.model.RemappedPartModel")
		replace("com.hbm_m.client.loader.DoorModelLoader.clearCanonicalCache();", "com.hbm_m.platform.legacy.Compat26.unavailable(\"door-canonical-cache\");")
		replace("RenderHooks.putBulkData(consumer, pose, SCRATCH_QUAD,", "RenderHooks.putBulkData(consumer, pose, SCRATCH_QUAD.quad(),")
	}
	// Runde 25, Teil 7: Shader-/Iris-Schicht, Render-Events, Rest.
	replacements.string(is26, "!mc26_rest_strings7") {
		replace("isVanished(event.getEntity())", "isVanished(com.hbm_m.platform.legacy.Compat26.renderedEntity(event))")
		replace("{ current = event.getEntity(); }", "{ current = com.hbm_m.platform.legacy.Compat26.renderedEntity(event); }")
		replace("return XFactoryDrill.harvesting || super.canAttackBlock(state, level, pos, player);", "return XFactoryDrill.harvesting || super.canDestroyBlock(hbm_mStack, state, level, pos, player);")
		replace("b = b.effect(() -> new MobEffectInstance(net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(e), t, a), effectChance);", "com.hbm_m.platform.legacy.Compat26.unavailable(\"food-effect\");")
		replace("return new BufferBuilder(new com.mojang.blaze3d.vertex.ByteBufferBuilder(capacity), mode, format);", "return new BufferBuilder(new com.mojang.blaze3d.vertex.ByteBufferBuilder(capacity), mode.topology(), format);")
		replace("super(sharedBuffer, it.unimi.dsi.fastutil.objects.Object2ObjectSortedMaps.emptyMap());", "super( );")
		replace("return vanilla.getVertexFormat();", "return com.mojang.blaze3d.vertex.DefaultVertexFormat.BLOCK;")
		replace("buffers.bufferSource(), camX, camY, camZ, tickDelta,", "com.hbm_m.platform.legacy.client.LegacyClient.bufferSource(net.minecraft.client.Minecraft.getInstance()), camX, camY, camZ, tickDelta,")
		replace("dispatcher.render(be, tickDelta, modelView, buffers);", "com.hbm_m.platform.legacy.client.LegacyBer.renderDirect(be, tickDelta, modelView, buffers, net.minecraft.util.LightCoordsUtil.FULL_BRIGHT, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);")
		replace("import com.mojang.blaze3d.shaders.BlendMode;", "import java.lang.Object;")
		replace("builder.setHasAmbientOcclusion(true);", "builder.setAmbientOcclusion(true);")
		replace("builder.setSprite(sprite);", "builder.setSprite(new net.minecraft.client.resources.model.sprite.Material.Baked(sprite, false));")
		replace("VANILLA_DEFAULT_BLEND_MODE.apply();", "java.util.Objects.hashCode(VANILLA_DEFAULT_BLEND_MODE);")
	}
	replacements.regex(is26, "!mc26_rest_regex7") {
		// BlendMode (Mojang-GL-Zustand) gibt es nicht mehr: Reflection-Hacks laufen ins Leere (Object), Konstruktor -> Platzhalter.
		replace("""\bnew com\.mojang\.blaze3d\.shaders\.BlendMode\(""", """com.hbm_m.platform.legacy.Compat26.blendMode(""", """(?!)""", """$0""")
		replace("""(?<!new )\bcom\.mojang\.blaze3d\.shaders\.BlendMode\b""", """java.lang.Object""", """(?!)""", """$0""")
		replace("""\bBlendMode\.class\b""", """Object.class""", """(?!)""", """$0""")
		replace("""(getTexture\(net\.minecraft\.client\.renderer\.texture\.TextureAtlas\.LOCATION_BLOCKS\))(\s+)\.bind\(\);""", """$1$2;""", """(?!)""", """$0""")
		replace("""\bcom\.mojang\.blaze3d\.vertex\.VertexFormat\.Mode\b""", """com.hbm_m.platform.legacy.client.render.LegacyVertexMode""", """\bcom\.hbm_m\.platform\.legacy\.client\.render\.LegacyVertexMode\b""", """com.mojang.blaze3d.vertex.VertexFormat.Mode""")
		replace("""\bcom\.mojang\.blaze3d\.vertex\.VertexFormat\b(?!\.Mode)""", """com.mojang.renderpearl.api.vertex.VertexFormat""", """\bcom\.mojang\.renderpearl\.api\.vertex\.VertexFormat\b""", """com.mojang.blaze3d.vertex.VertexFormat""")
		replace("""\bBlockEntityRenderer<\?> (\w+) = mc\.getBlockEntityRenderDispatcher\(\)\.getRenderer\(be\);""", """net.minecraft.client.renderer.blockentity.BlockEntityRenderer<?, ?> $1 = mc.getBlockEntityRenderDispatcher().getRenderer(be);""", """\bnet\.minecraft\.client\.renderer\.blockentity\.BlockEntityRenderer<\?, \?> (\w+) = mc\.getBlockEntityRenderDispatcher\(\)\.getRenderer\(be\);""", """BlockEntityRenderer<?> $1 = mc.getBlockEntityRenderDispatcher().getRenderer(be);""")
		replace("""public boolean mouseClicked\(double mouseX, double mouseY, int button\) \{(\s+)list\.setSelected\(this\);""", """public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent hbm_mEvent, boolean hbm_mDoubleClick) {$1list.setSelected(this);""", """public boolean mouseClicked\(net\.minecraft\.client\.input\.MouseButtonEvent hbm_mEvent, boolean hbm_mDoubleClick\) \{(\s+)list\.setSelected\(this\);""", """public boolean mouseClicked(double mouseX, double mouseY, int button) {$1list.setSelected(this);""")
	}
	// ═════════ Ende Runde 25 ═════════
	// Rezept-Index/JEI/Assembler: Einzelstellen mit neuer API.
	replacements.string(is26, "!mc26_recipe_misc") {
		replace("StackedContents stackedcontents = new StackedContents();", "net.minecraft.world.entity.player.StackedItemContents stackedcontents = new net.minecraft.world.entity.player.StackedItemContents();")
		replace("byIdSource.put(h.id(), val);", "byIdSource.put(h.id().identifier(), val);")
		replace("for (Ingredient ing : recipe.getIngredients()) {", "for (Ingredient ing : com.hbm_m.platform.legacy.DataCompat.ingredientsOf(recipe)) {")
		replace("return recipe.getGroup();", "return com.hbm_m.platform.legacy.DataCompat.groupOf(recipe);")
		replace("registration.addUniversalRecipeTransferHandler(new AnvilOverlayHandler());", "AnvilOverlayHandler hbm_mAnvil = new AnvilOverlayHandler(); registration.addRecipeTransferHandler(hbm_mAnvil, hbm_mAnvil.getRecipeType());")
	}
	replacements.regex(is26, "!mc26_jei_legacy_subtype") {
		replace("""@Override(\s+public String getLegacyStringSubtypeInfo\()""", """@com.hbm_m.platform.legacy.LegacyOverride$1""", """@com\.hbm_m\.platform\.legacy\.LegacyOverride(\s+public String getLegacyStringSubtypeInfo\()""", """@Override$1""")
	}
	// ICustomIngredient#getItems (ItemStacks) -> items() (Holder): Brücke platform/legacy/LegacyCustomIngredient.
	replacements.string(is26, "!mc26_custom_ingredient") {
		replace("implements ICustomIngredient {", "implements com.hbm_m.platform.legacy.LegacyCustomIngredient {")
	}
	// ModifyDefaultComponentsEvent: Initializer (Builder, Registries, Item), Prädikat (Item, Komponenten),
	// Builder#remove -> set(…, null), JukeboxPlayable ohne EitherHolder/showInTooltip.
	replacements.string(is26, "!mc26_default_components") {
		replace("event.modify(item, b -> b.", "event.modify(item, (b, hbm_mRegistries, hbm_mItem) -> b.")
		replace("event.modifyMatching(item -> ", "event.modifyMatching((item, hbm_mComponents) -> ")
		// Treffer dürfen sich nicht überlappen: "b -> b." und "remove(...)" getrennt.
		replace("                    b -> b.", "                    (b, hbm_mRegistries, hbm_mItem) -> b.")
		replace("remove(net.minecraft.core.component.DataComponents.MAX_DAMAGE).remove(net.minecraft.core.component.DataComponents.DAMAGE));", "set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, null).set(net.minecraft.core.component.DataComponents.DAMAGE, null));")
		replace("new net.minecraft.world.item.JukeboxPlayable(new net.minecraft.world.item.EitherHolder<>(song), true)", "new net.minecraft.world.item.JukeboxPlayable(hbm_mRegistries.lookupOrThrow(net.minecraft.core.registries.Registries.JUKEBOX_SONG).getOrThrow(song))")
	}
	// SavedData: alte save(CompoundTag, Provider)/Factory -> Brücke platform/legacy/SavedData (Codec über CompoundTag).
	replacements.regex(is26, "!mc26_saved_data") {
		replace("""\bnet\.minecraft\.world\.level\.saveddata\.SavedData\b""", """com.hbm_m.platform.legacy.SavedData""", """\bcom\.hbm_m\.platform\.legacy\.SavedData\b(?!\.computeIfAbsent)""", """net.minecraft.world.level.saveddata.SavedData""")
		replace("""\b((?:\w+\.)?(?:level|world|serverLevel|overworld)(?:\(\))?)\.getDataStorage\(\)\.computeIfAbsent\(""", """com.hbm_m.platform.legacy.SavedData.computeIfAbsent($1.getDataStorage(), """, """\bcom\.hbm_m\.platform\.legacy\.SavedData\.computeIfAbsent\(([\w.()]+)\.getDataStorage\(\), """, """$1.getDataStorage().computeIfAbsent(""")
	}
	// Chunk-Tickets: generische TicketType -> Brücke platform/legacy/TicketType (registrierte 26er-Typen, ohne Wert).
	replacements.regex(is26, "!mc26_tickets") {
		replace("""\bimport net\.minecraft\.server\.level\.TicketType;""", """import com.hbm_m.platform.legacy.TicketType;""", """\bimport com\.hbm_m\.platform\.legacy\.TicketType;""", """import net.minecraft.server.level.TicketType;""")
		replace("""\bnet\.minecraft\.server\.level\.TicketType(<|\.create\()""", """com.hbm_m.platform.legacy.TicketType$1""", """\bcom\.hbm_m\.platform\.legacy\.TicketType(<|\.create\()""", """net.minecraft.server.level.TicketType$1""")
		replace("""\b(\w+)\.getChunkSource\(\)\.(add|remove)RegionTicket\(""", """com.hbm_m.platform.legacy.TicketType.$2($1.getChunkSource(), """, """\bcom\.hbm_m\.platform\.legacy\.TicketType\.(add|remove)\((\w+)\.getChunkSource\(\), """, """$2.getChunkSource().$1RegionTicket(""")
		replace("""\bComparator\.comparingLong\(p -> \(long\) p\.x << 32 \^ p\.z\)""", """Comparator.comparingLong((net.minecraft.world.level.ChunkPos p) -> p.pack( ))""", """\bComparator\.comparingLong\(\(net\.minecraft\.world\.level\.ChunkPos p\) -> p\.pack\( \)\)""", """Comparator.comparingLong(p -> (long) p.x << 32 ^ p.z)""")
		replace("""\bjava\.util\.Comparator\.comparingLong\(net\.minecraft\.world\.level\.ChunkPos::toLong\)""", """java.util.Comparator.comparingLong((net.minecraft.world.level.ChunkPos p) -> p.pack())""", """\bjava\.util\.Comparator\.comparingLong\(\(net\.minecraft\.world\.level\.ChunkPos p\) -> p\.pack\(\)\)""", """java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong)""")
	}
	// Plattform-Hooks: Einzelaufrufe mit neuer API (Reichweite, Rezept ohne RegistryAccess, Component-JSON per Codec, IntTag).
	replacements.string(is26, "!mc26_platform_hooks") {
		replace("player.canInteractWithBlock(pos, slop)", "player.isWithinBlockInteractionRange(pos, slop)")
		replace("recipe.assemble(grid.toCraftingInput(), level.registryAccess())", "recipe.assemble(grid.toCraftingInput())")
		replace("net.minecraft.network.chat.Component.Serializer.fromJson(json, provider)", "net.minecraft.network.chat.ComponentSerialization.CODEC.parse(provider.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), com.google.gson.JsonParser.parseString(json)).result().orElse(null)")
		replace("net.minecraft.network.chat.Component.Serializer.toJson(component, provider)", "net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(provider.createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE), component).result().map(Object::toString).orElse(null)")
		replace("this.energy = intNbt.getAsInt();", "this.energy = intNbt.value();")
		replace("net.neoforged.neoforge.event.AddReloadListenerEvent event", "net.neoforged.neoforge.event.AddServerReloadListenersEvent event")
	}
	// Minecart-Bahnberechnung liegt am (alten) MinecartBehavior.
	replacements.regex(is26, "!mc26_minecart_pos") {
		replace("""\bcart\.(getPos|getPosOffs)\(""", """((net.minecraft.world.entity.vehicle.minecart.OldMinecartBehavior) cart.getBehavior()).$1(""", """\(\(net\.minecraft\.world\.entity\.vehicle\.minecart\.OldMinecartBehavior\) cart\.getBehavior\(\)\)\.(getPos|getPosOffs)\(""", """cart.$1(""")
	}
	// Level#getTimeOfDay -> LevelCompat (Sonnenwinkel-Attribut); Kamera-Winkel auch nach mainCamera( );
	// entityTranslucentEmissive ohne outline-Flag; debugLineStrip -> lines.
	replacements.regex(is26, "!mc26_time_of_day") {
		replace("""\b(world|self|level)\.getTimeOfDay\(""", """com.hbm_m.platform.legacy.LevelCompat.getTimeOfDay($1, """, """\bcom\.hbm_m\.platform\.legacy\.LevelCompat\.getTimeOfDay\((\w+), """, """$1.getTimeOfDay(""")
		replace("""\bgameRenderer\.getMainCamera\(\)\.getYRot\(\)""", """gameRenderer.mainCamera( ).yRot( )""", """\bgameRenderer\.mainCamera\( \)\.yRot\( \)""", """gameRenderer.getMainCamera().getYRot()""")
		replace("""\bgameRenderer\.getMainCamera\(\)\.getXRot\(\)""", """gameRenderer.mainCamera( ).xRot( )""", """\bgameRenderer\.mainCamera\( \)\.xRot\( \)""", """gameRenderer.getMainCamera().getXRot()""")
		replace("""\b(\w+)\.getBuffer\(RenderType\.entityTranslucentEmissive\((\w+), (?:true|false)\)\)""", """$1.getBuffer(net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucentEmissive($2 ))""", """\b(\w+)\.getBuffer\(net\.minecraft\.client\.renderer\.rendertype\.RenderTypes\.entityTranslucentEmissive\((\w+) \)\)""", """$1.getBuffer(RenderType.entityTranslucentEmissive($2, false))""")
		replace("""\bRenderType\.debugLineStrip\([\d.]+\)""", """net.minecraft.client.renderer.rendertype.RenderTypes.lines( )""", """\bnet\.minecraft\.client\.renderer\.rendertype\.RenderTypes\.lines\( \)""", """RenderType.debugLineStrip(2.0)""")
	}
	// LevelRenderer.getLightColor(level, state, pos) (3 Argumente) -> LightCoordsUtil mit BrightnessGetter.DEFAULT.
	replacements.regex(is26, "!mc26_light_color_state") {
		replace("""\b(?:LevelRenderer\.getLightColor|net\.minecraft\.util\.LightCoordsUtil\.getLightCoords)\(((?:\w+\.)*\w+(?:\(\))?), ((?:\w+\.)*\w+(?:\(\))?), ((?:\w+\.)*\w+(?:\(\))?)\)""", """net.minecraft.util.LightCoordsUtil.getLightCoords(net.minecraft.util.LightCoordsUtil.BrightnessGetter.DEFAULT, $1, $2, $3)""", """\bnet\.minecraft\.util\.LightCoordsUtil\.getLightCoords\(net\.minecraft\.util\.LightCoordsUtil\.BrightnessGetter\.DEFAULT, """, """LevelRenderer.getLightColor(""")
	}
	// GameRenderer: getDepthFar -> Kamera-Render-State; Lichttextur aktualisiert sich selbst; keine globalen Vanilla-Shader.
	replacements.regex(is26, "!mc26_game_renderer") {
		replace("""\bmc\.gameRenderer\.getDepthFar\(\)""", """mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState.depthFar""", """\bmc\.gameRenderer\.gameRenderState\(\)\.levelRenderState\.cameraRenderState\.depthFar""", """mc.gameRenderer.getDepthFar()""")
		replace("""\bmc\.gameRenderer\.lightTexture\(\)\.updateLightTexture\(""", """com.hbm_m.platform.legacy.client.LegacyClient.updateLightTexture(""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.updateLightTexture\(""", """mc.gameRenderer.lightTexture().updateLightTexture(""")
		replace("""\b(?:net\.minecraft\.client\.renderer\.)?GameRenderer\.(get\w+Shader)\(\)""", """com.hbm_m.platform.legacy.client.LegacyRenderSystem.vanillaShaderInstance("$1")""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyRenderSystem\.vanillaShaderInstance\("(\w+)"\)""", """GameRenderer.$1()""")
	}
	// LevelRenderer: Frustum liegt im Render-State, Abschnitts-Invalidierung im LevelExtractor.
	replacements.regex(is26, "!mc26_level_renderer") {
		replace("""\b(mc\.levelRenderer|lr)\.getFrustum\(\)""", """net.minecraft.client.Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState.cullFrustum""", """\bnet\.minecraft\.client\.Minecraft\.getInstance\(\)\.gameRenderer\.gameRenderState\(\)\.levelRenderState\.cameraRenderState\.cullFrustum""", """mc.levelRenderer.getFrustum()""")
		replace("""\bmc\.levelRenderer\.allChanged\(\)""", """mc.levelExtractor.allChanged()""", """\bmc\.levelExtractor\.allChanged\(\)""", """mc.levelRenderer.allChanged()""")
		replace("""\bmc\.levelRenderer\.blockChanged\(mc\.level, (\w+), \w+, \w+, ([\w.]+)\)""", """mc.levelExtractor.blockChanged($1, $2)""", """\bmc\.levelExtractor\.blockChanged\((\w+), ([\w.]+)\)""", """mc.levelRenderer.blockChanged(mc.level, $1, state, state, $2)""")
	}
	// NativeImage#getPixelRGBA (lieferte ABGR) -> ARGB.toABGR(getPixel); Style#withFont(Identifier) -> FontDescription;
	// TextureManager#register(String-Präfix, DynamicTexture) -> LegacyClient.registerDynamic.
	replacements.regex(is26, "!mc26_texture_misc") {
		replace("""\b(\w+)\.getPixelRGBA\(([^()]*)\)""", """net.minecraft.util.ARGB.toABGR($1.getPixel($2))""", """\bnet\.minecraft\.util\.ARGB\.toABGR\((\w+)\.getPixel\(([^()]*)\)\)""", """$1.getPixelRGBA($2)""")
		replace("""\.withFont\((?:ResourceLocation|Identifier)(\.\w+\([^()]*\))\)""", """.withFont(new net.minecraft.network.chat.FontDescription.Resource(net.minecraft.resources.Identifier$1))""", """\.withFont\(new net\.minecraft\.network\.chat\.FontDescription\.Resource\(net\.minecraft\.resources\.Identifier(\.\w+\([^()]*\))\)\)""", """.withFont(ResourceLocation$1)""")
		replace("""\bMinecraft\.getInstance\(\)\.getTextureManager\(\)\s*\.register\((\s*)(?="|RefStrings\.)""", """com.hbm_m.platform.legacy.client.LegacyClient.registerDynamic(Minecraft.getInstance().getTextureManager(),$1""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.registerDynamic\(Minecraft\.getInstance\(\)\.getTextureManager\(\),(\s*)""", """Minecraft.getInstance().getTextureManager().register($1""")
	}
	// Util.getPlatform().openFile(File) entfällt -> Blaze3D.openPath(Path).
	replacements.regex(is26, "!mc26_open_file") {
		replace("""\b(?:net\.minecraft\.util\.)?Util\.getPlatform\(\)\.openFile\((\w+)\)""", """com.mojang.blaze3d.Blaze3D.openPath($1.toPath())""", """\bcom\.mojang\.blaze3d\.Blaze3D\.openPath\((\w+)\.toPath\(\)\)""", """Util.getPlatform().openFile($1)""")
	}
	// LevelRenderer#renderLineBox entfällt -> LegacyClient.renderLineBox (gleiche Signaturen).
	replacements.regex(is26, "!mc26_line_box") {
		replace("""\b(?:net\.minecraft\.client\.renderer\.)?LevelRenderer\.renderLineBox\(""", """com.hbm_m.platform.legacy.client.LegacyClient.renderLineBox(""", """\bcom\.hbm_m\.platform\.legacy\.client\.LegacyClient\.renderLineBox\(""", """LevelRenderer.renderLineBox(""")
	}
	// EntityRenderDispatcher#cameraOrientation entfällt -> Kamera-Rotation.
	replacements.regex(is26, "!mc26_camera_orientation") {
		replace("""\b(\w+)\.getEntityRenderDispatcher\(\)\.cameraOrientation\(\)""", """$1.gameRenderer.mainCamera().rotation()""", """\b(\w+)\.gameRenderer\.mainCamera\(\)\.rotation\(\)""", """$1.getEntityRenderDispatcher().cameraOrientation()""")
	}
	// Blockzustände aus altem NBT (Name/Properties) -> LegacyNbtUtils liest beide Formate.
	replacements.regex(is26, "!mc26_legacy_block_state") {
		replace("""\bNbtUtils\.readBlockState\(""", """com.hbm_m.platform.legacy.LegacyNbtUtils .readBlockState(""", """\bcom\.hbm_m\.platform\.legacy\.LegacyNbtUtils \.readBlockState\(""", """NbtUtils.readBlockState(""")
	}
	// Rüstungsprüfung: Vanilla-Rüstung ist auf 26.x kein ArmorItem mehr -> platform/legacy/ArmorItemView erkennt beides.
	replacements.regex(is26, "!mc26_armor_item_view") {
		replace("""\b(\w+)\.getItem\(\) instanceof ArmorItem (armorItem|a)\b""", """com.hbm_m.platform.legacy.ArmorItemView.of($1) instanceof com.hbm_m.platform.legacy.ArmorItemView $2""", """\bcom\.hbm_m\.platform\.legacy\.ArmorItemView\.of\((\w+)\) instanceof com\.hbm_m\.platform\.legacy\.ArmorItemView (armorItem|a)\b""", """$1.getItem() instanceof ArmorItem $2""")
		replace("""\bvoid playEquipSound\(ArmorItem armorItem\)""", """void playEquipSound(com.hbm_m.platform.legacy.ArmorItemView armorItem)""", """\bvoid playEquipSound\(com\.hbm_m\.platform\.legacy\.ArmorItemView armorItem\)""", """void playEquipSound(ArmorItem armorItem)""")
		replace("""\b(\w+)\.getItem\(\) instanceof ArmorItem(?=\s*[)&|;])""", """com.hbm_m.platform.legacy.ArmorItemView.isArmor($1)""", """\bcom\.hbm_m\.platform\.legacy\.ArmorItemView\.isArmor\((\w+)\)""", """$1.getItem() instanceof ArmorItem""")
	}
	// GameTests: altes Annotations-System -> platform/legacy/gametest (LegacyGameTests registriert für 26.x).
	replacements.regex(is26, "!mc26_gametest") {
		replace("""\bnet\.minecraft\.gametest\.framework\.GameTest\b""", """com.hbm_m.platform.legacy.gametest.GameTest""", """\bcom\.hbm_m\.platform\.legacy\.gametest\.GameTest\b""", """net.minecraft.gametest.framework.GameTest""")
		replace("""\bnet\.(?:neoforged\.neoforge|minecraftforge)\.gametest\.(GameTestHolder|PrefixGameTestTemplate)\b""", """com.hbm_m.platform.legacy.gametest.$1""", """\bcom\.hbm_m\.platform\.legacy\.gametest\.(GameTestHolder|PrefixGameTestTemplate)\b""", """net.minecraftforge.gametest.$1""")
		replace("""\bnet\.(?:neoforged\.neoforge|minecraftforge)\.event\.RegisterGameTestsEvent\b""", """com.hbm_m.platform.legacy.gametest.RegisterGameTestsEvent""", """\bcom\.hbm_m\.platform\.legacy\.gametest\.RegisterGameTestsEvent\b""", """net.minecraftforge.event.RegisterGameTestsEvent""")
		replace("""\bnew GameTestAssertException\(""", """com.hbm_m.platform.legacy.gametest.LegacyGameTestAsserts .of(""", """\bcom\.hbm_m\.platform\.legacy\.gametest\.LegacyGameTestAsserts \.of\(""", """new GameTestAssertException(""")
		replace("""\bhelper\.getBlockEntity\(""", """com.hbm_m.platform.legacy.gametest.LegacyGameTestAsserts .blockEntity(helper, """, """\bcom\.hbm_m\.platform\.legacy\.gametest\.LegacyGameTestAsserts \.blockEntity\(helper, """, """helper.getBlockEntity(""")
		replace("""\be\.getValue\(\)\.getResultItem\(helper\.getLevel\(\)\.registryAccess\(\)\)""", """com.hbm_m.platform.legacy.gametest.LegacyGameTestAsserts .resultItem(e.getValue(), helper.getLevel())""", """\bcom\.hbm_m\.platform\.legacy\.gametest\.LegacyGameTestAsserts \.resultItem\(e\.getValue\(\), helper\.getLevel\(\)\)""", """e.getValue().getResultItem(helper.getLevel().registryAccess())""")
		replace("""\bnet\.minecraft\.world\.entity\.animal\.Pig\b""", """net.minecraft.world.entity.animal.pig.Pig""", """\bnet\.minecraft\.world\.entity\.animal\.pig\.Pig\b""", """net.minecraft.world.entity.animal.Pig""")
		replace("""\.getServer\(\)\.getStructureManager\(\)""", """.getServer().getStructureTemplateManager()""", """\.getServer\(\)\.getStructureTemplateManager\(\)""", """.getServer().getStructureManager()""")
		replace("""\bstate\.entityInside\(helper\.getLevel\(\), pos, living\)""", """state.entityInside(helper.getLevel(), pos, living, net.minecraft.world.entity.InsideBlockEffectApplier.NOOP, true)""", """\bstate\.entityInside\(helper\.getLevel\(\), pos, living, net\.minecraft\.world\.entity\.InsideBlockEffectApplier\.NOOP, true\)""", """state.entityInside(helper.getLevel(), pos, living)""")
		replace("""\bsize\.getInt\((\d)\)""", """size.getIntOr($1, 0)""", """\bsize\.getIntOr\((\d), 0\)""", """size.getInt($1)""")
		replace("""\.withPermission\(4\)""", """.withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.OWNER)""", """\.withPermission\(net\.minecraft\.server\.permissions\.LevelBasedPermissionSet\.OWNER\)""", """.withPermission(4)""")
		replace("""\bdev\.architectury\.impl\.NetworkAggregator\.S2C_TYPE\.containsKey\(""", """com.hbm_m.platform.legacy.RawNetwork.hasType(""", """\bcom\.hbm_m\.platform\.legacy\.RawNetwork\.hasType\(""", """dev.architectury.impl.NetworkAggregator.S2C_TYPE.containsKey(""")
		replace("""\breturn NetworkManager\.toPacket\(NetworkManager\.Side\.S2C, id, buf\);""", """return com.hbm_m.platform.legacy.RawNetwork.toPacket(NetworkManager.Side.S2C, id, buf, helper.getLevel().getServer().registryAccess());""", """\breturn com\.hbm_m\.platform\.legacy\.RawNetwork\.toPacket\(NetworkManager\.Side\.S2C, id, buf, helper\.getLevel\(\)\.getServer\(\)\.registryAccess\(\)\);""", """return NetworkManager.toPacket(NetworkManager.Side.S2C, id, buf);""")
	}
	// Merge von machines (Dez. 2026): Rüstungs-Layer, Helmlampe, WIAJ-Darsteller, Tests.
	replacements.regex(is26, "!mc26_raw_gl_stubs") {
		replace("""(?<![\w.])(?:com\.hbm_m\.client\.render\.shader\.)?(HeadlampMobLayer|NukeCloudMask|RawThermalVision)(?=\.\w+\(|::)""", """com.hbm_m.platform.legacy.client.render.RawGlStubs26.$1""", """(?!)""", """$0""")
	}
	replacements.regex(is26, "!mc26_sbw_stubs") {
		replace("""(?<![\w.])(?:com\.hbm_m\.(?:client\.)?compat\.sbw\.)?(SbwEntityRegistrar|SbwBulletCompat|SbwClientRegistrar|Brdm2NucleusRenderer)(?=\.\w+\()""", """com.hbm_m.platform.legacy.SbwStubs26.$1""", """(?!)""", """$0""")
	}
	replacements.regex(is26, "!mc26_machines_merge") {
		replace("""\bnearest\.value\(\)\.getPrecipitationAt\(center\)""", """nearest.value().getPrecipitationAt(center, level.getSeaLevel())""", """(?!)""", """$0""")
		replace("""\bnew BufferBuilder\(storage, mode, format\)""", """new BufferBuilder(storage, mode.topology(), format)""", """(?!)""", """$0""")
		replace("""\bvar (silo|set) = sets\.get\(""", """var $1 = sets.getValue(""", """(?!)""", """$0""")
		replace("""\binitial\.hasPostProcess\(level, absolute\)""", """initial.getPostProcessPos(level, absolute) != null""", """(?!)""", """$0""")
		replace("""\bnet\.minecraft\.world\.entity\.player\.Player player, boolean willHarvest\b""", """net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack hbm_mTool, boolean willHarvest""", """(?!)""", """$0""")
		replace("""\.hasPostProcess\(\(state, level, pos\) -> true\)""", """.postProcess((state, level, pos) -> pos)""", """(?!)""", """$0""")
		replace("""\bPlayerInteractEvent\.EntityInteractSpecific event\b""", """PlayerInteractEvent.EntityInteract event""", """(?!)""", """$0""")
		replace("""\bp == camera\.getEntity\(\)""", """p == camera.entity()""", """(?!)""", """$0""")
		replace("""\bmain\.viewWidth\b""", """main.width""", """(?!)""", """$0""")
		replace("""\bmain\.viewHeight\b""", """main.height""", """(?!)""", """$0""")
		replace("""\b(m|parentModel|getParentModel\(\))\.young\b""", """com.hbm_m.platform.legacy.client.entity.LegacyLivingLayer.young($1)""", """(?!)""", """$0""")
		replace("""(?<!\w)EntityRenderer<\?>""", """EntityRenderer<?, ?>""", """(?!)""", """$0""")
		replace("""\bimport net\.minecraft\.client\.resources\.PlayerSkin;""", """import net.minecraft.world.entity.player.PlayerModelType;""", """(?!)""", """$0""")
		replace("""(?<![\w.])PlayerSkin\.Model\b""", """PlayerModelType""", """(?!)""", """$0""")
		replace("""\bent\.getType\(\)\.is\(""", """ent.typeHolder().is(""", """(?!)""", """$0""")
		replace("""\bent\.getTags\(\)""", """ent.entityTags()""", """(?!)""", """$0""")
		replace("""\bcase KEYSYM ->""", """case KEYBOARD ->""", """(?!)""", """$0""")
		replace("""\bo\.graphicsMode\(\)\.get\(\)""", """com.hbm_m.platform.legacy.client.GraphicsStatus.current(o)""", """(?!)""", """$0""")
		replace("""\btransform\.apply\(leftHand, ps\)""", """transform.apply(leftHand, ps.last())""", """(?!)""", """$0""")
		replace("""\.getBlockPosition\(\)""", """.blockPosition()""", """(?!)""", """$0""")
		replace("""\bnet\.minecraft\.util\.Mth\.lerp\(pt, pl\.oBob, pl\.bob\)""", """(pl instanceof net.minecraft.client.player.AbstractClientPlayer acp ? acp.avatarState().getInterpolatedBob(pt) : 0.0F)""", """(?!)""", """$0""")
		replace("""\bhp\.getX\(\)""", """hp.x()""", """(?!)""", """$0""")
		replace("""\bhp\.getY\(\)""", """hp.y()""", """(?!)""", """$0""")
		replace("""\bhp\.getZ\(\)""", """hp.z()""", """(?!)""", """$0""")
		replace("""\bres\.getResult\(\) == InteractionResult\.SUCCESS""", """res instanceof InteractionResult.Success""", """(?!)""", """$0""")
		replace("""\bmc\.tell\(mc::stop\)""", """mc.schedule(mc::stop)""", """(?!)""", """$0""")
		replace("""\bRenderType (XRAY_QUADS|DEPTH_QUADS) = RenderType\.create\(""", """RenderType $1 = create(""", """(?!)""", """$0""")
		replace("""\? dispatcher\.getRenderer\(this\.fakeBe\) : null;""", """? (com.hbm_m.platform.legacy.client.LegacyBer<BlockEntity>) (Object) dispatcher.getRenderer (this.fakeBe) : null;""", """(?!)""", """$0""")
	}
	// Wärmebild-Vollshader (alte PostChain-API) -> Platzhalter in platform/legacy/client.
	replacements.string(is26, "!mc26_thermal") {
		replace("import com.hbm_m.powerarmor.overlay.HbmThermalHandler;", "import com.hbm_m.platform.legacy.client.HbmThermalHandler;")
	}
	// ArmorMaterial.Layer (NeoForge-getArmorTexture) gibt es nicht mehr -> Platzhalter in der ArmorItem-Brücke.
	replacements.regex(is26, "!mc26_armor_layer") {
		replace("""\bnet\.minecraft\.world\.item\.(?:equipment\.)?ArmorMaterial\.Layer\b""", """com.hbm_m.platform.legacy.ArmorItem.Layer""", """\bcom\.hbm_m\.platform\.legacy\.ArmorItem\.Layer\b""", """net.minecraft.world.item.ArmorMaterial.Layer""")
	}
	// Werkzeuge: Tier/SwordItem/TieredItem/DiggerItem/HoeItem gibt es nicht mehr (ToolMaterial + Item-Komponenten).
	replacements.regex(is26, "!mc26_tools") {
		replace("""\bnet\.minecraft\.world\.item\.(Tier|Tiers|TieredItem|SwordItem|DiggerItem|HoeItem)\b""", """com.hbm_m.platform.legacy.$1""", """\bcom\.hbm_m\.platform\.legacy\.(Tier|Tiers|TieredItem|SwordItem|DiggerItem|HoeItem)\b""", """net.minecraft.world.item.$1""")
	}
	replacements.string(is26, "!mc26_flying_mob") {
		replace("import net.minecraft.world.entity.FlyingMob;", "import com.hbm_m.platform.legacy.FlyingMob;")
	}
	replacements.string(is26, "!mc26_spawn_egg") {
		replace("import dev.architectury.core.item.ArchitecturySpawnEggItem;", "import com.hbm_m.platform.legacy.ArchitecturySpawnEggItem;")
	}
	// UseAnim heißt seit 1.21.2 ItemUseAnimation (gleiche Konstanten).
	replacements.regex(is26, "!mc26_use_anim") {
		replace("""\bUseAnim\b""", """ItemUseAnimation""", """\bItemUseAnimation\b""", """UseAnim""")
	}
	replacements.regex(is26, "!mc26_custom_recipe") {
		replace("""\bextends CustomRecipe\b""", """extends com.hbm_m.platform.legacy.LegacyCustomRecipe""", """\bextends com\.hbm_m\.platform\.legacy\.LegacyCustomRecipe\b""", """extends CustomRecipe""")
	}
	replacements.regex(is26, "!mc26_simple_crafting_serializer_new") {
		replace("""\bnew (?:net\.minecraft\.world\.item\.crafting\.)?SimpleCraftingRecipeSerializer<>\(""", """com.hbm_m.platform.legacy.CustomRecipeSerializers.simple(""", """\bcom\.hbm_m\.platform\.legacy\.CustomRecipeSerializers\.simple\(""", """new SimpleCraftingRecipeSerializer<>(""")
	}
	replacements.regex(is26, "!mc26_simple_crafting_serializer_type") {
		replace("""(?<![\w.])SimpleCraftingRecipeSerializer<""", """net.minecraft.world.item.crafting. RecipeSerializer<""", """\bnet\.minecraft\.world\.item\.crafting\. RecipeSerializer<""", """SimpleCraftingRecipeSerializer<""")
	}
	replacements.string(is26, "!mc26_simple_crafting_serializer_import") {
		replace("import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;", "import net.minecraft.world.item.crafting.RecipeSerializer ;")
	}
	replacements.regex(is26, "!mc26_recipe_serializer_register") {
		replace("""\(\) -> ([\w.]+)\.Serializer\.INSTANCE\)""", """() -> $1.Serializer.INSTANCE.vanilla())""", """\(\) -> ([\w.]+)\.Serializer\.INSTANCE\.vanilla\(\)\)""", """() -> $1.Serializer.INSTANCE)""")
	}
	replacements.regex(is26, "!mc26_block_atlas") {
		replace("""(?:\bnet\.minecraft\.world\.inventory\.)?\bInventoryMenu\.BLOCK_ATLAS\b""", """net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS""", """(?!)""", """$0""")
	}
	replacements.regex(is26, "!mc26_identifier") {
		// Keep Java strings such as "Fluid Identifier" intact on reset. JVM descriptors in
		// @At targets are type references even though they are inside a quoted string.
		val outsideString = """(?=(?:[^"\\\r\n]++|\\.|"(?:[^"\\\r\n]++|\\.)*+")*+(?:\r|\n|\z))"""
		val resourceType = """(?<=net[./]minecraft[./]resources[./])"""
		replace("""(?:${resourceType}ResourceLocation\b|\bResourceLocation\b$outsideString)""", "Identifier",
			"""(?:${resourceType}Identifier\b|(?<![-\w])Identifier\b(?!-)$outsideString)""", "ResourceLocation")
	}
}
