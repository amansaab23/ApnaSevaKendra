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
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.ScrollView;
import android.util.Base64;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private TextView status;
    private EditText apiKey;
    private TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private static final int MIC_PERMISSION = 41;\n    private boolean pendingVoiceSession = false;
    private static final String PREFS = "jarvis_secure";
    private static final String KEY_ALIAS = "JARVIS_GEMINI_AES";
    private static final String GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.8-flash:generateContent?key=";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(5, 10, 25));
        getWindow().setNavigationBarColor(Color.rgb(5, 10, 25));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(dp(24), dp(34), dp(24), dp(28));
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{Color.rgb(5, 13, 32), Color.rgb(10, 28, 52), Color.rgb(5, 10, 25)});
        root.setBackground(bg);

        TextView eyebrow = new TextView(this);
        eyebrow.setText("◈  NEURAL INTERFACE  //  PERSONAL AI");
        eyebrow.setTextColor(Color.rgb(103, 221, 255));
        eyebrow.setTextSize(11);
        eyebrow.setLetterSpacing(0.18f);
        eyebrow.setGravity(Gravity.CENTER);
        root.addView(eyebrow, matchWrap());

        TextView title = new TextView(this);
        title.setText("J.A.R.V.I.S");
        title.setShadowLayer(dp(18), 0, 0, Color.rgb(0, 190, 255));
        title.setTextColor(Color.WHITE);
        title.setTextSize(36);
        title.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(8), 0, 0);
        root.addView(title, matchWrap());

        TextView sub = new TextView(this);
        sub.setText("JUST A RATHER VERY INTELLIGENT SYSTEM  •  MK-II");
        sub.setTextColor(Color.rgb(142, 169, 197));
        sub.setTextSize(9);
        sub.setLetterSpacing(0.10f);
        sub.setGravity(Gravity.CENTER);
        sub.setPadding(0, dp(4), 0, dp(24));
        root.addView(sub, matchWrap());

        LinearLayout orbCard = card();
        orbCard.setGravity(Gravity.CENTER);
        orbCard.setPadding(dp(18), dp(20), dp(18), dp(20));
        TextView orb = new TextView(this);
        orb.setText("◉");
        orb.setShadowLayer(dp(22), 0, 0, Color.rgb(0, 195, 255));
        orb.setTextColor(Color.rgb(83, 220, 255));
        orb.setTextSize(62);
        orb.setGravity(Gravity.CENTER);
        GradientDrawable orbBg = new GradientDrawable();
        orbBg.setShape(GradientDrawable.OVAL);
        orbBg.setColor(Color.rgb(10, 42, 69));
        orbBg.setStroke(dp(2), Color.rgb(63, 197, 245));
        orb.setBackground(orbBg);
        LinearLayout.LayoutParams orbParams = new LinearLayout.LayoutParams(dp(118), dp(118));
        orbCard.addView(orb, orbParams);
        TextView tagline = new TextView(this);
        tagline.setText("◈  CORE SYSTEM  •  VOICE LINK READY  ◈");
        tagline.setTextColor(Color.rgb(137, 203, 226));
        tagline.setTextSize(10);
        tagline.setLetterSpacing(0.12f);
        tagline.setPadding(0, dp(14), 0, 0);
        orbCard.addView(tagline);
        root.addView(orbCard, matchWrapWithMargins(0, 0, 0, 18));

        LinearLayout statusCard = card();
        statusCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView statusLabel = new TextView(this);
        statusLabel.setText("●  LIVE SYSTEM TELEMETRY");
        statusLabel.setTextColor(Color.rgb(93, 210, 245));
        statusLabel.setTextSize(10);
        statusLabel.setLetterSpacing(0.12f);
        statusCard.addView(statusLabel, matchWrap());
        status = new TextView(this);
        status.setText("Ready to assist. Save your Gemini API key, then activate hands-free mode.");
        status.setTextColor(Color.WHITE);
        status.setTextSize(14);
        status.setLineSpacing(dp(3), 1.0f);
        status.setPadding(0, dp(8), 0, 0);
        statusCard.addView(status, matchWrap());
        root.addView(statusCard, matchWrapWithMargins(0, 0, 0, 18));

        Button listen = new Button(this);
        listen.setText("◉   INITIATE VOICE SESSION");
        styleButton(listen, Color.rgb(15, 91, 132));
        root.addView(listen, matchWrapWithMargins(0, 0, 0, 10));
        listen.setOnClickListener(v -> requestVoiceSession());

        LinearLayout keyCard = card();
        keyCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView keyTitle = new TextView(this);
        keyTitle.setText("⬡  NEURAL ENGINE  /  GEMINI LINK");
        keyTitle.setTextColor(Color.rgb(93, 210, 245));
        keyTitle.setTextSize(10);
        keyTitle.setLetterSpacing(0.12f);
        keyCard.addView(keyTitle, matchWrap());
        apiKey = new EditText(this);
        apiKey.setSingleLine(true);
        apiKey.setHint("Paste Gemini API key on this phone");
        apiKey.setHintTextColor(Color.rgb(116, 139, 164));
        apiKey.setTextColor(Color.WHITE);
        apiKey.setTextSize(13);
        apiKey.setInputType(129);
        apiKey.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setColor(Color.rgb(8, 22, 42));
        inputBg.setCornerRadius(dp(12));
        inputBg.setStroke(dp(1), Color.rgb(43, 82, 112));
        apiKey.setBackground(inputBg);
        LinearLayout.LayoutParams keyParams = matchWrapWithMargins(0, 12, 0, 10);
        keyCard.addView(apiKey, keyParams);
        Button save = new Button(this);
        save.setText("⬡  PAIR & SECURE API KEY");
        styleButton(save, Color.rgb(29, 69, 93));
        keyCard.addView(save, matchWrap());
        save.setOnClickListener(v -> {
            String key = apiKey.getText().toString().trim();
            if (!key.isEmpty()) {
                try {
                    saveEncrypted(key);
                    apiKey.setText("");
                    status.setText("Gemini key encrypted and saved. Starting JARVIS automatically...");
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        startWakeService();
                    } else {
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
                    }
                } catch (Exception e) {
                    status.setText("Could not securely save key: " + safeMessage(e));
                }
            }
        });
        root.addView(keyCard, matchWrapWithMargins(0, 0, 0, 18));

        Button activate = new Button(this);
        activate.setText("⚡   ENABLE ALWAYS-READY MODE");
        styleButton(activate, Color.rgb(0, 126, 160));
        root.addView(activate, matchWrapWithMargins(0, 0, 0, 10));
        activate.setOnClickListener(v -> {
            ArrayList<String> missing = new ArrayList<>();
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.RECORD_AUDIO);
            if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.CALL_PHONE);
            if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.SEND_SMS);
            if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.READ_CONTACTS);
            if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.POST_NOTIFICATIONS);
            if (!missing.isEmpty()) {
                requestPermissions(missing.toArray(new String[0]), MIC_PERMISSION);
                status.setText("Allow microphone, contacts, phone-call and SMS permissions to use all voice features.");
                return;
            }
            startWakeService();
        });

        Button stop = new Button(this);
        stop.setText("■   DISCONNECT VOICE LINK");
        styleButton(stop, Color.rgb(64, 43, 62));
        root.addView(stop, matchWrap());
        stop.setOnClickListener(v -> {
            stopService(new Intent(this, WakeService.class));
            status.setText("JARVIS listening stopped.");
        });

        TextView footer = new TextView(this);
        footer.setText("PUNJABI  /  हिंदी  /  ENGLISH   •   ENCRYPTED LOCAL KEY VAULT");
        footer.setTextColor(Color.rgb(104, 133, 159));
        footer.setTextSize(9);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(0, dp(22), 0, 0);
        root.addView(footer, matchWrap());

        scroll.addView(root);
        setContentView(scroll);

        // Resume the voice assistant automatically when the user has already
        // saved a key and granted microphone access on this device.
        new android.os.Handler(getMainLooper()).postDelayed(() -> {
            if (hasSavedGeminiKey() &&
                checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startWakeService();
            } else if (!hasSavedGeminiKey()) {
                status.setText("Paste your NEW Gemini API key once and tap Save. JARVIS will then start automatically.");
            } else {
                status.setText("Gemini key is saved. Allow microphone permission to start JARVIS automatically.");
            }
        }, 700);

        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("en", "IN"));
        });
        if (SpeechRecognizer.isRecognitionAvailable(this)) recognizer = SpeechRecognizer.createSpeechRecognizer(this);
    }

    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + 0.5f); }
    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
    }
    private LinearLayout.LayoutParams matchWrapWithMargins(int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams p = matchWrap();
        p.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return p;
    }
    private LinearLayout card() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(Color.rgb(12, 29, 51));
        shape.setCornerRadius(dp(20));
        shape.setStroke(dp(1), Color.rgb(29, 69, 96));
        panel.setBackground(shape);
        return panel;
    }
    private void styleButton(Button button, int color) {
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize(14);
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        button.setPadding(dp(14), dp(8), dp(14), dp(8));
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(14));
        shape.setStroke(dp(1), Color.rgb(67, 163, 196));
        button.setBackground(shape);
    }

    private boolean hasSavedGeminiKey() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).contains("key_iv") &&
               getSharedPreferences(PREFS, MODE_PRIVATE).contains("key_data");
    }

    private void startWakeService() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            status.setText("Microphone permission is required to activate JARVIS.");
            return;
        }
        try {
            Intent service = new Intent(this, WakeService.class);
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service);
            else startService(service);
            status.setText("JARVIS is active. Say “Hey Jarvis” to wake it.");
        } catch (Exception e) {
            status.setText("Could not start JARVIS: " + safeMessage(e));
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MIC_PERMISSION) {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                if (pendingVoiceSession) {
                    pendingVoiceSession = false;
                    launchVoiceSession();
                } else {
                    startWakeService();
                }
                if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                    status.setText("JARVIS active. Call/SMS permission denied: those actions will open the phone app for manual completion.");
                }
            } else {
                pendingVoiceSession = false;
                status.setText("Microphone permission is required. Enable it in Android App Settings.");
            }
        }
    }

    private void requestVoiceSession() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            pendingVoiceSession = true;
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
            return;
        }
        launchVoiceSession();
    }

    private void launchVoiceSession() {
        try {
            Intent service = new Intent(this, WakeService.class);
            service.setAction(WakeService.ACTION_LISTEN_NOW);
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service);
            else startService(service);
            status.setText("JARVIS: Listening for your command. You can also say Hey Jarvis hands-free.");
        } catch (Exception e) {
            status.setText("Could not start voice session: " + safeMessage(e));
        }
    }

    private void startListening() {
        requestVoiceSession();
    }

    private void startListeningNow() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
            return;
        }
        if (recognizer == null) {
            status.setText("Speech recognition is not available on this phone.");
            return;
        }
        status.setText("Listening… Speak Punjabi, Hindi or English.");
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to JARVIS");
        recognizer.setRecognitionListener(new android.speech.RecognitionListener() {
            public void onReadyForSpeech(Bundle b) {}
            public void onBeginningOfSpeech() {}
            public void onRmsChanged(float r) {}
            public void onBufferReceived(byte[] b) {}
            public void onEndOfSpeech() { status.setText("Thinking…"); }
            public void onError(int e) {
                String reason;
                switch (e) {
                    case SpeechRecognizer.ERROR_NETWORK_TIMEOUT: reason = "Internet connection timed out."; break;
                    case SpeechRecognizer.ERROR_NETWORK: reason = "Speech service network error. Check internet and Google speech services."; break;
                    case SpeechRecognizer.ERROR_AUDIO: reason = "Microphone audio error. Check microphone access and close other apps using the mic."; break;
                    case SpeechRecognizer.ERROR_SERVER: reason = "Speech recognition server error. Try again in a moment."; break;
                    case SpeechRecognizer.ERROR_CLIENT: reason = "Speech recognizer stopped. Tap Talk to Jarvis again."; break;
                    case SpeechRecognizer.ERROR_SPEECH_TIMEOUT: reason = "No speech detected. Tap Talk, wait for the listening prompt, then speak."; break;
                    case SpeechRecognizer.ERROR_NO_MATCH: reason = "No words recognized. Speak closer to the phone and try again."; break;
                    case SpeechRecognizer.ERROR_RECOGNIZER_BUSY: reason = "Speech service is busy. Wait a few seconds and try again."; break;
                    case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS: reason = "Microphone permission is missing. Enable it in Android Settings > Apps > JARVIS > Permissions."; break;
                    default: reason = "Speech recognition failed. Check microphone permission, internet and Google speech services.";
                }
                status.setText(reason + " (error " + e + ")");
            }
            public void onResults(Bundle b) {
                ArrayList<String> matches = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String said = (matches == null || matches.isEmpty()) ? "" : matches.get(0);
                if (said.isEmpty()) {
                    status.setText("I didn't catch that. Please try again.");
                } else {
                    status.setText("You: " + said + "\n\nJARVIS is thinking…");
                    askGemini(said);
                }
            }
            public void onPartialResults(Bundle b) {
                ArrayList<String> partial = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (partial != null && !partial.isEmpty()) status.setText("Hearing: " + partial.get(0));
            }
            public void onEvent(int t, Bundle b) {}
        });
        recognizer.startListening(intent);
    }

    private void askGemini(String prompt) {
        network.execute(() -> {
            HttpURLConnection connection = null;
            try {
                String key = readEncrypted();
                if (key == null || key.isEmpty()) {
                    runOnUiThread(() -> status.setText("Please save your Gemini API key first."));
                    return;
                }
                JSONObject part = new JSONObject().put("text",
                    "You are JARVIS, a helpful personal voice assistant. Reply naturally and concisely in the same language the user speaks. Support Punjabi (Gurmukhi), Hindi and English. If the user mixes languages, respond in the same mix. User said: " + prompt);
                JSONObject body = new JSONObject()
                    .put("contents", new JSONArray().put(new JSONObject()
                        .put("parts", new JSONArray().put(part))))
                    .put("generationConfig", new JSONObject().put("temperature", 0.6).put("maxOutputTokens", 700));
                URL url = new URL(GEMINI_URL + java.net.URLEncoder.encode(key, "UTF-8"));
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(30000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
                int code = connection.getResponseCode();
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                    code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream(),
                    StandardCharsets.UTF_8));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
                if (code < 200 || code >= 300) {
                    String detail = response.toString();
                    if (detail.length() > 1200) detail = detail.substring(0, 1200);
                    throw new Exception("Gemini API HTTP " + code + ": " + detail);
                }
                JSONObject parsed = new JSONObject(response.toString());
                String answer = parsed.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim();
                runOnUiThread(() -> speakAnswer(answer));
            } catch (Exception e) {
                String message = safeMessage(e);
                runOnUiThread(() -> status.setText("JARVIS error: " + message));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private void speakAnswer(String answer) {
        status.setText("JARVIS: " + answer);
        if (tts == null) return;
        Locale language = detectLanguage(answer);
        tts.setLanguage(language);
        tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply");
    }

    private Locale detectLanguage(String text) {
        for (int i = 0; i < text.length(); i++) {
            Character.UnicodeBlock block = Character.UnicodeBlock.of(text.charAt(i));
            if (block == Character.UnicodeBlock.GURMUKHI) return new Locale("pa", "IN");
            if (block == Character.UnicodeBlock.DEVANAGARI) return new Locale("hi", "IN");
        }
        return new Locale("en", "IN");
    }

    private void saveEncrypted(String value) throws Exception {
        SecretKey secret = getOrCreateSecretKey();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, secret);
        byte[] encrypted = cipher.doFinal(value.getBytes(StandardCharsets.UTF_8));
        String iv = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP);
        String data = Base64.encodeToString(encrypted, Base64.NO_WRAP);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString("key_iv", iv).putString("key_data", data).apply();
    }

    private String readEncrypted() throws Exception {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String ivText = prefs.getString("key_iv", null);
        String dataText = prefs.getString("key_data", null);
        if (ivText == null || dataText == null) return null;
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(),
            new GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(dataText, Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    private SecretKey getOrCreateSecretKey() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(KEY_ALIAS)) return (SecretKey) store.getKey(KEY_ALIAS, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build());
        return generator.generateKey();
    }

    private String safeMessage(Exception e) {
        String m = e.getMessage();
        return (m == null || m.trim().isEmpty()) ? "Please check your connection and settings." : m;
    }

    @Override protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) { tts.stop(); tts.shutdown(); }
        network.shutdownNow();
        super.onDestroy();
    }
}
