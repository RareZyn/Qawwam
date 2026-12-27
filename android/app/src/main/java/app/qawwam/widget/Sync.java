package app.qawwam.widget;

import android.content.Context;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;

/** All network work runs here, one job at a time, so a refresh can never bring back a task that is being ticked off. */
final class Sync {
    static final ExecutorService QUEUE = Executors.newSingleThreadExecutor();

    private Sync() {}

    static void refresh(Context c) {
        if (!Store.connected(c)) {
            TodoWidget.render(c);
            return;
        }
        attempt(c, "Couldn't refresh. Tap ↻ to try again.", () -> {});
        TodoWidget.render(c);
    }

    static void complete(Context c, String id) {
        List<Task> before = Store.tasks(c);
        if (before == null) return;
        List<Task> after = new ArrayList<>(before);
        after.removeIf(t -> t.id().equals(id));
        Store.setTasks(c, after);
        TodoWidget.render(c);
        if (!attempt(c, "Couldn't save that. Check your connection.", () -> Api.complete(c, id)) && Store.connected(c)) Store.setTasks(c, before);
        TodoWidget.render(c);
    }

    interface Job {
        void run() throws IOException, JSONException;
    }

    /** Do the job, then load the list again. True when the job itself went through. */
    static boolean attempt(Context c, String problem, Job job) {
        boolean done = false;
        try {
            job.run();
            done = true;
            Store.setTasks(c, Api.openTasks(c));
            Store.setError(c, "");
        } catch (Api.SignedOut e) {
            Store.disconnect(c, "Signed out. Tap to connect again.");
        } catch (IOException | JSONException e) {
            android.util.Log.w("QawwamWidget", e);
            Store.setError(c, done ? "Couldn't refresh. Tap ↻ to try again." : problem);
        }
        return done;
    }
}
