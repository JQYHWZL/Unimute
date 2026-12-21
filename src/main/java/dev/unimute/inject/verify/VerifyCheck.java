package dev.unimute.inject.verify;

/**
 * 改写后字节的四类校验项。
 *
 * <p>步号写死在枚举上而不是调用点：失败行里的 {@code step=3} 必须与「第几次检查」逐字对应，
 * 而枚举顺序被人改过之后，两处就会各说各的——读日志的人按步号去找根因，找错一层。
 * 步号一旦发布就是**契约**：只许追加在末尾，不许改既有项的数。
 *
 * <p>{@code wire} 是记录表与报表里出现的那个词，四个词互不重叠：帧坏不能被读成成员索引坏。
 */
public enum VerifyCheck {

    /**
     * 帧可计算：改写后的字节先过一遍数据流校验（栈形状、执行不会落到方法尾外），再用
     * {@code COMPUTE_FRAMES} 整类重算一遍并确认重算结果能读回来。
     *
     * <p>为什么要两步：数据流校验抓「栈不平」，重算抓「栈图与指令对不上」。只做前者会放过
     * 一份栈图写错（但数据流从入口推得通）的类，而 JVM 在 define 那一刻照样抛 {@code VerifyError}。
     */
    FRAMES(1, "frames", "帧可计算"),

    /** 局部变量表的槽位边界与类型自洽：索引不越界、作用域不反向、同一槽重叠区间里不许有两种类型。 */
    LOCAL_VARIABLE_TABLE(2, "lvt", "局部变量表"),

    /** 异常表区间合法：起止顺序、处理块落在方法体内、catch 类型是 Throwable 下的类名而不是数组。 */
    EXCEPTION_TABLE(3, "exception-table", "异常表"),

    /** 方法/字段引用能在宿主或库表里解析（名字 + 描述符逐字匹配，走继承链）。 */
    MEMBER_INDEX(4, "member-index", "成员索引");

    private final int step;
    private final String wire;
    private final String label;

    VerifyCheck(int step, String wire, String label) {
        this.step = step;
        this.wire = wire;
        this.label = label;
    }

    /** 第几步检查（1 起）。 */
    public int step() {
        return step;
    }

    /** 失败行里 {@code check=} 的值。 */
    public String wire() {
        return wire;
    }

    /** 人话里的步名。 */
    public String label() {
        return label;
    }
}
