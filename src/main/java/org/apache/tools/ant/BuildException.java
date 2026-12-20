package org.apache.tools.ant;

/**
 * 上游 {@code ant} 1.10.15 的 {@code org.apache.tools.ant.BuildException}：ant 任务失败时抛的运行时异常。
 *
 * <h2>谁会踩到它</h2>
 *
 * <p>语料证据（两件制品同一处）：{@code iris-1.7.6+mc1.20.1.jar} 与
 * {@code oculus-mc1.20.1-1.8.0.jar} 里的 {@code META-INF/jars/jcpp-1.4.14.jar!/org/anarres/cpp/CppTask}
 * 常量池 {@code Class #15} 指向本类，并在方法体里用两个构造器：
 * {@code <init>(Ljava/lang/String;)V} 与 {@code <init>(Ljava/lang/String;Ljava/lang/Throwable;Lorg/apache/tools/ant/Location;)V}。
 *
 * <h2>对齐情况（{@code javap -p} 原文，ant 1.10.15）</h2>
 *
 * <pre>
 * public class org.apache.tools.ant.BuildException extends java.lang.RuntimeException {
 *   public static org.apache.tools.ant.BuildException of(java.lang.Throwable);
 *   public org.apache.tools.ant.BuildException();
 *   public org.apache.tools.ant.BuildException(java.lang.String);
 *   public org.apache.tools.ant.BuildException(java.lang.String, java.lang.Object...);
 *   public org.apache.tools.ant.BuildException(java.lang.String, java.lang.Throwable);
 *   public org.apache.tools.ant.BuildException(java.lang.String, java.lang.Throwable, org.apache.tools.ant.Location);
 *   public org.apache.tools.ant.BuildException(java.lang.Throwable);
 *   public org.apache.tools.ant.BuildException(java.lang.String, org.apache.tools.ant.Location);
 *   public org.apache.tools.ant.BuildException(java.lang.Throwable, org.apache.tools.ant.Location);
 *   public java.lang.Throwable getException();
 *   public java.lang.String toString();
 *   public void setLocation(org.apache.tools.ant.Location);
 *   public org.apache.tools.ant.Location getLocation();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部公开成员，语义按上游：
 * <ul>
 *   <li>{@code (String, Object...)} 用 {@code String.format} 拼消息（上游原样），格式串坏了会把
 *       {@code IllegalFormatException} 交给调用方，不吞；</li>
 *   <li>{@link #getException()} 返回 {@code getCause()}（上游就是这一句）；</li>
 *   <li>{@link #toString()} 在位置已知时把 {@code location.toString()} 拼在 {@code super.toString()} 前面；</li>
 *   <li>位置缺省是 {@link Location#UNKNOWN_LOCATION}，不是 {@code null}——上游这么写，{@code getLocation()} 因此永不返回 {@code null}。</li>
 * </ul>
 * <b>没实现</b>：无。本类没有任何需要宿主能力的行为。
 */
public class BuildException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private Location location = Location.UNKNOWN_LOCATION;

    /** 上游的静态工厂：把一个已有异常包成 ant 的失败。 */
    public static BuildException of(Throwable cause) {
        return new BuildException(cause);
    }

    public BuildException() {
        super();
    }

    public BuildException(String message) {
        super(message);
    }

    public BuildException(String format, Object... args) {
        super(String.format(format, args));
    }

    public BuildException(String message, Throwable cause) {
        super(message, cause);
    }

    public BuildException(String message, Throwable cause, Location location) {
        this(message, cause);
        this.location = location == null ? Location.UNKNOWN_LOCATION : location;
    }

    public BuildException(Throwable cause) {
        super(cause);
    }

    public BuildException(String message, Location location) {
        this(message);
        this.location = location == null ? Location.UNKNOWN_LOCATION : location;
    }

    public BuildException(Throwable cause, Location location) {
        this(cause);
        this.location = location == null ? Location.UNKNOWN_LOCATION : location;
    }

    public Throwable getException() {
        return getCause();
    }

    @Override
    public String toString() {
        return location.toString() + super.toString();
    }

    public void setLocation(Location location) {
        this.location = location == null ? Location.UNKNOWN_LOCATION : location;
    }

    public Location getLocation() {
        return location;
    }
}
