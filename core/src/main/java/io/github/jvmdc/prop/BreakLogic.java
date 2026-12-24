package io.github.jvmdc.prop;

/** Breaking containers: one good hit breaks it for good. */
public final class BreakLogic {
    private BreakLogic() {
    }

    public static boolean breakOpen(Breakable breakable) {
        if (breakable.broken) {
            return false;
        }
        breakable.broken = true;
        return true;
    }
}
