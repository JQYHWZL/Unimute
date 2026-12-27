package net.fabricmc.loader.impl.launch.knot;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collection;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.launch.platform.container.IContainerHandle;
import org.spongepowered.asm.logging.ILogger;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.transformer.IMixinTransformer;
import org.spongepowered.asm.service.IClassBytecodeProvider;
import org.spongepowered.asm.service.IClassProvider;
import org.spongepowered.asm.service.IClassTracker;
import org.spongepowered.asm.service.IMixinAuditTrail;
import org.spongepowered.asm.service.IMixinInternal;
import org.spongepowered.asm.service.IMixinService;
import org.spongepowered.asm.service.ITransformer;
import org.spongepowered.asm.service.ITransformerProvider;
import org.spongepowered.asm.service.UnimuteMixinService;
import org.spongepowered.asm.util.ReEntranceLock;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code MixinServiceKnot}：Fabric Knot 的 Mixin 服务。
 *
 * <p>依据：{@code fabric-loader-0.15.11.jar} 的 {@code javap -p}——实现
 * {@code IClassBytecodeProvider}、{@code IClassProvider}、{@code IClassTracker}、
 * {@code IMixinService}、{@code ITransformerProvider} 五个接口，公开方法 37 条。
 *
 * <p>按「唯一主导原则」，Fabric 的 knot 启动器不是我们的入口，注入引擎由宿主提供。
 * 本类保留上游签名，但每一处答案都转给宿主自己的 {@link UnimuteMixinService}（同一个注入引擎、
 * 同一份类视图），不引入上游加载器作为运行时主导。上游 {@code getClassBytes} 读的是 knot 的
 * {@code KnotClassLoader}，这里读当前线程的宿主类加载器（装配器把 TCCL 设到整条游戏生命周期）。
 */
public class MixinServiceKnot implements IClassBytecodeProvider, IClassProvider, IClassTracker, IMixinService, ITransformerProvider {

    static IMixinTransformer transformer;

    private final ReEntranceLock lock = new ReEntranceLock(1);

    public MixinServiceKnot() {
    }

    private static UnimuteMixinService host() {
        return UnimuteMixinService.get();
    }

    private static ClassLoader loader() {
        ClassLoader current = Thread.currentThread().getContextClassLoader();
        return current != null ? current : MixinServiceKnot.class.getClassLoader();
    }

    private static byte[] readBytes(String className) throws IOException {
        String resource = className.replace('.', '/') + ".class";
        try (InputStream in = loader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IOException("宿主类加载器里没有 " + className + " 的字节（resource=" + resource + "）");
            }
            return in.readAllBytes();
        }
    }

    public byte[] getClassBytes(String name, String transformedName) throws IOException {
        return readBytes(name);
    }

    public byte[] getClassBytes(String name, boolean runTransformers) throws ClassNotFoundException, IOException {
        try {
            return readBytes(name);
        } catch (IOException missing) {
            throw new ClassNotFoundException(name + "：宿主类加载器里没有这份字节", missing);
        }
    }

    @Override
    public ClassNode getClassNode(String name) throws ClassNotFoundException, IOException {
        return host().getBytecodeProvider().getClassNode(name);
    }

    @Override
    public ClassNode getClassNode(String name, boolean runTransformers) throws ClassNotFoundException, IOException {
        return host().getBytecodeProvider().getClassNode(name, runTransformers);
    }

    @Override
    public ClassNode getClassNode(String name, boolean runTransformers, int readerFlags) throws ClassNotFoundException, IOException {
        return host().getBytecodeProvider().getClassNode(name, runTransformers, readerFlags);
    }

    @Override
    public URL[] getClassPath() {
        return host().getClassProvider().getClassPath();
    }

    @Override
    public Class<?> findClass(String name) throws ClassNotFoundException {
        return host().getClassProvider().findClass(name);
    }

    @Override
    public Class<?> findClass(String name, boolean initialize) throws ClassNotFoundException {
        return host().getClassProvider().findClass(name, initialize);
    }

    @Override
    public Class<?> findAgentClass(String name, boolean initialize) throws ClassNotFoundException {
        return host().getClassProvider().findAgentClass(name, initialize);
    }

    @Override
    public String getName() {
        return "Knot";
    }

    @Override
    public boolean isValid() {
        return true;
    }

    @Override
    public void prepare() {
        host().prepare();
    }

    @Override
    public MixinEnvironment.Phase getInitialPhase() {
        return MixinEnvironment.Phase.PREINIT;
    }

    @Override
    public void offer(IMixinInternal internal) {
        host().offer(internal);
    }

    @Override
    public void init() {
        host().init();
    }

    @Override
    public void beginPhase() {
        host().beginPhase();
    }

    @Override
    public void checkEnv(Object bootSource) {
        host().checkEnv(bootSource);
    }

    @Override
    public ReEntranceLock getReEntranceLock() {
        return this.lock;
    }

    @Override
    public IClassProvider getClassProvider() {
        return this;
    }

    @Override
    public IClassBytecodeProvider getBytecodeProvider() {
        return this;
    }

    @Override
    public ITransformerProvider getTransformerProvider() {
        return this;
    }

    @Override
    public IClassTracker getClassTracker() {
        return this;
    }

    @Override
    public IMixinAuditTrail getAuditTrail() {
        return host().getAuditTrail();
    }

    @Override
    public Collection<String> getPlatformAgents() {
        return host().getPlatformAgents();
    }

    @Override
    public IContainerHandle getPrimaryContainer() {
        return host().getPrimaryContainer();
    }

    @Override
    public Collection<IContainerHandle> getMixinContainers() {
        return host().getMixinContainers();
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        return loader().getResourceAsStream(name);
    }

    @Override
    public void registerInvalidClass(String className) {
        host().getClassTracker().registerInvalidClass(className);
    }

    @Override
    public boolean isClassLoaded(String className) {
        return host().getClassTracker().isClassLoaded(className);
    }

    @Override
    public String getClassRestrictions(String className) {
        return host().getClassTracker().getClassRestrictions(className);
    }

    @Override
    public Collection<ITransformer> getTransformers() {
        return host().getTransformerProvider().getTransformers();
    }

    @Override
    public Collection<ITransformer> getDelegatedTransformers() {
        return host().getTransformerProvider().getDelegatedTransformers();
    }

    @Override
    public void addTransformerExclusion(String name) {
        host().getTransformerProvider().addTransformerExclusion(name);
    }

    @Override
    public String getSideName() {
        return host().getSideName();
    }

    @Override
    public MixinEnvironment.CompatibilityLevel getMinCompatibilityLevel() {
        return host().getMinCompatibilityLevel();
    }

    @Override
    public MixinEnvironment.CompatibilityLevel getMaxCompatibilityLevel() {
        return host().getMaxCompatibilityLevel();
    }

    @Override
    public ILogger getLogger(String name) {
        return host().getLogger(name);
    }

    static IMixinTransformer getTransformer() {
        return transformer;
    }
        public org.objectweb.asm.tree.ClassNode getClassNode(java.lang.String a0, boolean a1, int a2) {
            throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 1.21.1 shim-gen 生成、语义未实现 net.fabricmc.loader.impl.launch.knot.MixinServiceKnot#getClassNode(Ljava/lang/String;ZI)Lorg/objectweb/asm/tree/ClassNode;");
        }
}
