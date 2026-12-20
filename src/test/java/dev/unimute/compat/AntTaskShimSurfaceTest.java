package dev.unimute.compat;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.apache.tools.ant.BuildException;
import org.apache.tools.ant.Location;
import org.apache.tools.ant.Project;
import org.apache.tools.ant.ProjectComponent;
import org.apache.tools.ant.Task;
import org.apache.tools.ant.taskdefs.Copy;
import org.apache.tools.ant.types.DataType;
import org.apache.tools.ant.types.Path;
import org.apache.tools.ant.types.Reference;
import org.junit.jupiter.api.Test;

/**
 * {@code org/apache/tools/ant/**} 垫片面（批次 1）：类能加载、签名与上游一致、做不到的成员抛我们自己的异常。
 *
 * <h2>这份清单是怎么来的</h2>
 *
 * <p>上游是 {@code org.apache.ant:ant:1.10.15}（本机缓存里那一份，{@code javap -p -s} 原文）。
 * 下面 {@link #EXPECTED} 里每一条都**逐字取自 javap**，不是照我们的源码回抄——回抄的话，两边一起写错
 * 也能自证通过。核对方式：把本类编译出来的 {@code .class} 与该 ant jar 同时加载，逐个成员用
 * 「名字 + 参数类型名 + 返回类型名」比对，本批 122 个成员 0 条差异（差异清单为空才算过）。
 *
 * <h2>语料证据（为什么会有人踩这些类）</h2>
 *
 * <pre>
 * iris-1.7.6+mc1.20.1.jar!/META-INF/jars/jcpp-1.4.14.jar!/org/anarres/cpp/CppTask
 *   extends org/apache/tools/ant/taskdefs/Copy
 *   Methodref BuildException."&lt;init&gt;"(Ljava/lang/String;)V
 *   Methodref BuildException."&lt;init&gt;"(Ljava/lang/String;Ljava/lang/Throwable;Lorg/apache/tools/ant/Location;)V
 *   Methodref Copy."&lt;init&gt;"()V
 *   Methodref Path."&lt;init&gt;"(Lorg/apache/tools/ant/Project;)V
 *   Methodref Path.add(Lorg/apache/tools/ant/types/Path;)V
 *   Methodref Path.list()[Ljava/lang/String;
 * </pre>
 *
 * <p>{@code oculus-mc1.20.1-1.8.0.jar} 带同一份 {@code jcpp}。也就是说这 5 个类不是「猜的缺口」：
 * 制品字节码里点着它们，少一个就是 {@code NoClassDefFoundError}。
 *
 * <p>另外 4 个类（{@code ProjectComponent}、{@code Task}、{@code types.DataType}、{@code types.Reference}）
 * 不在「按名字缺席」名单里，但它们是继承链与签名的一部分：
 * {@code CppTask → Copy → Task → ProjectComponent}、{@code Path → DataType → ProjectComponent}、
 * {@code Path."&lt;init&gt;"(Project)} 与 {@code DataType#setRefid(Reference)} 的描述符里带着它们。
 */
class AntTaskShimSurfaceTest {

    /** 上游 ant 1.10.15 的公开面（只列我们声明的那一段），格式：{@code 返回类型 名字(参数类型)}。 */
    private static final Map<String, List<String>> EXPECTED = new LinkedHashMap<>();

