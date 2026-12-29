/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml.loading;

/**
 * 上游 net.minecraftforge:fmlloader:1.20.1-47.4.28（sha256=9c26db7ee5ae50e0d3d493fe2f07dd4a10d61c1e678203af97986e45c269f414）里的类型，按上游字节生成。
 *
 * <p>本类<b>没有</b>实现上游语义：声明的是上游签名，方法体一律抛 {@code UnsupportedOperationException}
 * （码 {@code SHIM_MEMBER_UNIMPLEMENTED}）。要给它真语义，改生成器的输入，不要改本文件。
 */
public class ImmediateWindowHandler {
    private static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger();
    private static net.minecraftforge.fml.loading.ImmediateWindowProvider provider;
    private static net.minecraftforge.fml.loading.progress.ProgressMeter earlyProgress;

    /**
     * 上游 {@code load(launchTarget, arguments)}：非客户端目标 / 关闭窗口控制 / 无 provider 名 / 找不到
     * service 层时按原样记录并跳过；找到同名 provider 就包进 {@link Wrapper}。最后把 provider 名写回配置、
     * 没有 provider 则用 {@link DummyProvider}。
     */
    public static void load(String launchTarget, String[] arguments) {
        java.lang.ModuleLayer serviceLayer = cpw.mods.modlauncher.Launcher.INSTANCE.findLayerManager()
                .flatMap(manager -> manager.getLayer(cpw.mods.modlauncher.api.IModuleLayerManager.Layer.SERVICE))
                .orElse(null);
        String providerName = FMLConfig.getConfigValue(FMLConfig.ConfigValue.EARLY_WINDOW_PROVIDER);
        if (!java.util.List.of("forgeclient", "forgeclientuserdev", "forgeclientdev").contains(launchTarget)) {
            LOGGER.info("ImmediateWindowProvider not loading because launch target is {}", launchTarget);
        } else if (!FMLConfig.getBoolConfigValue(FMLConfig.ConfigValue.EARLY_WINDOW_CONTROL)) {
            LOGGER.info("ImmediateWindowProvider not loading because splash screen is disabled");
        } else if (providerName == null) {
            LOGGER.info("ImmediateWindowProvider not loading because splash screen provider is null");
        } else if (serviceLayer == null) {
            LOGGER.error("Failed to find service layer for ImmediateWindowProvider");
        } else {
            LOGGER.info("Loading ImmediateWindowProvider {}", providerName);
            java.util.Iterator<net.minecraftforge.fml.loading.ImmediateWindowProvider> itr =
                    java.util.ServiceLoader.load(serviceLayer, net.minecraftforge.fml.loading.ImmediateWindowProvider.class).iterator();
            while (itr.hasNext()) {
                try {
                    net.minecraftforge.fml.loading.ImmediateWindowProvider srvc = itr.next();
                    if (!providerName.equals(srvc.name())) {
                        continue;
                    }
                    provider = new Wrapper(srvc);
                    break;
                } catch (java.util.ServiceConfigurationError e) {
                    LOGGER.error("Failed to initalize ImmediateWindowProvider Service", e);
                }
            }
            if (provider == null) {
                LOGGER.info("Failed to find ImmediateWindowProvider {}, disabling", providerName);
            }
        }
        if (provider != null) {
            FMLConfig.updateConfig(FMLConfig.ConfigValue.EARLY_WINDOW_PROVIDER, provider.name());
        } else {
            provider = new DummyProvider();
        }
        FMLLoader.progressWindowTick = provider.initialize(arguments);
        earlyProgress = net.minecraftforge.fml.loading.progress.StartupNotificationManager.addProgressBar("EARLY", 0);
        earlyProgress.label("Bootstrapping Minecraft");
    }

