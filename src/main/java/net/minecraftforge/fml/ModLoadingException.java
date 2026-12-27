package net.minecraftforge.fml;

import java.util.Arrays;
import java.util.List;
import net.minecraftforge.forgespi.language.IModInfo;

/**
 * 模组加载期异常（对标 {@code net.minecraftforge:fmlcore:1.20.1-47.4.28} 里同名类，按反编译源对齐）。
 *
 * <p>{@link #getMessage()} / {@link #formatToString()} 走 {@link Bindings#getMessageParser()}
 * （上游同一条读法）；{@link #getCleanMessage()} 在格式化后再去控制码。
 */
public class ModLoadingException extends RuntimeException {
    private static final long serialVersionUID = 2048947398536935507L;
    private final IModInfo modInfo;
    private final ModLoadingStage errorStage;
    private final String i18nMessage;
    private final List<Object> context;

    public ModLoadingException(IModInfo modInfo, ModLoadingStage errorStage, String i18nMessage,
            Throwable originalException, Object... context) {
        super("Mod Loading Exception", originalException);
        this.modInfo = modInfo;
        this.errorStage = errorStage;
        this.i18nMessage = i18nMessage;
        this.context = Arrays.asList(context);
    }

    public String getI18NMessage() {
        return this.i18nMessage;
    }

    public Object[] getContext() {
        return this.context.toArray();
    }

    public String formatToString() {
        Object[] args = new Object[this.context.size() + 3];
        args[0] = this.modInfo;
        args[1] = this.errorStage;
        args[2] = this.getCause();
        for (int i = 0; i < this.context.size(); i++) {
            args[i + 3] = this.context.get(i);
        }
        I18NParser parser = (I18NParser) Bindings.getMessageParser().get();
        return parser.parseMessage(this.i18nMessage, args);
    }

    @Override
    public String getMessage() {
        return this.formatToString();
    }

    public IModInfo getModInfo() {
        return this.modInfo;
    }

    public String getCleanMessage() {
        I18NParser parser = (I18NParser) Bindings.getMessageParser().get();
        return parser.stripControlCodes(this.formatToString());
    }
}
