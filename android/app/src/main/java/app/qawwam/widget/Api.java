package app.qawwam.widget;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The few Firebase REST calls the widget needs. The documents match what the web app writes in src/lib/actions.ts. */
final class Api {
    private Api() {}

    record Session(String refresh, String uid, String email, String token, long expires) {}

    static class HttpError extends IOException {
        final int code;

        HttpError(int code, String body) {
            super("HTTP " + code + ": " + body);
            this.code = code;
        }
    }

    /** The saved sign-in no longer works, so the widget has to be connected again. */
    static final class SignedOut extends IOException {}

    private static String post(String url, String type, String body, String token) throws IOException {
        HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
        try {
            h.setConnectTimeout(8000);
            h.setReadTimeout(8000);
            h.setDoOutput(true);
            h.setRequestProperty("Content-Type", type);
            if (token != null) h.setRequestProperty("Authorization", "Bearer " + token);
            h.getOutputStream().write(body.getBytes(StandardCharsets.UTF_8));
            int code = h.getResponseCode();
            try (InputStream in = code < 400 ? h.getInputStream() : h.getErrorStream()) {
                String text = in == null ? "" : new String(readAll(in), StandardCharsets.UTF_8);
                if (code >= 400) throw new HttpError(code, text);
                return text;
            }
        } finally {
            h.disconnect();
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        return out.toByteArray();
    }

    /** Trade the long-lived refresh token for an hour of access. */
    static Session signIn(String refresh) throws IOException, JSONException {
        try {
            JSONObject r = new JSONObject(post(BuildConfig.TOKEN_URL, "application/x-www-form-urlencoded",
                    "grant_type=refresh_token&refresh_token=" + URLEncoder.encode(refresh, "UTF-8"), null));
            String token = r.getString("id_token");
            JSONObject claims = new JSONObject(new String(Base64.decode(token.split("\\.")[1], Base64.URL_SAFE), StandardCharsets.UTF_8));
            return new Session(r.getString("refresh_token"), r.getString("user_id"), claims.optString("email", "your account"), token,
                    System.currentTimeMillis() + r.getLong("expires_in") * 1000);
        } catch (HttpError e) {
            if (e.code == 400 || e.code == 401 || e.code == 403) throw new SignedOut();
            throw e;
        }
    }

    private static String token(Context c) throws IOException, JSONException {
        SharedPreferences p = Store.prefs(c);
        String refresh = p.getString("refresh", null);
        if (refresh == null) throw new SignedOut();
        if (System.currentTimeMillis() < p.getLong("expires", 0) - 60_000) return p.getString("token", null);
        Session s = signIn(refresh);
        p.edit().putString("refresh", s.refresh()).putString("token", s.token()).putLong("expires", s.expires()).apply();
        return s.token();
    }

    private static String root() {
        return "projects/" + BuildConfig.PROJECT + "/databases/(default)/documents";
    }

    private static String user(Context c) {
        return root() + "/users/" + Store.prefs(c).getString("uid", "");
    }

    private static JSONArray query(Context c, JSONObject q) throws IOException, JSONException {
        return new JSONArray(post(BuildConfig.FIRESTORE + user(c) + ":runQuery", "application/json", new JSONObject().put("structuredQuery", q).toString(), token(c)));
    }

    private static JSONObject from(String collection) throws JSONException {
        return new JSONObject().put("from", new JSONArray().put(new JSONObject().put("collectionId", collection)));
    }

    private static String id(JSONObject doc) throws JSONException {
        String name = doc.getString("name");
        return name.substring(name.lastIndexOf('/') + 1);
    }

    /** Firestore wraps each value in its type; numbers can arrive as whole or decimal. */
    private static double number(JSONObject fields, String key) {
        JSONObject v = fields.optJSONObject(key);
        return v == null ? 0 : v.optDouble("integerValue", v.optDouble("doubleValue", 0));
    }

    private static String text(JSONObject fields, String key) {
        JSONObject v = fields.optJSONObject(key);
        return v == null ? "" : v.optString("stringValue", "");
    }

    static List<Task> openTasks(Context c) throws IOException, JSONException {
        JSONObject open = new JSONObject().put("field", new JSONObject().put("fieldPath", "status")).put("op", "EQUAL").put("value", string("open"));
        JSONArray rows = query(c, from("todo_items").put("where", new JSONObject().put("fieldFilter", open)));
        List<Task> out = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject doc = rows.getJSONObject(i).optJSONObject("document");
            if (doc == null) continue;
            JSONObject f = doc.getJSONObject("fields");
            JSONObject urgent = f.optJSONObject("is_urgent");
            out.add(new Task(id(doc), text(f, "title"), text(f, "due_date"), urgent != null && urgent.optBoolean("booleanValue"), (long) number(f, "created_ms")));
        }
        out.sort(Task.BY_URGENCY);
        return out;
    }

    static void complete(Context c, String taskId) throws IOException, JSONException {
        JSONObject fields = new JSONObject().put("status", string("done")).put("completed_ms", integer(System.currentTimeMillis()));
        commit(c, new JSONArray().put(write(c, "todo_items", taskId, fields, "updated_at")
                .put("updateMask", new JSONObject().put("fieldPaths", new JSONArray().put("status").put("completed_ms")))
                // Without this a task deleted elsewhere would come back as an empty one.
                .put("currentDocument", new JSONObject().put("exists", true))));
    }

    /** New tasks go in the first group, as they do from the card on Home. */
    static void add(Context c, String title) throws IOException, JSONException {
        JSONArray writes = new JSONArray();
        String group = null;
        double best = Double.MAX_VALUE;
        JSONArray groups = query(c, from("todo_groups"));
        for (int i = 0; i < groups.length(); i++) {
            JSONObject doc = groups.getJSONObject(i).optJSONObject("document");
            if (doc == null) continue;
            double order = number(doc.getJSONObject("fields"), "sort_order");
            if (group == null || order < best) {
                group = id(doc);
                best = order;
            }
        }
        long now = System.currentTimeMillis();
        if (group == null) {
            group = newId();
            writes.put(write(c, "todo_groups", group, new JSONObject().put("name", string("General")).put("sort_order", integer(now)), "created_at"));
        }
        JSONObject none = new JSONObject().put("nullValue", JSONObject.NULL);
        writes.put(write(c, "todo_items", newId(), new JSONObject()
                .put("title", string(title))
                .put("note", none)
                .put("due_date", none)
                .put("is_urgent", new JSONObject().put("booleanValue", false))
                .put("group_id", string(group))
                .put("status", string("open"))
                .put("completed_ms", none)
                .put("created_ms", integer(now)), "created_at", "updated_at"));
        commit(c, writes);
    }

    private static void commit(Context c, JSONArray writes) throws IOException, JSONException {
        post(BuildConfig.FIRESTORE + root() + ":commit", "application/json", new JSONObject().put("writes", writes).toString(), token(c));
    }

    private static JSONObject write(Context c, String collection, String id, JSONObject fields, String... serverTimes) throws JSONException {
        JSONArray times = new JSONArray();
        for (String t : serverTimes) times.put(new JSONObject().put("fieldPath", t).put("setToServerValue", "REQUEST_TIME"));
        return new JSONObject()
                .put("update", new JSONObject().put("name", user(c) + "/" + collection + "/" + id).put("fields", fields))
                .put("updateTransforms", times);
    }

    private static JSONObject string(String v) throws JSONException {
        return new JSONObject().put("stringValue", v);
    }

    private static JSONObject integer(long v) throws JSONException {
        return new JSONObject().put("integerValue", String.valueOf(v));
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }
}