    public static void acceptGameLayer(java.lang.ModuleLayer a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 唯一主导原则：启动窗口归我们的宿主，不启用 Forge 的 ImmediateWindow 早期窗口 provider；本成员无 provider 可转 net.minecraftforge.fml.loading.ImmediateWindowHandler#acceptGameLayer(Ljava/lang/ModuleLayer;)V");
    }
    public static java.lang.String getGLVersion() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler#getGLVersion()Ljava/lang/String;");
    }
    public static java.util.function.Supplier loadingOverlay(java.util.function.Supplier a0, java.util.function.Supplier a1, java.util.function.Consumer a2, boolean a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler#loadingOverlay(Ljava/util/function/Supplier;Ljava/util/function/Supplier;Ljava/util/function/Consumer;Z)Ljava/util/function/Supplier;");
    }
    public static boolean positionWindow(java.util.Optional a0, java.util.function.IntConsumer a1, java.util.function.IntConsumer a2, java.util.function.IntConsumer a3, java.util.function.IntConsumer a4) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler#positionWindow(Ljava/util/Optional;Ljava/util/function/IntConsumer;Ljava/util/function/IntConsumer;Ljava/util/function/IntConsumer;Ljava/util/function/IntConsumer;)Z");
    }
    public static void renderTick() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 唯一主导原则：启动窗口归我们的宿主，不启用 Forge 的 ImmediateWindow 早期窗口 provider；本成员无 provider 可转 net.minecraftforge.fml.loading.ImmediateWindowHandler#renderTick()V");
    }
    public static long setupMinecraftWindow(java.util.function.IntSupplier a0, java.util.function.IntSupplier a1, java.util.function.Supplier a2, java.util.function.LongSupplier a3) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 唯一主导原则：启动窗口归我们的宿主，不启用 Forge 的 ImmediateWindow 早期窗口 provider；本成员无 provider 可转 net.minecraftforge.fml.loading.ImmediateWindowHandler#setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J");
    }
    public static void updateFBSize(java.util.function.IntConsumer a0, java.util.function.IntConsumer a1) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler#updateFBSize(Ljava/util/function/IntConsumer;Ljava/util/function/IntConsumer;)V");
    }
    public static void updateProgress(java.lang.String a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler#updateProgress(Ljava/lang/String;)V");
    }
    public ImmediateWindowHandler() {
        super();
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler#<init>()V");
    }
    public static class Wrapper implements net.minecraftforge.fml.loading.ImmediateWindowProvider {

        private final net.minecraftforge.fml.loading.ImmediateWindowProvider delegate;

        public Wrapper(net.minecraftforge.fml.loading.ImmediateWindowProvider delegate) {
            this.delegate = delegate;
        }
        public java.lang.String getGLVersion() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler.Wrapper#getGLVersion()Ljava/lang/String;");
        }
        public java.lang.Runnable initialize(java.lang.String[] a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler.Wrapper#initialize([Ljava/lang/String;)Ljava/lang/Runnable;");
        }
        public java.util.function.Supplier loadingOverlay(java.util.function.Supplier a0, java.util.function.Supplier a1, java.util.function.Consumer a2, boolean a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler.Wrapper#loadingOverlay(Ljava/util/function/Supplier;Ljava/util/function/Supplier;Ljava/util/function/Consumer;Z)Ljava/util/function/Supplier;");
        }
        public java.lang.String name() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler.Wrapper#name()Ljava/lang/String;");
        }
        public void periodicTick() {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler.Wrapper#periodicTick()V");
        }
        public boolean positionWindow(java.util.Optional a0, java.util.function.IntConsumer a1, java.util.function.IntConsumer a2, java.util.function.IntConsumer a3, java.util.function.IntConsumer a4) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler.Wrapper#positionWindow(Ljava/util/Optional;Ljava/util/function/IntConsumer;Ljava/util/function/IntConsumer;Ljava/util/function/IntConsumer;Ljava/util/function/IntConsumer;)Z");
        }
        public long setupMinecraftWindow(java.util.function.IntSupplier a0, java.util.function.IntSupplier a1, java.util.function.Supplier a2, java.util.function.LongSupplier a3) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler.Wrapper#setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J");
        }
        public void updateFramebufferSize(java.util.function.IntConsumer a0, java.util.function.IntConsumer a1) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler.Wrapper#updateFramebufferSize(Ljava/util/function/IntConsumer;Ljava/util/function/IntConsumer;)V");
        }
        public void updateModuleReads(java.lang.ModuleLayer a0) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.ImmediateWindowHandler.Wrapper#updateModuleReads(Ljava/lang/ModuleLayer;)V");
        }
    }

    /**
     * 上游 {@code ImmediateWindowHandler.DummyProvider}（record）：没有真实窗口时的占位提供者。
     * 它通过反射调用 {@code net.minecraftforge.client.loading.NoVizFallback} 里的四个静态方法
     * （{@code windowHandoff}/{@code windowPositioning}/{@code loadingOverlay}/{@code glVersion}），
     * 并在 {@code updateModuleReads} 里按名字装进四个静态字段。本类按上游字节逐条实现。
     *
     * <p>本仓没有 {@code NoVizFallback}：{@code updateModuleReads} 里 {@code Class.forName} 会走「找不到就带错抛」，
     * 其余反射调用在 {@code NV_*} 为 null 时同样抛（上游对反射失败也是 {@code IllegalStateException}）。
     */
    record DummyProvider() implements net.minecraftforge.fml.loading.ImmediateWindowProvider {

        private static java.lang.reflect.Method NV_HANDOFF;
        private static java.lang.reflect.Method NV_POSITION;
        private static java.lang.reflect.Method NV_OVERLAY;
        private static java.lang.reflect.Method NV_VERSION;

        @Override
        public String name() {
            return "dummyprovider";
        }

        @Override
        public Runnable initialize(String[] arguments) {
            return () -> {
            };
        }

        @Override
        public void updateFramebufferSize(java.util.function.IntConsumer width, java.util.function.IntConsumer height) {
        }

        @Override
        public long setupMinecraftWindow(java.util.function.IntSupplier width, java.util.function.IntSupplier height,
                java.util.function.Supplier title, java.util.function.LongSupplier monitor) {
            try {
                return ((java.util.function.LongSupplier) NV_HANDOFF.invoke(null, width, height, title, monitor))
                        .getAsLong();
            } catch (Throwable error) {
                throw new IllegalStateException("How did you get here?", error);
            }
        }

        @Override
        public boolean positionWindow(java.util.Optional window, java.util.function.IntConsumer x,
                java.util.function.IntConsumer y, java.util.function.IntConsumer width,
                java.util.function.IntConsumer height) {
            try {
                return (Boolean) NV_POSITION.invoke(null, window, x, y, width, height);
            } catch (Throwable error) {
                throw new IllegalStateException("How did you get here?", error);
            }
        }

        @Override
        public java.util.function.Supplier loadingOverlay(java.util.function.Supplier splash,
                java.util.function.Supplier resource, java.util.function.Consumer onError, boolean fadeIn) {
            try {
                return (java.util.function.Supplier) NV_OVERLAY.invoke(null, splash, resource, onError, fadeIn);
            } catch (Throwable error) {
                throw new IllegalStateException("How did you get here?", error);
            }
        }

        @Override
        public String getGLVersion() {
            try {
                return (String) NV_VERSION.invoke(null);
            } catch (Throwable error) {
                throw new IllegalStateException("无法读到 GL 版本（NV_VERSION 反射失败）", error);
            }
        }

        @Override
        public void updateModuleReads(ModuleLayer layer) {
            java.util.Optional<Module> forge = layer.findModule("forge");
            if (forge.isPresent()) {
                getClass().getModule().addReads(forge.get());
                Class<?> fallback = forge.map(module -> {
                    try {
                        return Class.forName(module, "net.minecraftforge.client.loading.NoVizFallback");
                    } catch (Throwable error) {
                        throw new IllegalStateException("NoVizFallback 不在 forge 模块里", error);
                    }
                }).orElseThrow();
                java.util.Map<String, java.lang.reflect.Method> methods = java.util.Arrays.stream(fallback.getMethods())
                        .filter(method -> java.lang.reflect.Modifier.isStatic(method.getModifiers()))
                        .collect(java.util.stream.Collectors.toMap(
                                java.lang.reflect.Method::getName, java.util.function.Function.identity()));
                NV_HANDOFF = methods.get("windowHandoff");
                NV_OVERLAY = methods.get("loadingOverlay");
                NV_POSITION = methods.get("windowPositioning");
                NV_VERSION = methods.get("glVersion");
            }
        }

        @Override
        public void periodicTick() {
        }
    }
}
