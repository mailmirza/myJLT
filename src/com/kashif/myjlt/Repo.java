package com.kashif.myjlt;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Fetches the three feeds, keeps the last good copy for offline use. */
final class Repo {
    static final String CALENDAR = "https://jlt.ae/calendar";
    static final String CINEMA = "https://jlt.ae/calendar/cinema-under-the-stars";
    static final String CINEMA_BACKDROP = "https://jlt.ae/hubfs/JLT/JLT%20Blogs/img-whats-on-cinema-under-the-stars.webp";

    static final int N_EVENTS = 5, N_MOVIES = 2, N_NEWS = 5;

    interface Listener {
        void onFeed(String feed, List<Parsers.Item> items, boolean fresh, String error);
    }

    private final SharedPreferences prefs;
    private final ExecutorService io = Executors.newFixedThreadPool(3);
    private final Handler main = new Handler(Looper.getMainLooper());

    Repo(Context ctx) { prefs = ctx.getSharedPreferences("feeds", Context.MODE_PRIVATE); }

    long lastRefresh() { return prefs.getLong("updated", 0); }

    List<Parsers.Item> cached(String feed) {
        try { return fromJson(new JSONArray(prefs.getString(feed, "[]"))); }
        catch (Exception e) { return new ArrayList<>(); }
    }

    void refresh(final Listener l) {
        run("events", l, new Task() {
            public List<Parsers.Item> load(long now) throws Exception {
                return Parsers.upcoming(Parsers.parseCalendar(Net.get(CALENDAR), now), now, N_EVENTS);
            }
        });
        run("movies", l, new Task() {
            public List<Parsers.Item> load(long now) throws Exception {
                return Parsers.upcoming(Parsers.parseCinema(Net.get(CINEMA), now, CINEMA), now, N_MOVIES);
            }
        });
        run("news", l, new Task() {
            public List<Parsers.Item> load(long now) throws Exception { return loadNews(); }
        });
    }

    private interface Task { List<Parsers.Item> load(long now) throws Exception; }

    private void run(final String feed, final Listener l, final Task t) {
        io.execute(new Runnable() {
            public void run() {
                List<Parsers.Item> items = null;
                String err = null;
                try {
                    items = t.load(System.currentTimeMillis());
                } catch (Throwable e) {
                    err = e.getMessage() == null ? e.toString() : e.getMessage();
                }
                // an empty parse usually means the page changed; keep the old copy instead
                if (items != null && !items.isEmpty()) {
                    prefs.edit().putString(feed, toJson(items).toString())
                            .putLong("updated", System.currentTimeMillis()).apply();
                }
                final boolean ok = items != null && !items.isEmpty();
                final List<Parsers.Item> show = ok ? items : cached(feed);
                final String error = ok ? null : (err != null ? err : "Nothing found");
                main.post(new Runnable() { public void run() { l.onFeed(feed, show, ok, error); } });
            }
        });
    }

    /** Several queries, each filtered to official UAE sources, merged newest-first. */
    static List<Parsers.Item> loadNews() throws Exception {
        String topic = "(JLT OR \"Jumeirah Lakes Towers\" OR \"Jumeirah Lake Towers\")";
        String sites = "(site:wam.ae OR site:mediaoffice.ae OR site:dmcc.ae OR site:rta.ae OR site:dm.gov.ae "
                + "OR site:dubaipolice.gov.ae OR site:dewa.gov.ae OR site:u.ae)";
        String g = "https://news.google.com/rss/search?hl=en-AE&gl=AE&ceid=AE:en&q=";
        List<List<Parsers.Item>> all = new ArrayList<>();
        Exception last = null;
        String[] google = {topic + " " + sites, topic + " Dubai"};
        for (String q : google) {
            try { all.add(Parsers.parseGoogleNews(Net.get(g + URLEncoder.encode(q, "UTF-8")))); }
            catch (Exception e) { last = e; }
        }
        try {
            all.add(Parsers.parseBingNews(Net.get("https://www.bing.com/news/search?format=rss&mkt=en-AE&q="
                    + URLEncoder.encode(topic + " " + sites, "UTF-8"))));
        } catch (Exception e) { last = e; }
        if (all.isEmpty() && last != null) throw last;
        return Parsers.topNews(all, N_NEWS);
    }

    // ------------------------------------------------------------------ JSON

    static JSONArray toJson(List<Parsers.Item> items) {
        JSONArray a = new JSONArray();
        try {
            for (Parsers.Item it : items) {
                JSONObject o = new JSONObject();
                o.put("kind", it.kind); o.put("title", it.title); o.put("subtitle", it.subtitle);
                o.put("desc", it.desc); o.put("time", it.time); o.put("venue", it.venue);
                o.put("price", it.price); o.put("image", it.image); o.put("link", it.link);
                o.put("start", it.start); o.put("end", it.end);
                a.put(o);
            }
        } catch (Exception ignored) {}
        return a;
    }

    static List<Parsers.Item> fromJson(JSONArray a) {
        List<Parsers.Item> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            Parsers.Item it = new Parsers.Item();
            it.kind = o.optString("kind"); it.title = o.optString("title"); it.subtitle = o.optString("subtitle");
            it.desc = o.optString("desc"); it.time = o.optString("time"); it.venue = o.optString("venue");
            it.price = o.optString("price"); it.image = o.optString("image"); it.link = o.optString("link");
            it.start = o.optLong("start"); it.end = o.optLong("end");
            out.add(it);
        }
        return out;
    }
}
