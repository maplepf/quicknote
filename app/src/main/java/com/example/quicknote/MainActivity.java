package com.example.quicknote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ListView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/** 笔记列表：点击打开，长按删除。 */
public class MainActivity extends Activity {
    private final ArrayList<File> files = new ArrayList<>();
    private ArrayAdapter<String> adapter;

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

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        Button add = new Button(this);
        add.setText("＋ 新建笔记");
        add.setOnClickListener(v -> open(null));

        ListView lv = new ListView(this);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        lv.setAdapter(adapter);
        lv.setOnItemClickListener((p, v, i, id) -> open(files.get(i)));
        lv.setOnItemLongClickListener((p, v, i, id) -> {
            confirmDelete(files.get(i));
            return true;
        });

        root.addView(add);
        root.addView(lv, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void open(File f) {
        Intent i = new Intent(this, EditActivity.class);
        if (f != null) i.putExtra("file", f.getAbsolutePath());
        startActivity(i);
    }

    private void refresh() {
        files.clear();
        adapter.clear();
        File[] fs = notesDir(this).listFiles();
        if (fs == null) return;
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        DateFormat df = new SimpleDateFormat("MM-dd HH:mm", Locale.getDefault());
        for (File f : fs) {
            files.add(f);
            adapter.add(title(f) + "\n" + df.format(new Date(f.lastModified())));
        }
    }

    private String title(File f) {
        try {
            String t = new JSONObject(read(f)).optString("t", "");
            for (String line : t.split("\n")) {
                String s = line.replace("￼", "[图片]").trim();
                if (!s.isEmpty()) return s.length() > 40 ? s.substring(0, 40) + "…" : s;
            }
        } catch (Exception ignored) {
        }
        return "(空笔记)";
    }

    private void confirmDelete(File f) {
        new AlertDialog.Builder(this)
                .setMessage("删除这条笔记？")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (d, w) -> {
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
                    refresh();
                })
                .show();
    }
}
