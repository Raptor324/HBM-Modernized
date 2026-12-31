@file:Suppress("unused", "DuplicatedCode")

import dev.kikugie.fletching_table.extension.FletchingTableExtension
import dev.kikugie.stonecutter.build.StonecutterBuildExtension
import me.modmuss50.mpp.ModPublishExtension
import me.modmuss50.mpp.ReleaseType
import org.gradle.api.file.DuplicatesStrategy
import org.gradle.api.JavaVersion
import org.gradle.api.NamedDomainObjectContainer
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.dsl.RepositoryHandler
import org.gradle.api.artifacts.repositories.MavenArtifactRepository
import org.gradle.api.plugins.JavaPluginExtension
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Copy
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.external.javadoc.StandardJavadocDocletOptions
import org.gradle.internal.extensions.stdlib.toDefaultLowerCase
import org.gradle.jvm.tasks.Jar
import org.gradle.kotlin.dsl.*
import org.gradle.language.jvm.tasks.ProcessResources
import org.gradle.plugins.ide.idea.model.IdeaModel
import java.io.File
import java.util.*
import java.util.zip.ZipFile
import javax.inject.Inject

fun Project.prop(name: String): String = (findProperty(name) ?: "") as String

fun Project.env(variable: String): String? = providers.environmentVariable(variable).orNull

fun Project.envTrue(variable: String): Boolean = env(variable)?.toDefaultLowerCase() == "true"

fun RepositoryHandler.strictMaven(
	url: String, vararg groups: String, configure: MavenArtifactRepository.() -> Unit = {}
) = exclusiveContent {
	forRepository { maven(url) { configure() } }
	filter { groups.forEach(::includeGroup) }
}

abstract class ModPlatformPlugin @Inject constructor() : Plugin<Project> {
	override fun apply(project: Project) = with(project) {
		val inferredLoader = project.buildFile.name.substringAfter('.').replace(".gradle.kts", "")
		val inferredLoaderIsFabric = inferredLoader == "fabric"

		val extension = extensions.create("platform", ModPlatformExtension::class.java).apply {
			loader.convention(inferredLoader)
			jarTask.convention(if (inferredLoaderIsFabric) "remapJar" else "jar")
			sourcesJarTask.convention(if (inferredLoaderIsFabric) "remapSourcesJar" else "sourcesJar")
		}

		// НЕ убирать kotlin.jvm/ksp: mixin annotation processing в ModDevGradle 2.x
		// идёт через KSP (генерация mixin-refmap), без плагина конфигурация падает с
		// "Mixin annotation processing requires KSP plugin".
		listOf(
			"org.jetbrains.kotlin.jvm",
			"com.google.devtools.ksp",
			"dev.kikugie.fletching-table"
		).forEach { apply(plugin = it) }

		afterEvaluate {
			configureProject(extension)
		}
	}

