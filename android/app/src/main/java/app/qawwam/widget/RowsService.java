package app.qawwam.widget;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import java.time.LocalDate;
import java.util.List;

/** Draws the scrolling rows from the saved list. */
public class RowsService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Rows(getApplicationContext());
    }

    private static final class Rows implements RemoteViewsFactory {
        private final Context c;
        private List<Task> tasks = List.of();

        Rows(Context c) {
            this.c = c;
        }

        @Override
        public void onDataSetChanged() {
            List<Task> saved = Store.tasks(c);
            tasks = saved == null ? List.of() : saved;
        }

        @Override
        public RemoteViews getViewAt(int i) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.row);
            if (i >= tasks.size()) return v;
            Task t = tasks.get(i);
            LocalDate today = LocalDate.now();
            v.setTextViewText(R.id.name, t.title());
            v.setTextViewText(R.id.due, t.dueLabel(today));
            v.setTextColor(R.id.due, c.getColor(t.overdue(today) ? R.color.red_text : R.color.dim));
            v.setViewVisibility(R.id.due, t.due().isEmpty() ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.urgent, t.urgent() ? View.VISIBLE : View.GONE);
            v.setContentDescription(R.id.check, "Mark " + t.title() + " done");
            v.setOnClickFillInIntent(R.id.check, new Intent().putExtra("id", t.id()));
            return v;
        }

        @Override public void onCreate() {}
        @Override public void onDestroy() {}
        @Override public int getCount() { return tasks.size(); }
        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int i) { return i < tasks.size() ? tasks.get(i).id().hashCode() : i; }
        @Override public boolean hasStableIds() { return true; }
    }
}
