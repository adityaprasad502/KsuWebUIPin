package app.pu94x.ksuwebuipin;

import android.os.Handler;
import android.os.Looper;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * One run of a module's action script. It outlives the screen that started it, because killing a
 * script halfway could leave the module half set up. All fields are used on the main thread.
 */
final class ActionRun {

    static final int EXIT_DISABLED = 64;
    static final int EXIT_MISSING = 65;
    private static final int MAX_CHARS = 64 * 1024;

    private static final Map<String, ActionRun> RUNNING = new HashMap<>();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    final StringBuilder output = new StringBuilder();
    private Runnable listener;
    private boolean finished;
    private int exitCode;

    private ActionRun() {}

    /** Starts the action, or returns the run already in progress for this module. */
    static ActionRun start(String moduleId) {
        ActionRun current = RUNNING.get(moduleId);
        if (current != null) return current;
        ActionRun run = new ActionRun();
        RUNNING.put(moduleId, run);
        new Thread(() -> run.execute(moduleId)).start();
        return run;
    }

    boolean finished() {
        return finished;
    }

    int exitCode() {
        return exitCode;
    }

    /** Called on each new line and once more when the script exits; pass null to detach. */
    void listen(Runnable next) {
        listener = next;
        if (next != null) next.run();
    }

    /**
     * The root manager's own runner is preferred, so scripts get the same environment as from
     * its Action button. Magisk has no such command, so its BusyBox shell is used the way the
     * Magisk app does. nsenter gives scripts the global mount namespace, where it is allowed.
     */
    private static String command(String moduleId) {
        String dir = SuShell.quote("/data/adb/modules/" + moduleId);
        String id = SuShell.quote(moduleId);
        return "exec 2>&1; d=" + dir + "; "
                + "if [ -f \"$d/disable\" ] || [ -f \"$d/remove\" ]; then exit " + EXIT_DISABLED
                + "; fi; "
                + "[ -f \"$d/action.sh\" ] || exit " + EXIT_MISSING + "; "
                + "g=''; nsenter -t 1 -m -- true >/dev/null 2>&1 && g='nsenter -t 1 -m --'; "
                + "if [ -x /data/adb/ksud ]; then exec $g /data/adb/ksud module action " + id + "; "
                + "elif [ -x /data/adb/apd ]; then exec $g /data/adb/apd module action " + id + "; "
                + "elif [ -x /data/adb/magisk/busybox ]; then export ASH_STANDALONE=1; "
                + "exec $g /data/adb/magisk/busybox sh -c 'cd \"$0\" && sh ./action.sh' \"$d\"; "
                + "else exec $g sh -c 'cd \"$0\" && exec sh ./action.sh' \"$d\"; fi";
    }

    private void execute(String moduleId) {
        int code = 1;
        Process proc = null;
        try {
            proc = SuShell.start(command(moduleId));
            Process p = proc;
            Thread reader = new Thread(() -> {
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        String next = line;
                        MAIN.post(() -> append(next));
                    }
                } catch (IOException ignored) {
                }
            });
            reader.start();
            code = proc.waitFor();
            // Bounded: a background child may keep the pipe open after the script exits.
            reader.join(2000L);
        } catch (IOException | InterruptedException e) {
            String message = e.getMessage() != null ? e.getMessage() : e.toString();
            MAIN.post(() -> append(message));
        }
        int result = code;
        MAIN.post(() -> {
            RUNNING.remove(moduleId);
            finished = true;
            exitCode = result;
            if (listener != null) listener.run();
        });
    }

    private void append(String line) {
        output.append(line).append('\n');
        // Only the tail is kept, so a chatty script cannot exhaust memory.
        if (output.length() > MAX_CHARS) output.delete(0, output.length() - MAX_CHARS);
        if (listener != null) listener.run();
    }
}
