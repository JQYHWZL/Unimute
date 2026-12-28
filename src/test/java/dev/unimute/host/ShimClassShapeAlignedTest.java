package dev.unimute.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.unimute.host.ShimSurfaceGapTable.Entry;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/**
 * 「类形状」这一维的回归用例：P0 的三族形态（多余 {@code final}、异常父类错位、上游接口没声明）
 * 各钉一条断言，并且把**我们修掉的每一条**钉在形状表上。
 *
 * <h2>为什么这几条要单独钉</h2>
 *
 * <p>这三族都不是「少个方法，调用时才炸」，而是模组一链接就失败：
 *
 * <ul>
 *   <li>我们 {@code final}、上游不是 → 模组 {@code extends} 这个类，字节码校验期 {@code VerifyError}；</li>
 *   <li>异常父类与上游不同 → 模组 {@code catch (MixinException)} 抓不到我们的异常（那条 catch 永远不执行）；</li>
 *   <li>上游接口没声明 → 模组 {@code instanceof}/强转落空，按接口注册的实现也拿不到。</li>
 * </ul>
 *
 * <p>第一种在本类里用**真的子类字节码**验：写一个 {@code extends} 我们那个类的类、交给 JVM 去链接。
 * 我们若是 {@code final}，链接当场失败——那正是模组会遇到的那一步，比读 {@code Modifier.isFinal} 更硬。
 * 后两种直接按模组写法跑一遍 {@code catch}。
 */
class ShimClassShapeAlignedTest {

    /** 只用来把一个反例子类定义出来；父类有 {@code ACC_FINAL} 时 {@code defineClass} 后续的链接会抛。 */
    private static final class ProbeLoader extends ClassLoader {

        ProbeLoader() {
            super(ShimClassShapeAlignedTest.class.getClassLoader());
        }

        Class<?> define(String binaryName, byte[] bytes) {
            return defineClass(binaryName, bytes, 0, bytes.length);
        }
    }

    /** P0-A：上游非 final、我们曾经 final 的类。上游 {@code javap} 的 access 是 {@code 33}（无 ACC_FINAL）。 */
    private static final List<Class<?>> MUST_BE_EXTENSIBLE = List.of(
            net.minecraftforge.registries.ForgeRegistries.class,
            net.minecraftforge.registries.DeferredRegister.class,
            net.minecraftforge.items.ItemHandlerHelper.class,
            net.minecraftforge.common.MinecraftForge.class,
            net.minecraftforge.network.NetworkHooks.class,
            net.minecraftforge.common.ForgeConfigSpec.class,
            net.minecraftforge.common.Tags.class,
            net.minecraftforge.common.crafting.CraftingHelper.class,
            net.minecraftforge.server.ServerLifecycleHooks.class,
            net.minecraftforge.network.simple.IndexedMessageCodec.class,
            net.minecraftforge.registries.GameData.class,
            net.minecraftforge.registries.ObjectHolderRegistry.class,
            net.minecraftforge.resource.ResourcePackLoader.class,
            net.minecraftforge.network.event.EventNetworkChannel.class,
            net.minecraftforge.common.data.ExistingFileHelper.class,
            net.minecraftforge.fluids.FluidUtil.class,
            net.minecraftforge.client.ForgeHooksClient.class,
            net.minecraftforge.common.ForgeMod.class,
            org.spongepowered.asm.util.SignaturePrinter.class,
            org.apache.logging.log4j.LogManager.class);