    static {
        EXPECTED.put("org.apache.tools.ant.Location", List.of(
                "new Locator",
                "new String",
                "new String, int, int",
                "String getFileName()",
                "int getLineNumber()",
                "int getColumnNumber()",
                "String toString()",
                "boolean equals(Object)",
                "int hashCode()"));
        EXPECTED.put("org.apache.tools.ant.BuildException", List.of(
                "BuildException of(Throwable)",
                "new ",
                "new String",
                "new String, Object[]",
                "new String, Throwable",
                "new String, Throwable, Location",
                "new Throwable",
                "new String, Location",
                "new Throwable, Location",
                "Throwable getException()",
                "String toString()",
                "void setLocation(Location)",
                "Location getLocation()"));
        EXPECTED.put("org.apache.tools.ant.Project", List.of(
                "new ",
                "void setName(String)",
                "String getName()",
                "void setDescription(String)",
                "String getDescription()",
                "void setBaseDir(File)",
                "File getBaseDir()",
                "void setProperty(String, String)",
                "void setUserProperty(String, String)",
                "String getProperty(String)",
                "String getUserProperty(String)",
                "void log(String)",
                "void log(String, int)",
                "void log(String, Throwable, int)",
                "void log(Task, String, int)",
                "void log(Task, String, Throwable, int)"));
        EXPECTED.put("org.apache.tools.ant.ProjectComponent", List.of(
                "new ",
                "void setProject(Project)",
                "Project getProject()",
                "Location getLocation()",
                "void setLocation(Location)",
                "void setDescription(String)",
                "String getDescription()",
                "void log(String)",
                "void log(String, int)",
                "Object clone()"));
        EXPECTED.put("org.apache.tools.ant.Task", List.of(
                "new ",
                "void setTaskName(String)",
                "String getTaskName()",
                "void setTaskType(String)",
                "String getTaskType()",
                "void init()",
                "void execute()",
                "void handleOutput(String)",
                "void handleFlush(String)",
                "int handleInput(byte[], int, int)",
                "void handleErrorOutput(String)",
                "void handleErrorFlush(String)",
                "void log(String)",
                "void log(String, int)",
                "void log(Throwable, int)",
                "void log(String, Throwable, int)",
                "void perform()"));
        EXPECTED.put("org.apache.tools.ant.types.Reference", List.of(
                "new ",
                "new String",
                "new Project, String",
                "void setRefId(String)",
                "String getRefId()",
                "void setProject(Project)",
                "Project getProject()",
                "Object getReferencedObject(Project)",
                "Object getReferencedObject()"));
        EXPECTED.put("org.apache.tools.ant.types.DataType", List.of(
                "new ",
                "boolean isReference()",
                "void setRefid(Reference)",
                "Reference getRefid()",
                "String getDataTypeName()",
                "void checkAttributesAllowed()",
                "void checkChildrenAllowed()",
                "BuildException tooManyAttributes()",
                "BuildException noChildrenAllowed()",
                "boolean isChecked()",
                "void setChecked(boolean)",
                "String toString()",
                "Object clone()"));
        EXPECTED.put("org.apache.tools.ant.types.Path", List.of(
                "new Project",
                "new Project, String",
                "void setLocation(File)",
                "void setPath(String)",
                "void add(Path)",
                "void append(Path)",
                "String[] list()",
                "int size()",
                "void setCache(boolean)",
                "String toString()",
                "Object clone()"));
        EXPECTED.put("org.apache.tools.ant.taskdefs.Copy", List.of(
                "new ",
                "void setFile(File)",
                "void setTofile(File)",
                "void setTodir(File)",
                "void setPreserveLastModified(String)",
                "void setPreserveLastModified(boolean)",
                "boolean getPreserveLastModified()",
                "void setFiltering(boolean)",
                "void setOverwrite(boolean)",
                "void setForce(boolean)",
                "boolean getForce()",
                "void setFlatten(boolean)",
                "void setVerbose(boolean)",
                "void setIncludeEmptyDirs(boolean)",
                "void setQuiet(boolean)",
                "void setEnableMultipleMappings(boolean)",
                "boolean isEnableMultipleMapping()",
                "void setFailOnError(boolean)",
                "void setEncoding(String)",
                "String getEncoding()",
                "void setOutputEncoding(String)",
                "String getOutputEncoding()",
                "void setGranularity(long)",
                "void execute()"));
    }

    @Test
    void everyShimClassDeclaresExactlyTheUpstreamSurfaceItClaims() throws ClassNotFoundException {
        for (Map.Entry<String, List<String>> entry : EXPECTED.entrySet()) {
            Class<?> shim = Class.forName(entry.getKey());
            assertEquals(new TreeSet<>(entry.getValue()), declaredSurface(shim),
                    entry.getKey() + " 的公开面与上游 ant 1.10.15 不一致（多声明或少声明都会让模组按错的前提分支）");
        }
    }

    @Test
    void inheritanceChainMatchesUpstream() {
        assertEquals(Task.class, Copy.class.getSuperclass(), "上游 Copy extends Task");
        assertEquals(ProjectComponent.class, Task.class.getSuperclass(), "上游 Task extends ProjectComponent");
        assertEquals(DataType.class, Path.class.getSuperclass(), "上游 Path extends DataType");
        assertEquals(ProjectComponent.class, DataType.class.getSuperclass(), "上游 DataType extends ProjectComponent");
        assertTrue(Modifier.isAbstract(Task.class.getModifiers()), "上游 Task 是抽象类");
        assertTrue(Modifier.isAbstract(DataType.class.getModifiers()), "上游 DataType 是抽象类");
    }

