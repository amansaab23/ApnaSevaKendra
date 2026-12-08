package com.asglobal.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.graphics.Color;
import java.util.ArrayList;
import java.util.Locale;

public class MainActivity extends Activity {
    private TextView status;
    private EditText apiKey;
    private TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private static final int MIC_PERMISSION = 41;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(5, 12, 28));
        getWindow().setNavigationBarColor(Color.rgb(5, 12, 28));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setPadding(28, 36, 28, 36);
        root.setBackgroundColor(Color.rgb(5, 12, 28));

        TextView title = new TextView(this);
        title.setText("J.A.R.V.I.S");
        title.setTextColor(Color.rgb(91, 220, 255));
        title.setTextSize(34);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("PERSONAL VOICE ASSISTANT");
        sub.setTextColor(Color.LTGRAY);
        sub.setTextSize(12);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        status = new TextView(this);
        status.setText("Hello. I am ready.\nTap the microphone and speak.");
        status.setTextColor(Color.WHITE);
        status.setTextSize(18);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, 48, 0, 32);
        root.addView(status);

        Button listen = new Button(this);
        listen.setText("🎙  SPEAK TO JARVIS");
        root.addView(listen);
        listen.setOnClickListener(v -> startListening());

        apiKey = new EditText(this);
        apiKey.setSingleLine(true);
        apiKey.setHint("Gemini API key (kept on this device)");
        apiKey.setHintTextColor(Color.GRAY);
        apiKey.setTextColor(Color.WHITE);
        apiKey.setInputType(129);
        root.addView(apiKey);

        Button save = new Button(this);
        save.setText("Save API key");
        root.addView(save);
        save.setOnClickListener(v -> {
            String key = apiKey.getText().toString().trim();
            if (!key.isEmpty()) {
                getSharedPreferences("jarvis_private", MODE_PRIVATE).edit().putString("gemini_key", key).apply();
                apiKey.setText("");
                status.setText("API key saved on this phone.");
            }
        });

        Button background = new Button(this);
        background.setText("Enable background listening service");
        root.addView(background);
        background.setOnClickListener(v -> {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
            } else {
                startForegroundService(new Intent(this, WakeService.class));
                status.setText("Background microphone service started. Wake-word detection is not enabled in this starter build yet.");
            }
        });
        setContentView(root);

        tts = new TextToSpeech(this, result -> { if (result == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("en", "IN")); });
        if (SpeechRecognizer.isRecognitionAvailable(this)) recognizer = SpeechRecognizer.createSpeechRecognizer(this);
    }

    private void startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION); return;
        }
        if (recognizer == null) { status.setText("Speech recognition is not available on this phone."); return; }
        status.setText("Listening…");
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pa-IN");
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "pa-IN");
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to JARVIS");
        recognizer.setRecognitionListener(new android.speech.RecognitionListener() {
            public void onReadyForSpeech(Bundle b) {}
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float r) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() { status.setText("Thinking…"); }
            public void onError(int e) { status.setText("Could not hear clearly. Tap and try again."); }
            public void onResults(Bundle b) {
                ArrayList<String> matches = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String said = (matches == null || matches.isEmpty()) ? "I didn't catch that." : matches.get(0);
                status.setText("You said:\n" + said + "\n\nGemini connection will be enabled in the next build.");
                if (tts != null) tts.speak(said, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply");
            }
            public void onPartialResults(Bundle b) {}
            public void onEvent(int t, Bundle b) {}
        });
        recognizer.startListening(intent);
    }

    @Override protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        super.onDestroy();
    }
}
