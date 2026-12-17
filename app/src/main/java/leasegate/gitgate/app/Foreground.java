package leasegate.gitgate.app;

import java.lang.foreign.*;

/// A command typed in a terminal may hand on its right to take the keyboard, so the tray's window
/// opens in front instead of dimmed behind the terminal (Windows keeps the foreground from a
/// background process). It works only when this process holds that right itself, which a command
/// started by an agent's shell usually does not; then, and on any failure, nothing changes.
final class Foreground {

    static final int ASFW_ANY = -1;

    static void allowAny() {
        if (!System.getProperty("os.name", "").startsWith("Windows")) return;
        try {
            var user32 = SymbolLookup.libraryLookup("user32.dll", Arena.global());
            var allow = Linker.nativeLinker().downcallHandle(user32.find("AllowSetForegroundWindow").orElseThrow(),
                FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT));
            var granted = (int) allow.invokeExact(ASFW_ANY);
        } catch (Throwable ignored) {}
    }

    private Foreground() {}
}
