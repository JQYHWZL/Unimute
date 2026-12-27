package net.minecraftforge.fml.loading.progress;

/**
 * 上游 Forge 47.4.28 的 {@code net.minecraftforge.fml.loading.progress.Message}：
 * 加载界面上的一行文本（内容 + 类型颜色）。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**；形状按基线 MEMBER 行（构造器 + {@code getText} + {@code getTypeColour}），
 * 颜色返回 {@code float[]}（RGB 三元组，上游如此）。
 *
 * <p><b>实现了</b>：全部三个成员。<b>没实现</b>：无。
 */
public class Message {

    private final String text;

    private final MessageType type;

    private final long timestamp;

    public Message(String text, MessageType type) {
        if (text == null || type == null) {
            throw new IllegalArgumentException("文本与类型都要给：缺一件这一行就无法被画出来");
        }
        this.text = text;
        this.type = type;
        this.timestamp = System.nanoTime();
    }

    long timestamp() {
        return timestamp;
    }

    public String getText() {
        return text;
    }

    /** 上游：RGB 三元组，取自 {@link MessageType#colour()}。 */
    public float[] getTypeColour() {
        return type.colour();
    }

    public MessageType getType() {
        return type;
    }

    @Override
    public String toString() {
        return text;
    }

    /** 上游的消息类型：常量顺序与颜色照抄基线（{@code LOC}/{@code MC}/{@code ML}/{@code MOD}）。 */
    public enum MessageType {
        LOC(new float[] {1.0f, 1.0f, 1.0f}),
        MC(new float[] {0.0f, 1.0f, 0.0f}),
        ML(new float[] {1.0f, 0.5f, 0.0f}),
        MOD(new float[] {1.0f, 1.0f, 0.0f});

        private final float[] colour;

        MessageType(float[] colour) {
            this.colour = colour;
        }

        public float[] colour() {
            return colour.clone();
        }
    }
}
