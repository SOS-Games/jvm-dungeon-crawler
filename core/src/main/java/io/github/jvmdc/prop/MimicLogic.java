package io.github.jvmdc.prop;

/** Mimic reveal: the first touch wakes it; after that it stays revealed. */
public final class MimicLogic {
    private MimicLogic() {
    }

    public static boolean reveal(Mimic mimic) {
        if (mimic.revealed) {
            return false;
        }
        mimic.revealed = true;
        return true;
    }
}