    /**
     * 上游 {@code extends} 链逐条照抄：{@code InjectionError extends MixinError}（{@code Error} 一侧）、
     * {@code InvalidInjectionException extends InvalidMixinException extends MixinException}、
     * {@code InvalidImplicitDiscriminatorException extends MixinException}、fabric 的
     * {@code api.VersionParsingException extends util.version.VersionParsingException}。
     */
    @Test
    void upstreamExceptionParentsCatchOurExceptions() {
        // 模组写 catch (MixinException)：三条注入期异常都必须进这一支。
        assertInstanceOf(org.spongepowered.asm.mixin.throwables.MixinException.class,
                new org.spongepowered.asm.mixin.injection.modify.InvalidImplicitDiscriminatorException("late discriminator"));
        assertInstanceOf(org.spongepowered.asm.mixin.throwables.MixinException.class,
                new org.spongepowered.asm.mixin.injection.throwables.InvalidInjectionException(
                        selectorContext(), "no injection point"));

        // 模组写 catch (InvalidMixinException)：注入异常按上游是它的子类，必须进这一支。
        assertInstanceOf(org.spongepowered.asm.mixin.transformer.throwables.InvalidMixinException.class,
                new org.spongepowered.asm.mixin.injection.throwables.InvalidInjectionException(
                        selectorContext(), "no injection point"));

        // 模组写 catch (MixinError)：不可恢复那一支必须进。
        assertInstanceOf(org.spongepowered.asm.mixin.throwables.MixinError.class,
                new org.spongepowered.asm.mixin.injection.throwables.InjectionError("write target gone"));

        // 模组写 catch (util.version.VersionParsingException)：fabric 的 api 档要能进 util 那一支。
        assertInstanceOf(net.fabricmc.loader.util.version.VersionParsingException.class,
                new net.fabricmc.loader.api.VersionParsingException("bad version"));

        // 反向也要钉住：上游的 InvalidImplicitDiscriminatorException **不是** InvalidInjectionException 的子类，
        // 我们不擅自收窄——否则模组里那条 catch 的行为会与上游不同。
        assertFalse(org.spongepowered.asm.mixin.injection.throwables.InvalidInjectionException.class
                        .isAssignableFrom(org.spongepowered.asm.mixin.injection.modify.InvalidImplicitDiscriminatorException.class),
                "上游 InvalidImplicitDiscriminatorException 直接挂 MixinException，不是 InvalidInjectionException");
    }

    /**
     * P0-A 的第一种硬证据：**真的写一个子类字节码**并让 JVM 链接它。
     *
     * <p>{@code ACC_FINAL} 的父类在这一步抛 {@code VerifyError}（「Cannot inherit from final class」），
     * 那正是模组装到我们运行期时会撞上的那一行；读 {@code Modifier.isFinal(...)} 只是同一件事的弱版本。
     */
    @Test
    void subclassOfUpstreamNonFinalClassLinks() throws Exception {
        Class<?> superType = net.minecraftforge.registries.ForgeRegistries.class;
        String superName = org.objectweb.asm.Type.getInternalName(superType);
        String name = "dev/unimute/host/ShapeProbeSubclass";
        ClassWriter writer = new ClassWriter(0);
        writer.visit(Opcodes.V17, Opcodes.ACC_PUBLIC, name, null, superName, null);
        MethodVisitor init = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.visitCode();
        init.visitVarInsn(Opcodes.ALOAD, 0);
        init.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "<init>", "()V", false);
        init.visitInsn(Opcodes.RETURN);
        init.visitMaxs(1, 1);
        init.visitEnd();
        writer.visitEnd();
        byte[] bytes = writer.toByteArray();

