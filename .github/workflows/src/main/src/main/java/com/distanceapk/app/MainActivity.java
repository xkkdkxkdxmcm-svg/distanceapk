package com.distanceapk.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Environment;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private static final String BACKUP = ".distbak";
    private static final Pattern SETTING = Pattern.compile(
            "(?i)([\\w.]*(?:(?:view|draw|render|visibility|visible|sight)_?(?:distance|dist|range)"
            + "|far_?(?:clip|plane))[\\w.]*\"?[ \\t]*(?:[:=]|value[ \\t]*=)[ \\t]*\"?)(\\d+(?:\\.\\d+)?)");

    private LinearLayout layout;
    private TextView status;
    private File game;
    private boolean busy;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 40, 40, 40);

        addButton("1) OYUN SEÇ", this::chooseGame);
        addButton("2) MESAFEYİ YARIYA DÜŞÜR", () -> start(0.5));
        addButton("VEYA ÇOK DÜŞÜR (%25)", () -> start(0.25));
        addButton("GERİ AL", () -> start(0));

        status = new TextView(this);
        status.setTextSize(16);
        status.setText("Önce oyunu tamamen kapat, sonra oyunu seç.");
        layout.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
    }

    private void addButton(String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setOnClickListener(v -> action.run());
        layout.addView(button);
    }

    private void chooseGame() {
        File data = new File(Environment.getExternalStorageDirectory(), "Android/data");
        File[] dirs = data.listFiles(File::isDirectory);
        if (dirs == null) {
            status.setText("Klasörler okunamadı. Depolama iznini ver.");
            return;
        }
        String[] names = new String[dirs.length];
        for (int i = 0; i < dirs.length; i++) {
            String pkg = dirs[i].getName();
            try {
                PackageManager pm = getPackageManager();
                names[i] = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)) + "\n" + pkg;
            } catch (PackageManager.NameNotFoundException e) {
                names[i] = pkg;
            }
        }
        new AlertDialog.Builder(this).setTitle("Oyunu seç")
                .setItems(names, (dialog, i) -> {
                    game = dirs[i];
                    status.setText("Seçildi: " + names[i]);
                }).show();
    }

    private void start(double factor) {
        if (busy) return;
        if (game == null) {
            status.setText("Önce OYUN SEÇ'e bas.");
            return;
        }
        busy = true;
        File folder = game;
        status.setText("Taranıyor...");
        new Thread(() -> {
            String result = process(folder, factor);
            runOnUiThread(() -> {
                status.setText(result);
                busy = false;
            });
        }).start();
    }

    private String process(File folder, double factor) {
        List<File> files = new ArrayList<>();
        scan(folder, files);
        StringBuilder report = new StringBuilder();
        int count = 0;
        for (File file : files) {
            try {
                if (factor == 0) {
                    if (restore(file)) count++;
                } else if (lowerFile(file, factor, report)) {
                    count++;
                }
            } catch (Exception e) {
                report.append("HATA ").append(file.getName()).append(": ")
                        .append(e.getMessage()).append('\n');
            }
        }
        if (factor == 0) return count + " dosya geri alındı.\n" + report;
        if (count == 0) return "Yeni değişiklik yapılacak mesafe ayarı bulunamadı.\n" + report;
        return count + " dosya değiştirildi:\n" + report + "\nŞimdi oyunu aç.";
    }

    private void scan(File dir, List<File> found) {
        File[] list = dir.listFiles();
        if (list == null) return;
        for (File f : list) {
            if (f.isDirectory()) scan(f, found);
            else found.add(f);
        }
    }

    private boolean restore(File backup) throws IOException {
        String path = backup.getPath();
        if (!path.endsWith(BACKUP)) return false;
        File original = new File(path.substring(0, path.length() - BACKUP.length()));
        Files.write(original.toPath(), Files.readAllBytes(backup.toPath()));
        backup.delete();
        return true;
    }

    private boolean lowerFile(File file, double factor, StringBuilder report) throws IOException {
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (!name.matches(".*\\.(ini|cfg|conf|json|xml|txt|properties)")
                || file.length() > 2_000_000) return false;

        File backup = new File(file.getPath() + BACKUP);
        File source = backup.exists() ? backup : file;
        String text = new String(Files.readAllBytes(source.toPath()), StandardCharsets.ISO_8859_1);
        Matcher m = SETTING.matcher(text);
        StringBuffer out = new StringBuffer();
        boolean changed = false;
        while (m.find()) {
            String old = m.group(2);
            String value = lower(old, factor);
            if (!value.equals(old)) {
                changed = true;
                report.append(file.getName()).append(": ").append(m.group(1))
                        .append(old).append(" → ").append(value).append('\n');
            }
            m.appendReplacement(out, Matcher.quoteReplacement(m.group(1) + value));
        }
        m.appendTail(out);
        if (!changed) return false;

        if (!backup.exists()) Files.copy(file.toPath(), backup.toPath());
        Files.write(file.toPath(), out.toString().getBytes(StandardCharsets.ISO_8859_1));
        return true;
    }

    private static String lower(String old, double factor) {
        double v = Double.parseDouble(old);
        if (old.contains(".")) return String.format(Locale.US, "%.2f", v * factor);
        if (v < 1) return old;
        return String.valueOf(Math.max(1, Math.round(v * factor)));
    }
  }
