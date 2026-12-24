package dev.unimute.coexist;

/** 共存房间输出表上的输出种类。 */
public enum OutputKind {

    REGISTRATION("registration"),
    CHANNEL("channel"),
    EVENT("event"),
    MEMBER("member"),
    INJECTION("injection-point"),
    ACCESS_TRANSFORMER("access-transformer");

    private final String label;

    OutputKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
