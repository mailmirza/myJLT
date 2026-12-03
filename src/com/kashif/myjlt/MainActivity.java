package com.kashif.myjlt;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * myJLT — a big-screen home for Jumeirah Lakes Towers.
 * Hero preview on top follows focus; three rows below: events, cinema, news.
 */
public class MainActivity extends Activity implements Repo.Listener {

    // palette
    static final int BG = 0xFF141414;
    static final int RED = 0xFFE50914;
    static final int GREEN = 0xFF46D369;
    static final int TEXT = 0xFFFFFFFF;
    static final int MUTED = 0xFFB3B3B3;
    static final int DIM = 0xFF808080;
    static final int CARD = 0xFF2A2A2A;

    static final long REFRESH_EVERY = 3 * 60 * 60 * 1000L;

    private float S = 1f;
    private final Handler ui = new Handler();
    private Repo repo;

    private FrameLayout root;
    private ImageView hero, heroPoster;
    private View heroInfo;
    private TextView heroKind, heroTitle, heroRel, heroDate, heroExtra, heroDesc, heroVenue;
    private TextView clock, status;
    private ScrollView rowsScroll;
    private LinearLayout rowsBox;
    private final LinearLayout[] rowStrip = new LinearLayout[3];
    private final View[] rowView = new View[3];
    private final TextView[] rowCount = new TextView[3];
    private final List<List<Parsers.Item>> data = new ArrayList<>();
    private FrameLayout detail;
    private View lastFocused;
    private Parsers.Item heroItem;
    private boolean firstFocusDone;
    private final String[] feeds = {"events", "movies", "news"};
    private final String[] errors = new String[3];

