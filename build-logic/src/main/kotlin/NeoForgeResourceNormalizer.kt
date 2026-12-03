// file: build-logic/src/main/kotlin/NeoForgeResourceNormalizer.kt
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.Project
import org.gradle.kotlin.dsl.named
import org.gradle.language.jvm.tasks.ProcessResources
import java.io.File

fun Project.registerNeoForgeResourceNormalizer() {
	tasks.named<ProcessResources>("processResources") {
		doLast {
			val dataDir = File(destinationDir, "data")
			if (!dataDir.isDirectory) return@doLast

			fun moveInto(source: File, target: File) {
				target.mkdirs()
				source.listFiles()!!.forEach { child ->
					val dest = File(target, child.name)
					if (dest.exists()) {
						if (child.isDirectory) moveInto(child, dest) else child.delete()
					} else {
						child.renameTo(dest)
					}
				}
				source.deleteRecursively()
			}

			val dirRenames = mapOf(
				"recipes" to "recipe", "advancements" to "advancement",
				"loot_tables" to "loot_table", "structures" to "structure",
			)
			val tagRenames = mapOf(
				"blocks" to "block", "items" to "item", "entity_types" to "entity_type",
				"fluids" to "fluid", "game_events" to "game_event",
			)

			// ---------- Фаза A: только перемещения/удаления файлов (без чтения содержимого) ----------

			// 1. Biome-модификаторы: forge/biome_modifier -> neoforge/biome_modifier
			val movedBiomeNamespaces = HashSet<String>()
			dataDir.listFiles()!!.filter { it.isDirectory }.forEach { nsDir ->
				val bm = File(nsDir, "forge/biome_modifier")
				if (bm.isDirectory) {
					moveInto(bm, File(nsDir, "neoforge/biome_modifier"))
					movedBiomeNamespaces += nsDir.name
				}
			}

			// 2. Переименование папок во множественном числе и переезд forge: -> c:
			dataDir.listFiles()!!.filter { it.isDirectory }.forEach { nsDir ->
				if (nsDir.name == "forge") {
					moveInto(nsDir, File(dataDir, "c"))
					val cTags = File(File(dataDir, "c"), "tags")
					if (cTags.isDirectory) {
						for ((old, new) in tagRenames) {
							val plural = File(cTags, old)
							if (plural.isDirectory) moveInto(plural, File(cTags, new))
						}
					}
				}
				for ((old, new) in dirRenames) {
					val plural = File(nsDir, old)
					if (plural.isDirectory) moveInto(plural, File(nsDir, new))
				}
				val tags = File(nsDir, "tags")
				if (tags.isDirectory) {
					for ((old, new) in tagRenames) {
						val plural = File(tags, old)
						if (plural.isDirectory) moveInto(plural, File(tags, new))
					}
				}
			}

			// 6. Удаление устаревших лут-таблиц батарей/конденсаторов/графита с copy_nbt
			listOf("loot_table", "loot_tables").forEach { dirName ->
				File(File(dataDir, "hbm_m"), dirName).walkTopDown()
					.filter {
						it.isFile && ((it.name.startsWith("machine_battery") || it.name == "machine_fensu.json")
							&& it.name != "machine_battery_socket.json" && it.name != "machine_battery_redd.json" && it.name != "machine_fensu.json"
							|| (it.name.startsWith("capacitor_") && it.name != "capacitor_bus.json")
							|| it.name.startsWith("block_graphite_"))
					}
					.forEach { it.delete() }
			}

			// ---------- Фаза B: один проход по каждому JSON — одно чтение, максимум одна запись ----------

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

			val isMc26 = this@registerNeoForgeResourceNormalizer.name.startsWith("26.")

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
			fun fixAdvancement26(tree: Any?): Boolean {
				val map = tree as? MutableMap<String, Any?> ?: return false
				var changed = false
				val icon = (map["display"] as? MutableMap<String, Any?>)?.get("icon") as? MutableMap<String, Any?>
				if (icon != null && icon.containsKey("item") && !icon.containsKey("id")) {
					icon["id"] = icon.remove("item"); icon.remove("nbt"); changed = true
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

			fun transformData(file: File, segments: List<String>, original: String): String {
				var text = original
				val ns = segments[0]
				val kind = segments.getOrNull(1)

				// 1b. Тексты biome-модификаторов
				if (kind == "neoforge" && segments.getOrNull(2) == "biome_modifier" && ns in movedBiomeNamespaces) {
					text = text
						.replace("\"forge:add_features\"", "\"neoforge:add_features\"")
						.replace("\"forge:add_spawns\"", "\"neoforge:add_spawns\"")
						.replace("\"hbm_m:add_carvers\"", "\"neoforge:add_carvers\"")
				}

				// 3. Ссылки на теги внутри JSON: forge: -> c:
				if (text.contains("forge:")) {
					text = text.replace("\"#forge:", "\"#c:").replace("\"forge:", "\"c:")
						.replace("\"c:glass\"", "\"c:glass_blocks\"").replace("\"#c:glass\"", "\"#c:glass_blocks\"")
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
									result.entries.associate { (k, v) -> if (k == "item") "id" to v else k to v }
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
					// c-Tags, die in 26.x umbenannt sind
					text = text.replace("\"#c:cobblestone\"", "\"#c:cobblestones\"").replace("\"c:cobblestone\"", "\"c:cobblestones\"")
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
				if (isMc26 && (kind == "recipe" || kind == "advancement" || kind == "loot_table")) {
					val tree = JsonSlurper().parseText(text)
					val changed = when (kind) {
						"recipe" -> fixRecipe26(tree)
						"advancement" -> fixAdvancement26(tree)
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

			fun jsonFiles(root: File): List<File> =
				root.walkTopDown().filter { it.isFile && it.extension == "json" }.toList()

			// Последовательно: Groovy JsonSlurper/JsonOutput грузят FastStringService через context classloader,
			// которого нет у потоков ForkJoinPool (parallelStream) -> "Unable to load FastStringService".
			jsonFiles(dataDir).forEach { file ->
				val segments = file.relativeTo(dataDir).invariantSeparatorsPath.split('/')
				val text = file.readText()
				val out = transformData(file, segments, text)
				if (out != text) file.writeText(out)
			}

			val assetsDir = File(destinationDir, "assets")
			if (assetsDir.isDirectory) {
				jsonFiles(assetsDir).forEach { file ->
					val text = file.readText()
					val out = transformAsset(text)
					if (out != text) file.writeText(out)
				}
			}
		}
	}
}