    /**
     * 做不到的成员必须抛**我们自己的异常**，不能是 {@code NoSuchMethodError}。
     *
     * <p>为什么这条单独钉：{@code NoSuchMethodError} 的错文本会把责任指到调用方（模组）身上，
     * 而真实原因是「我们没实现」。两种失败在玩家眼里完全不同——一个是模组写错了，一个是加载器缺东西。
     * 所以这里连「不是 Error 家族」也一起断言：{@link UnsupportedOperationException} 是 {@code RuntimeException}。
     */
    @Test
    void unsupportedMembersThrowOurOwnExceptionNotALinkageError() throws Exception {
        Copy copy = new Copy();
        Method execute = Copy.class.getMethod("execute");
        Throwable fromExecute = assertThrows(InvocationTargetException.class,
                () -> execute.invoke(copy), "反射调用会把异常包一层；下面拆开看它到底是什么");
        assertTrue(fromExecute.getCause() instanceof UnsupportedOperationException,
                "Copy#execute 必须抛我们自己的 UnsupportedOperationException，实际是 " + fromExecute.getCause());
        assertFalse(fromExecute.getCause() instanceof LinkageError,
                "做不到的成员抛的绝不能是 NoSuchMethodError/NoClassDefFoundError 一族");
        assertTrue(fromExecute.getCause().getMessage().contains("org.apache.tools.ant.taskdefs.Copy"),
                "异常文本要点名是哪个类做不到，玩家才定位得到： " + fromExecute.getCause().getMessage());

        Reference reference = new Reference("some.ref");
        Method resolved = Reference.class.getMethod("getReferencedObject");
        Throwable fromReference = assertThrows(InvocationTargetException.class,
                () -> resolved.invoke(reference));
        assertTrue(fromReference.getCause() instanceof UnsupportedOperationException,
                "Reference#getReferencedObject 必须抛我们自己的异常，实际是 " + fromReference.getCause());
        assertTrue(fromReference.getCause().getMessage().contains("some.ref"),
                "异常文本要带上 refid，否则调用方不知道是哪一个引用：" + fromReference.getCause().getMessage());
    }

    /** 上游语义：相对分量按 {@code Project#getBaseDir()} 解析成绝对路径；没有 baseDir 时保留原文。 */
    @Test
    void pathResolvesRelativeElementsAgainstProjectBaseDir() {
        Project project = new Project();
        File baseDir = new File(System.getProperty("java.io.tmpdir"), "ant-shim-baseline");
        project.setBaseDir(baseDir);

        Path path = new Path(project);
        path.setPath("alpha" + File.pathSeparator + "beta");
        String[] listed = path.list();

        assertEquals(2, listed.length, "两个分量就是两条");
        assertEquals(new File(baseDir, "alpha").getPath(), listed[0]);
        assertEquals(new File(baseDir, "beta").getPath(), listed[1]);
        assertEquals(2, path.size(), "size() 数的是分量数");

        Path absolute = new Path(project);
        File absoluteElement = new File(System.getProperty("java.io.tmpdir"), "abs-entry");
        absolute.setLocation(absoluteElement);
        assertArrayEquals(new String[] {absoluteElement.getAbsolutePath()}, absolute.list(),
                "setLocation(File) 在上游是「追加一条绝对路径分量」");
    }

    /** 上游 {@code translatePath} 的老约定：{@code ';'} 与 {@code ':'} 都算分隔符，与平台无关。 */
    @Test
    void pathSplitsOnBothSemicolonAndColonLikeUpstream() {
        Project project = new Project();
        project.setBaseDir(new File(System.getProperty("java.io.tmpdir")));
        Path path = new Path(project, "one;two:three");
        assertEquals(3, path.size(), "分号与冒号都要拆；写成平台相关就与上游分叉");
    }

    /** {@code setPath} 是替换、{@code append}/{@code add} 是并入——两者的差别按上游分别实现。 */
    @Test
    void setPathReplacesWhileAddAndAppendMerge() {
        Project project = new Project();
        project.setBaseDir(new File(System.getProperty("java.io.tmpdir")));
        Path left = new Path(project, "a;b");
        Path right = new Path(project, "c");

        left.append(right);
        assertEquals(3, left.size(), "append 把对方的分量并到尾部");

        left.add(right);
        assertEquals(4, left.size(), "add 同样并入（上游 add 不判重）");

        left.setPath("z");
        assertEquals(1, left.size(), "setPath 是替换，不是追加");
        assertEquals("z", new File(left.list()[0]).getName());
    }

    @Test
    void addRejectsNullAndReferenceAttributesBlockMutation() {
        Project project = new Project();
        project.setBaseDir(new File(System.getProperty("java.io.tmpdir")));
        Path path = new Path(project);
        BuildException nullAdd = assertThrows(BuildException.class, () -> path.add(null));
        assertEquals("No path specified", nullAdd.getMessage(), "上游原话");

        Path referenced = new Path(project);
        referenced.setRefid(new Reference("shared.path"));
        assertTrue(referenced.isReference(), "设了 refid 就是引用形态");
        BuildException blocked = assertThrows(BuildException.class, () -> referenced.setPath("x"));
        assertEquals("You must not specify more than one attribute when using refid", blocked.getMessage(),
                "上游原话：引用形态下不许再设属性");
    }

