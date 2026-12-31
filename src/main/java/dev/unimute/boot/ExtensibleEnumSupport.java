package dev.unimute.boot;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import sun.misc.Unsafe;

/**
 * 可扩展枚举（{@code IExtensibleEnum}）在宿主运行期的工厂实现：对标 Forge 的 {@code RuntimeEnumExtender}
 * 对 {@code create(String, ...)} 方法体的改写——先在 {@code $VALUES} 里按名字找，找不到就 new 一个实例、
 * 挂进数组、清枚举缓存并调 {@code init()}。
 *
 * <p>为什么放在这里而不是照抄 {@code RuntimeEnumExtender} 的 ASM 改写：那个类是对 {@code ILaunchPluginService}
 * 的垫片，在本宿主里没有插件流水线调它；而 {@code RecipeBookType.create(String)}（FarmersDelight
 * 的静态初始化器里 {@code ldc "COOKING" → invokestatic create}）必须真的产出可用常量。本类只做那件事，
 * 由程序化 donor 追加进原版类的 {@code create}/{@code init} 方法体调用。
 *
 * <p>实现只用 JDK 反射与 {@link Unsafe}：
 * <ul>
 *   <li>实例：枚举的 {@code (String,int)} 私有构造器；</li>
 *   <li>登记：替换静态的枚举常量数组（它是 {@code private static final}，反射写不进去，Unsafe 可以）；</li>
 *   <li>清缓存：{@code Class.enumConstants}/{@code enumConstantDirectory} 置空，{@code valueOf}/{@code values}
 *       才会看到新常量；</li>
 *   <li>{@code init()}：对 {@code RecipeBookType} 是把标签写进 {@code RecipeBookSettings} 的标签表
 *       （原版那张是 Guava ImmutableMap，先复制成可变 LinkedHashMap 再换掉静态字段引用）。</li>
 * </ul>
 */
public final class ExtensibleEnumSupport {

    private static final Unsafe UNSAFE = unsafe();

    private ExtensibleEnumSupport() {}

    private static Unsafe unsafe() {
        try {
            Field field = Unsafe.class.getDeclaredField("theUnsafe");
            field.setAccessible(true);
            return (Unsafe) field.get(null);
        } catch (ReflectiveOperationException unavailable) {
            throw new IllegalStateException("运行环境不提供 sun.misc.Unsafe（jdk.unsupported 缺失）", unavailable);
        }
    }

    /**
     * {@code IExtensibleEnum.create(String name)} 的真实现：同名常量已存在就返回它，否则新建一个并挂进常量表。
     *
     * @param enumType 被扩展的枚举类（目标原版类）
     * @param name     常量名（与上游一样按忽略大小写比对已有常量）
     */
    public static Object create(Class<?> enumType, String name) {
        if (enumType == null || !enumType.isEnum()) {
            throw new IllegalArgumentException("可扩展枚举的 create 只能作用在枚举类上，实际: " + enumType);
        }
        if (name == null || name.isEmpty()) {
            throw new IllegalArgumentException("可扩展枚举的 create 需要非空的常量名：" + enumType.getName());
        }
        Field valuesField = valuesField(enumType);
        Object[] values = (Object[]) readStatic(valuesField);
        for (Object value : values) {
            if (((Enum<?>) value).name().equalsIgnoreCase(name)) {
                return value;
            }
        }
        try {
            Constructor<?> constructor = enumType.getDeclaredConstructor(String.class, int.class);
            constructor.setAccessible(true);
            Object created = constructor.newInstance(name, values.length);
            Object[] extended = (Object[]) Array.newInstance(enumType, values.length + 1);
            System.arraycopy(values, 0, extended, 0, values.length);
            extended[values.length] = created;
            writeStatic(valuesField, extended);
            clearEnumCache(enumType);
            invokeInit(created);
            return created;
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("扩展枚举 " + enumType.getName() + " 失败（name=" + name + "）："
                    + failure, failure);
        }
    }

