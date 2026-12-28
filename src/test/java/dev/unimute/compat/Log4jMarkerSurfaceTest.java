package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.MarkerManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * log4j 垫片的 {@code Marker} 家族：公开面按上游 2.19.0 保留，语义按上游实现。
 *
 * <p>真事故：漏了 {@code setParents}，{@code com.mojang.logging.LogUtils} 初始化就抛
 * {@code NoSuchMethodError}，touhoulittlemaid 的构造器入口点整条异常
 * （{@code MOD_CLASS_UNRESOLVED}）。所以第一条用例是**对着上游 {@code javap} 的清单逐条核**，
 * 而不是「补了报错的那一个就行」——同族迟早还会被下一个模组碰到。
 */
class Log4jMarkerSurfaceTest {

    /** {@code javap log4j-api-2.19.0.jar org.apache.logging.log4j.Marker} 的原样清单（形参类型按擦除后写）。 */
    private static final Set<String> UPSTREAM_MARKER_MEMBERS = Set.of(
            "addParents(org.apache.logging.log4j.Marker[])",
            "equals(java.lang.Object)",
            "getName()",
            "getParents()",
            "hashCode()",
            "hasParents()",
            "isInstanceOf(org.apache.logging.log4j.Marker)",
            "isInstanceOf(java.lang.String)",
            "remove(org.apache.logging.log4j.Marker)",
            "setParents(org.apache.logging.log4j.Marker[])");

    @AfterEach
    void clearRegistry() {
        MarkerManager.clear();
    }

    @Test
    void upstreamMarkerSurfaceIsDeclared() {
        Set<String> declared = Stream.of(Marker.class.getDeclaredMethods())
                .map(Log4jMarkerSurfaceTest::signatureOf)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        assertEquals(
                UPSTREAM_MARKER_MEMBERS,
                declared,
                "Marker 的公开面必须与上游 2.19.0 逐条一致：少一个就是运行期 NoSuchMethodError");
    }

    @Test
    void parentsChainDrivesInstanceOf() {
        Marker grandparent = MarkerManager.getMarker("grand");
        Marker parent = MarkerManager.getMarker("parent").setParents(grandparent);
        Marker child = MarkerManager.getMarker("child").addParents(parent);

        assertTrue(child.isInstanceOf(parent), "自己挂上的父就是实例");
        assertTrue(child.isInstanceOf(grandparent), "父链上的祖父同样成立");
        assertTrue(child.isInstanceOf("grand"), "按名字判也要沿父链");
        assertTrue(child.isInstanceOf(child), "上游语义：自己也算自己的实例");
        assertFalse(parent.isInstanceOf(child), "方向不能反：父不是子的实例");
        assertFalse(child.isInstanceOf("nobody"), "链上不存在的名字不命中");
    }

    @Test
    void removeTakesTheMarkerOffTheWholeChain() {
        Marker grandparent = MarkerManager.getMarker("grand");
        Marker sibling = MarkerManager.getMarker("sibling").setParents(grandparent);
        Marker parent = MarkerManager.getMarker("parent").setParents(grandparent);
        Marker child = MarkerManager.getMarker("child").setParents(parent);

        assertFalse(child.remove(grandparent),
                "上游 2.22.1 的 remove 只摘直接挂着的父：grandparent 不在 child 的 parents 里，不能报摘到");
        assertTrue(child.isInstanceOf(grandparent), "没被摘过，链上仍命中");

        assertTrue(parent.remove(grandparent), "直接挂着的父可以摘掉");
        assertFalse(parent.isInstanceOf(grandparent), "摘掉之后不许再命中——否则实例判据形同虚设");
        assertFalse(child.isInstanceOf(grandparent), "父链断开后，子链上也命中不到祖父");
        assertTrue(sibling.isInstanceOf(grandparent), "没被走到的那条链上的挂载不受影响");
    }

    @Test
    void getParentsReturnsACopy() {
        Marker parent = MarkerManager.getMarker("parent");
        Marker child = MarkerManager.getMarker("child").setParents(parent);

        Marker[] handedOut = child.getParents();
        handedOut[0] = null;

        assertArrayEquals(new Marker[] {parent}, child.getParents(), "交出去的数组是副本；改它不许改到内部状态");
        assertTrue(child.hasParents());
    }

    @Test
    void sameNameIsTheSameMarkerAndEqual() {
        Marker first = MarkerManager.getMarker("dup");
        Marker second = MarkerManager.getMarker("dup");

        assertTrue(first == second, "同名恒等：模组拿 == 比较或当 Map 键都要成立");
        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode(), "相等必须与哈希一致");
        assertTrue(MarkerManager.exists("dup"));
        MarkerManager.clear();
        assertFalse(MarkerManager.exists("dup"), "clear 之后注册表为空（上游语义）");
    }

    @Test
    void getMarkerWithParentNameAttachesThatMarker() {
        Marker parent = MarkerManager.getMarker("parent");
        Marker child = MarkerManager.getMarker("child", "parent");

        assertTrue(child.isInstanceOf(parent), "按名字取父的那一版要挂上同一个实例，不是同名的新对象");
        assertEquals(1, child.getParents().length);
    }

    private static String signatureOf(Method method) {
        return method.getName() + "(" + Stream.of(method.getParameterTypes())
                .map(Class::getCanonicalName)
                .collect(Collectors.joining(",")) + ")";
    }
}
