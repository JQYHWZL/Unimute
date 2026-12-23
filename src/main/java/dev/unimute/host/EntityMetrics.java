package dev.unimute.host;

import dev.unimute.versions.Versions;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * 「按给定的 pose 与尺寸求眼高」这一个入口（给 {@code Size#setNewSize} 一类改尺寸的垫片用）。
 *
 * <p><b>为什么必须单列一个入口</b>：原版 {@code Entity#getEyeHeight(Pose, EntityDimensions)} 是
 * {@code protected}，模组侧（Pehkui 那族）要的是「**新尺寸下**的眼高」。能拿到的公开入口只有
 * {@code getEyeHeight(Pose)}（= 按**当前尺寸**算）与 {@code getEyeHeight()}。
 * 用后者冒充前者，在改尺寸之后会**静默算错**：不崩、不报错，碰撞箱眼睛位置偏了，最后记到模组头上。
 * 所以这里直接调原版那条三参方法，不另写一份公式，也不拿当前尺寸顶替。
 *
 * <p><b>为什么名字不写在这里</b>：{@link GameAnchors#VANILLA_ENTITY} / {@link GameAnchors#VANILLA_POSE} /
 * {@link GameAnchors#VANILLA_DIMENSIONS} / {@link GameAnchors#EYE_HEIGHT} 是 mojmap 的**人类可读键**，
 * 中转名（{@code class_1297} 那套）由 {@link GameAnchors} 按目标版本（{@link Versions#minecraft()}）
 * 从随仓符号表解析。写死中转名的代价是换版本时**静默**落到另一条方法上，或者零匹配——
 * 而 1.21.1 里这条三参方法确实已经没有了（同一入口在那一版解析不出来，必须带码说清）。
 *
 * <p><b>为什么它在本包里用 {@code Object} 收参</b>：本类是应用加载器一侧的宿主代码，运行期
 * 原版类型只存在于宿主加载器（{@code HostLoaderHandle}），所以形参写 {@code Object}，
 * 方法本身用反射在**实体自己的类**上找。这不是「规避类型检查」，是把加载器边界放在签名之外——
 * 签名里出现原版类型就等于要求原版类出现在应用加载器的常量池里，那会让游戏类被装成第二份。
 *
 * <p>失败形态（都不许静默给一个数）：
 * <ul>
 *   <li>{@code entity} 不是原版实体基类的实例 → {@link IllegalArgumentException}，写明收到什么类；</li>
 *   <li>实体类链上找不到那条三参方法 → {@link IllegalStateException}，写明「我们的符号表与这份客户端 jar 对不上」
 *       ——那是我们的缺陷，不是模组的。</li>
 * </ul>
 */
public final class EntityMetrics {

    private EntityMetrics() {}

    /**
     * 给定 pose 与尺寸下的眼高。
     *
     * @param entity     原版实体实例（原版实体基类的子类）
     * @param pose       原版姿态
     * @param dimensions 要算的那份尺寸——**不是**实体当前尺寸
     * @return 原版方法按这两个形参算出的值
     */
    public static float eyeHeight(Object entity, Object pose, Object dimensions) {
        if (entity == null || pose == null || dimensions == null) {
            throw new IllegalArgumentException("EntityMetrics.eyeHeight 需要实体、姿态、尺寸三样都不为空（收到 "
                    + (entity == null ? "entity=null " : "")
                    + (pose == null ? "pose=null " : "")
                    + (dimensions == null ? "dimensions=null" : "") + "）");
        }
        String version = Versions.minecraft();
        GameAnchors.Target entityAnchor = GameAnchors.require(version, GameAnchors.VANILLA_ENTITY);
        GameAnchors.Target poseAnchor = GameAnchors.require(version, GameAnchors.VANILLA_POSE);
        GameAnchors.Target dimensionsAnchor = GameAnchors.require(version, GameAnchors.VANILLA_DIMENSIONS);
        GameAnchors.Target eyeHeightAnchor = GameAnchors.require(version, GameAnchors.EYE_HEIGHT);
        ClassLoader loader = entity.getClass().getClassLoader();
        Class<?> entityType = load(loader, entityAnchor.dottedOwner());
        if (!entityType.isInstance(entity)) {
            throw new IllegalArgumentException("EntityMetrics.eyeHeight 收到的不是原版实体（"
                    + entity.getClass().getName() + " 不是 " + entityAnchor.text() + " 的实例）——"
                    + "这条查询不能对非实体对象作答，也不会退回一个常数");
        }
        Method eyeHeight = findInHierarchy(entity.getClass(), eyeHeightAnchor,
                load(loader, poseAnchor.dottedOwner()), load(loader, dimensionsAnchor.dottedOwner()));
        eyeHeight.setAccessible(true);
        Object result;
        try {
            result = eyeHeight.invoke(entity, pose, dimensions);
        } catch (IllegalAccessException blocked) {
            throw new IllegalStateException("取不到 " + eyeHeightAnchor.text()
                    + " 的访问权（" + blocked.getMessage() + "）：原版方法按规范是 protected，"
                    + "加载器的垫片在不具名模块里，这条边界不该被拦——拦了就是加载器的缺陷", blocked);
        } catch (InvocationTargetException failed) {
            Throwable cause = failed.getCause() == null ? failed : failed.getCause();
            throw new IllegalStateException("原版 " + eyeHeightAnchor.text() + " 抛了（"
                    + cause.getClass().getName() + ": " + cause.getMessage() + "）：这是实体自己的计算抛出的，"
                    + "不是加载器编的默认值", cause);
        }
        if (!(result instanceof Float height)) {
            throw new IllegalStateException(eyeHeightAnchor.text() + " 返回的不是 float（拿到 "
                    + (result == null ? "null" : result.getClass().getName())
                    + "）：加载器解析出的锚点与这份客户端 jar 对不上");
        }
        return height;
    }

    /**
     * 在类链上按「名字 + 形参类型 + 非 static」找：{@code getMethod} 只认 public，
     * 而这条方法按原版规范是 protected，用 {@code getMethod} 会永远找不到，
     * 那种「永远找不到」的判据会被误读成「原版没有这个方法」。
     */
    private static Method findInHierarchy(Class<?> type, GameAnchors.Target anchor, Class<?> first, Class<?> second) {
        for (Class<?> cursor = type; cursor != null; cursor = cursor.getSuperclass()) {
            for (Method candidate : cursor.getDeclaredMethods()) {
                if (candidate.getName().equals(anchor.member())
                        && candidate.getParameterCount() == 2
                        && candidate.getParameterTypes()[0] == first
                        && candidate.getParameterTypes()[1] == second
                        && !Modifier.isStatic(candidate.getModifiers())) {
                    return candidate;
                }
            }
        }
        throw new IllegalStateException("实体类链上没有 " + anchor.text()
                + "：加载器解析出的锚点与这份客户端 jar 对不上（这条是加载器自己的缺陷）");
    }

    private static Class<?> load(ClassLoader loader, String dottedName) {
        if (loader == null) {
            throw new IllegalStateException("实体是由引导加载器加载的（ClassLoader 为空），"
                    + "本入口只在宿主加载器里会话；那说明这个对象不是本加载器装载的实体");
        }
        try {
            return Class.forName(dottedName, false, loader);
        } catch (ClassNotFoundException absent) {
            throw new IllegalStateException("实体所在的加载器里没有 " + dottedName
                    + "：这份运行时的命名空间不是 intermediary，或者实体来自别的加载器", absent);
        }
    }
}
