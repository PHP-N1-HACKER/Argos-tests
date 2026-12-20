package uz.argos.channelapp;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends AppCompatActivity {

    private static final String CHANNEL = "ARGOSTEST";
    private static final String FEED_URL = "https://t.me/s/" + CHANNEL;
    private static final String BOT_URL = "https://t.me/Testmantiqargos_bot";
    private static final String SITE_URL = "https://vacancy.argos.uz";

    private static final Pattern P_ID = Pattern.compile("data-post=\"[^\"/]+/(\\d+)\"");
    private static final Pattern P_TEXT = Pattern.compile(
            "<div class=\"tgme_widget_message_text[^\"]*\"[^>]*>(.*?)</div>", Pattern.DOTALL);
    // A) variant, B. variant, A: variant (lotin yoki kirill harflari)
    private static final Pattern P_OPT = Pattern.compile(
            "^([A-Ea-e\u0410\u0411\u0412\u0413\u0414\u0430\u0431\u0432\u0433\u0434])\\s*[\\)\\.:]\\s*(.+)$");
    // Javob: B  /  To'g'ri javob - C  /  Answer: A
    private static final Pattern P_KEY = Pattern.compile(
            "(?iu)(?:to['\u2019`]?g['\u2019`]?ri\\s+javob|javob|\u0436\u0430\u0432\u043e\u0431|\u043e\u0442\u0432\u0435\u0442|answer)"
                    + "\\s*[:\\-\u2013\u2014]?\\s*([A-Ea-e\u0410\u0411\u0412\u0413\u0414\u0430\u0431\u0432\u0433\u0434])(?![\\p{L}])");

    private static class Post {
        long id;
        String text;
        String question;
        List<String> options = new ArrayList<>();
        int correct = -1;
        boolean isQuiz;
    }

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private LinearLayout feed;
    private ProgressBar progress;
    private TextView status;
    private Button btnMore;
    private long oldestId = Long.MAX_VALUE;
    private boolean loading = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        feed = findViewById(R.id.feed);
        progress = findViewById(R.id.progress);
        status = findViewById(R.id.status);
        btnMore = findViewById(R.id.btnMore);

        findViewById(R.id.btnRefresh).setOnClickListener(v -> load(false));
        btnMore.setOnClickListener(v -> load(true));
        findViewById(R.id.btnTelegram).setOnClickListener(v -> openTelegramChannel());
        findViewById(R.id.btnBot).setOnClickListener(v -> openExternal(Uri.parse(BOT_URL)));
        findViewById(R.id.btnSite).setOnClickListener(v -> openExternal(Uri.parse(SITE_URL)));

        load(false);
    }

    // ---------- yuklash ----------

    private void load(final boolean older) {
        if (loading) return;
        loading = true;
        progress.setVisibility(View.VISIBLE);
        status.setVisibility(View.GONE);
        final String url = older ? FEED_URL + "?before=" + oldestId : FEED_URL;

        io.execute(() -> {
            List<Post> posts = null;
            try {
                posts = parse(download(url));
            } catch (Exception ignored) {
            }
            final List<Post> result = posts;
            ui.post(() -> {
                loading = false;
                progress.setVisibility(View.GONE);
                if (result == null) {
                    status.setText(R.string.loading_error);
                    status.setVisibility(View.VISIBLE);
                    return;
                }
                if (!older) {
                    feed.removeAllViews();
                    oldestId = Long.MAX_VALUE;
                }
                for (Post p : result) {
                    feed.addView(buildCard(p));
                    if (p.id < oldestId) oldestId = p.id;
                }
                btnMore.setVisibility(result.isEmpty() || oldestId <= 1 ? View.GONE : View.VISIBLE);
            });
        });
    }

    private static String download(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 10) ArgosChannelApp");
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    // ---------- tahlil ----------

    private static List<Post> parse(String html) {
        List<Post> list = new ArrayList<>();
        String[] chunks = html.split("tgme_widget_message_wrap");
        for (int i = 1; i < chunks.length; i++) {
            String ch = chunks[i];
            Matcher mi = P_ID.matcher(ch);
            Matcher mt = P_TEXT.matcher(ch);
            if (!mi.find() || !mt.find()) continue;

            String raw = mt.group(1).replaceAll("(?i)<br\\s*/?>", "\n");
            String text = Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY).toString().trim();
            if (text.isEmpty()) continue;

            Post p = new Post();
            p.id = Long.parseLong(mi.group(1));
            p.text = text;
            analyze(p);
            list.add(p);
        }
        Collections.reverse(list); // yangisi birinchi
        return list;
    }

    private static int letterIndex(char ch) {
        char u = Character.toUpperCase(ch);
        if (u >= 'A' && u <= 'E') return u - 'A';
        switch (u) {
            case '\u0410': return 0;
            case '\u0411': return 1;
            case '\u0412': return 2;
            case '\u0413': return 3;
            case '\u0414': return 4;
            default: return -1;
        }
    }

    private static void analyze(Post p) {
        StringBuilder q = new StringBuilder();
        boolean inOptions = false;
        int markedCorrect = -1;
        for (String line : p.text.split("\n")) {
            String t = line.trim();
            boolean mark = t.contains("\u2705") || t.contains("\u2714");
            t = t.replace("\u2705", "").replace("\u2714\uFE0F", "").replace("\u2714", "").trim();
            Matcher m = P_OPT.matcher(t);
            if (m.matches()) {
                inOptions = true;
                p.options.add(m.group(2).trim());
                if (mark) markedCorrect = p.options.size() - 1;
            } else if (!inOptions && !t.isEmpty()) {
                if (q.length() > 0) q.append("\n");
                q.append(t);
            }
        }
        if (p.options.size() >= 2 && q.length() > 0) {
            p.isQuiz = true;
            p.question = q.toString();
            p.correct = markedCorrect;
            Matcher k = P_KEY.matcher(p.text);
            if (k.find()) {
                int idx = letterIndex(k.group(1).charAt(0));
                if (idx >= 0 && idx < p.options.size()) p.correct = idx;
            }
        }
    }

    // ---------- ko'rinish ----------

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable bg(int fill, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(10));
        d.setStroke(dp(1), stroke);
        return d;
    }

    private View buildCard(final Post p) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(bg(Color.WHITE, Color.parseColor("#E0E6EB")));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);

        TextView head = new TextView(this);
        head.setText("#" + p.id);
        head.setTextSize(12);
        head.setTextColor(Color.parseColor("#7A8894"));
        card.addView(head);

        TextView body = new TextView(this);
        body.setText(p.isQuiz ? p.question : p.text);
        body.setTextSize(15);
        body.setTextColor(Color.parseColor("#1D2730"));
        body.setTextIsSelectable(true);
        body.setPadding(0, dp(4), 0, dp(4));
        if (p.isQuiz) body.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(body);

        if (!p.isQuiz) return card;

        final List<TextView> views = new ArrayList<>();
        final boolean[] answered = new boolean[1];
        final TextView result = new TextView(this);
        result.setPadding(0, dp(8), 0, 0);
        result.setTextSize(14);
        result.setVisibility(View.GONE);

        for (int i = 0; i < p.options.size(); i++) {
            final int idx = i;
            TextView o = new TextView(this);
            o.setText((char) ('A' + i) + ") " + p.options.get(i));
            o.setTextSize(15);
            o.setTextColor(Color.parseColor("#1D2730"));
            o.setPadding(dp(12), dp(10), dp(12), dp(10));
            o.setBackground(bg(Color.parseColor("#F3F6F9"), Color.parseColor("#D5DCE2")));
            LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            olp.topMargin = dp(6);
            o.setLayoutParams(olp);
            o.setOnClickListener(v -> {
                if (answered[0]) return;
                answered[0] = true;
                if (p.correct >= 0) {
                    boolean ok = idx == p.correct;
                    views.get(p.correct).setBackground(bg(Color.parseColor("#DFF5E3"), Color.parseColor("#2E9E4F")));
                    if (!ok) {
                        views.get(idx).setBackground(bg(Color.parseColor("#FBE0E0"), Color.parseColor("#D33B3B")));
                    }
                    result.setText(ok ? "To'g'ri \u2705" : "Noto'g'ri \u274C  To'g'ri javob: "
                            + (char) ('A' + p.correct));
                    result.setTextColor(Color.parseColor(ok ? "#2E9E4F" : "#D33B3B"));
                } else {
                    views.get(idx).setBackground(bg(Color.parseColor("#DCEFFA"), Color.parseColor("#229ED9")));
                    result.setText("Javobingiz qabul qilindi. Bu postda to'g'ri javob ko'rsatilmagan.");
                    result.setTextColor(Color.parseColor("#5B6B78"));
                }
                result.setVisibility(View.VISIBLE);
            });
            views.add(o);
            card.addView(o);
        }
        card.addView(result);
        return card;
    }

    // ---------- tashqi havolalar ----------

    private void openTelegramChannel() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?domain=" + CHANNEL)));
        } catch (ActivityNotFoundException e) {
            openExternal(Uri.parse("https://t.me/" + CHANNEL));
        }
    }

    private void openExternal(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.no_app, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }
}
