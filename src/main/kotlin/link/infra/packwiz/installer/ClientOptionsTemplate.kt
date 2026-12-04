package link.infra.packwiz.installer

import okio.BufferedSource
import okio.buffer
import okio.source
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path

internal const val CLIENT_OPTIONS_TEMPLATE = "launcher-defaults/options.txt"
private const val MAX_OPTIONS_BYTES = 1024L * 1024

internal fun bundledClientOptions(): String = checkNotNull(
	UpdateManager::class.java.getResourceAsStream(CLIENT_OPTIONS_TEMPLATE)
) { "Missing $CLIENT_OPTIONS_TEMPLATE in the launcher JAR" }.source().buffer().use(::readClientOptions)

internal fun readLocalClientOptions(path: Path): String {
	check(Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) { "Expected a regular options template at $path" }
	return Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS).source().buffer().use(::readClientOptions)
}

internal fun readClientOptions(source: BufferedSource): String {
	check(!source.request(MAX_OPTIONS_BYTES + 1)) { "options.txt exceeds 1 MiB" }
	return source.readUtf8()
}