	private fun Project.configureProject(extension: ModPlatformExtension) {
		val loader = extension.loader.get()
		val isFabric = loader == "fabric"
		val isNeoForge = loader == "neoforge"
		val isForge = loader == "forge"

		val modId = prop("mod.id")
		val modVersion = prop("mod.version")
		val channelTag = prop("mod.channel_tag")
		val mcVersion = prop("deps.minecraft")

		val stonecutter = extensions.getByType<StonecutterBuildExtension>()

		listOf(
			"java",
			"me.modmuss50.mod-publish-plugin",
			"idea",
		).forEach { apply(plugin = it) }

		version = "$modVersion$channelTag+$mcVersion-$loader"

		extension.requiredJava.set(
			when {
				stonecutter.eval(stonecutter.current.version, ">=26.1") -> JavaVersion.VERSION_25
				stonecutter.eval(stonecutter.current.version, ">=1.20.6") -> JavaVersion.VERSION_21
				stonecutter.eval(stonecutter.current.version, ">=1.18") -> JavaVersion.VERSION_17
				stonecutter.eval(stonecutter.current.version, ">=1.17") -> JavaVersion.VERSION_16
				else -> JavaVersion.VERSION_1_8
			}
		)

		if (isFabric) {
			extension.dependencies { required("java") { versionRange = ">=${extension.requiredJava.get().majorVersion}" } }
		}

		configureFletchingTable()
		normalizeMixinEntries()
		val modern = name.startsWith("26.")
		val flashbackDumpEntry = "assets/$modId/compat/hbm_022_registry_dump.json"
		val includeFlashbackDump = providers.gradleProperty("includeFlashbackDump")
			.map { it.equals("true", ignoreCase = true) }
			.orElse(false)
			.get() && isNeoForge && mcVersion == "1.21.1"
		tasks.named<Jar>("jar") {
			inputs.property("includeFlashbackDump", includeFlashbackDump)
			if (!modern) exclude("mixins.$modId.mc26.json")
			// Dev runs use the classes directory. Strip test-only resources and hooks only on packaging.
			exclude("com/hbm_m/platform/legacy/gametest/**", "com/hbm_m/mixin/GameTestServerMassSaveMixin*.class",
				"data/sbw_trace/**", "data/mk5_profile/**", "data/tf_integration/**",
				"com/hbm_m/client/dev/Mk5ClientBench*.class",
				"com/hbm_m/client/dev/GlSmokeTestHook*.class",
				"com/hbm_m/client/dev/BarrelFillClientTestHook*.class",
				"com/hbm_m/client/dev/GrenadeThrowClientTestHook*.class",
				"com/hbm_m/client/dev/IconExportHook*.class",
				"com/hbm_m/client/dev/MultiblockBoundsAuditHook*.class",
				"com/hbm_m/client/dev/WiajPreviewExportHook*.class",
				"com/hbm_m/client/render/debug/CraterProfiler*.class",
				"com/hbm_m/client/render/debug/CraterSession*.class",
				"com/hbm_m/platform/Mk5BenchWorld*.class",
				"mk5/**")
			if (!includeFlashbackDump) {
				exclude(flashbackDumpEntry)
			}
			for (folder in listOf("structure", "structures")) {
				for (size in listOf("3x3x3", "5x5x5", "15x7x15")) {
					exclude("data/$modId/$folder/empty$size.nbt")
				}
			}
			filesMatching(listOf("mixins.$modId.json", "mixins.$modId.refmap.json")) {
				filter(GameTestMixinFilter::class.java)
			}
			doLast {
				ZipFile(archiveFile.get().asFile).use { zip ->
					val mixinTypes = mutableSetOf<String>()
					verifyMixinConfig(zip, "mixins.$modId.json", mixinTypes)
					verifyMixinConfig(zip, "mixins.$modId.visual.json", mixinTypes)
					if (modern) verifyMixinConfig(zip, "mixins.$modId.mc26.json", mixinTypes)
					val paths = hashSetOf<String>()
					for (entry in zip.entries().asSequence()) {
						check(!entry.name.startsWith("com/hbm_m/test/") &&
							!entry.name.endsWith("GameTest.class") &&
							!entry.name.contains("GameTestServerMassSaveMixin")) {
							"GameTest in runtime jar: ${entry.name}"
						}
						check(!entry.name.startsWith("mk5/") &&
							(includeFlashbackDump || entry.name != flashbackDumpEntry) &&
							!entry.name.contains("Mk5ClientBench") &&
							!entry.name.contains("GlSmokeTestHook") &&
							!entry.name.contains("BarrelFillClientTestHook") &&
							!entry.name.contains("GrenadeThrowClientTestHook") &&
							!entry.name.contains("IconExportHook") &&
							!entry.name.contains("MultiblockBoundsAuditHook") &&
							!entry.name.contains("WiajPreviewExportHook") &&
							!entry.name.contains("Mk5BenchWorld") &&
							!entry.name.contains("CraterProfiler") &&
							!entry.name.contains("CraterSession")) {
							"Dev-only artifact in runtime jar: ${entry.name}"
						}
						if (!entry.isDirectory && (entry.name.startsWith("assets/") || entry.name.startsWith("data/"))) {
							check(paths.add(entry.name)) { "Duplicate resource: " + entry.name }
						}
					}
					val required = mutableListOf("assets/$modId/lang/en_us.json", "assets/$modId/lang/ru_ru.json",
						"assets/$modId/models/item/", "assets/$modId/textures/", "assets/$modId/sounds/",
						"data/$modId/worldgen/placed_feature/", "data/$modId/tags/")
					if (includeFlashbackDump) {
						required.add(flashbackDumpEntry)
					}
					for (kind in listOf("recipe", "loot_table")) {
						required.add("data/$modId/" + kind + (if (isForge) "s/" else "/"))
					}
					if (modern) required.addAll(listOf("assets/$modId/items/", "data/$modId/worldgen/feature/"))
					for (prefix in required) {
						check(paths.any { it.startsWith(prefix) }) { "Missing packaged resource: $prefix" }
					}
				}
			}
		}
		configureJarTask(modId, loader)
		configureIdea()
		configureProcessResources(isFabric, isNeoForge, isForge, modId, "$modVersion$channelTag", mcVersion, extension, extension.requiredJava.get())
		if (isForge || isNeoForge) {
			registerNucleusMeshCompiler(stonecutter.current.version)
			registerDevRuntimeSupport(stonecutter.current.version)
		}
		if (isNeoForge) {
			registerNeoForgeResourceNormalizer()
		}
		registerShaderValidator()
		configureJava(stonecutter, extension.requiredJava.get())
		registerBuildAndCollectTask(extension, "$modVersion$channelTag")
		registerCompiledClassesGuard(extension.jarTask.get())
		configurePublishing(extension, loader, stonecutter, "$modVersion$channelTag", channelTag, version.toString())
	}

