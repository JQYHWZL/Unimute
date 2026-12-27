package net.minecraftforge.server.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * 上游 Forge 47.4.28 的 {@code EnumArgument}：把「枚举名」做成一个 brigadier 参数类型。
 *
 * <h2>语料引用</h2>
 *
 * <p>45 件语料里本类是**类型引用**（模组注册命令参数）；形状按基线 MEMBER 行。
 *
 * <p><b>实现了</b>：上表全部——{@code enumArgument(Class)} 工厂、{@code parse}（按名字解析，
 * **大小写不敏感**，解析不了抛 brigadier 的 {@code CommandSyntaxException} 并列出可选值）、
 * {@code listSuggestions}（给出全部枚举名）与 {@code getExamples}。
 *
 * <p><b>没实现</b>：无。
 */
public class EnumArgument<T extends Enum<T>> implements ArgumentType<T> {

    private final Class<T> enumClass;

    private EnumArgument(Class<T> enumClass) {
        this.enumClass = enumClass;
    }

    public static <T extends Enum<T>> EnumArgument<T> enumArgument(Class<T> enumClass) {
        if (enumClass == null) {
            throw new IllegalArgumentException("枚举类不得为空：没有它就无法按名字解析");
        }
        return new EnumArgument<>(enumClass);
    }

    @Override
    public T parse(StringReader reader) throws CommandSyntaxException {
        String text = reader.readUnquotedString();
        for (T constant : enumClass.getEnumConstants()) {
            if (constant.name().equalsIgnoreCase(text)) {
                return constant;
            }
        }
        String message = "未知的 " + enumClass.getSimpleName() + " 取值：" + text
                + "（可选：" + String.join(", ", names()) + "）";
        throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(() -> message)
                .createWithContext(reader);
    }

