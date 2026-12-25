package net.minecraftforge.client.event;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.class_2556.class_7602;
import net.minecraft.class_2561;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/**
 * 客户端收到聊天（对标 Forge 1.20.1 / 47.4.x 的
 * {@code net.minecraftforge.client.event.ClientChatReceivedEvent}）。
 *
 * <p>语料里 {@code getMessage()} 9 次：模组读它做过滤/改写。{@code setMessage} 也实现了——
 * 上游它真的替换要显示的那一条，只读不改会让「隐藏某类聊天」的模组静默失效。
 *
 * <p><b>可取消</b>：上游这个事件可取消（取消就不显示这条聊天）。
 *
 * <p><b>与模组的优先级</b>：本类属于<b>兜底实现</b>——模组若自带同名类，以模组的为准（一个名字一个定义者）；
 * 只有模组没有提供时，才落到本类。上面的实现范围描述的是<b>本类自己</b>的行为，不因这条而改变。
 */
@Cancelable
public class ClientChatReceivedEvent extends Event {

    private final class_7602 boundChatType;

    private class_2561 message;

    private final UUID sender;

    public ClientChatReceivedEvent(class_7602 boundChatType, class_2561 message, UUID sender) {
        this.boundChatType = boundChatType;
        this.message = Objects.requireNonNull(message, "聊天内容");
        this.sender = sender;
    }

    public class_2561 getMessage() {
        return message;
    }

    /** 换掉要显示的这条聊天（上游允许压缩成一条简短提示）。 */
    public void setMessage(class_2561 value) {
        this.message = Objects.requireNonNull(value, "替换后的聊天内容");
    }

    /** 这条聊天的来源类型（聊天 / 系统消息 / 快捷栏提示）。 */
    public class_7602 getBoundChatType() {
        return boundChatType;
    }

    /** 发送者；系统消息没有发送者。 */
    public UUID getSender() {
        return sender;
    }

    /** 上游的 {@code isSystem()}：发送者是 {@code Util.NIL_UUID} 就是系统消息。 */
    public boolean isSystem() {
        return java.util.Objects.equals(sender, net.minecraft.class_156.field_25140);
    }

    /** 上游：客户端收到一条<b>玩家</b>聊天消息时发布的事件。 */
    public static class Player extends ClientChatReceivedEvent {

        private final net.minecraft.class_7471 playerChatMessage;

        public Player(class_7602 boundChatType, class_2561 message,
                net.minecraft.class_7471 playerChatMessage, UUID sender) {
            super(boundChatType, message, sender);
            this.playerChatMessage = playerChatMessage;
        }

        /** 完整的玩家聊天消息（发送者 UUID、签名数据与可选正文）。 */
        public net.minecraft.class_7471 getPlayerChatMessage() {
            return playerChatMessage;
        }
    }

    /** 上游：客户端收到<b>系统</b>聊天消息时发布的事件（发送者固定为 {@code Util.NIL_UUID}）。 */
    public static class System extends ClientChatReceivedEvent {

        private final boolean overlay;

        public System(class_7602 boundChatType, class_2561 message, boolean overlay) {
            super(boundChatType, message, net.minecraft.class_156.field_25140);
            this.overlay = overlay;
        }

        /** 这条系统消息是否显示在快捷栏上方（overlay）。 */
        public boolean isOverlay() {
            return overlay;
        }
    }
}
