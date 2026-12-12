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

			// 1. Biome-модификаторы: forge/biome_modifier -> neoforge/biome_modifier
			dataDir.listFiles()!!.filter { it.isDirectory }.forEach { nsDir ->
				val bm = File(nsDir, "forge/biome_modifier")
				if (bm.isDirectory) {
					val target = File(nsDir, "neoforge/biome_modifier")
					moveInto(bm, target)
					target.walkTopDown().filter { it.isFile && it.extension == "json" }.forEach { f ->
						f.writeText(
							f.readText()
								.replace("\"forge:add_features\"", "\"neoforge:add_features\"")
								.replace("\"forge:add_spawns\"", "\"neoforge:add_spawns\"")
								.replace("\"hbm_m:add_carvers\"", "\"neoforge:add_carvers\"")
						)
					}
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

			// 3. Удаление устаревших лут-таблиц батарей/конденсаторов/графита с copy_nbt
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

			// 4. Однопроходная нормализация JSON в dataDir
			val slurper = JsonSlurper()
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

			dataDir.walkTopDown().filter { it.isFile && it.extension == "json" }.forEach { file ->
				val original = file.readText()
				var text = original
				val rel = file.relativeTo(dataDir).path.replace('\\', '/')

				if (text.contains("forge:")) {
					text = text.replace("\"#forge:", "\"#c:").replace("\"forge:", "\"c:")
						.replace("\"c:glass\"", "\"c:glass_blocks\"").replace("\"#c:glass\"", "\"#c:glass_blocks\"")
				}
				if (text.contains("\"minecraft:set_nbt\"")) {
					text = text.replace("\"minecraft:set_nbt\"", "\"minecraft:set_custom_data\"")
				}
				if (text.contains("\"minecraft:grass\"")) {
					text = text.replace("\"minecraft:grass\"", "\"minecraft:short_grass\"")
				}

				if (rel.contains("/loot_table/") && text.contains("minecraft:match_tool") && text.contains("\"enchantments\"")) {
					val tree = slurper.parseText(text)
					walkLoot(tree)
					text = JsonOutput.prettyPrint(JsonOutput.toJson(tree))
				} else if (rel.contains("/recipe/") && (text.contains("\"minecraft:") || text.contains("\"hbm_m:container_upgrade\"")) && text.contains("\"result\"")) {
					val tree = slurper.parseText(text) as? Map<*, *>
					val type = tree?.get("type") as? String
					if (tree != null && type != null && (type.startsWith("minecraft:") || type == "hbm_m:container_upgrade")) {
						val result = tree["result"]
						val normalized: Any? = when (result) {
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

				if (text != original) file.writeText(text)
			}

			// 8. Нормализация ассетов под NeoForge 1.21.1 (separate_transforms / neoforge_data)
			val assetsDir = File(destinationDir, "assets")
			if (assetsDir.isDirectory) {
				assetsDir.walkTopDown().filter { it.isFile && it.extension == "json" }.forEach { file ->
					val text = file.readText()
					var out = text
					if (out.contains("\"forge:separate_transforms\"")) {
						out = out.replace("\"forge:separate_transforms\"", "\"neoforge:separate_transforms\"")
					}
					if (out.contains("\"forge:composite\"")) {
						out = out.replace("\"forge:composite\"", "\"neoforge:composite\"")
					}
					if (out.contains("\"forge_data\":")) {
						out = out.replace("\"forge_data\":", "\"neoforge_data\":")
					}
					if (out != text) file.writeText(out)
				}
			}
		}
	}
}
