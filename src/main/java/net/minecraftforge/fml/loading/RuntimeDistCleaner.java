/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.fml.loading;

import com.google.common.collect.Streams;
import com.mojang.logging.LogUtils;
import cpw.mods.modlauncher.serviceapi.ILaunchPluginService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.api.distmarker.OnlyIns;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.Marker;
import org.slf4j.MarkerFactory;

/**
 * 按 {@code @OnlyIn}/{@code @OnlyIns} 清掉不属于当前侧别的类/字段/方法/接口
 * （对标 {@code net.minecraftforge:fmlloader:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 */
public final class RuntimeDistCleaner implements ILaunchPluginService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Marker DISTXFORM = MarkerFactory.getMarker("DISTXFORM");
    private static String DIST;
    private static final String ONLYIN = Type.getDescriptor(OnlyIn.class);
    private static final String ONLYINS = Type.getDescriptor(OnlyIns.class);
    private static final EnumSet<ILaunchPluginService.Phase> YAY = EnumSet.of(ILaunchPluginService.Phase.AFTER);
    private static final EnumSet<ILaunchPluginService.Phase> NAY =
            EnumSet.noneOf(ILaunchPluginService.Phase.class);

    public String name() {
        return "runtimedistcleaner";
    }

    public int processClassWithFlags(ILaunchPluginService.Phase phase, ClassNode classNode, Type classType,
            String reason) {
        AtomicBoolean changes = new AtomicBoolean();
        if (remove(classNode.visibleAnnotations, DIST)) {
            LOGGER.error(DISTXFORM, "Attempted to load class {} for invalid dist {}", classNode.name, DIST);
            throw new RuntimeException(
                    "Attempted to load class " + classNode.name + " for invalid dist " + DIST);
        }
        if (classNode.interfaces != null) {
            unpack(classNode.visibleAnnotations).stream()
                    .filter(ann -> Objects.equals(ann.desc, ONLYIN))
                    .filter(ann -> ann.values.contains("_interface"))
                    .filter(ann -> !Objects.equals(
                            ((String[]) ann.values.get(ann.values.indexOf("value") + 1))[1], DIST))
                    .map(ann -> ((Type) ann.values.get(ann.values.indexOf("_interface") + 1)).getInternalName())
                    .forEach(intf -> {
                        if (classNode.interfaces.remove(intf)) {
                            LOGGER.debug(DISTXFORM, "Removing Interface: {} implements {}", classNode.name, intf);
                            changes.compareAndSet(false, true);
                        }
                    });
            if (classNode.visibleAnnotations != null) {
                Iterator<AnnotationNode> itr = classNode.visibleAnnotations.iterator();
                while (itr.hasNext()) {
                    AnnotationNode ann2 = itr.next();
                    if (!Objects.equals(ann2.desc, ONLYIN) && !Objects.equals(ann2.desc, ONLYINS)) {
                        continue;
                    }
                    LOGGER.debug(DISTXFORM, "Removing Class Annotation: {} @{}", classNode.name, ann2.desc);
                    itr.remove();
                    changes.compareAndSet(false, true);
                }
            }
        }
        Iterator<FieldNode> fields = classNode.fields.iterator();
        while (fields.hasNext()) {
            FieldNode field = fields.next();
            if (!remove(field.visibleAnnotations, DIST)) {
                continue;
            }
            LOGGER.debug(DISTXFORM, "Removing field: {}.{}", classNode.name, field.name);
            fields.remove();
            changes.compareAndSet(false, true);
        }
        LambdaGatherer lambdaGatherer = new LambdaGatherer();
        Iterator<MethodNode> methods = classNode.methods.iterator();
        while (methods.hasNext()) {
            MethodNode method = methods.next();
            if (!remove(method.visibleAnnotations, DIST)) {
                continue;
            }
            LOGGER.debug(DISTXFORM, "Removing method: {}.{}{}", classNode.name, method.name, method.desc);
            methods.remove();
            lambdaGatherer.accept(method);
            changes.compareAndSet(false, true);
        }
        List<Handle> dynamicLambdaHandles = lambdaGatherer.getDynamicLambdaHandles();
        while (!dynamicLambdaHandles.isEmpty()) {
            lambdaGatherer = new LambdaGatherer();
            methods = classNode.methods.iterator();
            while (methods.hasNext()) {
                MethodNode method = methods.next();
                if ((method.access & 0x1000) == 0) {
                    continue;
                }
                for (Handle dynamicLambdaHandle : dynamicLambdaHandles) {
                    if (!method.name.equals(dynamicLambdaHandle.getName())
                            || !method.desc.equals(dynamicLambdaHandle.getDesc())) {
                        continue;
                    }
                    LOGGER.debug(DISTXFORM, "Removing lambda method: {}.{}{}",
                            classNode.name, method.name, method.desc);
                    methods.remove();
                    lambdaGatherer.accept(method);
                    changes.compareAndSet(false, true);
                }
            }
            dynamicLambdaHandles = lambdaGatherer.getDynamicLambdaHandles();
        }
        return changes.get() ? 256 : 0;
    }

    private static List<AnnotationNode> unpack(List<AnnotationNode> anns) {
        if (anns == null) {
            return Collections.emptyList();
        }
        List<AnnotationNode> ret = anns.stream()
                .filter(ann -> Objects.equals(ann.desc, ONLYIN))
                .collect(Collectors.toList());
        anns.stream()
                .filter(ann -> Objects.equals(ann.desc, ONLYINS) && ann.values != null)
                .map(ann -> (List<AnnotationNode>) ann.values.get(ann.values.indexOf("value") + 1))
                .filter(v -> v != null)
                .forEach(v -> v.forEach(ret::add));
        return ret;
    }

    private static boolean remove(List<AnnotationNode> anns, String side) {
        return unpack(anns).stream()
                .filter(ann -> Objects.equals(ann.desc, ONLYIN))
                .filter(ann -> !ann.values.contains("_interface"))
                .anyMatch(ann -> !Objects.equals(
                        ((String[]) ann.values.get(ann.values.indexOf("value") + 1))[1], side));
    }

    @SuppressWarnings("rawtypes")
    public Consumer getExtension() {
        return s -> {
            DIST = ((Dist) s).name();
            LOGGER.debug(DISTXFORM, "Configuring for Dist {}", DIST);
        };
    }

    public EnumSet<ILaunchPluginService.Phase> handlesClass(Type classType, boolean isEmpty) {
        if (isEmpty) {
            return NAY;
        }
        String internalName = classType.getInternalName();
        if (internalName.startsWith("net/minecraftforge/")) {
            return NAY;
        }
        if (FMLEnvironment.dist.isClient()
                && (internalName.startsWith("net/minecraft/") || internalName.startsWith("com/mojang/"))) {
            return NAY;
        }
        return YAY;
    }

    public static class LambdaGatherer extends MethodVisitor {
        private static final Handle META_FACTORY = new Handle(6,
                "java/lang/invoke/LambdaMetafactory", "metafactory",
                "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;",
                false);
        private final List<Handle> dynamicLambdaHandles = new ArrayList<>();

        public LambdaGatherer() {
            super(589824);
        }

        public void accept(MethodNode method) {
            Streams.stream((Iterator<org.objectweb.asm.tree.AbstractInsnNode>) method.instructions.iterator())
                    .filter(insnNode -> insnNode.getType() == 6)
                    .forEach(insnNode -> insnNode.accept(this));
        }

        public void visitInvokeDynamicInsn(String name, String desc, Handle bsm, Object... bsmArgs) {
            if (META_FACTORY.equals(bsm)) {
                Handle dynamicLambdaHandle = (Handle) bsmArgs[1];
                this.dynamicLambdaHandles.add(dynamicLambdaHandle);
            }
        }

        public List<Handle> getDynamicLambdaHandles() {
            return this.dynamicLambdaHandles;
        }
    }
public static class Target {
    public boolean equals(java.lang.Object a0) {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.RuntimeDistCleaner.Target#equals(Ljava/lang/Object;)Z");
    }
    public int hashCode() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.RuntimeDistCleaner.Target#hashCode()I");
    }
    public java.lang.String intf() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.RuntimeDistCleaner.Target#intf()Ljava/lang/String;");
    }
    public java.lang.String side() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.RuntimeDistCleaner.Target#side()Ljava/lang/String;");
    }
    public java.lang.String toString() {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.fml.loading.RuntimeDistCleaner.Target#toString()Ljava/lang/String;");
    }
}
}
