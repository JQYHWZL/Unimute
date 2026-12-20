package org.apache.tools.ant;

import java.io.Serializable;
import org.xml.sax.Locator;

/**
 * 上游 {@code ant} 1.10.15 的 {@code org.apache.tools.ant.Location}：一条「文件 + 行 + 列」位置。
 *
 * <h2>谁会踩到它</h2>
 *
 * <p>语料证据：{@code iris-1.7.6+mc1.20.1.jar!/META-INF/jars/jcpp-1.4.14.jar} 的
 * {@code org/anarres/cpp/CppTask} 常量池里有
 * {@code Methodref org/apache/tools/ant/BuildException.<init>(Ljava/lang/String;Ljava/lang/Throwable;Lorg/apache/tools/ant/Location;)V}。
 * 描述符里带着本类型，所以它必须在运行期存在，否则链接期就是 {@code NoClassDefFoundError}。
 *
 * <h2>对齐情况（{@code javap -p} 原文，ant 1.10.15）</h2>
 *
 * <pre>
 * public class org.apache.tools.ant.Location implements java.io.Serializable {
 *   public static final org.apache.tools.ant.Location UNKNOWN_LOCATION;
 *   public org.apache.tools.ant.Location(java.lang.String);
 *   public org.apache.tools.ant.Location(org.xml.sax.Locator);
 *   public org.apache.tools.ant.Location(java.lang.String, int, int);
 *   public java.lang.String getFileName();
 *   public int getLineNumber();
 *   public int getColumnNumber();
 *   public java.lang.String toString();
 *   public boolean equals(java.lang.Object);
 *   public int hashCode();
 * }
 * </pre>
 *
 * <p><b>实现了</b>：上表全部公开成员。本类是纯数据，语义可以逐字照抄，不存在「做不到」的成员。
 * <b>没实现</b>：上游的私有 ctor {@code (String,int,int,String)} 与私有静态 {@code FILE_UTILS} ——
 * 前者只被 {@code toString} 的缓存路径用到，后者用于路径规范化；两者都不进公开面，也不影响观察到的行为。
 *
 * <p>两个细节按上游写死：未知行/列是 {@code -1}（不是 {@code 0}，上游 {@code UNKNOWN_LOCATION}
 * 就是 {@code (null, -1, -1)}）；{@code toString()} 在文件名非空时末尾带 {@code ": "}，
 * 因为上游拿它直接拼在异常文本前面。
 */
public class Location implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 上游唯一的「没有位置」实例：文件名空、行列为 {@code -1}。 */
    public static final Location UNKNOWN_LOCATION = new Location();

    private static final int UNKNOWN = -1;

    private final String fileName;

    private final int lineNumber;

    private final int columnNumber;

    private Location() {
        this(null, UNKNOWN, UNKNOWN);
    }

    public Location(String fileName) {
        this(fileName, UNKNOWN, UNKNOWN);
    }

    /** 从 SAX 定位器取一行位置；{@code locator} 为 {@code null} 时上游同样落成 {@link #UNKNOWN_LOCATION} 的形态。 */
    public Location(Locator locator) {
        this(locator == null ? null : locator.getSystemId(),
                locator == null ? UNKNOWN : locator.getLineNumber(),
                locator == null ? UNKNOWN : locator.getColumnNumber());
    }

    public Location(String fileName, int lineNumber, int columnNumber) {
        this.fileName = fileName;
        this.lineNumber = lineNumber;
        this.columnNumber = columnNumber;
    }

    public String getFileName() {
        return fileName;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public int getColumnNumber() {
        return columnNumber;
    }

    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        if (fileName != null) {
            text.append(fileName);
            if (lineNumber != UNKNOWN) {
                text.append(':').append(lineNumber);
                if (columnNumber != UNKNOWN) {
                    text.append(':').append(columnNumber);
                }
            }
            text.append(": ");
        }
        return text.toString();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Location)) {
            return false;
        }
        Location that = (Location) other;
        return lineNumber == that.lineNumber
                && columnNumber == that.columnNumber
                && (fileName == null ? that.fileName == null : fileName.equals(that.fileName));
    }

    @Override
    public int hashCode() {
        int hash = fileName == null ? 0 : fileName.hashCode();
        hash = 31 * hash + lineNumber;
        return 31 * hash + columnNumber;
    }
}
