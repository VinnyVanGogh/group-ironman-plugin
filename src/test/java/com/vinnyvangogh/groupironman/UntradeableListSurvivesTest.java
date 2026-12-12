package com.vinnyvangogh.groupironman;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.runelite.client.config.ConfigItem;
import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * "The list keeps resetting": the saved Untradeables-to-ignore text must survive a restart and the group's settings
 * sync. RuneLite keeps it in the plugin's config group under one key; the default is only what the getter returns when
 * the key was never saved. So nothing in the plugin may write, unset, migrate or overwrite that key, and no group
 * sync may carry it.
 */
public class UntradeableListSurvivesTest
{
	private static final Path SOURCES = Paths.get("src/main/java/com/vinnyvangogh/groupironman");
	private static final String KEY = "eventUntradeableIgnore";

	@Test
	public void theKeyIsNeverWrittenByThePlugin() throws IOException
	{
		for (Path file : sources())
		{
			String code = read(file);
			String name = file.getFileName().toString();
			if (name.equals("GroupIronmanConfig.java"))
			{
				continue;
			}
			assertFalse(name + " names the key as a string", code.contains("\"" + KEY + "\""));
			assertFalse(name + " writes the list", code.contains("setEventUntradeableIgnore"));
		}
	}

	@Test
	public void onlyTheEventEngineReadsTheList() throws IOException
	{
		for (Path file : sources())
		{
			String name = file.getFileName().toString();
			if (!name.equals("GroupIronmanConfig.java") && read(file).contains(KEY + "()"))
			{
				assertEquals("GroupEventEngine.java", name);
			}
		}
	}

	@Test
	public void theSettingIsPlainGlobalConfigWithTheDefaultAsAGetterValue() throws Exception
	{
		ConfigItem item = GroupIronmanConfig.class.getMethod(KEY).getAnnotation(ConfigItem.class);
		assertEquals(KEY, item.keyName());
		assertFalse("not hidden, so the user's own text is what is saved", item.hidden());
		assertFalse("not secret", item.secret());
		GroupIronmanConfig defaults = new GroupIronmanConfig()
		{
		};
		assertEquals(EventDetect.DEFAULT_UNTRADEABLE_IGNORE, defaults.eventUntradeableIgnore());
	}

	@Test
	public void noCodePathRewritesConfigDefaults() throws IOException
	{
		String code = sources().stream().filter(p -> !p.getFileName().toString().equals("GroupIronmanConfig.java"))
			.map(UntradeableListSurvivesTest::read).collect(Collectors.joining("\n"));
		assertFalse(code.contains("setDefaultConfiguration"));
		assertFalse(code.contains("ConfigProfile"));
	}

	private static java.util.List<Path> sources() throws IOException
	{
		try (Stream<Path> files = Files.list(SOURCES))
		{
			return files.filter(p -> p.toString().endsWith(".java")).collect(Collectors.toList());
		}
	}

	private static String read(Path path)
	{
		try
		{
			return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
		}
		catch (IOException e)
		{
			throw new IllegalStateException(e);
		}
	}
}
