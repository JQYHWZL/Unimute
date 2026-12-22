package staticcheck.sc002;

import java.io.IOException;

/** 反例：普通 record 返回值不是拒绝证据标记，不能借「返回了个对象」逃过 SC002。 */
class NonEvidenceRecordCatch {

    Result run() {
        try {
            read();
            return null;
        } catch (IOException unreadable) {
            return new Result.Failed(unreadable.getMessage());
        }
    }

    private void read() throws IOException {
        throw new IOException("x");
    }

    interface Result {
        record Failed(String reason) implements Result {}
    }
}
