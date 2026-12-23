package staticcheck.sc002;

import dev.unimute.failure.RefusalEvidence;
import java.io.IOException;

/** 正向：catch 里返回显式拒绝证据类型，定码留给外层唯一裁决点，不判 SC002。 */
class RefusalEvidenceCatch {

    Result run() {
        try {
            read();
            return new Result.Ok();
        } catch (IOException unparsable) {
            return new Result.Unparsable(unparsable.getMessage());
        }
    }

    private void read() throws IOException {
        throw new IOException("x");
    }

    interface Result {
        final class Ok implements Result {}
        record Unparsable(String reason) implements Result, RefusalEvidence {}
    }
}
