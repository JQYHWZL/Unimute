/*
 * Copyright (c) Forge Development LLC
 * SPDX-License-Identifier: LGPL-2.1-only
 */
package net.minecraftforge.installertools;


/**
 * <p>upstream: net.minecraftforge:installertools:1.4.1（Forge 1.20.1 生态固定版本，见 tools/shim-surface/upstream-src.manifest）——
 * 由上游 sources jar 移植；只做本仓编译期所需的最小改写。
 */
import java.io.File;
import java.io.IOException;
import joptsimple.OptionException;
import joptsimple.OptionParser;
import joptsimple.OptionSet;
import joptsimple.OptionSpec;

public class CreateParents extends Task {

    @Override
    public void process(String[] args) throws IOException {

        OptionParser parser = new OptionParser();
        OptionSpec<File> targetO = parser.accepts("target").withRequiredArg().ofType(File.class).required();

        try {
            OptionSet options = parser.parse(args);

            File target = options.valueOf(targetO);

            log("Target: " + target);

            if (!target.getParentFile().exists() && !target.getParentFile().mkdirs())
                error("Could not make folders: " + target);
            log("Parents created");
        } catch (OptionException e) {
            parser.printHelpOn(System.out);
            e.printStackTrace();
        }
    }
}
