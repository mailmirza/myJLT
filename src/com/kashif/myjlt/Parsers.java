package com.kashif.myjlt;

import java.net.URLDecoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-Java parsers (no Android APIs) so they can be unit-tested on a desktop JVM.
 * They read structure from text patterns rather than CSS class names, so small
 * HubSpot template changes on jlt.ae don't break them.
 */
public final class Parsers {
    private Parsers() {}

    public static final TimeZone DUBAI = TimeZone.getTimeZone("Asia/Dubai");
    static final String[] MONTHS = {"jan","feb","mar","apr","may","jun","jul","aug","sep","oct","nov","dec"};
    static final String MON_RX = "(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Sept|Oct|Nov|Dec)[a-z]*";

    // ------------------------------------------------------------------ models

    public static class Item {
        public String kind;        // event | movie | news
        public String title = "";
        public String subtitle = ""; // category / source
        public String desc = "";
        public String time = "";
        public String venue = "";
        public String price = "";
        public String image = "";
        public String link = "";
        public long start;         // millis, Dubai midnight (events/movies) or pubDate (news)
        public long end;
    }

    // ------------------------------------------------------------------ jlt.ae/calendar

    private static final Pattern CAL_HREF = Pattern.compile(
            "href=[\"'](?:https?://(?:www\\.)?jlt\\.ae)?/calendar/([a-z0-9][a-z0-9\\-]*)[\"'?#]",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern H_TAG = Pattern.compile("<h[2-4][^>]*>(.*?)</h[2-4]>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern DAY_MON_YEAR = Pattern.compile(
            "\\b(\\d{1,2})\\s+" + MON_RX + "(?:\\s+(\\d{4}))?\\b");
    private static final Pattern TIME_RX = Pattern.compile("\\d{1,2}(:\\d{2})?\\s?(am|pm)|onwards",
            Pattern.CASE_INSENSITIVE);

    /** All events found on the calendar page, upcoming first (start >= today), sorted by start. */
    public static List<Item> parseCalendar(String html, long now) {
        List<int[]> spans = new ArrayList<>();
        List<String> slugs = new ArrayList<>();
        Matcher m = CAL_HREF.matcher(html);
        String last = null;
        while (m.find()) {
            String slug = m.group(1).toLowerCase(Locale.ROOT);
            if (slug.equals(last)) continue;
            if (!slugs.isEmpty()) spans.get(spans.size() - 1)[1] = m.start();
            slugs.add(slug);
            spans.add(new int[]{m.start(), html.length()});
            last = slug;
        }
        Map<String, Item> bySlug = new LinkedHashMap<>();
        for (int i = 0; i < slugs.size(); i++) {
            String slug = slugs.get(i);
            if (bySlug.containsKey(slug)) continue;
            int[] sp = spans.get(i);
            String block = html.substring(sp[0], Math.min(sp[1], sp[0] + 20000));
            int footer = indexOfAny(block, "Almas Conference", "Sign up to our newsletter", "<footer");
            if (footer > 0) block = block.substring(0, footer);
            Item it = parseEventBlock(block, slug, now);
            if (it != null) bySlug.put(slug, it);
        }
        List<Item> out = new ArrayList<>(bySlug.values());
        Collections.sort(out, new Comparator<Item>() {
            public int compare(Item a, Item b) { return Long.compare(a.start, b.start); }
        });
        return out;
    }

    /** Events whose start date is today or later, soonest first. */
    public static List<Item> upcoming(List<Item> all, long now, int n) {
        long today = startOfDay(now);
        List<Item> out = new ArrayList<>();
        for (Item it : all) if (it.start >= today && out.size() < n) out.add(it);
        return out;
    }

    static Item parseEventBlock(String block, String slug, long now) {
        Matcher h = H_TAG.matcher(block);
        if (!h.find()) return null;
        String title = clean(h.group(1));
        if (title.isEmpty() || title.length() > 90) return null;

        String before = text(block.substring(0, h.start()));
        String after = block.substring(h.end());
        List<String> segs = segments(after);
        List<String> pre = segments(block.substring(0, h.start()));

        // dates: look before and after the title (card templates differ)
        List<long[]> dates = new ArrayList<>();
        collectDates(before, dates);
        collectDates(text(after), dates);
        if (dates.isEmpty()) return null;

        Item it = new Item();
        it.kind = "event";
        it.title = title;
        it.link = "https://jlt.ae/calendar/" + slug;
        resolveRange(it, dates, now);

        for (String s : pre) {
            if (s.matches("[A-Z][a-z]+( [A-Z][a-z]+)?") && !s.matches(MON_RX) && s.length() < 20) it.subtitle = s;
        }
        for (String s : segs) {
            String low = s.toLowerCase(Locale.ROOT);
            if (low.equals("learn more") || low.startsWith("register") || low.equals("book now")) continue;
            if (DAY_MON_YEAR.matcher(s).matches() || s.matches("\\d{1,2}") || s.matches(MON_RX)) continue;
            if (it.price.isEmpty() && (low.equals("free") || low.startsWith("free ") || low.contains("aed"))) { it.price = s; continue; }
            if (it.time.isEmpty() && TIME_RX.matcher(s).find() && s.length() < 70) { it.time = s; continue; }
            if (it.desc.isEmpty() && s.length() > 25 && s.contains(" ")) { it.desc = s; continue; }
            if (it.venue.isEmpty() && (s.contains("JLT") || s.contains("Cluster") || s.contains("Park"))) { it.venue = s; }
        }
        it.image = firstImage(block);
        return it;
    }

    static void collectDates(String txt, List<long[]> out) {
        Matcher d = DAY_MON_YEAR.matcher(txt);
        while (d.find()) {
            int day = Integer.parseInt(d.group(1));
            int mon = monthIndex(d.group(2));
            int year = d.group(3) == null ? -1 : Integer.parseInt(d.group(3));
            if (day < 1 || day > 31 || mon < 0) continue;
            out.add(new long[]{day, mon, year});
        }
    }

    /** First date = start, last distinct date = end. Missing years are inferred around "now". */
    static void resolveRange(Item it, List<long[]> dates, long now) {
        long[] a = dates.get(0);
        it.start = dateOf((int) a[0], (int) a[1], (int) a[2], now, 0);
        it.end = it.start;
        for (int i = 1; i < dates.size(); i++) {
            long[] b = dates.get(i);
            long t = dateOf((int) b[0], (int) b[1], (int) b[2], now, 0);
            if (b[2] < 0 && t < it.start) t = addYear(t, 1);   // "03 Oct – 30 Jan"
            if (t != it.start) { it.end = Math.max(it.end, t); break; }
        }
    }

    // ------------------------------------------------------------------ cinema page

    private static final Pattern POSTER = Pattern.compile("<img[^>]*?alt=\"([^\"]+?)\\s+poster\"[^>]*>",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MON_DAY = Pattern.compile("\\b" + MON_RX + "\\s+(\\d{1,2})\\b");

    public static List<Item> parseCinema(String html, long now, String pageUrl) {
        List<Item> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Matcher m = POSTER.matcher(html);
        int prevEnd = 0;
        while (m.find()) {
            String title = clean(m.group(1));
            String before = text(html.substring(Math.max(prevEnd, m.start() - 4000), m.start()));
            int nextImg = html.indexOf("<img", m.end());
            String after = html.substring(m.end(), nextImg < 0 ? Math.min(html.length(), m.end() + 4000) : nextImg);
            prevEnd = m.end();
            Matcher d = MON_DAY.matcher(before);
            long[] found = null;
            while (d.find()) found = new long[]{Integer.parseInt(d.group(2)), monthIndex(d.group(1))};
            if (found == null) { // some templates put the date after the poster
                Matcher d2 = MON_DAY.matcher(text(after));
                if (d2.find()) found = new long[]{Integer.parseInt(d2.group(2)), monthIndex(d2.group(1))};
            }
            if (found == null || found[1] < 0 || title.isEmpty()) continue;
            Item it = new Item();
            it.kind = "movie";
            it.title = title;
            it.subtitle = "Cinema Under the Stars";
            it.start = it.end = dateOf((int) found[0], (int) found[1], -1, now, 0);
            it.image = attr(m.group(0), "src");
            if (it.image.isEmpty()) it.image = attr(m.group(0), "data-src");
            for (String s : segments(after)) {
                if (TIME_RX.matcher(s).find() && s.length() < 40) { it.time = s; break; }
            }
            if (it.time.isEmpty()) it.time = "Saturday, 7:30 PM";
            it.venue = "JLT Park, Cluster Q";
            it.price = "Free · Beanbag + popcorn AED 30";
            it.link = pageUrl;
            if (seen.add(it.title + it.start)) out.add(it);
        }
        Collections.sort(out, new Comparator<Item>() {
            public int compare(Item a, Item b) { return Long.compare(a.start, b.start); }
        });
        return out;
    }

    // ------------------------------------------------------------------ news (RSS)

    /** Official UAE government / government-entity news domains. Any *.gov.ae also counts. */
    public static final String[][] OFFICIAL = {
            {"wam.ae", "WAM"},
            {"mediaoffice.ae", "Dubai Media Office"},
            {"dmcc.ae", "DMCC"},
            {"jlt.ae", "JLT by DMCC"},
            {"rta.ae", "RTA"},
            {"dm.gov.ae", "Dubai Municipality"},
            {"dubaipolice.gov.ae", "Dubai Police"},
            {"dewa.gov.ae", "DEWA"},
            {"dubailand.gov.ae", "Dubai Land Dept"},
            {"dubaidet.gov.ae", "Dubai Economy & Tourism"},
            {"u.ae", "UAE Government"},
            {"dubai.ae", "Government of Dubai"},
    };

    public static String officialName(String host) {
        if (host == null) return null;
        host = host.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
        for (String[] o : OFFICIAL) if (host.equals(o[0]) || host.endsWith("." + o[0])) return o[1];
        if (host.endsWith(".gov.ae")) return host.replace(".gov.ae", "").toUpperCase(Locale.ROOT);
        return null;
    }

    static String hostOf(String url) {
        Matcher m = Pattern.compile("^https?://([^/:?#]+)", Pattern.CASE_INSENSITIVE).matcher(url == null ? "" : url.trim());
        return m.find() ? m.group(1) : null;
    }

    private static final Pattern ITEM = Pattern.compile("<item\\b.*?</item>", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    /** Google News RSS: <source url="https://wam.ae">WAM</source>, title ends with " - Source". */
    public static List<Item> parseGoogleNews(String xml) {
        List<Item> out = new ArrayList<>();
        Matcher m = ITEM.matcher(xml);
        while (m.find()) {
            String x = m.group();
            Matcher s = Pattern.compile("<source[^>]*url=\"([^\"]+)\"[^>]*>(.*?)</source>", Pattern.DOTALL).matcher(x);
            if (!s.find()) continue;
            String name = officialName(hostOf(s.group(1)));
            if (name == null) continue;
            Item it = newsItem(tag(x, "title"), tag(x, "link"), tag(x, "pubDate"), name);
            String src = clean(s.group(2));
            if (!src.isEmpty() && it.title.endsWith(" - " + src)) it.title = it.title.substring(0, it.title.length() - src.length() - 3).trim();
            if (it.start > 0) out.add(it);
        }
        return out;
    }

    /** Bing News RSS: link is apiclick.aspx?...&url=<encoded real url>. */
    public static List<Item> parseBingNews(String xml) {
        List<Item> out = new ArrayList<>();
        Matcher m = ITEM.matcher(xml);
        while (m.find()) {
            String x = m.group();
            String link = clean(tag(x, "link"));
            String real = link;
            Matcher u = Pattern.compile("[?&]url=([^&]+)").matcher(link);
            if (u.find()) {
                try { real = URLDecoder.decode(u.group(1), "UTF-8"); } catch (Exception ignored) {}
            }
            String name = officialName(hostOf(real));
            if (name == null) continue;
            Item it = newsItem(tag(x, "title"), real, tag(x, "pubDate"), name);
            if (it.start > 0) out.add(it);
        }
        return out;
    }

    static Item newsItem(String title, String link, String pub, String source) {
        Item it = new Item();
        it.kind = "news";
        it.title = clean(title);
        it.link = clean(link);
        it.subtitle = source;
        it.start = it.end = parseRfc822(clean(pub));
        return it;
    }

    /** Merge, de-duplicate by headline, newest first. */
    public static List<Item> topNews(List<List<Item>> lists, int n) {
        Map<String, Item> map = new LinkedHashMap<>();
        for (List<Item> l : lists) for (Item it : l) {
            String key = it.title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
            if (key.length() > 60) key = key.substring(0, 60);
            Item old = map.get(key);
            if (old == null || it.start > old.start) map.put(key, it);
        }
        List<Item> all = new ArrayList<>(map.values());
        Collections.sort(all, new Comparator<Item>() {
            public int compare(Item a, Item b) { return Long.compare(b.start, a.start); }
        });
        return all.size() > n ? new ArrayList<>(all.subList(0, n)) : all;
    }

    static long parseRfc822(String s) {
        String[] fmts = {"EEE, dd MMM yyyy HH:mm:ss zzz", "EEE, dd MMM yyyy HH:mm:ss Z", "dd MMM yyyy HH:mm:ss zzz"};
        for (String f : fmts) {
            try {
                SimpleDateFormat df = new SimpleDateFormat(f, Locale.ENGLISH);
                return df.parse(s).getTime();
            } catch (Exception ignored) {}
        }
        return 0;
    }

    // ------------------------------------------------------------------ date helpers

    static int monthIndex(String m) {
        String k = m.toLowerCase(Locale.ROOT);
        if (k.length() < 3) return -1;
        k = k.substring(0, 3);
        for (int i = 0; i < 12; i++) if (MONTHS[i].equals(k)) return i;
        return -1;
    }

    /** Midnight Dubai on day/month; if year unknown pick the year that lands nearest "now" (within -4..+8 months). */
    static long dateOf(int day, int mon, int year, long now, int unused) {
        Calendar c = Calendar.getInstance(DUBAI, Locale.ENGLISH);
        c.setTimeInMillis(now);
        int y = year > 0 ? year : c.get(Calendar.YEAR);
        Calendar d = Calendar.getInstance(DUBAI, Locale.ENGLISH);
        d.clear();
        d.set(y, mon, day, 0, 0, 0);
        if (year <= 0) {
            long diffDays = (d.getTimeInMillis() - now) / 86400000L;
            if (diffDays < -120) d.add(Calendar.YEAR, 1);
            else if (diffDays > 240) d.add(Calendar.YEAR, -1);
        }
        return d.getTimeInMillis();
    }

    static long addYear(long t, int n) {
        Calendar c = Calendar.getInstance(DUBAI, Locale.ENGLISH);
        c.setTimeInMillis(t);
        c.add(Calendar.YEAR, n);
        return c.getTimeInMillis();
    }

    public static long startOfDay(long t) {
        Calendar c = Calendar.getInstance(DUBAI, Locale.ENGLISH);
        c.setTimeInMillis(t);
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** "Sun 8 Nov", "9 – 15 Nov", "3 Oct – 30 Jan". */
    public static String dateLabel(Item it) {
        SimpleDateFormat one = new SimpleDateFormat("EEE d MMM", Locale.ENGLISH);
        one.setTimeZone(DUBAI);
        if (it.end <= it.start) return one.format(it.start);
        SimpleDateFormat dm = new SimpleDateFormat("d MMM", Locale.ENGLISH);
        SimpleDateFormat d = new SimpleDateFormat("d", Locale.ENGLISH);
        SimpleDateFormat mo = new SimpleDateFormat("MMM", Locale.ENGLISH);
        dm.setTimeZone(DUBAI); d.setTimeZone(DUBAI); mo.setTimeZone(DUBAI);
        boolean sameMonth = mo.format(it.start).equals(mo.format(it.end));
        return (sameMonth ? d.format(it.start) : dm.format(it.start)) + " – " + dm.format(it.end);
    }

    /** "Today", "Tomorrow", "In 6 days", "In 3 weeks", "On now". */
    public static String relative(Item it, long now) {
        long today = startOfDay(now);
        if (it.start < today && it.end >= today) return "On now";
        long days = Math.round((it.start - today) / 86400000.0);
        if (days <= 0) return "Today";
        if (days == 1) return "Tomorrow";
        if (days < 14) return "In " + days + " days";
        if (days < 60) return "In " + (days / 7) + " weeks";
        return "In " + Math.round(days / 30.0) + " months";
    }

    public static String ago(long t, long now) {
        long min = Math.max(0, (now - t) / 60000);
        if (min < 60) return min <= 1 ? "Just now" : min + " min ago";
        long h = min / 60;
        if (h < 24) return h + (h == 1 ? " hour ago" : " hours ago");
        long d = h / 24;
        if (d < 30) return d + (d == 1 ? " day ago" : " days ago");
        SimpleDateFormat f = new SimpleDateFormat("d MMM yyyy", Locale.ENGLISH);
        f.setTimeZone(DUBAI);
        return f.format(t);
    }

    // ------------------------------------------------------------------ HTML helpers

    static String firstImage(String block) {
        Matcher m = Pattern.compile("<img[^>]*>", Pattern.CASE_INSENSITIVE).matcher(block);
        while (m.find()) {
            String tag = m.group();
            String src = attr(tag, "data-src");
            if (src.isEmpty()) src = attr(tag, "src");
            if (src.isEmpty()) {
                String set = attr(tag, "srcset");
                if (!set.isEmpty()) src = set.split("[ ,]")[0];
            }
            if (!src.isEmpty() && !src.startsWith("data:") && !src.endsWith(".svg")) {
                if (src.startsWith("//")) src = "https:" + src;
                else if (src.startsWith("/")) src = "https://jlt.ae" + src;
                return src;
            }
        }
        return "";
    }

    static String attr(String tag, String name) {
        Matcher m = Pattern.compile("\\s" + name + "=[\"']([^\"']*)[\"']", Pattern.CASE_INSENSITIVE).matcher(tag);
        return m.find() ? decode(m.group(1)) : "";
    }

    static String tag(String x, String name) {
        Matcher m = Pattern.compile("<" + name + "\\b[^>]*>(.*?)</" + name + ">", Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(x);
        if (!m.find()) return "";
        String v = m.group(1).trim();
        if (v.startsWith("<![CDATA[")) v = v.substring(9, v.length() - 3);
        return v;
    }

    static int indexOfAny(String s, String... keys) {
        int best = -1;
        for (String k : keys) {
            int i = s.indexOf(k);
            if (i >= 0 && (best < 0 || i < best)) best = i;
        }
        return best;
    }

    static String stripNonContent(String html) {
        return html.replaceAll("(?is)<(script|style|noscript|svg)\\b.*?</\\1>", " ");
    }

    /** Visible text, tags replaced by spaces, whitespace collapsed. */
    static String text(String html) {
        return decode(stripNonContent(html).replaceAll("<[^>]+>", " ")).replaceAll("\\s+", " ").trim();
    }

    /** Text nodes in order, trimmed, non-empty. */
    static List<String> segments(String html) {
        List<String> out = new ArrayList<>();
        for (String p : stripNonContent(html).split("<[^>]+>")) {
            String s = decode(p).replaceAll("\\s+", " ").trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    static String clean(String s) {
        if (s == null) return "";
        if (s.startsWith("<![CDATA[")) s = s.substring(9, s.length() - 3);
        return decode(s.replaceAll("<[^>]+>", " ")).replaceAll("\\s+", " ").trim();
    }

    static String decode(String s) {
        if (s.indexOf('&') < 0) return s;
        StringBuilder b = new StringBuilder();
        Matcher m = Pattern.compile("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);").matcher(s);
        int last = 0;
        while (m.find()) {
            b.append(s, last, m.start());
            String e = m.group(1);
            String r;
            try {
                if (e.startsWith("#x") || e.startsWith("#X")) r = new String(Character.toChars(Integer.parseInt(e.substring(2), 16)));
                else if (e.startsWith("#")) r = new String(Character.toChars(Integer.parseInt(e.substring(1))));
                else r = NAMED.containsKey(e) ? NAMED.get(e) : m.group();
            } catch (Exception ex) { r = m.group(); }
            b.append(r);
            last = m.end();
        }
        b.append(s.substring(last));
        return b.toString();
    }

    private static final Map<String, String> NAMED = new LinkedHashMap<>();
    static {
        NAMED.put("amp", "&"); NAMED.put("lt", "<"); NAMED.put("gt", ">"); NAMED.put("quot", "\"");
        NAMED.put("apos", "'"); NAMED.put("nbsp", " "); NAMED.put("ndash", "–"); NAMED.put("mdash", "—");
        NAMED.put("rsquo", "’"); NAMED.put("lsquo", "‘"); NAMED.put("rdquo", "”"); NAMED.put("ldquo", "“");
        NAMED.put("middot", "·"); NAMED.put("hellip", "…"); NAMED.put("eacute", "é");
    }
}
