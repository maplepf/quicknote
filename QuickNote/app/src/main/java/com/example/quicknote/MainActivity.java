package com.example.quicknote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** 便签首页：搜索 + 两列瀑布流卡片，点击打开，长按删除。 */
public class MainActivity extends Activity {
    static final int INK = 0xFF2B2B2B;
    static final int SUB = 0xFF9A968E;
    static final int ACCENT = 0xFFF5A623;
    static final int BG = 0xFFF3F1EC;

    static class Note {
        File f;
        String text = "";
        String img;
        long time;
    }

    private final ArrayList<Note> notes = new ArrayList<>();
    private LinearLayout colL, colR;
    private TextView count, empty;
    private EditText search;

    // ---------- 存储工具 ----------

    static File notesDir(Context c) {
        File d = new File(c.getFilesDir(), "notes");
        d.mkdirs();
        return d;
    }

    static File imgDir(Context c) {
        File d = new File(c.getFilesDir(), "img");
        d.mkdirs();
        return d;
    }

    static String read(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    /** 删除便签及其中的图片文件。 */
    static void deleteNote(File f) {
        try {
            JSONArray a = new JSONObject(read(f)).optJSONArray("s");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONArray s = a.getJSONArray(i);
                    if (s.getInt(0) == 5) new File(s.getString(3)).delete();
                }
            }
        } catch (Exception ignored) {
        }
        f.delete();
    }

    static String fmt(long t) {
        Calendar n = Calendar.getInstance();
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(t);
        String p;
        if (n.get(Calendar.YEAR) != c.get(Calendar.YEAR)) p = "yyyy年M月d日";
        else if (n.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR)) p = "今天 HH:mm";
        else p = "M月d日 HH:mm";
        return new SimpleDateFormat(p, Locale.CHINA).format(new Date(t));
    }

    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    // ---------- 界面 ----------

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setFocusableInTouchMode(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);

        TextView title = new TextView(this);
        title.setText("便签");
        title.setTextSize(32);
        title.setTextColor(INK);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setPadding(dp(22), dp(14), dp(22), 0);
        content.addView(title);

        count = new TextView(this);
        count.setTextSize(12);
        count.setTextColor(SUB);
        count.setPadding(dp(22), dp(2), dp(22), dp(10));
        content.addView(count);

        search = new EditText(this);
        search.setHint("搜索便签");
        search.setHintTextColor(SUB);
        search.setTextColor(INK);
        search.setTextSize(14);
        search.setSingleLine();
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setPadding(dp(18), 0, dp(18), 0);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(0xFFE8E4DA);
        sbg.setCornerRadius(dp(22));
        search.setBackground(sbg);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int c, int d) {
            }

            public void onTextChanged(CharSequence s, int a, int c, int d) {
            }

            public void afterTextChanged(Editable e) {
                render();
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, dp(42));
        slp.setMargins(dp(16), 0, dp(16), dp(8));
        content.addView(search, slp);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(11), dp(4), dp(11), dp(110));
        colL = new LinearLayout(this);
        colL.setOrientation(LinearLayout.VERTICAL);
        colR = new LinearLayout(this);
        colR.setOrientation(LinearLayout.VERTICAL);
        row.addView(colL, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(colR, new LinearLayout.LayoutParams(0, -2, 1f));
        sv.addView(row);
        content.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        root.addView(content, new FrameLayout.LayoutParams(-1, -1));

        empty = new TextView(this);
        empty.setTextColor(SUB);
        empty.setTextSize(15);
        empty.setGravity(Gravity.CENTER);
        empty.setLineSpacing(dp(4), 1f);
        root.addView(empty, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        TextView fab = new TextView(this);
        fab.setText("+");
        fab.setTextSize(34);
        fab.setTextColor(0xFFFFFFFF);
        fab.setGravity(Gravity.CENTER);
        fab.setIncludeFontPadding(false);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(ACCENT);
        fab.setBackground(oval);
        fab.setElevation(dp(6));
        fab.setOnClickListener(v -> open(null));
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(dp(58), dp(58),
                Gravity.BOTTOM | Gravity.END);
        flp.setMargins(0, 0, dp(22), dp(26));
        root.addView(fab, flp);

        setContentView(root);
        root.requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
        render();
    }

    private void open(File f) {
        Intent i = new Intent(this, EditActivity.class);
        if (f != null) i.putExtra("file", f.getAbsolutePath());
        startActivity(i);
    }

    private void load() {
        notes.clear();
        File[] fs = notesDir(this).listFiles();
        if (fs == null) return;
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (File f : fs) {
            Note n = new Note();
            n.f = f;
            n.time = f.lastModified();
            try {
                JSONObject o = new JSONObject(read(f));
                n.text = o.optString("t", "");
                JSONArray a = o.optJSONArray("s");
                if (a != null) {
                    for (int i = 0; i < a.length(); i++) {
                        JSONArray s = a.getJSONArray(i);
                        if (s.getInt(0) == 5) {
                            n.img = s.getString(3);
                            break;
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            notes.add(n);
        }
    }

    private void render() {
        colL.removeAllViews();
        colR.removeAllViews();
        String q = search.getText().toString().trim().toLowerCase();
        int wl = 0, wr = 0, shown = 0;
        for (Note n : notes) {
            if (!q.isEmpty() && !n.text.toLowerCase().contains(q)) continue;
            View c = card(n);
            int w = weight(n);
            if (wl <= wr) {
                colL.addView(c);
                wl += w;
            } else {
                colR.addView(c);
                wr += w;
            }
            shown++;
        }
        count.setText(notes.size() + " 条便签");
        empty.setText(q.isEmpty() ? "还没有便签\n点右下角 + 开始记录" : "没有找到相关便签");
        empty.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
    }

    private int weight(Note n) {
        String t = n.text.replace("￼", "").trim();
        return 4 + (n.img != null ? 7 : 0) + Math.min(7, t.length() / 14 + 1);
    }

    private Bitmap thumb(String path) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = 4;
        return BitmapFactory.decodeFile(path, o);
    }

    private View card(final Note n) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFFFFFFFF);
        bg.setCornerRadius(dp(14));
        bg.setStroke(1, 0xFFEAE5DA);
        c.setBackground(bg);
        final int r = dp(14);
        c.setClipToOutline(true);
        c.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), r);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(5), dp(5), dp(5), dp(5));
        c.setLayoutParams(lp);

        if (n.img != null) {
            Bitmap bm = thumb(n.img);
            if (bm != null) {
                ImageView iv = new ImageView(this);
                iv.setImageBitmap(bm);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                c.addView(iv, new LinearLayout.LayoutParams(-1, dp(120)));
            }
        }

        String clean = n.text.replace("￼", "").trim();
        String head = clean, body = "";
        int i = clean.indexOf('\n');
        if (i >= 0) {
            head = clean.substring(0, i).trim();
            body = clean.substring(i + 1).trim();
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(12), dp(14), dp(12));

        if (!head.isEmpty()) {
            TextView t = new TextView(this);
            t.setText(head);
            t.setTextSize(15);
            t.setTextColor(INK);
            t.setTypeface(null, android.graphics.Typeface.BOLD);
            t.setMaxLines(2);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            box.addView(t);
        }
        if (!body.isEmpty()) {
            TextView t = new TextView(this);
            t.setText(body);
            t.setTextSize(13);
            t.setTextColor(0xFF6B675F);
            t.setLineSpacing(dp(2), 1f);
            t.setMaxLines(5);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(0, dp(4), 0, 0);
            box.addView(t);
        }
        TextView d = new TextView(this);
        d.setText(fmt(n.time));
        d.setTextSize(11);
        d.setTextColor(0xFFB9B4A8);
        d.setPadding(0, dp(8), 0, 0);
        box.addView(d);
        c.addView(box);

        c.setOnClickListener(v -> open(n.f));
        c.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setMessage("删除这条便签？")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("删除", (dg, w) -> {
                        deleteNote(n.f);
                        load();
                        render();
                    })
                    .show();
            return true;
        });
        return c;
    }
}