    @Override
    public <S> CompletableFuture<Suggestions> listSuggestions(CommandContext<S> context, SuggestionsBuilder builder) {
        String remaining = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String name : names()) {
            if (name.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(name);
            }
        }
        return builder.buildFuture();
    }

    @Override
    public Collection<String> getExamples() {
        return List.of(names().toArray(new String[0]));
    }

    private Set<String> names() {
        Set<String> names = new LinkedHashSet<>();
        for (T constant : enumClass.getEnumConstants()) {
            names.add(constant.name());
        }
        return names;
    }
    public static class Info implements net.minecraft.class_2314 {

        public Info() {
            throw new UnsupportedOperationException(
                    "SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info member=<init>()V capability=stub");
        }

        /** 上游成员 {@code serializeToNetwork(Lnet/minecraftforge/server/command/EnumArgument$Info$Template;Lnet/minecraft/network/FriendlyByteBuf;)V}；未实现，调用即抛。 */
        public void serializeToNetwork(net.minecraftforge.server.command.EnumArgument.Info.Template a0, net.minecraft.class_2540 a1) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info member=serializeToNetwork capability=stub");
        }

        /** 上游成员 {@code deserializeFromNetwork(Lnet/minecraft/network/FriendlyByteBuf;)Lnet/minecraftforge/server/command/EnumArgument$Info$Template;}；未实现，调用即抛。 */
        public net.minecraftforge.server.command.EnumArgument.Info.Template deserializeFromNetwork(net.minecraft.class_2540 a0) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info member=deserializeFromNetwork capability=stub");
        }

        /** 上游成员 {@code serializeToJson(Lnet/minecraftforge/server/command/EnumArgument$Info$Template;Lcom/google/gson/JsonObject;)V}；未实现，调用即抛。 */
        public void serializeToJson(net.minecraftforge.server.command.EnumArgument.Info.Template a0, com.google.gson.JsonObject a1) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info member=serializeToJson capability=stub");
        }

        /** 上游成员 {@code unpack(Lnet/minecraftforge/server/command/EnumArgument;)Lnet/minecraftforge/server/command/EnumArgument$Info$Template;}；未实现，调用即抛。 */
        public net.minecraftforge.server.command.EnumArgument.Info.Template unpack(net.minecraftforge.server.command.EnumArgument a0) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info member=unpack capability=stub");
        }

        /** MC 接口侧实现（intermediary 名，上游源码里写作 mojmap 名） {@code method_10007(Lnet/minecraft/class_2314$class_7217;Lnet/minecraft/class_2540;)V}；未实现，调用即抛。 */
        public void method_10007(net.minecraft.class_2314.class_7217 a0, net.minecraft.class_2540 a1) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info member=method_10007 capability=stub");
        }

        /** MC 接口侧实现（intermediary 名，上游源码里写作 mojmap 名） {@code method_10005(Lnet/minecraft/class_2540;)Lnet/minecraft/class_2314$class_7217;}；未实现，调用即抛。 */
        public net.minecraft.class_2314.class_7217 method_10005(net.minecraft.class_2540 a0) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info member=method_10005 capability=stub");
        }

        /** MC 接口侧实现（intermediary 名，上游源码里写作 mojmap 名） {@code method_10006(Lnet/minecraft/class_2314$class_7217;Lcom/google/gson/JsonObject;)V}；未实现，调用即抛。 */
        public void method_10006(net.minecraft.class_2314.class_7217 a0, com.google.gson.JsonObject a1) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info member=method_10006 capability=stub");
        }

        /** MC 接口侧实现（intermediary 名，上游源码里写作 mojmap 名） {@code method_41726(Lcom/mojang/brigadier/arguments/ArgumentType;)Lnet/minecraft/class_2314$class_7217;}；未实现，调用即抛。 */
        public net.minecraft.class_2314.class_7217 method_41726(com.mojang.brigadier.arguments.ArgumentType a0) {
            throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info member=method_41726 capability=stub");
        }
            public static class Template implements net.minecraft.class_2314.class_7217 {

            public Template() {
                throw new UnsupportedOperationException(
                        "SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info$Template member=<init>()V capability=stub");
            }

            /** 上游成员 {@code instantiate(Lnet/minecraft/commands/CommandBuildContext;)Lnet/minecraftforge/server/command/EnumArgument;}；未实现，调用即抛。 */
            public net.minecraftforge.server.command.EnumArgument instantiate(net.minecraft.class_7157 a0) {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info$Template member=instantiate capability=stub");
            }

            /** 上游成员 {@code m_213709_()Lnet/minecraft/commands/synchronization/ArgumentTypeInfo;}；未实现，调用即抛。 */
            public net.minecraft.class_2314 m_213709_() {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info$Template member=m_213709_ capability=stub");
            }

            /** MC 接口侧实现（intermediary 名，上游源码里写作 mojmap 名） {@code method_41730(Lnet/minecraft/class_7157;)Lcom/mojang/brigadier/arguments/ArgumentType;}；未实现，调用即抛。 */
            public com.mojang.brigadier.arguments.ArgumentType method_41730(net.minecraft.class_7157 a0) {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info$Template member=method_41730 capability=stub");
            }

            /** MC 接口侧实现（intermediary 名，上游源码里写作 mojmap 名） {@code method_41728()Lnet/minecraft/class_2314;}；未实现，调用即抛。 */
            public net.minecraft.class_2314 method_41728() {
                throw new UnsupportedOperationException("SHIM_MEMBER_UNIMPLEMENTED owner=net.minecraftforge.server.command.EnumArgument$Info$Template member=method_41728 capability=stub");
            }
                    // region forge1211gen net/minecraftforge/server/command/EnumArgument$Info$Template
            public net.minecraft.class_2314 type() {
                throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED + " 本成员由 shim-gen 生成、语义未实现 net.minecraftforge.server.command.EnumArgument.Info.Template#type()Lnet/minecraft/class_2314;");
            }
            // endregion forge1211gen
        }
}
}
