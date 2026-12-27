package app.qawwam.widget;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

/** The small "Add task" box that opens over the home screen. */
public class AddActivity extends Activity {
    private EditText task;
    private Button save;
    private TextView problem;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.add);
        task = findViewById(R.id.task);
        save = findViewById(R.id.save);
        problem = findViewById(R.id.problem);
        findViewById(R.id.cancel).setOnClickListener(v -> finish());
        save.setOnClickListener(v -> save());
        task.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_DONE) save();
            return true;
        });
        task.requestFocus();
    }

    private void save() {
        String title = task.getText().toString().trim();
        if (title.isEmpty() || !save.isEnabled()) return;
        save.setEnabled(false);
        save.setText("Adding…");
        problem.setVisibility(View.GONE);
        Context c = getApplicationContext();
        Sync.QUEUE.execute(() -> {
            boolean ok = Sync.attempt(c, "", () -> Api.add(c, title));
            TodoWidget.render(c);
            runOnUiThread(() -> {
                if (ok) {
                    Toast.makeText(c, "Task added", Toast.LENGTH_SHORT).show();
                    finish();
                    return;
                }
                // Keep the text, so nothing has to be typed twice.
                save.setEnabled(true);
                save.setText("Add");
                problem.setText(Store.connected(c) ? "Couldn't add it. Check your connection and try again." : "Signed out. Open Qawwam Widget to connect again.");
                problem.setVisibility(View.VISIBLE);
            });
        });
    }
}