    @Test
    void buildExceptionCarriesCauseAndLocation() {
        Location location = new Location("build.xml", 12, 3);
        IllegalStateException cause = new IllegalStateException("boom");
        BuildException failure = new BuildException("copy failed", cause, location);

        assertSame(cause, failure.getException(), "上游 getException() 返回 cause");
        assertSame(cause, failure.getCause(), "cause 同时落在 Throwable 那一侧");
        assertSame(location, failure.getLocation());
        assertTrue(failure.toString().startsWith("build.xml:12:3: "),
                "上游 toString() 把 location 原文拼在最前： " + failure);

        BuildException plain = new BuildException("x");
        assertSame(Location.UNKNOWN_LOCATION, plain.getLocation(),
                "没给位置时是 UNKNOWN_LOCATION，不是 null——上游如此，getLocation() 因此永不返回 null");
        assertEquals("x", plain.getMessage());
        assertEquals(" formatted 1", new BuildException(" formatted %d", 1).getMessage(),
                "(String, Object...) 走 String.format，与上游一致");
    }

    @Test
    void copyRejectsNullTargetsWithTheUpstreamWording() {
        Copy copy = new Copy();
        assertEquals("No file specified",
                assertThrows(BuildException.class, () -> copy.setFile(null)).getMessage());
        assertEquals("No file specified for tofile",
                assertThrows(BuildException.class, () -> copy.setTofile(null)).getMessage());
        assertEquals("No directory specified for todir",
                assertThrows(BuildException.class, () -> copy.setTodir(null)).getMessage());

        copy.setPreserveLastModified("yes");
        assertTrue(copy.getPreserveLastModified(), "上游 toBoolean 认 yes");
        copy.setPreserveLastModified("off");
        assertFalse(copy.getPreserveLastModified(), "上游 toBoolean 认 off");
        assertThrows(BuildException.class, () -> copy.setPreserveLastModified("maybe"),
                "其它字符串按上游抛 BuildException，不静默当成 false");
    }

    @Test
    void everyCorpusReferencedTypeLoads() {
        List<String> names = List.of(
                "org.apache.tools.ant.BuildException",
                "org.apache.tools.ant.Location",
                "org.apache.tools.ant.Project",
                "org.apache.tools.ant.ProjectComponent",
                "org.apache.tools.ant.Task",
                "org.apache.tools.ant.types.DataType",
                "org.apache.tools.ant.types.Path",
                "org.apache.tools.ant.types.Reference",
                "org.apache.tools.ant.taskdefs.Copy");
        for (String name : names) {
            assertNotNull(loadWithoutLinkageError(name), name + " 必须能在我们的加载器里解析出来");
        }
    }

    private static Class<?> loadWithoutLinkageError(String name) {
        try {
            return Class.forName(name, false, AntTaskShimSurfaceTest.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError failure) {
            throw new AssertionError("类加载失败：" + name, failure);
        }
    }

    /** 本类声明的公开/受保护成员，格式 {@code 返回类型 名字(参数类型)}；构造器记作 {@code new 参数类型}。 */
    private static TreeSet<String> declaredSurface(Class<?> type) {
        TreeSet<String> surface = new TreeSet<>();
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (Modifier.isPublic(constructor.getModifiers()) || Modifier.isProtected(constructor.getModifiers())) {
                surface.add("new " + parameterNames(constructor.getParameterTypes()));
            }
        }
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) || Modifier.isProtected(method.getModifiers())) {
                surface.add(shortName(method.getReturnType()) + " " + method.getName()
                        + "(" + parameterNames(method.getParameterTypes()) + ")");
            }
        }
        return surface;
    }

    private static String parameterNames(Class<?>[] types) {
        List<String> names = new ArrayList<>();
        for (Class<?> parameter : types) {
            names.add(shortName(parameter));
        }
        return String.join(", ", names);
    }

    private static String shortName(Class<?> type) {
        if (type.isArray()) {
            return shortName(type.getComponentType()) + "[]";
        }
        String name = type.getName();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? name : name.substring(dot + 1);
    }

    @Test
    void projectLogLevelsKeepTheUpstreamValues() {
        assertEquals(0, Project.MSG_ERR);
        assertEquals(1, Project.MSG_WARN);
        assertEquals(2, Project.MSG_INFO);
        assertEquals(3, Project.MSG_VERBOSE);
        assertEquals(4, Project.MSG_DEBUG);
    }
}
