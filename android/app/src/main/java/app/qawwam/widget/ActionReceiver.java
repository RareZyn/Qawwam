package app.qawwam.widget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Taps on the widget: tick a task, or refresh. */
public class ActionReceiver extends BroadcastReceiver {
    static final String DONE = "app.qawwam.widget.DONE";
    static final String REFRESH = "app.qawwam.widget.REFRESH";

    @Override
    public void onReceive(Context c, Intent intent) {
        String id = intent.getStringExtra("id");
        boolean done = DONE.equals(intent.getAction()) && id != null;
        PendingResult result = goAsync();
        Sync.QUEUE.execute(() -> {
            try {
                if (done) Sync.complete(c, id);
                else Sync.refresh(c);
            } finally {
                result.finish();
            }
        });
    }
}
