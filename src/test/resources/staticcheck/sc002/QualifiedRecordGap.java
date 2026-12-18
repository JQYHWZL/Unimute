package staticcheck.sc002;

import java.io.IOException;

/** 正向：全限定与裸名两种 recordGap 调用都算「已记账」，不许判 SC002。 */
class QualifiedRecordGap {

    void fullyQualified() {
        try {
            read();
        } catch (IOException unreadable) {
            dev.unimute.host.HostBridge.recordGap("TABLE_UNREADABLE", "p", "d", "ours");
        }
    }

    void bareName() {
        try {
            read();
        } catch (IOException unreadable) {
            recordGap("TABLE_UNREADABLE", "p", "d", "ours");
        }
    }

    private void read() throws IOException {
        throw new IOException("x");
    }

    private static void recordGap(String code, String a, String b, String c) {
        dev.unimute.failure.Refusals.refuse(code);
    }
}
