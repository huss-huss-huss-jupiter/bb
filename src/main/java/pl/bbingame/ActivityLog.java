package pl.bbingame;

import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Dziennik aktywności (pokazywany komendą /bblog, zapisywany też w blockbench/activity.log). */
public final class ActivityLog {
    private ActivityLog() {}

    static final Deque<String> q = new ArrayDeque<>();
    static final DateTimeFormatter F = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public static synchronized void add(String s) {
        String line = LocalDateTime.now().format(F) + "  " + s;
        q.addLast(line);
        while (q.size() > 300) q.pollFirst();
        try {
            Files.writeString(ProjectIO.dir().resolve("activity.log"), line + "\n",
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Exception ignored) {
        }
    }

    public static synchronized List<String> last(int n) {
        List<String> all = new ArrayList<>(q);
        return all.subList(Math.max(0, all.size() - n), all.size());
    }
}
