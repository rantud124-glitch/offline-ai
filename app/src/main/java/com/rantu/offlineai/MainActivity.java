package com.rantu.offlineai;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.widget.Button;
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
    private TextView output;
    private TextToSpeech tts;
    private String pdfText = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        PDFBoxResourceLoader.init(getApplicationContext());
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(40, 40, 40, 40);
        input = new EditText(this);
        input.setHint("Sawal ya command likhiye");
        output = new TextView(this);
        output.setTextSize(18);
        layout.addView(button("PDF chuno", this::pickPdf));
        layout.addView(input);
        layout.addView(button("Poochho", () -> run(input.getText().toString())));
        layout.addView(button("Bolo (mic)", this::listen));
        layout.addView(button("Screen control ON karo",
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        layout.addView(button("Awaaz roko", () -> tts.stop()));
        layout.addView(output);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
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

    private Button button(String name, Runnable action) {
        Button b = new Button(this);
        b.setText(name);
        b.setOnClickListener(v -> action.run());
        return b;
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
            if (words != null && !words.isEmpty()) {
                input.setText(words.get(0));
                run(words.get(0));
            }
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
        } else if (has(s, "scroll", "स्क्रॉल")) {
            boolean down = !has(s, "upar", "up", "ऊपर");
            control(c -> c.scroll(down));
        } else if (s.equals("back") || s.equals("peeche jao") || s.equals("पीछे जाओ")) {
            control(ControlService::back);
        } else if (s.equals("home") || s.equals("home jao") || s.equals("होम जाओ")) {
            control(ControlService::home);
        } else if (s.endsWith("dabao") || s.endsWith("दबाओ")) {
            String label = s.replace("dabao", "").replace("दबाओ", "").trim();
            control(c -> c.tap(label));
        } else {
            answer(s);
        }
    }

    private interface Action {
        void apply(ControlService c);
    }

    private void control(Action action) {
        if (ControlService.instance == null) {
            say("Pehle screen control ON kijiye.");
            return;
        }
        moveTaskToBack(true);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (ControlService.instance != null) action.apply(ControlService.instance);
        }, 1500);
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
            say("Pehle PDF chuniye.");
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
        output.setText(text);
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "answer");
    }

    @Override
    protected void onDestroy() {
        tts.shutdown();
        super.onDestroy();
    }
}
