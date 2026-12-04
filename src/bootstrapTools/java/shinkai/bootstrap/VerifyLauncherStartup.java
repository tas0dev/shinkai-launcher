package shinkai.bootstrap;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;

/** Resolves the launcher GUI startup calls from the actual distribution JAR before signing. */
public final class VerifyLauncherStartup {
	private static final String ROOT = "link/infra/packwiz/installer/";
	private static final String LOAD_OWNER = ROOT + "LaunchTimeKt";
	private static final String GUI_OWNER = ROOT + "ui/gui/GUIHandler";
	private static final Pattern CALL = Pattern.compile("// Method (" + LOAD_OWNER + "|" + GUI_OWNER
			+ ")\\.((?:loadShinkaiLaunch|setLaunchTime)[\\w$]*):(\\S+)");

	private VerifyLauncherStartup() {}

	public static void main(String[] args) throws Exception {
		if (args.length != 1) throw new IllegalArgumentException("Expected the distribution JAR path");
		Path jar = Path.of(args[0]);
		var disassembly = new StringWriter();
		var output = new PrintWriter(disassembly);
		var javap = ToolProvider.findFirst("javap").orElseThrow();
		if (javap.run(output, output, "-classpath", jar.toString(), "-p", "-c", ROOT.replace('/', '.') + "Main") != 0) {
			throw new IllegalStateException(disassembly.toString());
		}
		var checked = new HashSet<String>();
		try (var loader = new URLClassLoader(new URL[] {jar.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
			var links = CALL.matcher(disassembly.toString());
			var lookup = MethodHandles.publicLookup();
			while (links.find()) {
				String owner = links.group(1);
				Class<?> type = loader.loadClass(owner.replace('/', '.'));
				String name = links.group(2);
				MethodType signature = MethodType.fromMethodDescriptorString(links.group(3), loader);
				if (LOAD_OWNER.equals(owner)) lookup.findStatic(type, name, signature);
				else lookup.findVirtual(type, name, signature);
				checked.add(owner);
			}
		}
		if (!checked.equals(Set.of(LOAD_OWNER, GUI_OWNER))) throw new IllegalStateException("Missing launch notice startup calls in the JAR");
		System.out.println("Packaged launcher GUI startup calls verified");
	}
}
