package link.infra.packwiz.installer

import java.nio.file.Files
import java.nio.file.Paths
import kotlin.system.exitProcess

internal object KeyBindingCheck {
	private val inputName = Regex("(?:key\\.(?:keyboard|mouse)|scancode)\\.[a-z0-9_.-]+")

	enum class Modifier(val label: String) {
		NONE(""), SHIFT("Shift"), CONTROL("Ctrl"), ALT("Alt")
	}

	data class Binding(val id: String, val key: String, val modifier: Modifier) {
		val input: String get() = if (modifier == Modifier.NONE) key else "${modifier.label} + $key"
	}

	data class ModifierOverlap(val modifierBinding: Binding, val shortcuts: List<Binding>)

	data class Report(
		val assigned: Int,
		val duplicates: List<List<Binding>>,
		val differentModifiers: List<List<Binding>>,
		val modifierOverlaps: List<ModifierOverlap>,
	)

	fun inspect(lines: Sequence<String>, macOS: Boolean = false): Report {
		val seen = HashSet<String>()
		val bindings = lines.mapIndexedNotNull { lineIndex, raw ->
			val line = if (lineIndex == 0) raw.removePrefix("\uFEFF") else raw
			if (!line.startsWith("key_")) return@mapIndexedNotNull null
			val parts = line.split(':', limit = 4)
			val location = "options.txt line ${lineIndex + 1}"
			val id = parts[0].removePrefix("key_")
			require(id.isNotBlank() && parts.size in 2..3 && inputName.matches(parts[1])) { "$location has an invalid key binding" }
			require(seen.add(id)) { "$location repeats the binding ID $id" }
			val modifier = parts.getOrNull(2)?.let { name ->
				requireNotNull(Modifier.values().firstOrNull { it.name == name }) { "$location has an unknown modifier: $name" }
			} ?: Modifier.NONE
			if (parts[1] == "key.keyboard.unknown") return@mapIndexedNotNull null
			val key = when (parts[1]) {
				"key.mouse.1" -> "key.mouse.left"
				"key.mouse.2" -> "key.mouse.right"
				"key.mouse.3" -> "key.mouse.middle"
				else -> parts[1]
			}
			Binding(id, key, if (modifierKey(key, macOS) == modifier) Modifier.NONE else modifier)
		}.sortedBy { it.id }.toList()
		require(seen.isNotEmpty()) { "The file contains no Minecraft key bindings" }

		val byKey = bindings.groupBy { it.key }.toSortedMap()
		val shortcuts = bindings.groupBy { it.modifier }
		return Report(
			assigned = bindings.size,
			duplicates = byKey.values.flatMap { group -> group.groupBy { it.modifier }.values.filter { it.size > 1 } },
			differentModifiers = byKey.values.filter { group -> group.map { it.modifier }.distinct().size > 1 },
			modifierOverlaps = bindings.mapNotNull { binding ->
				val modifier = modifierKey(binding.key, macOS) ?: return@mapNotNull null
				val affected = shortcuts[modifier].orEmpty().filter { it.key != binding.key }
				if (affected.isEmpty()) null else ModifierOverlap(binding, affected)
			},
		)
	}

	private fun modifierKey(key: String, macOS: Boolean): Modifier? = when (key) {
		"key.keyboard.left.shift", "key.keyboard.right.shift" -> Modifier.SHIFT
		"key.keyboard.left.alt", "key.keyboard.right.alt" -> Modifier.ALT
		"key.keyboard.left.control", "key.keyboard.right.control" -> if (macOS) null else Modifier.CONTROL
		"key.keyboard.left.win", "key.keyboard.right.win" -> if (macOS) Modifier.CONTROL else null
		else -> null
	}

	@JvmStatic
	fun main(args: Array<String>) {
		require(args.size == 1) { "Pass the path to options.txt" }
		val macOS = System.getProperty("os.name").startsWith("Mac", ignoreCase = true)
		val report = Files.newBufferedReader(Paths.get(args[0])).useLines { inspect(it, macOS) }
		println("Checked ${report.assigned} assigned key bindings. Exact duplicates: ${report.duplicates.size}.")
		for (group in report.duplicates) {
			println("Duplicate ${group.first().input}: ${group.joinToString { it.id }}")
		}
		if (report.differentModifiers.isNotEmpty() || report.modifierOverlaps.isNotEmpty()) {
			println("Potential overlaps (the relevant game screens and input conditions are not recorded in options.txt):")
			for (group in report.differentModifiers) {
				println("Shared key: ${group.joinToString { "${it.input} (${it.id})" }}")
			}
			for ((binding, shortcuts) in report.modifierOverlaps) {
				println("Modifier key: ${binding.input} (${binding.id}) and ${shortcuts.joinToString { "${it.input} (${it.id})" }}")
			}
		}
		if (report.duplicates.isNotEmpty()) exitProcess(1)
	}
}
