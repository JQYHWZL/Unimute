/**
 * upstream: net.minecraftforge:forge:1.20.1-47.4.28 / 1.21.1-52.1.20（见 tools/shim-surface/upstream-src.manifest）
 */
package net.minecraftforge.eventbus;

import java.lang.reflect.Modifier;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * 把带 {@code @SubscribeEvent} 的方法（以及它所在类）放宽成 public（对标
 * {@code net.minecraftforge:eventbus:6.2.33} 里同名类，按反编译源对齐）；私有标注直接抛。
 */
public class EventAccessTransformer {
    private static final Logger LOGGER = LogManager.getLogger();

    public boolean transform(ClassNode classNode, Type classType) {
        boolean changed = false;
        for (MethodNode method : classNode.methods) {
            if (!this.hasAnnotation(method)) {
                continue;
            }
            if (Modifier.isPrivate(method.access)) {
                LOGGER.error("Illegal private member annotated as @SubscribeEvent : {}.{}",
                        classNode.name, method.name);
                throw new RuntimeException("Illegal private member with @SubscribeEvent annotation");
            }
            LOGGER.debug("Transforming @SubscribeEvent method to public {}.{}",
                    classNode.name, method.name);
            int access = classNode.access & 0xFFFFFFF9 | 1;
            if (classNode.access != access) {
                classNode.access = access;
                changed = true;
            }
            if (method.access == (access = method.access & 0xFFFFFFF9 | 1)) {
                continue;
            }
            method.access = access;
            changed = true;
        }
        return changed;
    }

    private boolean hasAnnotation(MethodNode method) {
        if (method.visibleAnnotations == null) {
            return false;
        }
        for (AnnotationNode ann : method.visibleAnnotations) {
            if (!"Lnet/minecraftforge/eventbus/api/SubscribeEvent;".equals(ann.desc)) {
                continue;
            }
            return true;
        }
        return false;
    }
}
