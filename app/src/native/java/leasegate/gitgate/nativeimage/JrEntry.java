package leasegate.gitgate.nativeimage;

import leasegate.gitgate.app.GitgateMain;
import org.graalvm.nativeimage.IsolateThread;
import org.graalvm.nativeimage.c.function.CEntryPoint;
import org.graalvm.nativeimage.c.type.*;
import org.graalvm.word.WordFactory;

import java.nio.charset.StandardCharsets;

/// What jr calls in the shared library (javabuildhelper guide entry). Both programs exit through
/// System.exit, whose code reaches the shell; the tray returns from main when it quits.
public final class JrEntry {

    @CEntryPoint(name = "jr_main")
    static int jrMain(IsolateThread thread, int argc, CCharPointerPointer argv) {
        var args = new String[argc];
        for (var i = 0; i < argc; i++) args[i] = utf8(argv.read(i));
        System.setProperty("jr.hosted", "true");
        try {
            // one library behind gitgate.exe and gh.exe: jr names the exe, and the name says which program this is
            var exe = System.getProperty("io.github.jarrunner.jr.exe", "gitgate");
            if (java.nio.file.Path.of(exe).getFileName().toString().toLowerCase(java.util.Locale.ROOT).startsWith("gh")) leasegate.gitgate.cli.Main.main(args);
            else GitgateMain.main(args);
            joinNonDaemonThreads();
            return 0;
        } catch (Throwable t) {
            t.printStackTrace();
            return 1;
        } finally {
            System.out.flush();
            System.err.flush();
        }
    }

    static void joinNonDaemonThreads() throws InterruptedException {
        for (var t : Thread.getAllStackTraces().keySet())
            if (t != Thread.currentThread() && !t.isDaemon() && t.isAlive()) t.join();
    }

    @CEntryPoint(name = "jr_set_property")
    static void setProperty(IsolateThread thread, CCharPointer key, CCharPointer value) {
        System.setProperty(utf8(key), utf8(value));
    }

    @CEntryPoint(name = "jr_set_exit_callback")
    static void setExitCallback(IsolateThread thread, ExitCallback callback) {
        Runtime.getRuntime().addShutdownHook(new ExitHookThread(callback));
    }

    static String utf8(CCharPointer p) {
        var n = 0;
        while (p.read(n) != 0) n++;
        return CTypeConversion.toJavaString(p, WordFactory.unsigned(n), StandardCharsets.UTF_8);
    }

    private JrEntry() {}
}