        Class<?> subclass = new ProbeLoader().define(name.replace('/', '.'), bytes);
        assertEquals(superType, subclass.getSuperclass(), "反例子类的父类必须是我们那个类");
        assertFalse(Modifier.isFinal(superType.getModifiers()),
                () -> superType.getName() + " 上游不是 final，我们也不能是——否则上面那一步就该抛 VerifyError 了");
    }

    @Test
    void everyUpstreamNonFinalShimClassIsExtensible() {
        TreeSet<String> stillFinal = new TreeSet<>();
        for (Class<?> type : MUST_BE_EXTENSIBLE) {
            if (Modifier.isFinal(type.getModifiers())) {
                stillFinal.add(type.getName());
            }
        }
        assertTrue(stillFinal.isEmpty(),
                () -> "这些类上游不是 final，我们仍是 final（模组 extends 它们会 VerifyError）：" + stillFinal);
    }

    /**
     * P0-C：上游接口声明必须在我们这边也在——模组按接口判型/强转时判的是这个。
     *
     * <p>判据读的是**我们编出来的字节**（{@code .class} 里的 {@code interfaces} 表），不是运行期
     * {@code isAssignableFrom}：MC 侧的 {@code Ingredient$Value} 在未放宽的 jar 里是包私有的，
     * 运行期反射会抛 {@code IllegalAccessError}——那是我方测试环境的限制，不是这一维的事实。
     */
    @Test
    void upstreamDeclaredInterfacesAreImplemented() throws Exception {
        Map<String, Boolean> present = new java.util.LinkedHashMap<>();
        present.put("MultiPartBlockStateBuilder implements IGeneratedBlockState",
                implementsInterface("net/minecraftforge/client/model/generators/MultiPartBlockStateBuilder",
                        "net/minecraftforge/client/model/generators/IGeneratedBlockState"));
        present.put("VariantBlockStateBuilder implements IGeneratedBlockState",
                implementsInterface("net/minecraftforge/client/model/generators/VariantBlockStateBuilder",
                        "net/minecraftforge/client/model/generators/IGeneratedBlockState"));
        present.put("BasicItemListing implements VillagerTrades$ItemListing",
                implementsInterface("net/minecraftforge/common/BasicItemListing",
                        "net/minecraft/class_3853$class_1652"));
        present.put("MultiItemValue implements Ingredient$Value",
                implementsInterface("net/minecraftforge/common/crafting/MultiItemValue",
                        "net/minecraft/class_1856$class_1859"));
        present.put("IForgeEntity implements ICapabilitySerializable",
                implementsInterface("net/minecraftforge/common/extensions/IForgeEntity",
                        "net/minecraftforge/common/capabilities/ICapabilitySerializable"));
        present.put("ForgeRegistry implements IForgeRegistryModifiable",
                implementsInterface("net/minecraftforge/registries/ForgeRegistry",
                        "net/minecraftforge/registries/IForgeRegistryModifiable"));
        present.put("MixinEnvironment implements ITokenProvider",
                implementsInterface("org/spongepowered/asm/mixin/MixinEnvironment",
                        "org/spongepowered/asm/util/ITokenProvider"));
        present.put("InjectionInfo implements ISliceContext",
                implementsInterface("org/spongepowered/asm/mixin/injection/struct/InjectionInfo",
                        "org/spongepowered/asm/mixin/injection/code/ISliceContext"));
        present.put("MemberInfo implements ITargetSelectorConstructor",
                implementsInterface("org/spongepowered/asm/mixin/injection/struct/MemberInfo",
                        "org/spongepowered/asm/mixin/injection/selectors/ITargetSelectorConstructor"));
        present.put("MemberInfo implements ITargetSelectorRemappable",
                implementsInterface("org/spongepowered/asm/mixin/injection/struct/MemberInfo",
                        "org/spongepowered/asm/mixin/injection/selectors/ITargetSelectorRemappable"));
        present.put("TargetClassContext implements ITargetClassContext",
                implementsInterface("org/spongepowered/asm/mixin/transformer/TargetClassContext",
                        "org/spongepowered/asm/mixin/transformer/ext/ITargetClassContext"));
        present.put("CustomValue$CvArray extends CustomValue",
                implementsInterface("net/fabricmc/loader/api/metadata/CustomValue$CvArray",
                        "net/fabricmc/loader/api/metadata/CustomValue"));
        present.put("CustomValue$CvArray extends Iterable",
                implementsInterface("net/fabricmc/loader/api/metadata/CustomValue$CvArray", "java/lang/Iterable"));
        present.put("CustomValue$CvObject extends CustomValue",
                implementsInterface("net/fabricmc/loader/api/metadata/CustomValue$CvObject",
                        "net/fabricmc/loader/api/metadata/CustomValue"));
        present.put("CustomValue$CvObject extends Iterable",
                implementsInterface("net/fabricmc/loader/api/metadata/CustomValue$CvObject", "java/lang/Iterable"));
        present.put("VersionPredicate implements Predicate",
                implementsInterface("net/fabricmc/loader/api/metadata/version/VersionPredicate",
                        "java/util/function/Predicate"));
        present.put("Appender extends LifeCycle",
                implementsInterface("org/apache/logging/log4j/core/Appender",
                        "org/apache/logging/log4j/core/LifeCycle"));

        List<String> absent = present.entrySet().stream()
                .filter(entry -> !entry.getValue())
                .map(Map.Entry::getKey)
                .toList();
        assertTrue(absent.isEmpty(), () -> "上游声明了这些接口关系，我们这边没有（模组判型/强转会落空）：" + absent);
    }

    /**
     * 读我们自己的 {@code .class}：{@code interfaces} 表里有没有那一条（{@code instanceof} 判的就是它）。
     *
     * <p>按**内部名**找资源、不碰 {@code Foo.class} 字面量：那会把类真的加载起来，而 MC 侧那两个接口
     * 在未放宽的测试 jar 里是包私有的，加载期会抛 {@code IllegalAccessError}——那是测试 classpath 的
     * 限制（运行期由 {@code UpstreamWidening} 放宽），不是这一维的事实。
     */
    private static boolean implementsInterface(String internalName, String internalInterface) throws java.io.IOException {
        String resource = "/" + internalName + ".class";
        try (java.io.InputStream stream = ShimClassShapeAlignedTest.class.getResourceAsStream(resource)) {
            if (stream == null) {
                throw new IllegalStateException("读不到我们自己的类文件 " + resource + "：判不了接口表");
            }
            return demonstratesInterface(new org.objectweb.asm.ClassReader(stream.readAllBytes()), internalInterface);
        }
    }

    private static boolean demonstratesInterface(org.objectweb.asm.ClassReader reader, String internalInterface) {
        for (String declared : reader.getInterfaces()) {
            if (declared.equals(internalInterface)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 形状表本身：能量出来、能被读进来，并且**我们修掉的那几条已经不在表里**。
     *
     * <p>「能读进来」不是形式主义：读口对 kind/aspect/处置/过期行四道判据都在读取时执行，
     * 任何一条不合，{@link ShimSurfaceGapTable#read} 直接抛——这一行就是那道的入口。
     */
    @Test
    void classShapeTableIsReadableAndDroppedTheFixedRows() {
        Path repo = ShimSurfaceBaseline.repoRoot();
        ShimSurfaceGapTable table = ShimSurfaceGapTable.read(repo);
        List<Entry> shapes = table.rows().values().stream().filter(Entry::isShapeRow).toList();
        assertFalse(shapes.isEmpty(), "类形状表一行都没有：这一维等于没人看（libs/shim-surface/shim-surface-shapes.tsv）");

        Set<String> stillThere = new TreeSet<>();
        for (Entry entry : shapes) {
            String subject = entry.owner() + " " + entry.member() + " " + entry.ours() + " -> " + entry.upstream();
            for (String fixed : FIXED_SHAPES) {
                if (subject.startsWith(fixed)) {
                    stillThere.add(subject);
                }
            }
        }
        assertTrue(stillThere.isEmpty(), () -> "这些形状差异已经修掉了，表里还留着行（重跑生成器删行）：" + stillThere);

        List<String> selfEqual = shapes.stream()
                .filter(entry -> entry.ours().equals(entry.upstream()))
                .map(Entry::key)
                .toList();
        assertTrue(selfEqual.isEmpty(), () -> "这些形状行两侧相等，是过期行：" + selfEqual);
    }

    /** 本次修掉的形状差异（表里只留前缀，ours/upstream 那一半由生成器重写）。 */
    private static final List<String> FIXED_SHAPES = List.of(
            "org/apache/logging/log4j/LogManager final",
            "org/spongepowered/asm/util/SignaturePrinter final",
            "net/fabricmc/loader/api/metadata/CustomValue$CvArray implements",
            "net/fabricmc/loader/api/metadata/CustomValue$CvObject implements",
            "net/fabricmc/loader/api/metadata/version/VersionPredicate implements",
            "org/apache/logging/log4j/core/Appender implements",
            "net/minecraftforge/client/model/generators/MultiPartBlockStateBuilder implements",
            "net/minecraftforge/client/model/generators/VariantBlockStateBuilder implements",
            "net/minecraftforge/common/BasicItemListing implements",
            "net/minecraftforge/common/crafting/MultiItemValue implements",
            "net/minecraftforge/common/extensions/IForgeEntity implements",
            "net/minecraftforge/registries/ForgeRegistry implements",
            "net/fabricmc/loader/api/VersionParsingException super",
            "org/spongepowered/asm/mixin/injection/modify/InvalidImplicitDiscriminatorException super",
            "org/spongepowered/asm/mixin/injection/throwables/InjectionError super",
            "org/spongepowered/asm/mixin/injection/throwables/InvalidInjectionException super");

    /** 反例：一个仍然列为 {@code fill} 的过期形态必须被读口拒掉（不是靠人看）。 */
    @Test
    void shapeRowThatNoLongerDiffersIsRejected() {
        ShimSurfaceGapTable.Entry row = new ShimSurfaceGapTable.Entry("CLASS-SHAPE", "org/apache/logging/log4j/LogManager",
                "final", "not final => not final", ShimSurfaceGapTable.FILL, "SHIM_CLASS_SHAPE_STRICTER",
                "unassigned", "与上游声明对齐后删掉本行", "我们 final、上游不是", 7, 0);
        assertThrows(IllegalStateException.class, () -> ShimSurfaceGapTable.validateForTest(row),
                "两侧相等的形状行必须被拒：它是过期行");
    }

    /**
     * 最小 {@code ISelectorContext}：上游的 {@code InvalidInjectionException(ISelectorContext, String)}
     * 会调 {@code selectorContext.getMixin()}，传 null 会 NPE——所以给一个各方法答 null 的壳。
     */
    private static org.spongepowered.asm.mixin.injection.selectors.ISelectorContext selectorContext() {
        return new org.spongepowered.asm.mixin.injection.selectors.ISelectorContext() {
            @Override
            public org.spongepowered.asm.mixin.injection.selectors.ISelectorContext getParent() {
                return null;
            }

            @Override
            public org.spongepowered.asm.mixin.refmap.IMixinContext getMixin() {
                return new org.spongepowered.asm.mixin.refmap.IMixinContext() {
                    @Override
                    public org.spongepowered.asm.mixin.extensibility.IMixinInfo getMixin() {
                        return null;
                    }

                    @Override
                    public org.spongepowered.asm.mixin.transformer.ext.Extensions getExtensions() {
                        return null;
                    }

                    @Override
                    public String getClassName() {
                        return "";
                    }

                    @Override
                    public String getClassRef() {
                        return "";
                    }

                    @Override
                    public String getTargetClassName() {
                        return "";
                    }

                    @Override
                    public String getTargetClassRef() {
                        return "";
                    }

                    @Override
                    public org.spongepowered.asm.mixin.refmap.IReferenceMapper getReferenceMapper() {
                        return null;
                    }

                    @Override
                    public boolean getOption(org.spongepowered.asm.mixin.MixinEnvironment.Option option) {
                        return false;
                    }

                    @Override
                    public int getPriority() {
                        return 0;
                    }
                };
            }

            @Override
            public Object getMethod() {
                return null;
            }

            @Override
            public org.spongepowered.asm.util.asm.IAnnotationHandle getAnnotation() {
                return null;
            }

            @Override
            public org.spongepowered.asm.util.asm.IAnnotationHandle getSelectorAnnotation() {
                return null;
            }

            @Override
            public String getSelectorCoordinate(boolean leaf) {
                return "";
            }

            @Override
            public String remap(String reference) {
                return reference;
            }

            @Override
            public String getElementDescription() {
                return "";
            }
        };
    }
}