	private fun Project.configureJarTask(modId: String, loader: String) {
		val isForge = loader == "forge"

		tasks.withType<Jar>().configureEach {
			archiveBaseName.set(modId)
			duplicatesStrategy = DuplicatesStrategy.EXCLUDE
			if (isForge) {
				manifest.attributes(
					"MixinConfigs" to "${prop("mod.mixin_config")},mixins.$modId.visual.json"
				)
			}
		}
	}

	private fun Project.configureProcessResources(
		isFabric: Boolean,
		isNeoForge: Boolean,
		isForge: Boolean,
		modId: String,
		modVersion: String,
		mcVersion: String,
		extension: ModPlatformExtension,
		requiredJava: JavaVersion
	) {
		// All targets share the same Crowdin and generated translations.
		val languagePath = "assets/$modId/lang/*.json"
		val shared = rootProject.tasks
		val languages = if ("prepareLanguages" in shared.names) shared.named("prepareLanguages")
		else shared.register<org.gradle.api.tasks.Sync>("prepareLanguages") {
			duplicatesStrategy = DuplicatesStrategy.EXCLUDE
			includeEmptyDirs = false
			from(rootProject.file("src/main/resources")) { include(languagePath) }
			from(rootProject.file("src/generated/resources")) { include(languagePath) }
			into(rootProject.layout.buildDirectory.dir("generated/languages"))
			doLast {
				val langDir = File(destinationDir, "assets/$modId/lang")
				if (!langDir.isDirectory) return@doLast

				fun parseJson(file: File): Any? = groovy.json.JsonSlurper().parse(file)

				// en_us сортируется первым: всё, что ему структурно идентично,
				// гарантированно попадёт в дубликаты и будет удалено.
				val candidates = (langDir.listFiles { f: File -> f.isFile && f.extension == "json" } ?: emptyArray())
					.sortedBy { if (it.name == "en_us.json") "" else it.name }

				val uniqueContents = mutableListOf<Any?>()
				var removed = 0
				for (candidate in candidates) {
					try {
						val content = parseJson(candidate)
						if (uniqueContents.any { it == content }) {
							if (candidate.delete()) removed++
						} else {
							uniqueContents.add(content)
						}
					} catch (e: Exception) {
						logger.warn("Skipping ${candidate.name}: failed to parse JSON (${e.message})")
					}
				}
				if (removed > 0) logger.lifecycle("prepareLanguages: removed $removed duplicate lang files (identical to en_us or to each other)")
			}
		}
		the<SourceSetContainer>().getByName("main").resources.exclude(languagePath)
		tasks.named<ProcessResources>("processResources") {
			from(languages)
			dependsOn(tasks.named("stonecutterGenerate"))
			// kspKotlin обязателен: это mixin annotation processing (refmap), не «мёртвый» таск.
			dependsOn("kspKotlin")
			duplicatesStrategy = DuplicatesStrategy.EXCLUDE

			// Лицензии и NOTICE кладутся в META-INF каждого JAR (см. NOTICE.md).
			from(rootProject.files("LICENSE", "LICENSE.LESSER", "NOTICE.md")) {
				into("META-INF")
			}

			filesMatching("*.mixins.json") { expand("java" to "JAVA_${requiredJava.majorVersion}") }

			var contributors = prop("mod.contributors")
			var authors = prop("mod.authors")
			var issuesUrl = prop("mod.issues_url")
			if (issuesUrl == "") issuesUrl = prop("mod.sources_url") + "/issues"

			if (isFabric) {
				contributors = contributors.replace(", ", "\", \"")
				authors = authors.replace(", ", "\", \"")
			}

			val dependencies = buildDependenciesBlock(isFabric, modId, extension.dependencies)

			val javafmlRange = prop("deps.javafml_range").ifBlank { "[47,)" }
			val forgeDepRange = prop("deps.forge_dependency_range").ifBlank { "[1,)" }
			val minecraftDepRange = prop("deps.minecraft_dependency_range").ifBlank { "[$mcVersion,1.21)" }
			val architecturyDepRange = "[${prop("deps.architectury")},)"
			val clothConfigDepRange = "[${prop("deps.cloth-config")},)"

			val props = mapOf(
				"version" to modVersion,
				"minecraft" to mcVersion,
				"id" to modId,
				"name" to prop("mod.name"),
				"group" to prop("mod.group"),
				"authors" to authors,
				"contributors" to contributors,
				"license" to prop("mod.license"),
				"description" to prop("mod.description"),
				"issues_url" to issuesUrl,
				"homepage_url" to prop("mod.homepage_url"),
				"sources_url" to prop("mod.sources_url"),
				"discord_url" to prop("mod.discord_url"),
				"dependencies" to dependencies,
				"mixin_config" to prop("mod.mixin_config"),
				"javafml_range" to javafmlRange,
				// Старые имена плейсхолдеров (шаблон mods.toml как в Forge MDK / legacy Gradle)
				"loader_version_range" to javafmlRange,
				"mod_license" to prop("mod.license"),
				"mod_id" to modId,
				"mod_version" to modVersion,
				"mod_name" to prop("mod.name"),
				"mod_authors" to authors,
				"mod_description" to prop("mod.description"),
				"forge_version_range" to forgeDepRange,
				"minecraft_version_range" to minecraftDepRange,
				"architectury_version_range" to architecturyDepRange,
				"cloth_config_version_range" to clothConfigDepRange
			)

			when {
				isFabric -> {
					filesMatching("fabric.mod.json") { expand(props) }
					exclude("META-INF/mods.toml", "META-INF/neoforge.mods.toml", "aw/*.cfg", ".cache", "pack.mcmeta")
				}

				isNeoForge -> {
					filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
					exclude("META-INF/mods.toml", "fabric.mod.json", "aw/*.accesswidener", ".cache", "pack.mcmeta")
				}

				isForge -> {
					filesMatching("META-INF/mods.toml") { expand(props) }
					exclude("META-INF/neoforge.mods.toml", "fabric.mod.json", "aw/*.accesswidener", ".cache")
				}
			}


		}
	}

