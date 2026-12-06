package com.example.quicknote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Date;
import java.util.HashSet;

/**
 * 横线纸风格的编辑页：加粗/斜体/下划线/字号/颜色/插入图片，自动保存。
 * 存储格式为 JSON：{"t":纯文本,"s":[[类型,起,止,值],...]}
 * 类型：0 粗体 1 斜体 2 下划线 3 字号(sp) 4 颜色 5 图片(值=文件路径)
 */
public class EditActivity extends Activity {
    private static final int REQ_IMG = 1;
    private static final int FL = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
    private static final int DEFAULT_SIZE = 17;
    private static final int PAPER = 0xFFFFFDF7;
    private static final int LINE = 0xFFEFE8D6;
    private static final int INK = 0xFF2B2B2B;

    private EditText et;
    private File file;
    private boolean deleted;

    /** 带横线的输入框，像一张信纸。 */
    private class Lined extends EditText {
        private final Paint p = new Paint();

        Lined(Context c) {
            super(c);
            p.setColor(LINE);
            p.setStrokeWidth(Math.max(1, dp(1)));
        }

        @Override
        protected void onDraw(Canvas cv) {
            if (getLayout() != null) {
                int off = dp(5);
                int left = getPaddingLeft();
                int right = getWidth() - getPaddingRight();
                int y = 0;
                for (int i = 0; i < getLineCount(); i++) {
                    y = getLineBounds(i, null) + off;
                    cv.drawLine(left, y, right, y, p);
                }
                int lh = getLineHeight();
                int limit = getHeight() + getScrollY();
                while (y + lh < limit) {
                    y += lh;
                    cv.drawLine(left, y, right, y, p);
                }
            }
            super.onDraw(cv);
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        String path = b != null ? b.getString("file") : null;
        if (path == null) path = getIntent().getStringExtra("file");
        file = path != null ? new File(path)
                : new File(MainActivity.notesDir(this), System.currentTimeMillis() + ".json");
        boolean isNew = !file.exists();

        getWindow().setStatusBarColor(PAPER);
        getWindow().setNavigationBarColor(0xFFFFFFFF);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | (isNew ? WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE : 0));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PAPER);

        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(6), dp(2), dp(6), 0);
        top.addView(label("‹", 32, INK, dp(14), v -> finish()));
        top.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        top.addView(label("分享", 15, 0xFF6B675F, dp(14), v -> share()));
        top.addView(label("删除", 15, 0xFFD9534F, dp(14), v -> confirmDelete()));
        root.addView(top, new LinearLayout.LayoutParams(-1, dp(48)));

        TextView date = new TextView(this);
        date.setTextSize(12);
        date.setTextColor(0xFFB9B4A8);
        date.setPadding(dp(22), dp(2), dp(22), dp(4));
        long t = isNew ? System.currentTimeMillis() : file.lastModified();
        date.setText(new java.text.SimpleDateFormat("yyyy年M月d日  HH:mm",
                java.util.Locale.CHINA).format(new Date(t)));
        root.addView(date);

        // 正文
        et = new Lined(this);
        et.setSaveEnabled(false);
        et.setBackground(null);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setTextSize(DEFAULT_SIZE);
        et.setTextColor(INK);
        et.setHint("写点什么…");
        et.setHintTextColor(0xFFC9C4B8);
        et.setLineSpacing(dp(8), 1f);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setPadding(dp(22), dp(4), dp(22), dp(12));
        root.addView(et, new LinearLayout.LayoutParams(-1, 0, 1f));

        // 底部工具栏
        View div = new View(this);
        div.setBackgroundColor(0xFFEEEAE0);
        root.addView(div, new LinearLayout.LayoutParams(-1, 1));

        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(0xFFFFFFFF);
        bar.addView(tool("B", Typeface.BOLD, INK, v -> toggle(0)), tp());
        bar.addView(tool("I", Typeface.ITALIC, INK, v -> toggle(1)), tp());
        TextView u = tool("U", Typeface.NORMAL, INK, v -> toggle(2));
        u.setPaintFlags(u.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG);
        bar.addView(u, tp());
        bar.addView(tool("A−", Typeface.NORMAL, INK, v -> changeSize(-2)), tp());
        bar.addView(tool("A+", Typeface.NORMAL, INK, v -> changeSize(2)), tp());
        bar.addView(tool("●", Typeface.NORMAL, MainActivity.ACCENT, v -> pickColor()), tp());
        bar.addView(tool("图片", Typeface.NORMAL, INK, v -> pickImage()), tp());
        root.addView(bar, new LinearLayout.LayoutParams(-1, dp(52)));

        setContentView(root);

        if (!isNew) load();
        et.requestFocus();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("file", file.getAbsolutePath());
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (!deleted) save();
    }

    // ---------- 小组件 ----------

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView label(String s, int sp, int color, int pad, View.OnClickListener l) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setPadding(pad, 0, pad, 0);
        t.setOnClickListener(l);
        return t;
    }

    private TextView tool(String s, int style, int color, View.OnClickListener l) {
        TextView t = label(s, 17, color, 0, l);
        t.setTypeface(null, style);
        return t;
    }

    private LinearLayout.LayoutParams tp() {
        return new LinearLayout.LayoutParams(0, -1, 1f);
    }

    // ---------- 文字样式 ----------

    private int kindOf(Object o) {
        if (o instanceof StyleSpan) {
            int st = ((StyleSpan) o).getStyle();
            return st == Typeface.BOLD ? 0 : st == Typeface.ITALIC ? 1 : -1;
        }
        if (o instanceof UnderlineSpan) return 2;
        if (o instanceof AbsoluteSizeSpan) return 3;
        if (o instanceof ForegroundColorSpan) return 4;
        return -1;
    }

    private int valOf(Object o) {
        if (o instanceof AbsoluteSizeSpan) return ((AbsoluteSizeSpan) o).getSize();
        if (o instanceof ForegroundColorSpan) return ((ForegroundColorSpan) o).getForegroundColor();
        return 0;
    }

    private Object make(int k, int v) {
        switch (k) {
            case 0: return new StyleSpan(Typeface.BOLD);
            case 1: return new StyleSpan(Typeface.ITALIC);
            case 2: return new UnderlineSpan();
            case 3: return new AbsoluteSizeSpan(v, true);
            default: return new ForegroundColorSpan(v);
        }
    }

    /** 清除选区内某类样式，选区外的部分保留。 */
    private void clear(int k, int s, int e) {
        Editable ed = et.getText();
        for (Object o : ed.getSpans(s, e, Object.class)) {
            if (kindOf(o) != k) continue;
            int a = ed.getSpanStart(o), z = ed.getSpanEnd(o), v = valOf(o);
            ed.removeSpan(o);
            if (a < s) ed.setSpan(make(k, v), a, s, FL);
            if (z > e) ed.setSpan(make(k, v), e, z, FL);
        }
    }

    private boolean covered(int k, int s, int e) {
        Editable ed = et.getText();
        for (Object o : ed.getSpans(s, e, Object.class)) {
            if (kindOf(o) == k && ed.getSpanStart(o) <= s && ed.getSpanEnd(o) >= e) return true;
        }
        return false;
    }

    private int[] sel() {
        int a = et.getSelectionStart(), b = et.getSelectionEnd();
        int s = Math.min(a, b), e = Math.max(a, b);
        if (s < 0 || s == e) {
            Toast.makeText(this, "请先选中文字", Toast.LENGTH_SHORT).show();
            return null;
        }
        return new int[]{s, e};
    }

    private void toggle(int k) {
        int[] r = sel();
        if (r == null) return;
        boolean had = covered(k, r[0], r[1]);
        clear(k, r[0], r[1]);
        if (!had) et.getText().setSpan(make(k, 0), r[0], r[1], FL);
    }

    private void changeSize(int delta) {
        int[] r = sel();
        if (r == null) return;
        Editable ed = et.getText();
        int cur = DEFAULT_SIZE;
        for (Object o : ed.getSpans(r[0], r[0] + 1, Object.class)) {
            if (kindOf(o) == 3 && ed.getSpanStart(o) <= r[0]) cur = valOf(o);
        }
        int size = Math.max(10, Math.min(60, cur + delta));
        clear(3, r[0], r[1]);
        ed.setSpan(new AbsoluteSizeSpan(size, true), r[0], r[1], FL);
    }

    private void pickColor() {
        final int[] r = sel();
        if (r == null) return;
        final int[] cols = {0, 0xFFD32F2F, 0xFFF57C00, 0xFF2E9E5B, 0xFF1976D2, 0xFF7B1FA2, 0xFF8A8478};
        final AlertDialog[] dlg = new AlertDialog[1];
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER);
        row.setPadding(dp(12), dp(22), dp(12), dp(14));
        for (final int col : cols) {
            View v = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(col == 0 ? 0xFFFFFFFF : col);
            if (col == 0) g.setStroke(dp(2), 0xFFCCCCCC);
            v.setBackground(g);
            v.setOnClickListener(x -> {
                clear(4, r[0], r[1]);
                if (col != 0) {
                    et.getText().setSpan(new ForegroundColorSpan(col), r[0], r[1], FL);
                }
                dlg[0].dismiss();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(30), dp(30));
            lp.setMargins(dp(4), 0, dp(4), 0);
            row.addView(v, lp);
        }
        dlg[0] = new AlertDialog.Builder(this).setView(row).create();
        dlg[0].show();
    }

    // ---------- 分享 / 删除 ----------

    private String plain() {
        return et.getText().toString().replace("￼", "").trim();
    }

    private void share() {
        String s = plain();
        if (s.isEmpty()) {
            Toast.makeText(this, "内容为空", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, s);
        startActivity(Intent.createChooser(i, "分享便签"));
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setMessage("删除这条便签？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> {
                    deleted = true;
                    MainActivity.deleteNote(file);
                    finish();
                })
                .show();
    }

    // ---------- 图片 ----------

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, REQ_IMG);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_IMG && res == RESULT_OK && data != null && data.getData() != null) {
            String p = importImage(data.getData());
            if (p == null) {
                Toast.makeText(this, "图片读取失败", Toast.LENGTH_SHORT).show();
                return;
            }
            insertImage(p);
        }
    }

    /** 把所选图片缩小后复制到应用私有目录（长边 ≤1280，JPEG 85%），控制体积。 */
    private String importImage(Uri u) {
        try {
            int rot = 0;
            try (InputStream in = getContentResolver().openInputStream(u)) {
                int o = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
                rot = o == 6 ? 90 : o == 3 ? 180 : o == 8 ? 270 : 0;
            } catch (Exception ignored) {
            }

            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(u)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int max = 1280, ss = 1;
            while (o.outWidth / ss > max * 2 || o.outHeight / ss > max * 2) ss *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = ss;

            Bitmap bm;
            try (InputStream in = getContentResolver().openInputStream(u)) {
                bm = BitmapFactory.decodeStream(in, null, o);
            }
            if (bm == null) return null;

            float sc = Math.min(1f, (float) max / Math.max(bm.getWidth(), bm.getHeight()));
            Matrix m = new Matrix();
            m.postScale(sc, sc);
            m.postRotate(rot);
            Bitmap out = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);

            File f = new File(MainActivity.imgDir(this), System.currentTimeMillis() + ".jpg");
            try (FileOutputStream fo = new FileOutputStream(f)) {
                out.compress(Bitmap.CompressFormat.JPEG, 85, fo);
            }
            return f.getAbsolutePath();
        } catch (Exception e) {
            return null;
        }
    }

    private Drawable loadDrawable(String path) {
        Bitmap bm = BitmapFactory.decodeFile(path);
        if (bm == null) return null;
        BitmapDrawable d = new BitmapDrawable(getResources(), bm);
        int w = getResources().getDisplayMetrics().widthPixels - dp(44);
        float r = Math.min(1f, (float) w / bm.getWidth());
        d.setBounds(0, 0, (int) (bm.getWidth() * r), (int) (bm.getHeight() * r));
        return d;
    }

    private void insertImage(String path) {
        Drawable d = loadDrawable(path);
        if (d == null) return;
        Editable ed = et.getText();
        int p = et.getSelectionStart();
        if (p < 0) p = ed.length();
        ed.insert(p, "\n￼\n");
        ed.setSpan(new ImageSpan(d, path), p + 1, p + 2, FL);
        et.setSelection(p + 3);
    }

    // ---------- 存取 ----------

    private void load() {
        try {
            JSONObject o = new JSONObject(MainActivity.read(file));
            SpannableStringBuilder sb = new SpannableStringBuilder(o.optString("t", ""));
            JSONArray a = o.optJSONArray("s");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONArray s = a.getJSONArray(i);
                    int k = s.getInt(0), st = s.getInt(1), en = s.getInt(2);
                    if (st < 0 || en > sb.length() || st >= en) continue;
                    if (k == 5) {
                        String p = s.getString(3);
                        Drawable d = loadDrawable(p);
                        if (d != null) sb.setSpan(new ImageSpan(d, p), st, en, FL);
                    } else {
                        sb.setSpan(make(k, s.optInt(3)), st, en, FL);
                    }
                }
            }
            et.setText(sb);
            et.setSelection(sb.length());
        } catch (Exception e) {
            Toast.makeText(this, "便签读取失败", Toast.LENGTH_SHORT).show();
        }
    }

    private HashSet<String> imagesIn(File f) {
        HashSet<String> set = new HashSet<>();
        try {
            JSONArray a = new JSONObject(MainActivity.read(f)).optJSONArray("s");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONArray s = a.getJSONArray(i);
                    if (s.getInt(0) == 5) set.add(s.getString(3));
                }
            }
        } catch (Exception ignored) {
        }
        return set;
    }

    private void save() {
        if (et == null) return;
        Editable ed = et.getText();
        if (ed.toString().trim().isEmpty()) {
            MainActivity.deleteNote(file);
            return;
        }
        try {
            HashSet<String> old = file.exists() ? imagesIn(file) : new HashSet<String>();
            HashSet<String> now = new HashSet<>();
            JSONArray arr = new JSONArray();
            for (Object sp : ed.getSpans(0, ed.length(), Object.class)) {
                int a = ed.getSpanStart(sp), z = ed.getSpanEnd(sp);
                if (a >= z) continue;
                if (sp instanceof ImageSpan) {
                    String src = ((ImageSpan) sp).getSource();
                    if (src != null) {
                        arr.put(new JSONArray().put(5).put(a).put(z).put(src));
                        now.add(src);
                    }
                } else {
                    int k = kindOf(sp);
                    if (k >= 0) arr.put(new JSONArray().put(k).put(a).put(z).put(valOf(sp)));
                }
            }
            JSONObject o = new JSONObject().put("t", ed.toString()).put("s", arr);
            try (FileOutputStream fo = new FileOutputStream(file)) {
                fo.write(o.toString().getBytes("UTF-8"));
            }
            // 清理已从笔记中删除的图片文件
            for (String p : old) {
                if (!now.contains(p)) new File(p).delete();
            }
        } catch (Exception ignored) {
        }
    }
}
