package app.qawwam.widget;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;

/** What the widget remembers on this device: the connection and the last list it loaded. */
final class Store {
    private Store() {}

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("widget", Context.MODE_PRIVATE);
    }

    static boolean connected(Context c) {
        return prefs(c).contains("refresh");
    }

    static void connect(Context c, Api.Session s) {
        prefs(c).edit().clear().putString("refresh", s.refresh()).putString("uid", s.uid()).putString("email", s.email())
                .putString("token", s.token()).putLong("expires", s.expires()).apply();
    }

    static void disconnect(Context c, String why) {
        prefs(c).edit().clear().putString("error", why).apply();
    }

    static String error(Context c) {
        return prefs(c).getString("error", "");
    }

    static void setError(Context c, String text) {
        prefs(c).edit().putString("error", text).apply();
    }

    /** null until the first list has loaded. */
    static List<Task> tasks(Context c) {
        String raw = prefs(c).getString("tasks", null);
        if (raw == null) return null;
        List<Task> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) out.add(Task.fromJson(a.getJSONObject(i)));
        } catch (JSONException e) {
            return null;
        }
        return out;
    }

    static void setTasks(Context c, List<Task> tasks) {
        JSONArray a = new JSONArray();
        try {
            for (Task t : tasks) a.put(t.toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs(c).edit().putString("tasks", a.toString()).apply();
    }
}