	private fun buildDependenciesBlock(
		isFabric: Boolean, modId: String, deps: DependenciesConfig
	): String = if (isFabric) {
		buildString {
			fun joinGroup(
				name: String, container: NamedDomainObjectContainer<Dependency>
			): String? {
				if (container.isEmpty()) return null
				val entries = container.joinToString(",\n    ") {
					"\"${it.modid.get()}\": \"${it.versionRange.get()}\""
				}
				return "\n  \"$name\": {\n    $entries\n  }"
			}

			val groups = listOfNotNull(
				joinGroup("depends", deps.required),
				joinGroup("recommends", deps.optional),
				joinGroup("breaks", deps.incompatible)
			)

			append(groups.joinToString(","))
		}
	} else {
		buildString {
			fun appendBlock(container: NamedDomainObjectContainer<Dependency>, type: String) {
				container.forEach {
					appendLine(
						"""

						[[dependencies.$modId]]
						modId = "${it.modid.get()}"
						side = "${it.environment.get().uppercase(Locale.getDefault())}"
                        versionRange = "${it.forgeVersionRange.get()}"
						mandatory = ${if (type == "required") "true" else "false"}
                        type = "$type"
						""".replace("                  ", "").trimIndent()
					)
				}
			}

			appendBlock(deps.required, "required")
			appendBlock(deps.optional, "optional")
			appendBlock(deps.incompatible, "incompatible")
		}
	}

