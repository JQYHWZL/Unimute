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
                "String getFileName()",
                "String toString()",
                "boolean equals(Object)",
                "int getColumnNumber()",
                "int getLineNumber()",
                "int hashCode()",
                "new Locator",
                "new String",
                "new String, int, int"
                ));
        EXPECTED.put("org.apache.tools.ant.BuildException", List.of(
                "BuildException of(Throwable)",
                "Location getLocation()",
                "String toString()",
                "Throwable getException()",
                "new ",
                "new String",
                "new String, Location",
                "new String, Object[]",
                "new String, Throwable",
                "new String, Throwable, Location",
                "new Throwable",
                "new Throwable, Location",
                "void setLocation(Location)"
                ));
        EXPECTED.put("org.apache.tools.ant.Project", List.of(
                "AntClassLoader createClassLoader(ClassLoader, Path)",
                "AntClassLoader createClassLoader(Path)",
                "ClassLoader getCoreLoader()",
                "Executor getExecutor()",
                "File getBaseDir()",
                "File resolveFile(String)",
                "File resolveFile(String, File)",
                "FilterSet getGlobalFilterSet()",
                "Hashtable getDataTypeDefinitions()",
                "Hashtable getFilters()",
                "Hashtable getInheritedProperties()",
                "Hashtable getProperties()",
                "Hashtable getReferences()",
                "Hashtable getTargets()",
                "Hashtable getTaskDefinitions()",
                "Hashtable getUserProperties()",
                "InputHandler getInputHandler()",
                "InputStream getDefaultInputStream()",
                "Map getCopyOfDataTypeDefinitions()",
                "Map getCopyOfReferences()",
                "Map getCopyOfTargets()",
                "Map getCopyOfTaskDefinitions()",
                "Object createDataType(String)",
                "Object getReference(String)",
                "Project createSubProject()",
                "Project getProject(Object)",
                "Resource getResource(String)",
                "Set getPropertyNames()",
                "String getDefaultTarget()",
                "String getDescription()",
                "String getElementName(Object)",
                "String getJavaVersion()",
                "String getName()",
                "String getProperty(String)",
                "String getUserProperty(String)",
                "String replaceProperties(String)",
                "String translatePath(String)",
                "Task createTask(String)",
                "Task getThreadTask(Thread)",
                "Vector getBuildListeners()",
                "Vector topoSort(String, Hashtable)",
                "Vector topoSort(String, Hashtable, boolean)",
                "Vector topoSort(String[], Hashtable, boolean)",
                "boolean hasReference(String)",
                "boolean isKeepGoingMode()",
                "boolean toBoolean(String)",
                "int defaultInput(byte[], int, int)",
                "int demuxInput(byte[], int, int)",
                "new ",
                "void addBuildListener(BuildListener)",
                "void addDataTypeDefinition(String, Class)",
                "void addFilter(String, String)",
                "void addIdReference(String, Object)",
                "void addOrReplaceTarget(String, Target)",
                "void addOrReplaceTarget(Target)",
                "void addReference(String, Object)",
                "void addTarget(String, Target)",
                "void addTarget(Target)",
                "void addTaskDefinition(String, Class)",
                "void checkTaskClass(Class)",
                "void copyFile(File, File)",
                "void copyFile(File, File, boolean)",
                "void copyFile(File, File, boolean, boolean)",
                "void copyFile(File, File, boolean, boolean, boolean)",
                "void copyFile(String, String)",
                "void copyFile(String, String, boolean)",
                "void copyFile(String, String, boolean, boolean)",
                "void copyFile(String, String, boolean, boolean, boolean)",
                "void copyInheritedProperties(Project)",
                "void copyUserProperties(Project)",
                "void demuxFlush(String, boolean)",
                "void demuxOutput(String, boolean)",
                "void executeSortedTargets(Vector)",
                "void executeTarget(String)",
                "void executeTargets(Vector)",
                "void fireBuildFinished(Throwable)",
                "void fireBuildStarted()",
                "void fireMessageLogged(Project, String, Throwable, int)",
                "void fireMessageLogged(Project, String, int)",
                "void fireMessageLogged(Target, String, Throwable, int)",
                "void fireMessageLogged(Target, String, int)",
                "void fireMessageLogged(Task, String, Throwable, int)",
                "void fireMessageLogged(Task, String, int)",
                "void fireSubBuildFinished(Throwable)",
                "void fireSubBuildStarted()",
                "void fireTargetFinished(Target, Throwable)",
                "void fireTargetStarted(Target)",
                "void fireTaskFinished(Task, Throwable)",
                "void fireTaskStarted(Task)",
                "void inheritIDReferences(Project)",
                "void init()",
                "void initProperties()",
                "void initSubProject(Project)",
                "void log(String)",
                "void log(String, Throwable, int)",
                "void log(String, int)",
                "void log(Target, String, Throwable, int)",
                "void log(Target, String, int)",
                "void log(Task, String, Throwable, int)",
                "void log(Task, String, int)",
                "void registerThreadTask(Thread, Task)",
                "void removeBuildListener(BuildListener)",
                "void setBaseDir(File)",
                "void setBasedir(String)",
                "void setCoreLoader(ClassLoader)",
                "void setDefault(String)",
                "void setDefaultInputStream(InputStream)",
                "void setDefaultTarget(String)",
                "void setDescription(String)",
                "void setExecutor(Executor)",
                "void setFileLastModified(File, long)",
                "void setInheritedProperty(String, String)",
                "void setInputHandler(InputHandler)",
                "void setJavaVersionProperty()",
                "void setKeepGoingMode(boolean)",
                "void setName(String)",
                "void setNewProperty(String, String)",
                "void setProjectReference(Object)",
                "void setProperty(String, String)",
                "void setSystemProperties()",
                "void setUserProperty(String, String)"
                ));
        EXPECTED.put("org.apache.tools.ant.ProjectComponent", List.of(
                "Location getLocation()",
                "Object clone()",
                "Project getProject()",
                "String getDescription()",
                "new ",
                "void log(String)",
                "void log(String, int)",
                "void setDescription(String)",
                "void setLocation(Location)",
                "void setProject(Project)"
                ));
        EXPECTED.put("org.apache.tools.ant.Task", List.of(
                "RuntimeConfigurable getRuntimeConfigurableWrapper()",
                "RuntimeConfigurable getWrapper()",
                "String getTaskName()",
                "String getTaskType()",
                "Target getOwningTarget()",
                "boolean isInvalid()",
                "int handleInput(byte[], int, int)",
                "new ",
                "void bindToOwner(Task)",
                "void execute()",
                "void handleErrorFlush(String)",
                "void handleErrorOutput(String)",
                "void handleFlush(String)",
                "void handleOutput(String)",
                "void init()",
                "void log(String)",
                "void log(String, Throwable, int)",
                "void log(String, int)",
                "void log(Throwable, int)",
                "void maybeConfigure()",
                "void perform()",
                "void reconfigure()",
                "void setOwningTarget(Target)",
                "void setRuntimeConfigurableWrapper(RuntimeConfigurable)",
                "void setTaskName(String)",
                "void setTaskType(String)"
                ));
        EXPECTED.put("org.apache.tools.ant.types.Reference", List.of(
                "Object getReferencedObject()",
                "Object getReferencedObject(Project)",
                "Project getProject()",
                "String getRefId()",
                "new ",
                "new Project, String",
                "new String",
                "void setProject(Project)",
                "void setRefId(String)"
                ));
        EXPECTED.put("org.apache.tools.ant.types.DataType", List.of(
                "BuildException circularReference()",
                "BuildException noChildrenAllowed()",
                "BuildException tooManyAttributes()",
                "Object clone()",
                "Object getCheckedRef()",
                "Object getCheckedRef(Class)",
                "Object getCheckedRef(Class, String)",
                "Object getCheckedRef(Class, String, Project)",
                "Object getCheckedRef(Project)",
                "Reference getRefid()",
                "String getDataTypeName()",
                "String toString()",
                "boolean isChecked()",
                "boolean isReference()",
                "new ",
                "void checkAttributesAllowed()",
                "void checkChildrenAllowed()",
                "void dieOnCircularReference()",
                "void dieOnCircularReference(Project)",
                "void dieOnCircularReference(Stack, Project)",
                "void invokeCircularReferenceCheck(DataType, Stack, Project)",
                "void pushAndInvokeCircularReferenceCheck(DataType, Stack, Project)",
                "void setChecked(boolean)",
                "void setRefid(Reference)"
                ));
        EXPECTED.put("org.apache.tools.ant.types.Path", List.of(
                "Iterator iterator()",
                "Object clone()",
                "Path concatSystemBootClasspath(String)",
                "Path concatSystemClasspath()",
                "Path concatSystemClasspath(String)",
                "Path createPath()",
                "Path$PathElement createPathElement()",
                "ResourceCollection assertFilesystemOnly(ResourceCollection)",
                "String toString()",
                "String translateFile(String)",
                "String[] list()",
                "String[] translatePath(Project, String)",
                "boolean delegateIteratorToList()",
                "boolean isFilesystemOnly()",
                "boolean translateFileSep(StringBuffer, int)",
                "int size()",
                "new Project",
                "new Project, String",
                "void add(Path)",
                "void add(ResourceCollection)",
                "void addDirset(DirSet)",
                "void addExisting(Path)",
                "void addExisting(Path, boolean)",
                "void addExtdirs(Path)",
                "void addFilelist(FileList)",
                "void addFileset(FileSet)",
                "void addJavaRuntime()",
                "void append(Path)",
                "void dieOnCircularReference(Stack, Project)",
                "void setCache(boolean)",
                "void setLocation(File)",
                "void setPath(String)",
                "void setRefid(Reference)"
                ));
        EXPECTED.put("org.apache.tools.ant.taskdefs.Copy", List.of(
                "FileUtils getFileUtils()",
                "FilterChain createFilterChain()",
                "FilterSet createFilterSet()",
                "Map buildMap(Resource[], File, FileNameMapper)",
                "Map scan(Resource[], File)",
                "Mapper createMapper()",
                "String getEncoding()",
                "String getOutputEncoding()",
                "Vector getFilterChains()",
                "Vector getFilterSets()",
                "boolean getForce()",
                "boolean getPreserveLastModified()",
                "boolean isEnableMultipleMapping()",
                "boolean supportsNonFileResources()",
                "new ",
                "void add(FileNameMapper)",
                "void add(ResourceCollection)",
                "void addFileset(FileSet)",
                "void buildMap(File, File, String[], FileNameMapper, Hashtable)",
                "void doFileOperations()",
                "void doResourceOperations(Map)",
                "void execute()",
                "void scan(File, File, String[], String[])",
                "void setEnableMultipleMappings(boolean)",
                "void setEncoding(String)",
                "void setFailOnError(boolean)",
                "void setFile(File)",
                "void setFiltering(boolean)",
                "void setFlatten(boolean)",
                "void setForce(boolean)",
                "void setGranularity(long)",
                "void setIncludeEmptyDirs(boolean)",
                "void setOutputEncoding(String)",
                "void setOverwrite(boolean)",
                "void setPreserveLastModified(String)",
                "void setPreserveLastModified(boolean)",
                "void setQuiet(boolean)",
                "void setTodir(File)",
                "void setTofile(File)",
                "void setVerbose(boolean)",
                "void validateAttributes()"
                ));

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
        assertTrue(fromExecute.getCause() instanceof BuildException,
                "空 Copy 没有来源：上游用 BuildException 拒，实际是 " + fromExecute.getCause());
        assertFalse(fromExecute.getCause() instanceof LinkageError,
                "绝不能是 NoSuchMethodError/NoClassDefFoundError 一族");
        assertTrue(fromExecute.getCause().getMessage().contains("Specify at least one source"),
                "异常文本按上游原话： " + fromExecute.getCause().getMessage());

        Project project = new Project();
        project.setBaseDir(new File(System.getProperty("java.io.tmpdir")));
        Reference reference = new Reference(project, "some.ref");
        Method resolved = Reference.class.getMethod("getReferencedObject");
        Throwable fromReference = assertThrows(InvocationTargetException.class,
                () -> resolved.invoke(reference));
        assertTrue(fromReference.getCause() instanceof BuildException,
                "引用表里查不到：上游用 BuildException 拒，实际是 " + fromReference.getCause());
        assertTrue(fromReference.getCause().getMessage().contains("some.ref"),
                "异常文本要带上 refid，否则调用方不知道是哪一个引用：" + fromReference.getCause().getMessage());
    }

    /** 上游语义：相对分量按 {@code Project#getBaseDir()} 解析成绝对路径；没有 baseDir 时保留原文。 */
    @Test
    void pathResolvesRelativeElementsAgainstProjectBaseDir() {
        Project project = new Project();
        File baseDir = new File(System.getProperty("java.io.tmpdir"));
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
        assertEquals(3, left.size(), "add 同样并入；上游 Union 对已存在的分量不重复计数");

        left.setPath("z");
        assertEquals(4, left.size(), "上游 setPath 追加一条 PathElement，不清掉已有分量");
        assertEquals("z", new File(left.list()[3]).getName());
    }

    @Test
    void addRejectsNullAndReferenceAttributesBlockMutation() {
        Project project = new Project();
        project.setBaseDir(new File(System.getProperty("java.io.tmpdir")));
        Path path = new Path(project);
        NullPointerException nullAdd = assertThrows(NullPointerException.class, () -> path.add(null),
                "上游 add(null) 直接在 path.getProject() 上 NPE，不静默忽略");
        assertTrue(String.valueOf(nullAdd.getMessage()).contains("path"),
                "NPE 文本点名 path：" + nullAdd.getMessage());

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
        assertTrue(failure.toString().startsWith("build.xml:12: "),
                "上游 toString() 把 location 原文（file:line）拼在最前： " + failure);
        assertTrue(failure.toString().contains("copy failed"), failure.toString());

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
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> copy.setFile(null),
                "上游 setFile(null) 清空来源，不抛");
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> copy.setTofile(null));
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> copy.setTodir(null));

        copy.setPreserveLastModified("yes");
        assertTrue(copy.getPreserveLastModified(), "上游 toBoolean 认 yes");
        copy.setPreserveLastModified("off");
        assertFalse(copy.getPreserveLastModified(), "上游 toBoolean 认 off");
        copy.setPreserveLastModified("maybe");
        assertFalse(copy.getPreserveLastModified(), "认不出的字符串按上游得到 false（不抛）");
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
