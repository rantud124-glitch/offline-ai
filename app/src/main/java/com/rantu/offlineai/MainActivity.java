package com.rantu.offlineai;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private EditText input;
    private TextView output, greeting;
    private TextToSpeech tts;
    private String pdfText = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        PDFBoxResourceLoader.init(getApplicationContext());
        if (getActionBar() != null) getActionBar().hide();
        getWindow().setStatusBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.WHITE);
        page.setPadding(dp(16), dp(16), dp(16), dp(16));

        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.VERTICAL);
        middle.setGravity(Gravity.CENTER);
        greeting = text("✦\nNamaste, Rantu", 30, Color.rgb(30, 30, 30));
        greeting.setGravity(Gravity.CENTER);
        output = text("", 18, Color.rgb(30, 30, 30));
        output.setPadding(dp(8), dp(16), dp(8), dp(16));
        middle.addView(greeting);
        middle.addView(output);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(middle);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        TextView stop = text("Awaaz roko", 14, Color.GRAY);
        stop.setGravity(Gravity.CENTER);
        stop.setPadding(0, dp(8), 0, dp(8));
        stop.setOnClickListener(v -> tts.stop());
        page.addView(stop);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(8), dp(8), dp(8));
        bar.setBackground(round(Color.rgb(242, 242, 242)));
        input = new EditText(this);
        input.setHint("Sawal poochhiye");
        input.setBackground(null);
        input.setPadding(dp(10), 0, dp(10), 0);
        bar.addView(circle("+", Color.WHITE, Color.BLACK, this::pickPdf));
        bar.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(circle("🎤", Color.WHITE, Color.BLACK, this::listen));
        bar.addView(circle("↑", Color.BLACK, Color.WHITE, () -> {
            String q = input.getText().toString();
            input.setText("");
            run(q);
        }));
        page.addView(bar);
        setContentView(page);

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("hi", "IN"));
        });
        try {
            File saved = new File(getFilesDir(), "pdf.txt");
            if (saved.exists()) {
                pdfText = new String(Files.readAllBytes(saved.toPath()), StandardCharsets.UTF_8);
                output.setText("Pichli PDF yaad hai.");
            }
        } catch (Exception e) {
            output.setText("PDF dobara chuniye.");
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        return t;
    }

    private GradientDrawable round(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(32));
        return d;
    }

    private TextView circle(String s, int bg, int fg, Runnable action) {
        TextView t = text(s, 20, fg);
        t.setGravity(Gravity.CENTER);
        t.setBackground(round(bg));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(46), dp(46));
        p.setMargins(dp(3), 0, dp(3), 0);
        t.setLayoutParams(p);
        t.setOnClickListener(v -> action.run());
        return t;
    }

    private void pickPdf() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("application/pdf");
        startActivityForResult(i, 1);
    }

    private void listen() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN");
        i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        try {
            startActivityForResult(i, 2);
        } catch (Exception e) {
            say("Is phone mein voice input nahin mila.");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        if (request == 1) readPdf(data.getData());
        if (request == 2) {
            ArrayList<String> words =
                    data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (words != null && !words.isEmpty()) run(words.get(0));
        }
    }

    private void readPdf(Uri uri) {
        output.setText("PDF padh raha hoon...");
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri);
                 PDDocument doc = PDDocument.load(in)) {
                String text = new PDFTextStripper().getText(doc);
                try (OutputStream out = new FileOutputStream(new File(getFilesDir(), "pdf.txt"))) {
                    out.write(text.getBytes(StandardCharsets.UTF_8));
                }
                runOnUiThread(() -> {
                    pdfText = text;
                    say(text.trim().isEmpty()
                            ? "Is PDF mein likhai nahin mili."
                            : "PDF padh li. Ab sawal poochhiye.");
                });
            } catch (Exception e) {
                runOnUiThread(() -> say("PDF nahin padh paya."));
            }
        }).start();
    }

    private boolean has(String s, String... words) {
        for (String w : words) if (s.contains(w)) return true;
        return false;
    }

    private void run(String raw) {
        String s = raw.toLowerCase().trim();
        if (s.isEmpty()) return;
        if (has(s, "torch", "टॉर्च")) {
            torch(!has(s, "off", "band", "बंद", "ऑफ"));
        } else if (s.endsWith("kholo") || s.endsWith("खोलो")) {
            openApp(s.replace("kholo", "").replace("खोलो", "").trim());
        } else {
            answer(s);
        }
    }

    private void torch(boolean on) {
        try {
            CameraManager camera = (CameraManager) getSystemService(CAMERA_SERVICE);
            camera.setTorchMode(camera.getCameraIdList()[0], on);
        } catch (Exception e) {
            say("Torch nahin chali.");
        }
    }

    private void openApp(String name) {
        name = name.replace("यूट्यूब", "youtube").replace("व्हाट्सएप", "whatsapp")
                .replace("क्रोम", "chrome").replace("कैमरा", "camera")
                .replace("सेटिंग्स", "settings").replace("सेटिंग", "settings");
        Intent all = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo app : getPackageManager().queryIntentActivities(all, 0)) {
            String label = app.loadLabel(getPackageManager()).toString().toLowerCase();
            if (!name.isEmpty() && label.contains(name)) {
                startActivity(getPackageManager()
                        .getLaunchIntentForPackage(app.activityInfo.packageName));
                return;
            }
        }
        say("Ye app nahin mila.");
    }

    private void answer(String question) {
        if (pdfText.trim().isEmpty()) {
            say("Pehle + dabakar PDF chuniye.");
            return;
        }
        String skip = " hai kya ka ki ke me mein the is of what है क्या का की के में ";
        String[] words = question.split("[\\s?,.!।]+");
        String[] lines = pdfText.split("\n");
        String best = "";
        int bestScore = 0;
        for (int i = 0; i < lines.length; i++) {
            StringBuilder part = new StringBuilder();
            for (int j = i; j < Math.min(i + 3, lines.length); j++) {
                part.append(lines[j].trim()).append(' ');
            }
            String low = part.toString().toLowerCase();
            int score = 0;
            for (String w : words) {
                if (w.length() > 1 && !skip.contains(" " + w + " ") && low.contains(w)) score++;
            }
            if (score > bestScore) {
                bestScore = score;
                best = part.toString();
            }
        }
        say(bestScore == 0 ? "PDF mein iska jawab nahin mila." : best);
    }

    private void say(String text) {
        greeting.setVisibility(View.GONE);
        output.setText(text);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "answer");
    }

    @Override
    protected void onDestroy() {
        tts.shutdown();
        super.onDestroy();
    }
}
