package net.minecraftforge.registries;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.class_2960;

/**
 * 上游 {@code net.minecraftforge.registries.ObjectHolderRef}：一个 {@code @ObjectHolder} 字段的注入引用。
 *
 * <p>语义按 47.4.28 universal jar 字节码逐条实现：
 * <ul>
 *   <li>{@code create(...)} 先在活动表里找目标表；找不到返回 {@code null}（上游同样如此）。</li>
 *   <li>带「委托字段」标记时，用当前字段值反查注册名；字段为空或等于默认值则放弃这条注入。</li>
 *   <li>{@code accept(Predicate)} 只在谓词认同目标表时执行 {@link #run()}。</li>
 *   <li>{@code run()} 按注册名取值并写进字段；取不到时记 debug 日志、不写。写失败记 warn，不抛。</li>
 * </ul>
 *
 * upstream: Forge 1.20.1 47.4.28（forge-1.20.1-47.4.28-universal.jar）net.minecraftforge.registries.ObjectHolderRef —— create 在活动表查不到目标注册表返回 null、委托字段值为 null 或等于默认值返回 null、accept 谓词不认同目标表直接 return 均为上游原逻辑；run 写字段遇 IllegalArgumentException/ReflectiveOperationException 上游仅 LOGGER.warn 不抛出（与上一条「写失败记 warn，不抛」一致）。
 */
class ObjectHolderRef
        implements Consumer<Predicate<class_2960>>, Runnable {

    private static final org.apache.logging.log4j.Logger LOGGER =
            org.apache.logging.log4j.LogManager.getLogger();

    private final Field field;
    private final class_2960 injectedObject;
    private final ForgeRegistry<?> registry;

    static ObjectHolderRef create(class_2960 registryName, Field field, String annotationValue,
            boolean useDelegateField) {
        ForgeRegistry<?> registry = RegistryManager.ACTIVE.getRegistry(registryName);
        if (registry == null) {
            return null;
        }
        class_2960 injectedObject;
        if (useDelegateField) {
            Object fieldValue;
            try {
                fieldValue = field.get(null);
            } catch (IllegalAccessException inaccessible) {
                throw new RuntimeException(inaccessible);
            }
            Object defaultValue = registry.getDefaultKey() == null
                    ? null : registry.getValue(registry.getDefaultKey());
            if (fieldValue == null || fieldValue == defaultValue) {
                return null;
            }
            @SuppressWarnings({"rawtypes", "unchecked"})
            class_2960 lookedUp = ((ForgeRegistry) registry).getKey(fieldValue);
            injectedObject = lookedUp;
        } else {
            try {
                injectedObject = class_2960.method_60654(annotationValue);
            } catch (RuntimeException invalid) {
                throw new IllegalArgumentException("Invalid @ObjectHolder annotation on " + field, invalid);
            }
        }
        if (injectedObject == null) {
            throw new IllegalStateException(String.format(Locale.ENGLISH,
                    "The ObjectHolder annotation cannot apply to a field that does not map to a registry."
                            + " Ensure the registry was created during NewRegistryEvent. (found : %s at %s.%s)",
                    field.getType().getName(), field.getDeclaringClass().getName(), field.getName()));
        }
        field.setAccessible(true);
        if (Modifier.isFinal(field.getModifiers())) {
            throw new RuntimeException("Cannot use @ObjectHolder on final field " + field.getDeclaringClass().getName()
                    + "." + field.getName());
        }
        return new ObjectHolderRef(registry, field, injectedObject);
    }

    private ObjectHolderRef(ForgeRegistry<?> registry, Field field, class_2960 injectedObject) {
        this.registry = registry;
        this.field = field;
        this.injectedObject = injectedObject;
    }

    @Override
    public void accept(Predicate<class_2960> filter) {
        if (registry == null || !filter.test(registry.getRegistryName())) {
            return;
        }
        run();
    }

    @Override
    public void run() {
        Object value = registry.containsKey(injectedObject) ? registry.getValue(injectedObject) : null;
        if (value == null) {
            LOGGER.debug("Unable to lookup {} for {}. This means the object wasn't registered."
                    + " It's likely just mod options.", injectedObject, field);
            return;
        }
        try {
            field.set(null, value);
        } catch (IllegalArgumentException | ReflectiveOperationException failure) {
            LOGGER.warn("Unable to set {} with value {} ({})", field, value, injectedObject, failure);
        }
    }

    @Override
    public int hashCode() {
        return field.hashCode();
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof ObjectHolderRef ref)) {
            return false;
        }
        return field.equals(ref.field);
    }
}
