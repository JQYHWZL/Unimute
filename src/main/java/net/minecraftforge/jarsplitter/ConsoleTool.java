package net.minecraftforge.jarsplitter;

/**
 * 上游 Forge jarsplitter 1.1.4 的 {@code ConsoleTool}：安装期把 universal jar 拆成 slim/data 的命令行工具。
 * 本宿主运行期不跑安装期工具，{@code main} 按能力缺口带码拒绝。
 */
public class ConsoleTool {

    private static final java.io.OutputStream NULL_OUTPUT = new java.io.OutputStream() {
        @Override
        public void write(int b) throws java.io.IOException {
        }
    };

    public ConsoleTool() {
    }

    public static void log(String message) {
        System.out.println(message);
    }

    public static void main(String[] args) throws java.io.IOException {
        throw new UnsupportedOperationException(dev.unimute.host.HostFailure.SHIM_MEMBER_UNIMPLEMENTED
                + " jarsplitter.ConsoleTool.main：安装期拆包工具，本宿主运行期不跑");
    }
}
