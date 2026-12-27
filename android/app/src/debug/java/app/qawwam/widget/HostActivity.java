package app.qawwam.widget;

import android.app.Activity;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.widget.FrameLayout;

/** Stands in for the launcher in tests: shows the real widget on a plain screen. */
public class HostActivity extends Activity {
    private AppWidgetHost host;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        host = new AppWidgetHost(getApplicationContext(), 1);
        host.deleteHost();
        AppWidgetManager m = AppWidgetManager.getInstance(this);
        int id = host.allocateAppWidgetId();
        if (!m.bindAppWidgetIdIfAllowed(id, new ComponentName(this, TodoWidget.class))) throw new IllegalStateException("Run: appwidget grantbind");
        AppWidgetHostView v = host.createView(getApplicationContext(), id, m.getAppWidgetInfo(id));
        float dp = getResources().getDisplayMetrics().density;
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(0xFF35506B);
        frame.setPadding(0, (int) (60 * dp), 0, 0);
        frame.addView(v, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, (int) (380 * dp)));
        setContentView(frame);
        host.startListening();
    }

    @Override
    protected void onDestroy() {
        host.stopListening();
        super.onDestroy();
    }
}
