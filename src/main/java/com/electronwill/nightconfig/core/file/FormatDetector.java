/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植；仅 {@code tryLoad} 做一个不改变功能的最小改写（先查资源再加载，
 * 缺失格式模块时早退、存在却加载失败时抛错），以通过 staticCheck SC001（上游此处是空 catch）。
 */
package com.electronwill.nightconfig.core.file;

import com.electronwill.nightconfig.core.ConfigFormat;
import com.electronwill.nightconfig.core.utils.StringUtils;

import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Utility class for detecting the format of configurations files.
 *
 * @author TheElectronWill
 */
public final class FormatDetector {
	private static final Map<String, Supplier<ConfigFormat<?>>> registry = new ConcurrentHashMap<>();

	/**
	 * Registers a ConfigFormat for a specific fileExtension.
	 *
	 * @param fileExtension the file extension
	 * @param format        the config format
	 */
	public static void registerExtension(String fileExtension, ConfigFormat<?> format) {
		registry.put(fileExtension, () -> format);
	}

	/**
	 * Registers a ConfigFormat's supplier for a specific fileExtension.
	 *
	 * @param fileExtension  the file extension
	 * @param formatSupplier the Supplier of the config format
	 */
	public static void registerExtension(String fileExtension,
										 Supplier<ConfigFormat<?>> formatSupplier) {
		registry.put(fileExtension, formatSupplier);
	}

	/**
	 * Detects the ConfigFormat of a file.
	 *
	 * @param file the file
	 * @return the associated ConfigFormat, or null if not found
	 */
	public static ConfigFormat<?> detect(File file) {
		return detectByName(file.getName());
	}

	/**
	 * Detects the ConfigFormat of a file.
	 *
	 * @param file the file
	 * @return the associated ConfigFormat, or null if not found
	 */
	public static ConfigFormat<?> detect(Path file) {
		return detectByName(file.getFileName().toString());
	}

	/**
	 * Detects the ConfigFormat of a filename.
	 *
	 * @param fileName the file name
	 * @return the associated ConfigFormat, or null if not found
	 */
	public static ConfigFormat<?> detectByName(String fileName) {
		List<String> splitted = StringUtils.split(fileName, '.');
		String fileExtension = splitted.get(splitted.size() - 1);//the last part
		Supplier<ConfigFormat<?>> supplier = registry.get(fileExtension);
		return (supplier == null) ? null : supplier.get();
	}

	// Automatic registration of the officialy supported formats
	// Custom formats must be loaded by the user
	static {
		tryLoad("com.electronwill.nightconfig.toml.TomlFormat");
		tryLoad("com.electronwill.nightconfig.hocon.HoconFormat");
		tryLoad("com.electronwill.nightconfig.json.JsonFormat");
		tryLoad("com.electronwill.nightconfig.yaml.YamlFormat");
	}

	private static void tryLoad(String className) {
		String resource = className.replace('.', '/') + ".class";
		ClassLoader loader = FormatDetector.class.getClassLoader();
		if (loader == null || loader.getResource(resource) == null) {
			return;// optional format module is not on the classpath
		}
		try {
			Class.forName(className);
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException("Config format class is present but cannot be loaded: " + className, e);
		}
	}

	private FormatDetector() {}// Utility class cannot be constructed
}