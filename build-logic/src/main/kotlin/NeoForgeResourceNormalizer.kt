// file: build-logic/src/main/kotlin/NeoForgeResourceNormalizer.kt
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.*
import org.gradle.kotlin.dsl.named
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.gradle.language.jvm.tasks.ProcessResources
import org.gradle.work.Incremental
import org.gradle.work.InputChanges
import java.nio.file.Files
import java.io.File

fun Project.registerNeoForgeResourceNormalizer() {
	val modern = name.startsWith("26.")
	val converted = layout.buildDirectory.dir("generated/mc26")
	val outputDir = layout.buildDirectory.dir("generated/neoResources")
	val languages = "assets/hbm_m/lang/"
	val generate = tasks.register<GenerateNeoForgeResources>("generateNeoForgeResources") {
		dependsOn(":1.20.1-forge:verifySharedData")
		mc26.set(modern)
		output.set(outputDir)
		roots.add(rootProject.file("src/main/resources"))
		roots.add(rootProject.file("src/generated/resources"))
		if (modern) {
			dependsOn("generateMc26Resources")
			roots.add(rootProject.file("src/mc26/resources"))
			roots.add(converted.get().asFile.resolve("items"))
			roots.add(converted.get().asFile.resolve("worldgen"))
		}
		for (root in roots) sources.from(fileTree(root) {
			include("data/**", "assets/**/*.json")
			exclude("$languages**")
		})
	}
	// Both ModDev runs and Jar consume the complete main output, including extra directories.
	val main = extensions.getByType<SourceSetContainer>().getByName("main")
	val mediaRoot = rootProject.file("src/main/resources")
	val mediaOutput = rootProject.layout.buildDirectory.dir("generated/neoMedia")
	val shared = rootProject.tasks
	val media = if ("prepareNeoMedia" in shared.names) shared.named("prepareNeoMedia")
	else shared.register<PrepareNeoMedia>("prepareNeoMedia") {
		sources.from(rootProject.fileTree(mediaRoot) {
			include("assets/hbm_m/**/*.png", "assets/hbm_m/**/*.ogg")
		})
		output.set(mediaOutput)
	}
	main.output.dir(mapOf("builtBy" to media), mediaOutput)
	main.output.dir(mapOf("builtBy" to generate), outputDir)
	// The shared prepareLanguages task owns translations.
	main.resources.exclude { entry ->
		val path = entry.path
		(path.startsWith("assets/hbm_m/") && (path.endsWith(".png") || path.endsWith(".ogg")) &&
				entry.file.toPath().startsWith(mediaRoot.toPath())) ||
			path == "data" || path.startsWith("data/") ||
			(path.startsWith("assets/") && path.endsWith(".json") && !path.startsWith(languages))
	}
	tasks.named<ProcessResources>("processResources") {
		dependsOn(generate, media)
	}
}

abstract class GenerateNeoForgeResources : DefaultTask() {
	@get:Incremental @get:InputFiles @get:IgnoreEmptyDirectories
	@get:PathSensitive(PathSensitivity.ABSOLUTE)
	abstract val sources: ConfigurableFileCollection
	@get:Input abstract val mc26: Property<Boolean>
	@get:OutputDirectory abstract val output: DirectoryProperty
	@get:Internal val roots = mutableListOf<File>()

	private val dirRenames = mapOf(
		"recipes" to "recipe", "advancements" to "advancement",
		"loot_tables" to "loot_table", "structures" to "structure",
	)
	private val tagRenames = mapOf(
		"blocks" to "block", "items" to "item", "entity_types" to "entity_type",
		"fluids" to "fluid", "game_events" to "game_event",
	)

