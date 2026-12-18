package net.minecraftforge.server.command;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.class_2165;
import net.minecraft.class_2168;
import net.minecraft.class_2561;

/**
 * 命令用例的假命令源：把 {@code sendSuccess} 发出去的那几行原文收下来，权限等级由 {@link #withPermission(int)} 给。
 *
 * <p>为什么值得一个夹具而不是每处匿名实现：{@link TPSCommand} 与 {@link TrackCommand} 的每条执行体都是
 * 「取参数 → 动状态 → 发一行」，判定点全在「发了哪一行、状态变了没有」。一个会记账的命令源让这两件事都可断言，
 * 且不需要一个真服务端——上游的 {@link class_2168} 只把消息转给 {@code CommandSource}，
 * 位置、世界、服务端这些字段本夹具一个都不读。
 *
 * <p>{@code method_9201()}（{@code shouldInformAdmins}）故意答 {@code false}：答 {@code true} 时
 * {@link class_2168#method_9226} 还会走一遍「广播给管理员」的分支（那条分支要读服务端），
 * 而那一支与「发给了发起人」这件事无关。
 */
final class RecordingCommandSource implements class_2165 {

    private final List<class_2561> messages = new ArrayList<>();

    private final class_2168 stack;

    private RecordingCommandSource(int permissionLevel) {
        this.stack = new class_2168(this, null, null, null, permissionLevel, "unimute-test", null, null, null);
    }

    /** 权限等级是上游 {@code hasPermission(int)} 唯一读的那个数；位置、世界、服务端本夹具一概不碰。 */
    static RecordingCommandSource withPermission(int permissionLevel) {
        return new RecordingCommandSource(permissionLevel);
    }

    class_2168 stack() {
        return stack;
    }

    /** 收到的每一行，取原版 {@code Component#getString()}：翻译键在语言表里没有时原样返回键本身。 */
    List<String> texts() {
        List<String> out = new ArrayList<>();
        for (class_2561 message : messages) {
            out.add(message.getString());
        }
        return out;
    }

    boolean sawKey(String translationKey) {
        for (String text : texts()) {
            if (text.contains(translationKey)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void method_43496(class_2561 message) {
        messages.add(message);
    }

    @Override
    public boolean method_9200() {
        return true;
    }

    @Override
    public boolean method_9202() {
        return true;
    }

    @Override
    public boolean method_9201() {
        return false;
    }
}