	private fun Project.configureJava(stonecutter: StonecutterBuildExtension, requiredJava: JavaVersion) {
		extensions.configure<JavaPluginExtension>("java") {
			sourceCompatibility = requiredJava
			targetCompatibility = requiredJava
		}

		// sources/javadoc-джарки нужны только публикации и buildAndCollect. withSourcesJar()/
		// withJavadocJar() цепляют их к assemble, и каждый дев-билд тратил на них ~15-20 c
		// (zip 20k исходников + javadoc-генерация). Поэтому регистрируем вручную, вне
		// assemble: зависимости проставлены явно (buildAndCollect — через from(Task),
		// публикация — через dependsOn ниже).
		// Источники захватываются ВНЕ лямбды конфигурации: внутри неё receiver — таск,
		// и the<SourceSetContainer>() искал бы расширение у таска, а не у проекта.
		val mainSourceSet = the<SourceSetContainer>().named("main")
		val javadocTask = tasks.named("javadoc")
		val sourcesJar = tasks.register<Jar>("sourcesJar") {
			archiveClassifier = "sources"
			from(mainSourceSet.map { it.allSource })
		}
		val javadocJar = tasks.register<Jar>("javadocJar") {
			archiveClassifier = "javadoc"
			from(javadocTask)
		}
		if (prop("withDocs").equals("true", ignoreCase = true) || envTrue("WITH_DOCS")) {
			tasks.named("assemble") {
				dependsOn(sourcesJar, javadocJar)
			}
		}

		// Javadoc: UTF-8; не валим build из-за несовместимых/незавершённых комментариев (doclint, битые @link)
		tasks.withType<Javadoc>().configureEach {
			isFailOnError = false
			(options as StandardJavadocDocletOptions).encoding = "UTF-8"
			(options as StandardJavadocDocletOptions).charSet = "UTF-8"
		}
	}

	private fun Project.configureIdea() {
		extensions.configure<IdeaModel>("idea") {
			module {
				isDownloadJavadoc = true
				isDownloadSources = true
			}
		}
	}

	private fun Project.configureFletchingTable() {
		extensions.configure<FletchingTableExtension> {
			mixins.create("main").apply {
				mixin("default", prop("mod.mixin_config"))
			}
		}
	}

