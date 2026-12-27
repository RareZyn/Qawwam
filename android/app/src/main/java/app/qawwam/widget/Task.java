package app.qawwam.widget;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Locale;
import org.json.JSONException;
import org.json.JSONObject;

/** One open to-do, with the same order and date wording as the web app (src/pages/todoParts.ts). */
record Task(String id, String title, String due, boolean urgent, long created) {
    static final Comparator<Task> BY_URGENCY =
            Comparator.comparing((Task t) -> !t.urgent).thenComparing(t -> t.due.isEmpty() ? "9999" : t.due).thenComparingLong(t -> t.created);

    JSONObject toJson() throws JSONException {
        return new JSONObject().put("id", id).put("title", title).put("due", due).put("urgent", urgent).put("created", created);
    }

    static Task fromJson(JSONObject o) throws JSONException {
        return new Task(o.getString("id"), o.getString("title"), o.getString("due"), o.getBoolean("urgent"), o.getLong("created"));
    }

    boolean overdue(LocalDate today) {
        return !due.isEmpty() && due.compareTo(today.toString()) < 0;
    }

    String dueLabel(LocalDate today) {
        if (due.isEmpty()) return "";
        LocalDate d = LocalDate.parse(due);
        long days = ChronoUnit.DAYS.between(today, d);
        String day = d.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH));
        if (days < 0) return "Overdue · " + day;
        return days == 0 ? "Today" : days == 1 ? "Tomorrow" : day;
    }
}