    // ------------------------------------------------------------------ lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        S = Math.max(dm.widthPixels, dm.heightPixels) / 1920f;
        repo = new Repo(this);
        for (int i = 0; i < 3; i++) data.add(new ArrayList<Parsers.Item>());
        buildUi();
        for (int i = 0; i < 3; i++) setRow(i, repo.cached(feeds[i]), false);
        refresh();
        tick.run();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (System.currentTimeMillis() - repo.lastRefresh() > 60 * 60 * 1000L) refresh();
    }

    @Override
    protected void onDestroy() {
        ui.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void refresh() {
        status.setText("Updating…");
        repo.refresh(this);
        ui.removeCallbacks(autoRefresh);
        ui.postDelayed(autoRefresh, REFRESH_EVERY);
    }

    private final Runnable autoRefresh = new Runnable() { public void run() { refresh(); } };

    private final Runnable tick = new Runnable() {
        public void run() {
            SimpleDateFormat f = new SimpleDateFormat("EEE d MMM  ·  h:mm a", Locale.ENGLISH);
            f.setTimeZone(Parsers.DUBAI);
            clock.setText(f.format(System.currentTimeMillis()));
            ui.postDelayed(this, 30000);
        }
    };

    @Override
    public void onFeed(String feed, List<Parsers.Item> items, boolean fresh, String error) {
        int i = feed.equals("events") ? 0 : feed.equals("movies") ? 1 : 2;
        errors[i] = error;
        setRow(i, items, true);
        long t = repo.lastRefresh();
        boolean anyErr = errors[0] != null || errors[1] != null || errors[2] != null;
        SimpleDateFormat f = new SimpleDateFormat("h:mm a", Locale.ENGLISH);
        f.setTimeZone(Parsers.DUBAI);
        status.setText(t == 0 ? "Offline" : (anyErr ? "Partly offline · saved " : "Updated ") + f.format(t));
    }

    // ------------------------------------------------------------------ layout

    private int px(float v) { return Math.round(v * S); }

    private TextView text(float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size));
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return t;
    }

    private static FrameLayout.LayoutParams flp(int w, int h, int gravity) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h);
        p.gravity = gravity;
        return p;
    }

    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(BG);

        // hero image (right-weighted, faded into the background)
        hero = new ImageView(this);
        hero.setScaleType(ImageView.ScaleType.CENTER_CROP);
        FrameLayout.LayoutParams hp = flp(px(1500), px(800), Gravity.TOP | Gravity.RIGHT);
        root.addView(hero, hp);

        View scrimL = new View(this);
        scrimL.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{BG, BG, 0xD9141414, 0x66141414, 0x00141414}));
        root.addView(scrimL, flp(px(1350), px(800), Gravity.TOP | Gravity.LEFT));

        View scrimB = new View(this);
        scrimB.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00141414, 0xB3141414, BG}));
        FrameLayout.LayoutParams sb = flp(ViewGroup.LayoutParams.MATCH_PARENT, px(380), Gravity.TOP);
        sb.topMargin = px(440);
        root.addView(scrimB, sb);

        View scrimT = new View(this);
        scrimT.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xCC000000, 0x00000000}));
        root.addView(scrimT, flp(ViewGroup.LayoutParams.MATCH_PARENT, px(170), Gravity.TOP));

        heroPoster = new ImageView(this);
        heroPoster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        heroPoster.setElevation(px(20));
        FrameLayout.LayoutParams pp = flp(px(270), px(405), Gravity.TOP | Gravity.RIGHT);
        pp.topMargin = px(130);
        pp.rightMargin = px(130);
        heroPoster.setVisibility(View.GONE);
        root.addView(heroPoster, pp);

        buildTopBar();
        buildHeroInfo();

        rowsScroll = new ScrollView(this);
        rowsScroll.setVerticalScrollBarEnabled(false);
        rowsScroll.setClipChildren(false);
        rowsScroll.setClipToPadding(false);
        rowsScroll.setSmoothScrollingEnabled(true);
        rowsBox = new LinearLayout(this);
        rowsBox.setOrientation(LinearLayout.VERTICAL);
        rowsBox.setClipChildren(false);
        rowsBox.setPadding(0, 0, 0, px(560));
        rowsScroll.addView(rowsBox);
        FrameLayout.LayoutParams rp = flp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.TOP);
        rp.topMargin = px(600);
        root.addView(rowsScroll, rp);

        rowView[0] = buildRow(0, "Coming up in JLT");
        rowView[1] = buildRow(1, "Cinema Under the Stars");
        rowView[2] = buildRow(2, "Top 5 JLT news today");

        detail = new FrameLayout(this);
        detail.setVisibility(View.GONE);
        root.addView(detail, new FrameLayout.LayoutParams(-1, -1));

        setContentView(root);
    }

    private void buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(80), px(40), px(80), 0);

        TextView logo = text(52, TEXT, true);
        logo.setText(android.text.Html.fromHtml("<font color='#E50914'>my</font>JLT"));
        logo.setLetterSpacing(-0.02f);
        logo.setShadowLayer(px(8), 0, px(2), 0x99000000);
        bar.addView(logo);

        String[] nav = {"Home", "Events", "Cinema", "News"};
        for (int i = 0; i < nav.length; i++) {
            TextView n = text(24, i == 0 ? TEXT : MUTED, i == 0);
            n.setText(nav[i]);
            n.setPadding(i == 0 ? px(56) : px(32), px(6), 0, 0);
            bar.addView(n);
        }

        View spacer = new View(this);
        bar.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        status = text(20, DIM, false);
        status.setPadding(0, 0, px(28), 0);
        bar.addView(status);

        final TextView refreshBtn = text(20, TEXT, true);
        refreshBtn.setText("⟳  Refresh");
        refreshBtn.setPadding(px(22), px(10), px(22), px(10));
        refreshBtn.setFocusable(true);
        final GradientDrawable rb = new GradientDrawable();
        rb.setCornerRadius(px(6));
        rb.setColor(0x33FFFFFF);
        refreshBtn.setBackground(rb);
        refreshBtn.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean f) {
                rb.setColor(f ? TEXT : 0x33FFFFFF);
                refreshBtn.setTextColor(f ? 0xFF000000 : TEXT);
                if (f) rowsScroll.smoothScrollTo(0, 0);
            }
        });
        refreshBtn.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { refresh(); } });
        bar.addView(refreshBtn);

        clock = text(26, TEXT, false);
        clock.setPadding(px(32), 0, 0, 0);
        bar.addView(clock);

        root.addView(bar, new FrameLayout.LayoutParams(-1, -2));
    }

    private void buildHeroInfo() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        heroInfo = box;

        heroKind = text(22, TEXT, true);
        heroKind.setLetterSpacing(0.25f);
        box.addView(heroKind);

        heroTitle = text(78, TEXT, true);
        heroTitle.setMaxLines(2);
        heroTitle.setEllipsize(TextUtils.TruncateAt.END);
        heroTitle.setShadowLayer(px(12), 0, px(3), 0xAA000000);
        heroTitle.setLineSpacing(0, 0.95f);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = px(14);
        box.addView(heroTitle, tp);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.HORIZONTAL);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        heroRel = text(28, GREEN, true);
        heroDate = text(28, TEXT, false);
        heroDate.setPadding(px(22), 0, 0, 0);
        heroExtra = text(20, TEXT, false);
        GradientDrawable chip = new GradientDrawable();
        chip.setStroke(px(2), 0x99FFFFFF);
        chip.setCornerRadius(px(4));
        heroExtra.setBackground(chip);
        heroExtra.setPadding(px(12), px(5), px(12), px(5));
        LinearLayout.LayoutParams xp = new LinearLayout.LayoutParams(-2, -2);
        xp.leftMargin = px(22);
        meta.addView(heroRel);
        meta.addView(heroDate);
        meta.addView(heroExtra, xp);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-2, -2);
        mp.topMargin = px(22);
        box.addView(meta, mp);

        heroDesc = text(28, 0xFFE5E5E5, false);
        heroDesc.setMaxLines(2);
        heroDesc.setEllipsize(TextUtils.TruncateAt.END);
        heroDesc.setLineSpacing(px(6), 1f);
        heroDesc.setShadowLayer(px(6), 0, px(2), 0x99000000);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, -2);
        dp.topMargin = px(22);
        box.addView(heroDesc, dp);

        heroVenue = text(22, MUTED, false);
        LinearLayout.LayoutParams vp = new LinearLayout.LayoutParams(-1, -2);
        vp.topMargin = px(14);
        box.addView(heroVenue, vp);

        FrameLayout.LayoutParams lp = flp(px(1000), -2, Gravity.TOP | Gravity.LEFT);
        lp.leftMargin = px(80);
        lp.topMargin = px(165);
        root.addView(box, lp);
    }

    private View buildRow(int idx, String title) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setClipChildren(false);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.BOTTOM);
        head.setPadding(px(80), px(10), 0, 0);
        TextView t = text(32, 0xFFE5E5E5, true);
        t.setText(title);
        head.addView(t);
        rowCount[idx] = text(20, DIM, false);
        rowCount[idx].setPadding(px(18), 0, 0, px(3));
        head.addView(rowCount[idx]);
        row.addView(head);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipChildren(false);
        hs.setClipToPadding(false);
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setClipChildren(false);
        strip.setPadding(px(80), px(26), px(80), px(34));
        hs.addView(strip);
        row.addView(hs);
        rowStrip[idx] = strip;

        rowsBox.addView(row);
        return row;
    }

    // ------------------------------------------------------------------ rows

    private void setRow(final int idx, List<Parsers.Item> items, boolean fromNetwork) {
        long now = System.currentTimeMillis();
        long today = Parsers.startOfDay(now);
        List<Parsers.Item> show = new ArrayList<>();
        for (Parsers.Item it : items) {
            if (idx < 2 && it.start < today) continue;   // drop passed events/films from a saved copy
            show.add(it);
        }
        data.set(idx, show);

        int focusedIdx = -1;
        LinearLayout strip = rowStrip[idx];
        for (int i = 0; i < strip.getChildCount(); i++) if (strip.getChildAt(i).hasFocus()) focusedIdx = i;
        strip.removeAllViews();

        if (idx == 0) rowCount[0].setText(show.isEmpty() ? "" : "Next " + show.size() + " events · jlt.ae");
        if (idx == 1) rowCount[1].setText(show.isEmpty() ? "" : "JLT Park · next " + show.size() + " films");
        if (idx == 2) rowCount[2].setText(show.isEmpty() ? "" : "WAM · Dubai Media Office · DMCC & other official sources");

        if (show.isEmpty()) {
            String msg = !fromNetwork ? "Loading…" : idx == 0 ? "No upcoming events listed on jlt.ae right now"
                    : idx == 1 ? "No upcoming films announced yet" : "No recent JLT stories from official sources";
            strip.addView(messageCard(msg, idx));
        } else {
            for (int i = 0; i < show.size(); i++) {
                View card = idx == 0 ? eventCard(show.get(i), i == 0) : idx == 1 ? movieCard(show.get(i), i == 0)
                        : newsCard(show.get(i), i + 1);
                strip.addView(card);
            }
        }
        if (focusedIdx >= 0 && strip.getChildCount() > 0) {
            strip.getChildAt(Math.min(focusedIdx, strip.getChildCount() - 1)).requestFocus();
        } else if (!firstFocusDone && !show.isEmpty() && (idx == 0 || data.get(0).isEmpty())) {
            // start on the first event; if events haven't arrived, on whatever row did
            firstFocusDone = true;
            strip.getChildAt(0).requestFocus();
        }
        if (heroItem == null && !show.isEmpty() && idx == 0) showHero(show.get(0));
    }

    private FrameLayout baseCard(int w, int h, final int row, final Parsers.Item it) {
        return baseCard(w, h, row, it, null);
    }

    private FrameLayout baseCard(int w, int h, final int row, final Parsers.Item it, final FrameLayout ringOn) {
        final FrameLayout c = new FrameLayout(this);
        c.setFocusable(true);
        c.setClipToOutline(true);
        final GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(px(8));
        c.setBackground(bg);
        final GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(px(8));
        ring.setStroke(px(4), TEXT);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.rightMargin = px(22);
        c.setLayoutParams(lp);
        c.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            public void onFocusChange(View v, boolean f) {
                v.animate().scaleX(f ? 1.09f : 1f).scaleY(f ? 1.09f : 1f)
                        .translationZ(f ? px(24) : 0).setDuration(180)
                        .setInterpolator(new DecelerateInterpolator()).start();
                (ringOn != null ? ringOn : c).setForeground(f ? ring : null);
                if (f) {
                    lastFocused = v;
                    scrollToRow(row);
                    if (it != null) showHeroSoon(it);
                }
            }
        });
        if (it != null) c.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { openDetail(it); }
        });
        return c;
    }

    private void scrollToRow(int row) {
        int y = rowView[row].getTop();
        if (rowsScroll.getScrollY() != y) rowsScroll.smoothScrollTo(0, y);
    }

    private View messageCard(String msg, int row) {
        FrameLayout c = baseCard(px(620), px(200), row, null);
        TextView t = text(24, MUTED, false);
        t.setText(msg);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(30), 0, px(30), 0);
        c.addView(t, new FrameLayout.LayoutParams(-1, -1));
        return c;
    }

    private View eventCard(Parsers.Item it, boolean next) {
        int w = px(420), h = px(236);
        FrameLayout c = baseCard(w, h, 0, it);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        c.addView(img, new FrameLayout.LayoutParams(-1, -1));
        ImageLoader.into(img, it.image, 640);

        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0x22000000, 0xE6000000}));
        c.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(px(20), 0, px(20), px(16));
        TextView title = text(28, TEXT, true);
        title.setText(it.title);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        txt.addView(title);
        TextView date = text(21, 0xFFDDDDDD, false);
        date.setText(Parsers.dateLabel(it) + (it.time.isEmpty() ? "" : "  ·  " + shortTime(it.time)));
        date.setSingleLine(true);
        date.setEllipsize(TextUtils.TruncateAt.END);
        date.setPadding(0, px(8), 0, 0);
        txt.addView(date);
        c.addView(txt, flp(-1, -2, Gravity.BOTTOM));

        if (!it.subtitle.isEmpty()) c.addView(tag(it.subtitle.toUpperCase(Locale.ENGLISH), 0xCC000000, TEXT),
                corner(Gravity.TOP | Gravity.LEFT));
        if (next) c.addView(tag(Parsers.relative(it, System.currentTimeMillis()).toUpperCase(Locale.ENGLISH), RED, TEXT),
                corner(Gravity.TOP | Gravity.RIGHT));
        return c;
    }

    private View movieCard(Parsers.Item it, boolean next) {
        int w = px(250), h = px(375);
        FrameLayout c = baseCard(w, h, 1, it);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        c.addView(img, new FrameLayout.LayoutParams(-1, -1));
        ImageLoader.into(img, it.image, 400);

        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0x00000000, 0xF0000000}));
        c.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout txt = new LinearLayout(this);
        txt.setOrientation(LinearLayout.VERTICAL);
        txt.setPadding(px(16), 0, px(16), px(14));
        TextView title = text(24, TEXT, true);
        title.setText(it.title);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        txt.addView(title);
        TextView date = text(19, 0xFFDDDDDD, false);
        date.setText(Parsers.dateLabel(it) + "  ·  " + shortTime(it.time));
        date.setPadding(0, px(6), 0, 0);
        txt.addView(date);
        c.addView(txt, flp(-1, -2, Gravity.BOTTOM));
        if (next) c.addView(tag("NEXT SCREENING", RED, TEXT), corner(Gravity.TOP | Gravity.LEFT));
        return c;
    }

    private View newsCard(Parsers.Item it, int rank) {
        int numW = px(150), w = px(380), h = px(236);
        FrameLayout tile = new FrameLayout(this);
        FrameLayout c = baseCard(numW + w, h, 2, it, tile);
        c.setBackground(null);
        c.setClipToOutline(false);

        RankView num = new RankView(this, String.valueOf(rank), px(270));
        c.addView(num, flp(numW + px(40), -1, Gravity.LEFT));

        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{sourceColor(it.subtitle), 0xFF181818});
        g.setCornerRadius(px(8));
        tile.setBackground(g);
        tile.setPadding(px(22), px(20), px(22), px(18));

        TextView src = text(18, TEXT, true);
        src.setText(it.subtitle.toUpperCase(Locale.ENGLISH));
        src.setLetterSpacing(0.15f);
        tile.addView(src, flp(-1, -2, Gravity.TOP));

        TextView head = text(25, TEXT, true);
        head.setText(it.title);
        head.setMaxLines(4);
        head.setEllipsize(TextUtils.TruncateAt.END);
        head.setLineSpacing(px(4), 1f);
        FrameLayout.LayoutParams hp = flp(-1, -2, Gravity.TOP);
        hp.topMargin = px(36);
        tile.addView(head, hp);

        TextView when = text(18, 0xFFCCCCCC, false);
        when.setText(Parsers.ago(it.start, System.currentTimeMillis()));
        tile.addView(when, flp(-2, -2, Gravity.BOTTOM | Gravity.LEFT));

        FrameLayout.LayoutParams tp = flp(w, -1, Gravity.RIGHT);
        c.addView(tile, tp);
        return c;
    }

    private TextView tag(String s, int bg, int fg) {
        TextView t = text(15, fg, true);
        t.setText(s);
        t.setLetterSpacing(0.12f);
        t.setPadding(px(10), px(6), px(10), px(6));
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(px(4));
        t.setBackground(d);
        return t;
    }

    private FrameLayout.LayoutParams corner(int gravity) {
        FrameLayout.LayoutParams p = flp(-2, -2, gravity);
        p.setMargins(px(12), px(12), px(12), px(12));
        return p;
    }

    static int sourceColor(String s) {
        String k = s == null ? "" : s.toLowerCase(Locale.ROOT);
        if (k.contains("wam")) return 0xFF0B3D6E;
        if (k.contains("media office")) return 0xFF7A1F2B;
        if (k.contains("dmcc") || k.contains("jlt")) return 0xFF0E5E5A;
        if (k.contains("rta")) return 0xFFA0461B;
        if (k.contains("police")) return 0xFF1F5130;
        return 0xFF3A3A6A;
    }

    static String shortTime(String t) {
        if (t == null) return "";
        String s = t.replaceFirst("(?i)^(every |daily, |saturdays?, |sundays?, )", "");
        return s.length() > 22 ? s.substring(0, 22).trim() + "…" : s;
    }

    /** Large outlined rank numeral for the news row. */
    static class RankView extends View {
        final String n;
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        RankView(Context c, String n, float size) {
            super(c);
            this.n = n;
            Typeface tf = Typeface.create("sans-serif-black", Typeface.BOLD);
            for (Paint p : new Paint[]{stroke, fill}) { p.setTextSize(size); p.setTypeface(tf); }
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(size / 40f);
            stroke.setColor(0xFF8C8C8C);
            fill.setColor(0xFF141414);
        }
        @Override protected void onDraw(Canvas c) {
            float y = getHeight() + stroke.getTextSize() * 0.12f;
            c.drawText(n, 0, y, fill);
            c.drawText(n, 0, y, stroke);
        }
    }

    // ------------------------------------------------------------------ hero

    private Parsers.Item pendingHero;
    private final Runnable heroSwap = new Runnable() {
        public void run() { if (pendingHero != null) showHero(pendingHero); }
    };

    private void showHeroSoon(Parsers.Item it) {
        pendingHero = it;
        ui.removeCallbacks(heroSwap);
        ui.postDelayed(heroSwap, heroItem == null ? 0 : 220);
    }

    private void showHero(final Parsers.Item it) {
        if (it == heroItem) return;
        heroItem = it;
        long now = System.currentTimeMillis();
        boolean news = "news".equals(it.kind);
        boolean movie = "movie".equals(it.kind);

        heroKind.setText(news ? "NEWS  ·  " + it.subtitle.toUpperCase(Locale.ENGLISH)
                : movie ? "CINEMA UNDER THE STARS" : "EVENT" + (it.subtitle.isEmpty() ? "" : "  ·  " + it.subtitle.toUpperCase(Locale.ENGLISH)));
        heroTitle.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(news ? 52 : it.title.length() > 22 ? 64 : 80));
        heroTitle.setMaxLines(news ? 3 : 2);
        heroTitle.setText(it.title);
        heroRel.setText(news ? Parsers.ago(it.start, now) : Parsers.relative(it, now));
        heroDate.setText(news ? "Official source" : Parsers.dateLabel(it) + (it.time.isEmpty() ? "" : "  ·  " + (movie ? shortTime(it.time) : it.time)));
        String extra = news ? it.subtitle : it.price.contains("·") ? it.price.substring(0, it.price.indexOf('·')).trim() : it.price;
        heroExtra.setText(extra);
        heroExtra.setVisibility(extra.isEmpty() ? View.GONE : View.VISIBLE);
        heroDesc.setText(news ? "Press OK for the full story link — scan the QR code with your phone."
                : movie ? "Open-air screening on the lawn. Bring a blanket, or grab a beanbag and popcorn for AED 30."
                : it.desc);
        heroVenue.setText(news ? "" : it.venue.isEmpty() ? "" : "📍  " + it.venue);

        heroInfo.setAlpha(0f);
        heroInfo.setTranslationY(px(18));
        heroInfo.animate().alpha(1f).translationY(0).setDuration(380).setInterpolator(new DecelerateInterpolator()).start();

        if (movie) {
            heroPoster.setVisibility(View.VISIBLE);
            heroPoster.setImageDrawable(null);
            ImageLoader.into(heroPoster, it.image, 400);
            heroPoster.setTranslationX(px(40));
            heroPoster.animate().translationX(0).setDuration(450).start();
        } else {
            heroPoster.setVisibility(View.GONE);
        }

        if (news) {
            GradientDrawable art = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{BG, sourceColor(it.subtitle), 0xFF000000});
            hero.animate().cancel();
            hero.setImageDrawable(art);
            fadeHeroIn();
            return;
        }
        final String url = movie ? Repo.CINEMA_BACKDROP : it.image;
        Bitmap hit = ImageLoader.cached(url, 1400);
        if (hit != null) { hero.setImageBitmap(hit); fadeHeroIn(); return; }
        hero.animate().alpha(0.25f).setDuration(150).start();
        ImageLoader.load(url, 1400, new ImageLoader.Callback() {
            public void onLoaded(Bitmap b) {
                if (heroItem != it) return;
                if (b != null) hero.setImageBitmap(b);
                fadeHeroIn();
            }
        });
    }

    /** Fade in, then a slow Ken Burns push so the screen never feels static. */
    private void fadeHeroIn() {
        hero.animate().cancel();
        hero.setScaleX(1f);
        hero.setScaleY(1f);
        hero.setPivotX(hero.getWidth() * 0.7f);
        hero.setPivotY(hero.getHeight() * 0.4f);
        hero.setAlpha(0f);
        hero.animate().alpha(1f).setDuration(500).withEndAction(new Runnable() {
            public void run() {
                hero.animate().scaleX(1.08f).scaleY(1.08f).setDuration(16000)
                        .setInterpolator(new LinearInterpolator()).start();
            }
        }).start();
    }

    // ------------------------------------------------------------------ detail (OK)

    private void openDetail(Parsers.Item it) {
        detail.removeAllViews();
        detail.setBackground(new ColorDrawable(0xF0101010));
        long now = System.currentTimeMillis();
        boolean news = "news".equals(it.kind);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        TextView kind = text(22, RED, true);
        kind.setLetterSpacing(0.25f);
        kind.setText(heroKind.getText());
        box.addView(kind);
        TextView title = text(news ? 50 : 70, TEXT, true);
        title.setText(it.title);
        title.setPadding(0, px(16), 0, px(22));
        box.addView(title);
        addLine(box, news ? Parsers.ago(it.start, now) : Parsers.relative(it, now), GREEN, true);
        if (!news) {
            addLine(box, "📅  " + Parsers.dateLabel(it), TEXT, false);
            if (!it.time.isEmpty()) addLine(box, "🕒  " + it.time, TEXT, false);
            if (!it.venue.isEmpty()) addLine(box, "📍  " + it.venue, TEXT, false);
            if (!it.price.isEmpty()) addLine(box, "🎟  " + it.price, TEXT, false);
            if (!it.desc.isEmpty()) addLine(box, it.desc, 0xFFD0D0D0, false);
        } else {
            addLine(box, "Source: " + it.subtitle, TEXT, false);
        }
        TextView hint = text(20, DIM, false);
        hint.setText("Press BACK to return\n\nmyJLT " + BuildConfig.VERSION + " · Unofficial community app · not affiliated with DMCC or JLT");
        hint.setPadding(0, px(40), 0, 0);
        box.addView(hint);
        FrameLayout.LayoutParams bp = flp(px(1050), -2, Gravity.CENTER_VERTICAL | Gravity.LEFT);
        bp.leftMargin = px(110);
        detail.addView(box, bp);

        LinearLayout qrBox = new LinearLayout(this);
        qrBox.setOrientation(LinearLayout.VERTICAL);
        qrBox.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable w = new GradientDrawable();
        w.setColor(0xFFFFFFFF);
        w.setCornerRadius(px(16));
        qrBox.setBackground(w);
        qrBox.setPadding(px(30), px(30), px(30), px(26));
        ImageView qr = new ImageView(this);
        qr.setImageBitmap(qr(it.link, px(380)));
        qrBox.addView(qr, new LinearLayout.LayoutParams(px(380), px(380)));
        TextView cap = text(22, 0xFF111111, true);
        cap.setText("Scan to open on your phone");
        cap.setPadding(0, px(18), 0, 0);
        qrBox.addView(cap);
        FrameLayout.LayoutParams qp = flp(-2, -2, Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        qp.rightMargin = px(140);
        detail.addView(qrBox, qp);

        detail.setVisibility(View.VISIBLE);
        detail.setAlpha(0f);
        detail.animate().alpha(1f).setDuration(220).start();
        detail.setFocusable(true);
        detail.requestFocus();
    }

    private void addLine(LinearLayout box, String s, int color, boolean bold) {
        TextView t = text(28, color, bold);
        t.setText(s);
        t.setLineSpacing(px(6), 1f);
        t.setPadding(0, px(10), 0, 0);
        box.addView(t);
    }

    private void closeDetail() {
        detail.animate().alpha(0f).setDuration(160).withEndAction(new Runnable() {
            public void run() { detail.setVisibility(View.GONE); }
        }).start();
        if (lastFocused != null) lastFocused.requestFocus();
    }

    static Bitmap qr(String text, int size) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.MARGIN, 0);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            BitMatrix m = new QRCodeWriter().encode(text == null || text.isEmpty() ? "https://jlt.ae" : text,
                    BarcodeFormat.QR_CODE, size, size, hints);
            int[] px = new int[size * size];
            for (int y = 0; y < size; y++) for (int x = 0; x < size; x++)
                px[y * size + x] = m.get(x, y) ? Color.BLACK : Color.WHITE;
            return Bitmap.createBitmap(px, size, size, Bitmap.Config.RGB_565);
        } catch (Exception e) {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.RGB_565);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (detail.getVisibility() == View.VISIBLE && e.getAction() == KeyEvent.ACTION_DOWN) {
            int k = e.getKeyCode();
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE || k == KeyEvent.KEYCODE_DPAD_CENTER
                    || k == KeyEvent.KEYCODE_ENTER) {
                closeDetail();
            }
            return true;  // swallow D-pad while the detail is open
        }
        if (detail.getVisibility() == View.VISIBLE) return true;
        return super.dispatchKeyEvent(e);
    }
}
