package net.fabricmc.loader.language;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.launch.common.FabricLauncherBase;
import org.objectweb.asm.ClassReader;

/**
 * 上游 {@code fabric-loader 0.15.11} 的 {@code net.fabricmc.loader.language.JavaLanguageAdapter}
 * （旧包名一族，上游标了 {@code @Deprecated}；新版在 {@code net.fabricmc.loader.impl.language}）。
 * upstream: fabric-loader 0.15.11 net/fabricmc/loader/language/JavaLanguageAdapter.java（取不到资源即 false / ClassNotFoundException，上游原样）
 *
 * <p><b>依据</b>：{@code fabric-loader-0.15.11-sources.jar} 里同名文件逐行对照（jar sha256 见
 * {@code tools/classgate/upstream/manifest.tsv} 的 {@code fabric-loader-0.15.11} 行；上游源码里
 * {@code canApplyInterface}、{@code getClass}、{@code createInstance} 三个成员逐行照抄）。
 *
 * <h2>逐成员：做了 / 没做</h2>
 * <ul>
 *   <li>{@link #canApplyInterface(String)}：实现，语义照上游——模组类实现了
 *       {@code ClientModInitializer} 而我们跑在 {@code SERVER} 侧（或反过来 {@code DedicatedServerModInitializer}
 *       跑在 {@code CLIENT} 侧）时，这个类<b>不适用</b>；其余接口递归判。这条结论决定
 *       {@code RETURN_NULL} 与 {@code CRASH} 两种行为落在哪一类上，抄错等于替模组改判。
 *       <p><b>为什么「{@code stream == null} 就 {@code return false}」不改写成抛异常</b>：上游这一行的语义是
 *       「这个接口的字节取不到，所以这个类在当前环境里<b>不适用</b>」，调用方据此跳过整个类。
 *       改成抛 {@link ClassNotFoundException} 会把「本该安静跳过」变成「模组当场崩溃」，
 *       而崩溃现场指向模组自己的类——那是把上游的宽容翻成我们的失败。所以这里保留上游原样的返回，
 *       并按仓库既有的垫片范围豁免登记（{@code check/RuleScanner#shimExempt}，凭据是本类 javadoc 的
 *       {@code upstream:} 行；产品代码 {@code dev/unimute/**} 不享受这条）。</li>
 *   <li>{@link #getClass(String, Options)}：实现。资源走 {@link FabricLauncherBase#getLauncher()} 的
 *       {@code getResourceAsStream}（与上游同一入口），取不到字节抛 {@link ClassNotFoundException}
 *       {@code "Could not find or load class <name>"}；父接口不适用时按
 *       {@link LanguageAdapter.Options#getMissingSuperclassBehavior()} 决定返回 {@code null} 还是抛
 *       {@code ClassNotFoundException("Could not find or load class <接口内部名>")}——<b>注意抛出的是接口名，
 *       不是类名</b>，上游原文如此，改成类名会让按日志定位的人查错地方。</li>
 *   <li>{@link #createInstance(Class, Options)}：实现，走无参构造器；四类反射失败各自折成
 *       {@link LanguageAdapterException}，消息原文照抄（{@code "Could not find constructor for class …!"}、
 *       {@code "Could not access constructor of class …!"}、{@code "Could not instantiate class …!"}）。</li>
 * </ul>
 *
 * <p>与上游的唯一实现差异：取资源名用的 {@code className.replace('.', '/') + ".class"} 直接写在本类里
 * （上游调 {@code net.fabricmc.loader.impl.util.LoaderUtil.getClassFileName}）。这个工具类属于上游 loader
 * 内部实现、我们垫片树里没有；它的实现就是一行替换加后缀，照抄那一行比为了它再造一个 {@code impl.util}
 * 类更小，也不会多出一份会分叉的判据。
 */
@Deprecated
public class JavaLanguageAdapter implements LanguageAdapter {

    private static boolean canApplyInterface(String itfString) throws IOException {
        // TODO: Be a bit more involved
        switch (itfString) {
        case "net/fabricmc/api/ClientModInitializer":
            if (FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER) {
                return false;
            }

            break;
        case "net/fabricmc/api/DedicatedServerModInitializer":
            if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
                return false;
            }
        }

        InputStream stream = FabricLauncherBase.getLauncher().getResourceAsStream(classFileName(itfString));
        if (stream == null) return false;

        ClassReader reader;
        try (InputStream closeable = stream) {
            reader = new ClassReader(closeable);
        }

        for (String s : reader.getInterfaces()) {
            if (!canApplyInterface(s)) {
                return false;
            }
        }

        return true;
    }

    public static Class<?> getClass(String className, Options options) throws ClassNotFoundException, IOException {
        InputStream stream = FabricLauncherBase.getLauncher().getResourceAsStream(classFileName(className));
        if (stream == null) throw new ClassNotFoundException("Could not find or load class " + className);

        ClassReader reader;
        try (InputStream closeable = stream) {
            reader = new ClassReader(closeable);
        }

        for (String s : reader.getInterfaces()) {
            if (!canApplyInterface(s)) {
                switch (options.getMissingSuperclassBehavior()) {
                case RETURN_NULL:
                    return null;
                case CRASH:
                default:
                    throw new ClassNotFoundException("Could not find or load class " + s);
                }
            }
        }

        return FabricLauncherBase.getClass(className);
    }

    @Override
    public Object createInstance(Class<?> modClass, Options options) throws LanguageAdapterException {
        try {
            Constructor<?> constructor = modClass.getDeclaredConstructor();
            return constructor.newInstance();
        } catch (NoSuchMethodException e) {
            throw new LanguageAdapterException("Could not find constructor for class " + modClass.getName() + "!", e);
        } catch (IllegalAccessException e) {
            throw new LanguageAdapterException("Could not access constructor of class " + modClass.getName() + "!", e);
        } catch (InvocationTargetException | IllegalArgumentException | InstantiationException e) {
            throw new LanguageAdapterException("Could not instantiate class " + modClass.getName() + "!", e);
        }
    }

    /** 上游 {@code LoaderUtil.getClassFileName} 的实现（一行：点换斜杠加后缀）。 */
    private static String classFileName(String className) {
        return className.replace('.', '/') + ".class";
    }
}
