package com.example.quicknote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * 富文本编辑页：加粗/斜体/下划线/字号/颜色/插入图片。
 * 存储格式为 JSON：{"t":纯文本,"s":[[类型,起,止,值],...]}
 * 类型：0 粗体 1 斜体 2 下划线 3 字号(sp) 4 颜色 5 图片(值=文件路径)
 */
public class EditActivity extends Activity {
    private static final int REQ_IMG = 1;
    private static final int FL = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE;
    private static final int DEFAULT_SIZE = 18;

    private EditText et;
    private File file;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        String path = b != null ? b.getString("file") : null;
        if (path == null) path = getIntent().getStringExtra("file");
        file = path != null ? new File(path)
                : new File(MainActivity.notesDir(this), System.currentTimeMillis() + ".json");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.addView(btn("B", v -> toggle(0)));
        bar.addView(btn("I", v -> toggle(1)));
        bar.addView(btn("U", v -> toggle(2)));
        bar.addView(btn("A-", v -> changeSize(-2)));
        bar.addView(btn("A+", v -> changeSize(2)));
        bar.addView(btn("颜色", v -> pickColor()));
        bar.addView(btn("图片", v -> pickImage()));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(bar);
        root.addView(hs);

        et = new EditText(this);
        et.setBackground(null);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setTextSize(DEFAULT_SIZE);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        et.setPadding(dp(16), dp(8), dp(16), dp(8));
        et.setHint("在这里写点什么…");
        root.addView(et, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        if (file.exists()) load();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("file", file.getAbsolutePath());
    }

    @Override
    protected void onPause() {
        super.onPause();
        save();
    }

    // ---------- 工具栏 ----------

    private Button btn(String text, View.OnClickListener l) {
        Button x = new Button(this);
        x.setText(text);
        x.setAllCaps(false);
        x.setMinWidth(0);
        x.setMinimumWidth(dp(56));
        if (text.equals("B")) x.setTypeface(null, Typeface.BOLD);
        if (text.equals("I")) x.setTypeface(null, Typeface.ITALIC);
        x.setOnClickListener(l);
        return x;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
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
        final String[] names = {"默认", "红", "橙", "绿", "蓝", "紫", "灰"};
        final int[] cols = {0, 0xFFD32F2F, 0xFFF57C00, 0xFF388E3C, 0xFF1976D2, 0xFF7B1FA2, 0xFF757575};
        new AlertDialog.Builder(this).setItems(names, (d, i) -> {
            clear(4, r[0], r[1]);
            if (i > 0) et.getText().setSpan(new ForegroundColorSpan(cols[i]), r[0], r[1], FL);
        }).show();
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

    /** 把所选图片缩小后复制到应用私有目录（长边 ≤1280，JPEG 85%），控制笔记体积。 */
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
        int w = getResources().getDisplayMetrics().widthPixels - dp(32);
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
            Toast.makeText(this, "笔记读取失败", Toast.LENGTH_SHORT).show();
        }
    }

    private void save() {
        if (et == null) return;
        Editable ed = et.getText();
        if (ed.toString().trim().isEmpty()) {
            file.delete();
            return;
        }
        try {
            JSONArray arr = new JSONArray();
            for (Object sp : ed.getSpans(0, ed.length(), Object.class)) {
                int a = ed.getSpanStart(sp), z = ed.getSpanEnd(sp);
                if (a >= z) continue;
                if (sp instanceof ImageSpan) {
                    String src = ((ImageSpan) sp).getSource();
                    if (src != null) arr.put(new JSONArray().put(5).put(a).put(z).put(src));
                } else {
                    int k = kindOf(sp);
                    if (k >= 0) arr.put(new JSONArray().put(k).put(a).put(z).put(valOf(sp)));
                }
            }
            JSONObject o = new JSONObject().put("t", ed.toString()).put("s", arr);
            try (FileOutputStream fo = new FileOutputStream(file)) {
                fo.write(o.toString().getBytes("UTF-8"));
            }
        } catch (Exception ignored) {
        }
    }
}
