package app.qawwam.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;
import java.util.List;

public class TodoWidget extends AppWidgetProvider {
    static final String APP_URL = "https://my-qawwam.vercel.app";

    /** Runs when a widget is added, after a restart, and every 30 minutes. */
    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        render(c);
        BroadcastReceiver.PendingResult result = goAsync();
        Sync.QUEUE.execute(() -> {
            try {
                Sync.refresh(c);
            } finally {
                result.finish();
            }
        });
    }

    static void render(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, TodoWidget.class));
        if (ids.length == 0) return;
        boolean connected = Store.connected(c);
        List<Task> tasks = Store.tasks(c);
        String error = Store.error(c);

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.title, tasks == null || tasks.isEmpty() ? "To-do" : "To-do · " + tasks.size());
        v.setViewVisibility(R.id.error, connected && !error.isEmpty() ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.error, error);
        v.setViewVisibility(R.id.refresh, connected ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.add, connected ? View.VISIBLE : View.GONE);
        v.setTextViewText(R.id.empty, !connected ? (error.isEmpty() ? "Tap to connect Qawwam" : error) : tasks != null ? "Nothing to do. Enjoy the free time." : error.isEmpty() ? "Loading…" : "");
        v.setRemoteAdapter(R.id.list, new Intent(c, RowsService.class));
        v.setEmptyView(R.id.list, R.id.empty);

        int fixed = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent setup = PendingIntent.getActivity(c, 1, new Intent(c, MainActivity.class), fixed);
        PendingIntent open = PendingIntent.getActivity(c, 2, new Intent(Intent.ACTION_VIEW, Uri.parse(APP_URL + "/todo")), fixed);
        v.setOnClickPendingIntent(R.id.title, connected ? open : setup);
        v.setOnClickPendingIntent(R.id.empty, connected ? open : setup);
        v.setOnClickPendingIntent(R.id.add, PendingIntent.getActivity(c, 3, new Intent(c, AddActivity.class), fixed));
        v.setOnClickPendingIntent(R.id.refresh, PendingIntent.getBroadcast(c, 4, new Intent(c, ActionReceiver.class).setAction(ActionReceiver.REFRESH), fixed));
        // Mutable, because each row fills in its own task. The target is our own private receiver.
        int template = PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        v.setPendingIntentTemplate(R.id.list, PendingIntent.getBroadcast(c, 5, new Intent(c, ActionReceiver.class).setAction(ActionReceiver.DONE), template));

        m.updateAppWidget(ids, v);
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }
}