	/**
	 * FletchingTable haengt voll qualifizierte Mixins aus fremden Paketen (z. B. die 26.x-only
	 * com.hbm_m.platform.legacy.mixin.*) an die Haupt-Config an. Mixin loest Eintraege relativ zu "package" auf,
	 * solche Eintraege sind also nie ladbar ("mixin ... was not found") - in jeder Version entfernen.
	 * Auf 26.x sind die Legacy-Mixins ueber mixins.hbm_m.mc26.json (eigenes package) registriert.
	 */
	private fun Project.normalizeMixinEntries() {
		val configName = prop("mod.mixin_config").ifEmpty { "mixins.hbm_m.json" }
		tasks.named<ProcessResources>("processResources") {
			doLast {
				val cfg = File(destinationDir, configName)
				if (!cfg.exists()) return@doLast
				@Suppress("UNCHECKED_CAST")
				val json = groovy.json.JsonSlurper().parse(cfg) as MutableMap<String, Any?>
				// FletchingTable also appends side-specific classes to the common list.
				val visual = groovy.json.JsonSlurper().parse(File(destinationDir, "mixins.hbm_m.visual.json")) as Map<*, *>
				val sided = listOf(json["client"], json["server"], visual["client"])
					.flatMap { (it as? List<*>).orEmpty() }.toSet()
				val removed = sortedSetOf<String>()
				for (key in listOf("mixins", "client", "server")) {
					val list = json[key] as? List<*> ?: continue
					val kept = list.filterIsInstance<String>().filterNot { entry ->
						val remove = entry.startsWith("com.") || (key == "mixins" && entry in sided)
						if (remove) removed += entry
						remove
					}
					json[key] = kept
				}
				if (removed.isNotEmpty()) {
					cfg.writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(json)))
					logger.lifecycle("[mixins] Removed ${removed.size} foreign or redundant entries from $configName")
				}
			}
		}
	}

	private fun verifyMixinConfig(zip: ZipFile, name: String, seen: MutableSet<String>) {
		val entry = checkNotNull(zip.getEntry(name)) { "Missing mixin config $name" }
		val config = zip.getInputStream(entry).use { groovy.json.JsonSlurper().parse(it) as Map<*, *> }
		val pkg = config["package"] as String
		for (side in listOf("mixins", "client", "server")) {
			for (mixin in (config[side] as? List<*>).orEmpty()) {
				val type = "$pkg.$mixin"
				check(seen.add(type)) { "Duplicate mixin $type in $name" }
				check(side == "client" || !type.startsWith("$pkg.client.")) { "Client mixin $type in $side" }
				check(zip.getEntry(type.replace('.', '/') + ".class") != null) { "Missing mixin class $type in $name" }
			}
		}
	}

	private fun ModPlatformExtension.releaseJarTaskName(): String =
		if (loader.get() == "forge") "reobfJar" else jarTask.get()

	private fun Project.registerBuildAndCollectTask(extension: ModPlatformExtension, modVersion: String) {
		tasks.register<Copy>("buildAndCollect") {
			group = "build"
			from(
				tasks.named(extension.releaseJarTaskName()),
				tasks.named(extension.sourcesJarTask.get()),
				tasks.named("javadocJar").get()
			)
			into(rootProject.layout.buildDirectory.file("libs/$modVersion"))
			dependsOn("build")
		}
	}

	private fun Project.configurePublishing(
		ext: ModPlatformExtension,
		loader: String,
		stonecutter: StonecutterBuildExtension,
		modVersion: String,
		channelTag: String,
		fullVersion: String,
	) {
		val additionalVersions = (findProperty("publish.additionalVersions") as String?)?.split(',')?.map(String::trim)
			?.filter(String::isNotEmpty).orEmpty()

		val releaseType = ReleaseType.of(
			channelTag.substringAfter('-').substringBefore('.').ifEmpty { "stable" })

		extensions.configure<ModPublishExtension>("publishMods") {
			val mrStaging = envTrue("TEST_PUBLISHING_WITH_MR_STAGING")

			val modrinthAccessToken = env("MODRINTH_API_TOKEN")
			val curseforgeAccessToken = env("CURSEFORGE_API_TOKEN")
			if (!envTrue("ENABLE_PUBLISHING")) {
				dryRun = true
			}

			val jarTask = tasks.named(ext.releaseJarTaskName()).map { it as Jar }
			val srcJarTask = tasks.named(ext.sourcesJarTask.get()).map { it as Jar }
			// mpp НЕ вайрит зависимости входных файлов сам (PublishModTask просто бросает
			// FileNotFoundException, если таски не собраны; раньше sourcesJar спасал его
			// wiring в assemble) — явные dependsOn позволяют запускать публикацию standalone.
			tasks.withType<me.modmuss50.mpp.PublishModTask>().configureEach {
				dependsOn(jarTask, srcJarTask)
			}
			val currentVersion = stonecutter.current.version
			val deps = ext.dependencies

			file.set(jarTask.flatMap(Jar::getArchiveFile))
			additionalFiles.from(srcJarTask.flatMap(Jar::getArchiveFile))
			type = releaseType
			version = fullVersion
			val changelogFile = rootProject.file("CHANGELOG.md")
			changelog.set(if (changelogFile.exists()) changelogFile.readText() else "")
			modLoaders.add(loader)

			displayName = "${prop("mod.name")} $modVersion ${loader.replaceFirstChar(Char::titlecase)} $currentVersion"

			modrinth(deps, currentVersion, additionalVersions, mrStaging, modrinthAccessToken)
			if (!mrStaging) curseforge(deps, currentVersion, additionalVersions, false, curseforgeAccessToken)
		}
	}

	fun whenNotNull(stringProp: Property<String>, action: (String) -> Unit) {
		if (!stringProp.orNull.isNullOrBlank()) action(stringProp.get())
	}

	private fun ModPublishExtension.modrinth(
		deps: DependenciesConfig,
		currentVersion: String,
		additionalVersions: List<String>,
		staging: Boolean,
		acesssToken: String?
	) = modrinth {
		if (staging) apiEndpoint = "https://staging-api.modrinth.com/v2"
		projectId = project.prop("publish.modrinth")
		accessToken = acesssToken
		minecraftVersions.addAll(listOf(currentVersion) + additionalVersions)

		if (!staging) {
			deps.required.forEach { dep -> whenNotNull(dep.modrinth) { requires(it) } }
			deps.optional.forEach { dep -> whenNotNull(dep.modrinth) { optional(it) } }
			deps.incompatible.forEach { dep -> whenNotNull(dep.modrinth) { incompatible(it) } }
			deps.embeds.forEach { dep -> whenNotNull(dep.modrinth) { embeds(it) } }
		}
	}

	private fun ModPublishExtension.curseforge(
		deps: DependenciesConfig,
		currentVersion: String,
		additionalVersions: List<String>,
		staging: Boolean,
		acesssToken: String?
	) = curseforge {
		projectId = project.prop("publish.curseforge")
		accessToken = acesssToken
		minecraftVersions.addAll(listOf(currentVersion) + additionalVersions)

		deps.required.forEach { dep -> whenNotNull(dep.curseforge) { requires(it) } }
		deps.optional.forEach { dep -> whenNotNull(dep.curseforge) { optional(it) } }
		deps.incompatible.forEach { dep -> whenNotNull(dep.curseforge) { incompatible(it) } }
		deps.embeds.forEach { dep -> whenNotNull(dep.curseforge) { embeds(it) } }
	}
}

/** Remove the dev-only mixin from both the runtime mixin list and Forge mapping tables. */
class GameTestMixinFilter(reader: java.io.Reader) : java.io.FilterReader(
	java.io.StringReader(stripGameTestMixin(reader))
)

private fun stripGameTestMixin(reader: java.io.Reader): String {
	val name = "GameTestServerMassSaveMixin"
	val key = "com/hbm_m/mixin/$name"
	val json = groovy.json.JsonSlurper().parse(reader) as Map<*, *>
	(json["mixins"] as? MutableList<*>)?.remove(name)
	(json["mappings"] as? MutableMap<*, *>)?.remove(key)
	(json["data"] as? Map<*, *>)?.values?.forEach { (it as? MutableMap<*, *>)?.remove(key) }
	return groovy.json.JsonOutput.toJson(json)
}