	private val commonTagNames = mapOf(
		"sand" to "sands",
		"stone" to "stones",
		"cobblestone" to "cobblestones",
		"glass" to "glass_blocks",
		"glass/colorless" to "glass_blocks/colorless",
		"slimeballs" to "slime_balls",
	)
	private val commonTagReference = Regex(""""(#?)(?:forge|c):([a-z0-9_./-]+)"""")

	private fun target(path: String, shared: Boolean): String? {
		if (!path.startsWith("data/")) return path
		val parts = path.split('/').toMutableList()
		if (parts.size < 4) return path
		if (shared && mc26.get() && parts[1] == "hbm_m") {
			if (parts[2] == "forge" && parts[3] == "biome_modifier") return null
			if (parts[2] == "worldgen" && parts[3] in legacyWorldgen) return null
		}
		if (parts[1] == "forge") parts[1] = "c"
		if (parts[2] == "forge" && parts[3] == "biome_modifier") parts[2] = "neoforge"
		parts[2] = dirRenames[parts[2]] ?: parts[2]
		if (parts[2] == "tags") parts[3] = tagRenames[parts[3]] ?: parts[3]
		if (parts[1] == "hbm_m" && parts[2] == "loot_table") {
			val name = parts.last()
			if (name.startsWith("machine_battery") && name != "machine_battery_socket.json" && name != "machine_battery_redd.json"
				|| name.startsWith("capacitor_") && name != "capacitor_bus.json"
				|| name.startsWith("block_graphite_")) return null
		}
		return parts.joinToString("/")
	}

	private val legacyWorldgen = setOf("configured_carver", "configured_feature", "placed_feature", "biome", "processor_list")

	@TaskAction
	fun generate(changes: InputChanges) {
		val destination = output.get().asFile
		val changed = mutableSetOf<String>()
		// Re-resolve collisions on removal so a shadowed input becomes visible again.
		val selected = mutableMapOf<String, File>()
		val priority = mutableMapOf<String, Int>()
		fun resolve(file: File, dirty: Boolean) {
			val index = roots.indexOfFirst { file.startsWith(it) }
			val path = file.relativeTo(roots[index]).invariantSeparatorsPath
			val key = target(path, index < 2) ?: return
			if (dirty) {
				changed.add(key)
				return
			}
			val rank = index + (if (path == key) 0 else roots.size)
			if (rank < (priority[key] ?: Int.MAX_VALUE)) {
				selected[key] = file
				priority[key] = rank
			}
		}
		changes.getFileChanges(sources).forEach { resolve(it.file, true) }
		sources.files.forEach { resolve(it, false) }

		@Suppress("UNCHECKED_CAST")
		fun fixPredicate(predicate: MutableMap<String, Any>) {
			val ench = predicate.remove("enchantments") as? List<Any> ?: return
			val converted = ench.map { e ->
				val m = e as MutableMap<String, Any>
				val out = linkedMapOf<String, Any>()
				m["enchantment"]?.let { out["enchantments"] = it }
				m["levels"]?.let { out["levels"] = it }
				out
			}
			predicate["predicates"] = linkedMapOf("minecraft:enchantments" to converted)
		}

		@Suppress("UNCHECKED_CAST")
		fun walkLoot(node: Any?) {
			when (node) {
				is MutableMap<*, *> -> {
					if (node["condition"] == "minecraft:match_tool") {
						(node["predicate"] as? MutableMap<String, Any>)?.let { fixPredicate(it) }
					}
					node.values.forEach { walkLoot(it) }
				}
				is MutableList<*> -> node.forEach { walkLoot(it) }
			}
		}

		val isMc26 = mc26.get()

		// 26.x-Ingredient: "id" | "#tag" | ["id", ...] statt {"item"}/{"tag"}. null = unveraendert lassen.
		// Custom-Zutaten erkennt NeoForge 26.x am Schluessel "neoforge:ingredient_type" (nicht mehr "type");
		// Listen mit Tags/Custom-Zutaten (OreDict-Alternativen) werden zu neoforge:compound.
		fun ingredient26(node: Any?): Any? = when (node) {
			is Map<*, *> -> when {
				node.containsKey("type") -> node.entries.associate { (k, v) ->
					(if (k == "type") "neoforge:ingredient_type" else k) to v
				}
				node.containsKey("item") -> node["item"]
				node.containsKey("tag") -> "#" + node["tag"]
				else -> null
			}
			is List<*> -> {
				val converted = node.map { ingredient26(it) ?: it }
				when {
					converted.size == 1 -> converted[0]
					converted.all { it is String && !it.startsWith("#") } -> converted
					else -> mapOf("neoforge:ingredient_type" to "neoforge:compound", "children" to converted)
				}
			}
			else -> null
		}

		@Suppress("UNCHECKED_CAST")
		fun fixRecipe26(tree: Any?): Boolean {
			val map = tree as? MutableMap<String, Any?> ?: return false
			val type = map["type"] as? String ?: return false
			// hbm-Rezepte normalisiert RecipeHooks (Java); container_upgrade nutzt aber den Vanilla-Shaped-Codec
			if (!type.startsWith("minecraft:") && type != "hbm_m:container_upgrade") return false
			var changed = false
			fun swap(container: MutableMap<String, Any?>, key: String) {
				val conv = ingredient26(container[key]) ?: return
				container[key] = conv; changed = true
			}
			listOf("ingredient", "base", "addition", "template").forEach { if (map.containsKey(it)) swap(map, it) }
			(map["key"] as? MutableMap<String, Any?>)?.let { key -> key.keys.toList().forEach { swap(key, it) } }
			(map["ingredients"] as? MutableList<Any?>)?.let { list ->
				for (i in list.indices) ingredient26(list[i])?.let { list[i] = it; changed = true }
			}
			return changed
		}

		@Suppress("UNCHECKED_CAST")
		fun fixAdvancement(tree: Any?): Boolean {
			val map = tree as? MutableMap<String, Any?> ?: return false
			var changed = false
			val display = map["display"] as? MutableMap<String, Any?>
			val icon = display?.get("icon") as? MutableMap<String, Any?>
			if (icon != null && icon.containsKey("item") && !icon.containsKey("id")) {
				icon["id"] = icon.remove("item"); icon.remove("nbt"); changed = true
			}
			// Both NeoForge versions require icon.id, but only 26.x changes criteria.
			if (!isMc26) return changed
			// ClientAsset.ResourceTexture adds the textures/ prefix and .png suffix.
			val background = display?.get("background") as? String
			if (display != null && background != null && background.endsWith(".png") && ":textures/" in background) {
				display["background"] = background.replace(":textures/", ":").removeSuffix(".png")
				changed = true
			}
			(map["criteria"] as? Map<String, Any?>)?.values?.forEach { c ->
				val crit = c as? MutableMap<String, Any?> ?: return@forEach
				val cond = crit["conditions"] as? MutableMap<String, Any?> ?: return@forEach
				if (crit["trigger"] == "minecraft:recipe_unlocked" && cond.containsKey("recipe") && !cond.containsKey("recipes")) {
					cond["recipes"] = cond.remove("recipe"); changed = true
				}
				// Entity-Praedikate als Liste von Loot-Bedingungen ("child": [{...}]) nimmt 26.x nicht mehr:
				// eine Bedingung direkt, mehrere als minecraft:all_of
				for ((k, v) in cond.entries.toList()) {
					val list = v as? List<*> ?: continue
					if (list.isEmpty() || !list.all { it is Map<*, *> && it.containsKey("condition") }) continue
					// 26.x: Loot-Bedingungen tragen ihren Typ unter "type" statt "condition"
					// Entity-Praedikate sind in 26.x Maps aus Sub-Praedikaten: "type" -> "minecraft:entity_type",
					// uebrige Schluessel bekommen den minecraft:-Namespace
					fun entityPredicate26(p: Any?): Any? = (p as? Map<*, *>)?.entries?.associate { (pk, pv) ->
						val key = pk.toString()
						when {
							key == "type" -> "minecraft:entity_type"
							key.contains(':') -> key
							else -> "minecraft:$key"
						} to pv
					} ?: p
					val terms = list.map { c ->
						(c as Map<*, *>).entries.associate { (ck, cv) ->
							when (ck) {
								"condition" -> "type" to cv
								"predicate" -> "predicate" to entityPredicate26(cv)
								else -> ck to cv
							}
						}
					}
					cond[k] = if (terms.size == 1) terms[0] else mapOf("type" to "minecraft:all_of", "terms" to terms)
					changed = true
				}
			}
			return changed
		}

		// Zahlenbereiche {"min","max"} ohne "type" -> minecraft:uniform
		@Suppress("UNCHECKED_CAST")
		fun fixLoot26(node: Any?): Boolean {
			var changed = false
			when (node) {
				is MutableMap<*, *> -> {
					val m = node as MutableMap<String, Any?>
					// 26.3 ignores legacy entry functions. Keep the egg count and Fortune bonus in order.
					if (m["name"] == "hbm_m:egg_glyphid" && m["functions"] is List<*> && "modifier" !in m) {
						val functions = m.remove("functions") as List<MutableMap<String, Any?>>
						for (function in functions) function["type"] = function.remove("function")
						m["modifier"] = functions
						changed = true
					}
					for ((k, v) in m.entries.toList()) {
						if (v is MutableMap<*, *> && !v.containsKey("type") && v.containsKey("min") && v.containsKey("max")
							&& v["min"] is Number && v["max"] is Number && k in setOf("count", "rolls", "bonus_rolls", "levels", "damage", "value")) {
							(v as MutableMap<String, Any?>)["type"] = "minecraft:uniform"; changed = true
						}
						if (fixLoot26(v)) changed = true
					}
				}
				is MutableList<*> -> node.forEach { if (fixLoot26(it)) changed = true }
			}
			return changed
		}

		fun transformData(segments: List<String>, original: String): String {
			var text = original
			val kind = segments.getOrNull(1)

			// 1b. Тексты biome-модификаторов
			if (kind == "neoforge" && segments.getOrNull(2) == "biome_modifier") {
				text = text
					.replace("\"forge:add_features\"", "\"neoforge:add_features\"")
					.replace("\"forge:add_spawns\"", "\"neoforge:add_spawns\"")
					.replace("\"hbm_m:add_carvers\"", "\"neoforge:add_carvers\"")
			}

			// 3. Ссылки на теги внутри JSON: forge: -> c:
			if ("forge:" in text || "c:" in text) {
				text = commonTagReference.replace(text) { match ->
					val (prefix, name) = match.destructured
					"\"${prefix}c:${commonTagNames[name] ?: name}\""
				}
			}

			// 4. Ремап silk-touch предикатов в loot_table
			if (kind == "loot_table" && text.contains("minecraft:match_tool")) {
				val tree = JsonSlurper().parseText(text)
				walkLoot(tree)
				text = JsonOutput.prettyPrint(JsonOutput.toJson(tree))
			}

			// 5. Нормализация ванильных рецептов ("item" -> "id")
			if (kind == "recipe") {
				val tree = JsonSlurper().parseText(text) as? Map<*, *>
				val type = tree?.get("type") as? String
				if (tree != null && type != null && (type.startsWith("minecraft:") || type == "hbm_m:container_upgrade")) {
					val normalized: Any? = when (val result = tree["result"]) {
						is String -> mapOf("id" to result)
						is Map<*, *> ->
							if (result.containsKey("item") && !result.containsKey("id"))
								result.entries.associate { (k, v) -> if (k == "item") "id" to v else k to v }.toMutableMap().apply {
									// Vanilla cooking bypasses RecipeHooks. Preserve the Forge ItemHot SNBT.
									if (type == "minecraft:smelting" && this["nbt"] is String && !containsKey("components")) {
										put("components", mapOf("minecraft:custom_data" to remove("nbt")))
									}
								}
							else null
						else -> null
					}
					if (normalized != null) {
						val copy = tree.toMutableMap()
						copy["result"] = normalized
						text = JsonOutput.prettyPrint(JsonOutput.toJson(copy))
					}
				}
			}

			// 9. 26.x: Datenformate (Rezepte/Advancements/Loot sind dort Registries -> jeder Fehler bricht das Weltladen ab)
			if (isMc26 && kind == "recipe") {
				// Rezepte mit Luft als Ausgabe (fehlende Items) sind ungueltig; frueher still verworfen, in 26.x
				// wuerde der Fehler das Weltladen abbrechen -> per Bedingung ueberspringen
				@Suppress("UNCHECKED_CAST")
				val tree = JsonSlurper().parseText(text) as? MutableMap<String, Any?>
				val out = (tree?.get("output") ?: tree?.get("result")) as? Map<*, *>
				if (tree != null && (out?.get("item") == "minecraft:air" || out?.get("id") == "minecraft:air")
					&& !tree.containsKey("neoforge:conditions")) {
					tree["neoforge:conditions"] = listOf(mapOf("type" to "neoforge:never"))
					text = JsonOutput.prettyPrint(JsonOutput.toJson(tree))
				}
			}
			if (kind == "advancement" || (isMc26 && (kind == "recipe" || kind == "loot_table"))) {
				val tree = JsonSlurper().parseText(text)
				val changed = when (kind) {
					"recipe" -> fixRecipe26(tree)
					"advancement" -> fixAdvancement(tree)
					else -> fixLoot26(tree)
				}
				if (changed) text = JsonOutput.prettyPrint(JsonOutput.toJson(tree))
			}

			// 7. set_nbt -> set_custom_data и grass -> short_grass
			if (text.contains("\"minecraft:set_nbt\"")) {
				text = text.replace("\"minecraft:set_nbt\"", "\"minecraft:set_custom_data\"")
			}
			if (text.contains("\"minecraft:grass\"")) {
				text = text.replace("\"minecraft:grass\"", "\"minecraft:short_grass\"")
			}
			return text
		}

		// 8. Нормализация ассетов под NeoForge 1.21.1 (separate_transforms / neoforge_data)
		fun transformAsset(original: String): String {
			var out = original
			if (out.contains("\"forge:separate_transforms\"")) {
				out = out.replace("\"forge:separate_transforms\"", "\"neoforge:separate_transforms\"")
			}
			if (out.contains("\"forge_data\":")) {
				out = out.replace("\"forge_data\":", "\"neoforge_data\":")
			}
			return out
		}

		for (key in changed) {
			val dest = destination.resolve(key)
			val source = selected[key]
			if (source == null) {
				java.nio.file.Files.deleteIfExists(dest.toPath())
				continue
			}
			dest.parentFile.mkdirs()
			if (source.extension != "json") {
				source.copyTo(dest, overwrite = true)
				continue
			}
			val text = source.readText()
			var result = if (key.startsWith("assets/")) transformAsset(text)
				else transformData(key.removePrefix("data/").split('/'), text)
			if (isMc26 && "/tags/" in key) {
				result = result.replace("\"minecraft:chain\"", "\"minecraft:iron_chain\"")
			}
			dest.writeText(result)
		}
		logger.lifecycle("$path: processed " + changed.size + " resource paths")
	}
}

abstract class PrepareNeoMedia : DefaultTask() {
	@get:Incremental @get:InputFiles @get:IgnoreEmptyDirectories
	@get:PathSensitive(PathSensitivity.RELATIVE)
	abstract val sources: ConfigurableFileCollection
	@get:OutputDirectory abstract val output: DirectoryProperty

	@TaskAction
	fun copyChanges(changes: InputChanges) {
		val root = output.get().asFile
		for (change in changes.getFileChanges(sources)) {
			val dest = root.resolve(change.normalizedPath)
			if (change.changeType == org.gradle.work.ChangeType.REMOVED) Files.deleteIfExists(dest.toPath())
			else change.file.copyTo(dest, overwrite = true)
		}
	}
}
