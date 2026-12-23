package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.types.Path;
import org.apache.tools.ant.types.Reference;
import org.junit.jupiter.api.Test;

/**
 * {@code Path#toString()} 是隐式调用面：日志、异常消息、调试器都会打印它。
 *
 * <p>上游（ant 1.10.13，{@code javap -c} 原文）的 {@code toString()} 先看 {@code isReference()}：
 * 是引用就委托 {@code getRef().toString()}，否则把分量表拼回去。<b>它永远走不到
 * {@code noChildrenAllowed()} 那条抛异常的支路</b>，而我们此前的实现无条件调 {@code list()}，
 * 于是打印一条引用形态的 Path 就抛 {@code BuildException}——一行日志炸掉整场加载。
 *
 * <p>本宿主没有 ant 的对象引用表，委托不到被引用的对象，所以引用形态打印 {@code refid=<id>}：
 * 说出「这是一条引用、id 是什么」，不编一条看起来真的路径。
 */
class AntPathToStringTest {

    private static Path referencePath(String refid) {
        Project project = new Project();
        project.setBaseDir(new File(System.getProperty("java.io.tmpdir")));
        Path path = new Path(project);
        path.setRefid(new Reference(refid));
        return path;
    }

    /** 修前红的这一条：引用形态打印即抛。 */
    @Test
    void referencePathToStringDoesNotThrow() {
        Path referenced = referencePath("shared.path");

        String rendered = assertDoesNotThrow(referenced::toString,
                "toString() 是隐式调用面，不许抛（上游在 isReference() 时就分出去了，走不到 noChildrenAllowed）");

        assertEquals("refid=shared.path", rendered, "委托不到被引用对象时，至少要说清引用的是哪个 id");
    }

    /** 引用 id 为空时仍然是可打印的：这是一条「能读的日志」，不是一次崩溃。 */
    @Test
    void referenceWithoutAnIdStillPrints() {
        Path referenced = referencePath(null);

        assertTrue(assertDoesNotThrow(referenced::toString).startsWith("refid="),
                "没有 id 时也说「这是引用」，不编造路径");
    }

    /** 普通形态的形状不变：仍是上游那条「分量用平台分隔符拼回去」。 */
    @Test
    void plainPathStillJoinsElementsWithThePlatformSeparator() {
        Path plain = new Path(new Project());
        plain.append(new Path(new Project(), "a"));
        plain.append(new Path(new Project(), "b"));

        String rendered = plain.toString();

        assertEquals("a" + File.pathSeparator + "b", rendered, "上游普通形态就是 list() 拼回去");
    }

    /** 记录的边界：{@code list()} 自身在引用形态上仍抛（那是 UNIM-362 的类形状批要处理的委派，本批不动）。 */
    @Test
    void listStillRejectsReferenceShapes() {
        Path referenced = referencePath("shared.path");

        BuildException blocked = org.junit.jupiter.api.Assertions.assertThrows(BuildException.class, referenced::list);
        assertEquals("You must not specify nested elements when using refid", blocked.getMessage(),
                "上游原话；这条边界留在明面上，等引用表落地时再改成委派");
    }
}
