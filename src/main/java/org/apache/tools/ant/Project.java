package org.apache.tools.ant;

import java.io.File;
import java.io.PrintStream;
import java.util.Hashtable;
import java.util.Map;

/**
 * 上游 {@code ant} 1.10.15 的 {@code org.apache.tools.ant.Project}：ant 里那个「项目」对象。
 *
 * <h2>谁会踩到它</h2>
 *
 * <p>语料证据：{@code iris-1.7.6+mc1.20.1.jar}（与 {@code oculus-mc1.20.1-1.8.0.jar}）内嵌的
 * {@code jcpp-1.4.14.jar!/org/anarres/cpp/CppTask} 里
 * {@code Methodref org/apache/tools/ant/types/Path.<init>(Lorg/apache/tools/ant/Project;)V} ——
 * 描述符带着本类型。本类不在 classgate 的「按名字缺席」名单上，但缺了它 {@code Path} 的构造器签名
 * 根本写不出来，链接期同样 {@code NoClassDefFoundError}。
 *
 * <h2>对齐情况（{@code javap -p} 原文，ant 1.10.15，只列我们声明的那一段）</h2>
 *
 * <pre>
 * public class org.apache.tools.ant.Project implements org.apache.tools.ant.types.ResourceFactory {
 *   public static final int MSG_ERR;      // 0
 *   public static final int MSG_WARN;     // 1
 *   public static final int MSG_INFO;     // 2
 *   public static final int MSG_VERBOSE;  // 3
 *   public static final int MSG_DEBUG;    // 4
 *   public void setName(java.lang.String);
 *   public java.lang.String getName();
 *   public void setDescription(java.lang.String);
 *   public java.lang.String getDescription();
 *   public void setBaseDir(java.io.File) throws org.apache.tools.ant.BuildException;
 *   public java.io.File getBaseDir();
 *   public void setProperty(java.lang.String, java.lang.String);
 *   public void setUserProperty(java.lang.String, java.lang.String);
 *   public java.lang.String getProperty(java.lang.String);
 *   public java.lang.String getUserProperty(java.lang.String);
 *   public void log(java.lang.String);
 *   public void log(java.lang.String, int);
 *   public void log(java.lang.String, java.lang.Throwable, int);
 *   public void log(org.apache.tools.ant.Task, java.lang.String, int);
 *   public void log(org.apache.tools.ant.Task, java.lang.String, java.lang.Throwable, int);
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部成员，语义按上游：
 * <ul>
 *   <li>属性表是真表：{@link #setProperty} 写进去，{@link #getProperty} 读得回来；
 *       没设过的键返回 {@code null}——上游对「没有这个属性」的答案就是 {@code null}，这里照抄，
 *       不是「编一个假值」；</li>
 *   <li>{@link #setBaseDir} 把相对路径解析成绝对路径后存下（上游 {@code resolveFile}），
 *       {@code null} 时按上游抛 {@link BuildException}；</li>
 *   <li>{@link #log(String, int)} 在级别不高于 {@link #MSG_INFO} 时打到 {@code System.out}；
 *       上游把这个阈值放在一个可配字段里，本宿主没有 {@code build.xml} 也没有命令行 {@code -verbose}，
 *       所以阈值固定成上游的默认值 {@code MSG_INFO}——**没有对外暴露一个改了也不起作用的 setter**。</li>
 * </ul>
 *
 * <p><b>没实现</b>（上游有、这里既不声明也不执行，逐条写清）：
 * <ul>
 *   <li>接口 {@code org.apache.tools.ant.types.ResourceFactory}：它的 {@code getResource(String)}
 *       要拖进 {@code types.Resource} 一族，而语料里没有任何类引用这一族；</li>
 *   <li>目标执行体系：{@code executeTarget}、{@code addTarget}、{@code getTargets}、{@code performSubProjects}
 *       等。它们要 {@code org.apache.tools.ant.Target} 与任务名解析，而这些只有 ant 自己的引擎会调；
 *       本宿主的启动路径不跑 ant 引擎，声明一个空体会让调用方以为任务真跑了——那比
 *       {@code NoSuchMethodError} 更糟（同样的判断见 {@code cpw/mods/modlauncher/Launcher} 为什么
 *       不声明 {@code main(String...)}）；</li>
 *   <li>监听器/日志分发（{@code addBuildListener}、{@code fireXXX}）：本宿主没有 ant 的构建事件流；</li>
 *   <li>{@code log(Target, ...)} 两条：要 {@code org.apache.tools.ant.Target}（同「目标执行体系」那条）。</li>
 * </ul>
 *
 * <p>一句话：**数据面照抄，执行面缺席。** 缺席是显式的——调用方拿到的是 {@code NoSuchMethodError}，
 * 而不是「任务静默成功」。
 */
public class Project {

    public static final int MSG_ERR = 0;

    public static final int MSG_WARN = 1;

    public static final int MSG_INFO = 2;

    public static final int MSG_VERBOSE = 3;

    public static final int MSG_DEBUG = 4;

    private String name;

    private String description;

    private File baseDir;

    private final Map<String, String> properties = new Hashtable<>();

    private final Map<String, String> userProperties = new Hashtable<>();


    public void setName(String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDescription() {
        return description;
    }

    public void setBaseDir(File baseDir) throws BuildException {
        if (baseDir == null) {
            throw new BuildException("Base directory must not be null");
        }
        this.baseDir = baseDir.getAbsoluteFile();
    }

    public File getBaseDir() {
        return baseDir;
    }

    public void setProperty(String name, String value) {
        properties.put(name, value);
    }

    public void setUserProperty(String name, String value) {
        setProperty(name, value);
        userProperties.put(name, value);
    }

    public String getProperty(String name) {
        return properties.get(name);
    }

    public String getUserProperty(String name) {
        return userProperties.get(name);
    }

    public void log(String message) {
        log(message, MSG_INFO);
    }

    public void log(String message, int level) {
        if (level <= MSG_INFO) {
            stream().println(message);
        }
    }

    public void log(String message, Throwable throwable, int level) {
        if (level <= MSG_INFO) {
            stream().println(message);
            if (throwable != null) {
                throwable.printStackTrace(stream());
            }
        }
    }

    public void log(Task task, String message, int level) {
        String name = task == null ? null : task.getTaskName();
        log(name == null || name.isEmpty() ? message : name + ": " + message, level);
    }

    public void log(Task task, String message, Throwable throwable, int level) {
        String name = task == null ? null : task.getTaskName();
        log(name == null || name.isEmpty() ? message : name + ": " + message, throwable, level);
    }

    private static PrintStream stream() {
        return System.out;
    }
}
