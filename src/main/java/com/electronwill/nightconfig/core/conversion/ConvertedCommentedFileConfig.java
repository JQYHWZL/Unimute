/*
 * upstream: com.electronwill.night-config:core:3.6.4（上游 sources jar；jar sha256=1bc71c67b54ba9c8e5030b3ddaef7dee16ae43fee6850368f76b0cffef819700）
 * 按上游源码原样移植，不做空壳与改写。
 */
package com.electronwill.nightconfig.core.conversion;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;

import java.io.File;
import java.nio.file.Path;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * @author TheElectronWill
 */
public final class ConvertedCommentedFileConfig
		extends AbstractConvertedCommentedConfig<CommentedFileConfig>
		implements CommentedFileConfig {

	public ConvertedCommentedFileConfig(CommentedFileConfig config, ConversionTable readTable,
										ConversionTable writeTable,
										Predicate<Class<?>> supportPredicate) {
		this(config, readTable::convert, writeTable::convert, supportPredicate);
	}

	public ConvertedCommentedFileConfig(CommentedFileConfig config,
										Function<Object, Object> readConversion,
										Function<Object, Object> writeConversion,
										Predicate<Class<?>> supportPredicate) {
		super(config, readConversion, writeConversion, supportPredicate);
	}

	@Override
	public File getFile() {
		return config.getFile();
	}

	@Override
	public Path getNioPath() {
		return config.getNioPath();
	}

	@Override
	public void save() {
		config.save();
	}

	@Override
	public void load() {
		config.load();
	}

	@Override
	public void close() {
		config.close();
	}
}