package link.infra.packwiz.installer

import com.google.gson.JsonParser
import link.infra.packwiz.installer.target.Side
import link.infra.packwiz.installer.target.path.PackwizFilePath
import link.infra.packwiz.installer.ui.IUserInterface
import link.infra.packwiz.installer.ui.cli.CLIHandler
import link.infra.packwiz.installer.ui.data.ExceptionDetails
import okio.ByteString.Companion.encodeUtf8
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ClientOptionsIntegrationTest {
	@get:Rule val temp = TemporaryFolder()

	@Test fun seedsWindowedDefaultsAndKeepsPlayerChoicesAcrossUpdates() {
		val fixture = Fixture()
		val template = "version:3955\r\nfullscreen:true\r\nsoundCategory_music:0.5\r\nkey_key.jump:key.keyboard.space\r\n"
		fixture.publish(template, "First pack rule")
		fixture.update()
		assertEquals("version:3955\nsoundCategory_music:0.5\nkey_key.jump:key.keyboard.space\nfullscreen:false\n", fixture.options.readText())

		val playerOptions = "fullscreen:true\r\nkey_key.jump:key.keyboard.j\r\n"
		fixture.options.writeText(playerOptions)
		// Simulate an instance which still tracks options.txt from an older launcher.
		val oldManifest = JsonParser.parseString(fixture.manifest.readText()).asJsonObject
		oldManifest.getAsJsonObject("cachedFiles").add("options.txt", JsonParser.parseString("""{"cachedLocation":"options.txt"}"""))
		fixture.manifest.writeText(oldManifest.toString())

		fixture.publish("fullscreen:false\nkey_key.jump:key.keyboard.k\n", "Second pack rule", alias = true)
		fixture.update()
		assertEquals(playerOptions, fixture.options.readText())
		assertEquals("Second pack rule", fixture.rules.readText())
		assertFalse(JsonParser.parseString(fixture.manifest.readText()).asJsonObject.getAsJsonObject("cachedFiles").has("options.txt"))

		fixture.publish(null, "Third pack rule")
		fixture.update()
		assertEquals(playerOptions, fixture.options.readText())
		assertEquals("Third pack rule", fixture.rules.readText())

		fixture.options.delete()
		fixture.update()
		assertEquals("fullscreen:false\n", fixture.options.readText())
	}

	@Test fun verifiesTheTemplateBeforeInstallingIt() {
		val fixture = Fixture()
		fixture.publish("fullscreen:true\n", "Pack rule")
		fixture.pack.resolve("options.txt").writeText("fullscreen:false\nkey_key.jump:key.keyboard.k\n")

		val failure = assertThrows(AssertionError::class.java) { fixture.update() }
		assertEquals("The options.txt hash does not match index.toml", failure.cause?.message)
		assertFalse(fixture.options.exists())
	}

	@Test fun onlyTheNewInstanceTakesTheUpdatedDefaults() {
		val fixture = Fixture()
		fixture.publish("fullscreen:false\nkey_mod.action:key.keyboard.h\n", "Release one")
		fixture.update()
		val playerOptions = "version:3955\r\nfullscreen:true\r\nkey_mod.action:key.mouse.4\r\n"
		fixture.options.writeText(playerOptions)

		val newInstance = temp.newFolder("new-instance")
		fixture.publish("version:3955\nfullscreen:true\nkey_mod.action:key.keyboard.k\n", "Release two", alias = true)
		fixture.update(newInstance)
		fixture.update()

		assertEquals("version:3955\nkey_mod.action:key.keyboard.k\nfullscreen:false\n", newInstance.resolve("options.txt").readText())
		assertEquals(playerOptions, fixture.options.readText())
		assertEquals("Release two", fixture.rules.readText())
		assertEquals("Release two", newInstance.resolve("rules.txt").readText())
	}

	@Test fun preservesAnImportedOptionsFileBeforeAnyPackwizInstall() {
		val fixture = Fixture()
		val importedOptions = "fullscreen:true\nkey_mod.action:key.keyboard.z\n"
		fixture.options.writeText(importedOptions)
		assertFalse(fixture.manifest.exists())
		fixture.publish("fullscreen:false\nkey_mod.action:key.keyboard.k\n", "Pack rule")

		fixture.update()

		assertEquals(importedOptions, fixture.options.readText())
		assertEquals("Pack rule", fixture.rules.readText())
	}

	@Test fun theBundledShinkaiProfileStartsWindowedWithNoOverlappingKeys() {
		val profile = bundledClientOptions()
		val report = KeyBindingCheck.inspect(profile.lineSequence())
		assertEquals(listOf("fullscreen:false"), profile.lineSequence().filter { it.startsWith("fullscreen:") }.toList())
		assertTrue("The profile must contain assigned keys", report.assigned > 0)
		assertTrue("Duplicate inputs: ${report.duplicates}", report.duplicates.isEmpty())
		assertTrue("Shared inputs: ${report.differentModifiers}", report.differentModifiers.isEmpty())
		assertTrue("Modifier overlaps: ${report.modifierOverlaps}", report.modifierOverlaps.isEmpty())
	}

	@Test fun readsTheEditableTemplateOnlyWhenAnInstanceHasNoOptions() {
		val fixture = Fixture()
		val localTemplate = "version:3955\r\nfullscreen:false\r\nkey_mod.action:key.keyboard.k\r\n"
		fixture.template.parentFile.mkdirs()
		fixture.template.writeText(localTemplate)
		fixture.publish("fullscreen:true\nkey_mod.action:key.keyboard.j\n", "Release one", templateOverride = "fullscreen:true\n")

		fixture.update()

		assertEquals(localTemplate, fixture.options.readText())
		assertEquals(localTemplate, fixture.template.readText())
		val personal = "fullscreen:true\nkey_mod.action:key.mouse.4\n"
		fixture.options.writeText(personal)
		val nextTemplate = "fullscreen:false\nkey_mod.action:key.keyboard.h\n"
		fixture.template.writeText(nextTemplate)
		fixture.publish(null, "Release two")
		fixture.update()

		assertEquals(personal, fixture.options.readText())
		assertEquals(nextTemplate, fixture.template.readText())
		assertEquals("Release two", fixture.rules.readText())
	}

	@Test fun preservesTheInstalledBootstrapAcrossPackUpdates() {
		val fixture = Fixture()
		val bootstrap = fixture.options.resolveSibling("bootstrap.jar")
		bootstrap.writeText("Current local bootstrap")
		fixture.publish(null, "Release one", bootstrap = "Old pack bootstrap")
		fixture.update()
		assertEquals("Current local bootstrap", bootstrap.readText())
		fixture.publish(null, "Release two")
		fixture.update()
		assertEquals("Current local bootstrap", bootstrap.readText())
		assertEquals("Release two", fixture.rules.readText())
	}

	private inner class Fixture {
		val pack = temp.newFolder("pack")
		private val instance = temp.newFolder("instance")
		val options = instance.resolve("options.txt")
		val template = instance.resolve(CLIENT_OPTIONS_TEMPLATE)
		val manifest = instance.resolve("packwiz.json")
		val rules = instance.resolve("rules.txt")
		private val ui = object : IUserInterface by CLIHandler() {
			override fun showErrorAndExit(message: String, e: Exception?): Nothing = throw AssertionError(message, e)
			override fun showExceptions(exceptions: List<ExceptionDetails>, numTotal: Int, allowsIgnore: Boolean): IUserInterface.ExceptionListResult =
				throw AssertionError("Unexpected installer error", exceptions.first().exception)
		}

		fun publish(template: String?, rules: String, alias: Boolean = false, templateOverride: String? = null, bootstrap: String? = null) {
			val index = buildString {
				appendLine("hash-format = \"sha256\"")
				fun addFile(name: String, contents: String) {
					val file = pack.resolve(name)
					file.parentFile.mkdirs()
					file.writeText(contents)
					appendLine("[[files]]")
					appendLine("file = \"$name\"")
					appendLine("hash = \"${contents.encodeUtf8().sha256().hex()}\"")
				}
				addFile("rules.txt", rules)
				if (bootstrap != null) addFile("bootstrap.jar", bootstrap)
				if (templateOverride != null) addFile(CLIENT_OPTIONS_TEMPLATE, templateOverride)
				if (template != null) {
					addFile(if (alias) "client-defaults.txt" else "options.txt", template)
					if (alias) appendLine("alias = \"options.txt\"")
				}
			}
			pack.resolve("index.toml").writeText(index)
			pack.resolve("pack.toml").writeText("""
				name = "Client settings test"
				[index]
				file = "index.toml"
				hash-format = "sha256"
				hash = "${index.encodeUtf8().sha256().hex()}"
			""".trimIndent())
		}

		fun update(target: File = instance) {
			val folder = PackwizFilePath(target.toOkioPath())
			val launcherOptions = UpdateManager.Options(PackwizFilePath(pack.toOkioPath(), "pack.toml"), folder / "packwiz.json", folder, folder, Side.CLIENT)
			UpdateManager(launcherOptions, ui)
		}
	}
}
