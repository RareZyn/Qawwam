package app.qawwam.widget;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import org.json.JSONException;

/** Connect to Qawwam, then put the widget on the home screen. */
public class MainActivity extends Activity {
    private TextView status;
    private Button primary;
    private Button secondary;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.main);
        status = findViewById(R.id.status);
        primary = findViewById(R.id.primary);
        secondary = findViewById(R.id.secondary);
        secondary.setOnClickListener(v -> {
            Store.disconnect(this, "");
            TodoWidget.render(this);
            show();
        });
        show();
        if (state == null) connect(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        connect(intent);
    }

    private void show() {
        boolean connected = Store.connected(this);
        secondary.setVisibility(connected ? View.VISIBLE : View.GONE);
        primary.setEnabled(true);
        if (connected) {
            status.setText("Connected as " + Store.prefs(this).getString("email", "") + ".\n\nAdd the widget here, or press and hold your home screen and choose Widgets.");
            primary.setText("Add to home screen");
            primary.setOnClickListener(v -> {
                AppWidgetManager m = getSystemService(AppWidgetManager.class);
                if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(new ComponentName(this, TodoWidget.class), null, null))
                    Toast.makeText(this, "Press and hold your home screen, then choose Widgets.", Toast.LENGTH_LONG).show();
            });
        } else {
            status.setText("Open Qawwam, go to More, and tap Connect under Home screen widget.");
            primary.setText("Open Qawwam");
            primary.setOnClickListener(v -> {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(TodoWidget.APP_URL + "/settings")));
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(this, "No browser found.", Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    /** The web app hands over its sign-in. Any web page could open this screen, so the account is always confirmed first. */
    private void connect(Intent intent) {
        String refresh = intent.getStringExtra("rt");
        if (refresh == null) return;
        intent.removeExtra("rt");
        status.setText("Connecting…");
        primary.setEnabled(false);
        Context c = getApplicationContext();
        Sync.QUEUE.execute(() -> {
            Api.Session session = null;
            try {
                session = Api.signIn(refresh);
            } catch (IOException | JSONException e) {
                android.util.Log.w("QawwamWidget", e);
            }
            Api.Session s = session;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                show();
                if (s == null) {
                    Toast.makeText(this, "Couldn't connect. Check your internet and try again.", Toast.LENGTH_LONG).show();
                    return;
                }
                new AlertDialog.Builder(this)
                        .setTitle("Connect this widget?")
                        .setMessage("It will show and change the to-do list of " + s.email() + ".")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Connect", (d, w) -> {
                            Store.connect(c, s);
                            show();
                            Sync.QUEUE.execute(() -> Sync.refresh(c));
                        })
                        .show();
            });
        });
    }
}