    /**
     * {@code RecipeBookType.init()} 的实现：按上游把自定义类型的两个配方书标签登记进
     * {@code RecipeBookSettings} 的标签表（{@code is<name>GuiOpen} / {@code is<name>FilteringCraftable}，
     * 名字取下划线去掉后的小写形态）。
     *
     * @param self          被初始化（刚 create 出来）的枚举常量
     * @param settingsClass {@code net.minecraft.class_5411}（{@code RecipeBookSettings}）
     * @param tagsField     标签表的静态字段名（原版 {@code field_25735}）
     */
    public static void recipeBookInit(Object self, Class<?> settingsClass, String tagsField) {
        if (!(self instanceof Enum<?> type)) {
            throw new IllegalArgumentException("RecipeBookType.init 的接收者不是枚举常量: " + self);
        }
        String bare = type.name().toLowerCase(Locale.ROOT).replace("_", "");
        addRecipeBookTags(settingsClass, tagsField, self,
                "is" + bare + "GuiOpen", "is" + bare + "FilteringCraftable");
    }

    /**
     * {@code RecipeBookSettings.addTagsForType(type, openTag, filteringTag)} 的实现：
     * 把 (type, Pair.of(openTag, filteringTag)) 写进静态标签表。
     */
    public static void addRecipeBookTags(
            Class<?> settingsClass, String tagsField, Object type, String openTag, String filteringTag) {
        if (settingsClass == null || tagsField == null || type == null || openTag == null || filteringTag == null) {
            throw new IllegalArgumentException("RecipeBookSettings 标签登记缺参数："
                    + "settingsClass=" + settingsClass + " tagsField=" + tagsField + " type=" + type);
        }
        Field field = staticField(settingsClass, tagsField);
        Object raw = readStatic(field);
        if (!(raw instanceof Map<?, ?> current)) {
            throw new IllegalStateException(settingsClass.getName() + "." + tagsField
                    + " 不是 Map（实际 " + (raw == null ? "null" : raw.getClass().getName()) + "）：无法登记配方书标签");
        }
        // 原版那张是 Guava ImmutableMap：不能就地 put，复制成可变表后换掉静态引用（字段是 final，Unsafe 写）。
        Map<Object, Object> mutable = new HashMap<>(current);
        mutable.put(type, pairOf(openTag, filteringTag));
        writeStatic(field, mutable);
    }

    private static Field valuesField(Class<?> enumType) {
        for (Field field : enumType.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers()) && field.getType().isArray()
                    && field.getType().getComponentType() == enumType) {
                return field;
            }
        }
        throw new IllegalStateException("枚举 " + enumType.getName() + " 找不到静态常量数组字段（$VALUES）");
    }

    private static Field staticField(Class<?> holder, String name) {
        try {
            return holder.getDeclaredField(name);
        } catch (NoSuchFieldException absent) {
            throw new IllegalStateException(holder.getName() + " 没有静态字段 " + name + "（字段投影与上游不一致）", absent);
        }
    }

    private static Object readStatic(Field field) {
        Object base = UNSAFE.staticFieldBase(field);
        long offset = UNSAFE.staticFieldOffset(field);
        return UNSAFE.getObject(base, offset);
    }

    private static void writeStatic(Field field, Object value) {
        Object base = UNSAFE.staticFieldBase(field);
        long offset = UNSAFE.staticFieldOffset(field);
        UNSAFE.putObject(base, offset, value);
    }

    private static void clearEnumCache(Class<?> enumType) {
        // 直接扫 Class 的字段表而不是 getDeclaredField + catch：不同 JDK 版本这两个缓存字段可能缺席，
        // 「没有这个字段」是正常形态（没有缓存要清），写成 catch-return 会被静态检查当成吞异常。
        for (Field field : Class.class.getDeclaredFields()) {
            if (field.getName().equals("enumConstants") || field.getName().equals("enumConstantDirectory")) {
                long offset = UNSAFE.objectFieldOffset(field);
                UNSAFE.putObject(enumType, offset, null);
            }
        }
    }

    private static void invokeInit(Object created) throws ReflectiveOperationException {
        for (Method candidate : created.getClass().getDeclaredMethods()) {
            if (candidate.getName().equals("init") && candidate.getParameterCount() == 0) {
                candidate.setAccessible(true);
                candidate.invoke(created);
                return;
            }
        }
        // 没有 init 钩子：上游契约里它只是可选的构造后钩子，不是失败。
    }

    private static Object pairOf(String first, String second) {
        try {
            Class<?> pair = Class.forName("com.mojang.datafixers.util.Pair");
            Method of = pair.getMethod("of", Object.class, Object.class);
            return of.invoke(null, first, second);
        } catch (ReflectiveOperationException unavailable) {
            throw new IllegalStateException("com.mojang.datafixers.util.Pair 不可用：配方书标签表无法写入", unavailable);
        }
    }
}
