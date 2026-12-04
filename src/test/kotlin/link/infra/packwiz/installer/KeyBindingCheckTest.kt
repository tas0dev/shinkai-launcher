package link.infra.packwiz.installer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyBindingCheckTest {
	@Test fun reportsExactKeyboardAndMouseDuplicatesAndSkipsUnassignedBindings() {
		val report = KeyBindingCheck.inspect(sequenceOf(
			"\uFEFFversion:3955",
			"fullscreen:false",
			"key_mod.first:key.keyboard.b",
			"key_mod.second:key.keyboard.b:NONE",
			"key_mod.mouse:key.mouse.1:SHIFT",
			"key_mod.alt_mouse:key.mouse.left:SHIFT",
			"key_mod.unassigned:key.keyboard.unknown",
			"key_mod.also_unassigned:key.keyboard.unknown",
			"key_mod.side_button:key.mouse.4",
			"key_mod.scan_code:scancode.123",
		))

		assertEquals(6, report.assigned)
		assertEquals(listOf(listOf("mod.first", "mod.second"), listOf("mod.alt_mouse", "mod.mouse")),
			report.duplicates.map { group -> group.map { it.id } })
		assertTrue(report.differentModifiers.isEmpty())
		assertTrue(report.modifierOverlaps.isEmpty())
	}

	@Test fun reportsSharedKeysAndModifierKeysSeparatelyFromExactDuplicates() {
		val report = KeyBindingCheck.inspect(sequenceOf(
			"key_key.swapOffhand:key.keyboard.f",
			"key_key.sneak:key.keyboard.left.shift",
			"key_key.sprint:key.keyboard.right.control",
			"key_mod.search:key.keyboard.f:CONTROL",
			"key_mod.alternate:key.keyboard.f:SHIFT",
			"key_mod.mark:key.mouse.4:SHIFT",
			"key_mod.selfShift:key.keyboard.right.shift:SHIFT",
		))

		assertTrue(report.duplicates.isEmpty())
		assertEquals(listOf("key.swapOffhand", "mod.alternate", "mod.search"), report.differentModifiers.single().map { it.id })
		assertEquals(mapOf(
			"key.sneak" to listOf("mod.alternate", "mod.mark"),
			"key.sprint" to listOf("mod.search"),
			"mod.selfShift" to listOf("mod.alternate", "mod.mark"),
		), report.modifierOverlaps.associate { it.modifierBinding.id to it.shortcuts.map { binding -> binding.id } })
	}

	@Test fun usesCommandForControlShortcutsOnMac() {
		val report = KeyBindingCheck.inspect(sequenceOf(
			"key_mod.command:key.keyboard.left.win",
			"key_mod.control:key.keyboard.left.control",
			"key_mod.search:key.keyboard.f:CONTROL",
		), macOS = true)
		assertEquals("mod.command", report.modifierOverlaps.single().modifierBinding.id)
	}

	@Test fun rejectsInvalidOrRepeatedBindingEntries() {
		assertThrows(IllegalArgumentException::class.java) { KeyBindingCheck.inspect(sequenceOf("fullscreen:false")) }
		assertThrows(IllegalArgumentException::class.java) { KeyBindingCheck.inspect(sequenceOf("key_mod.example")) }
		assertThrows(IllegalArgumentException::class.java) { KeyBindingCheck.inspect(sequenceOf("key_mod.example:key.keyboard.a:CTR")) }
		assertThrows(IllegalArgumentException::class.java) { KeyBindingCheck.inspect(sequenceOf(
			"key_mod.example:key.keyboard.a", "key_mod.example:key.keyboard.b",
		)) }
	}
}
