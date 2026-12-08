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
    private static final int MIC_PERMISSION = 41;
    private static final String PREFS = "jarvis_secure";
    private static final String KEY_ALIAS = "JARVIS_GEMINI_AES";
    private static final String GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=";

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
        status.setText("Hello. Save your Gemini API key, then activate Hey Jarvis.");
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
        apiKey.setHint("Gemini API key (encrypted on this phone)");
        apiKey.setHintTextColor(Color.GRAY);
        apiKey.setTextColor(Color.WHITE);
        apiKey.setInputType(129);
        root.addView(apiKey);

        Button save = new Button(this);
        save.setText("Securely save API key");
        root.addView(save);
        save.setOnClickListener(v -> {
            String key = apiKey.getText().toString().trim();
            if (!key.isEmpty()) {
                try {
                    saveEncrypted(key);
                    apiKey.setText("");
                    status.setText("Gemini key encrypted and saved on this device.");
                } catch (Exception e) {
                    status.setText("Could not securely save key: " + safeMessage(e));
                }
            }
        });
        Button activate = new Button(this);
        activate.setText("▶  START HANDS-FREE JARVIS");
        root.addView(activate);
        activate.setOnClickListener(v -> {
            ArrayList<String> missing = new ArrayList<>();
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.RECORD_AUDIO);
            if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.CALL_PHONE);
            if (checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) missing.add(Manifest.permission.SEND_SMS);
            if (!missing.isEmpty()) {
                requestPermissions(missing.toArray(new String[0]), MIC_PERMISSION);
                status.setText("Allow microphone, phone-call and SMS permissions. If Call/SMS permission is denied, JARVIS will open the phone app instead.");
                return;
            }
            startWakeService();
        });

        Button stop = new Button(this);
        stop.setText("■  STOP JARVIS");
        root.addView(stop);
        stop.setOnClickListener(v -> {
            stopService(new Intent(this, WakeService.class));
            status.setText("JARVIS listening stopped.");
        });

        setContentView(root);

        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) {
                tts.setLanguage(new Locale("en", "IN"));
            }
        });
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        }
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
                startWakeService();
                if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED ||
                    checkSelfPermission(Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
                    status.setText("JARVIS active. Call/SMS permission denied: those actions will open the phone app for manual completion.");
                }
            } else {
                status.setText("Microphone permission is required. Enable it in Android App Settings.");
            }
        }
    }

    private void startListening() {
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
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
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
                String said = (matches == null || matches.isEmpty()) ? "" : matches.get(0);
                if (said.isEmpty()) {
                    status.setText("I didn't catch that. Please try again.");
                } else {
                    status.setText("You: " + said + "\n\nJARVIS is thinking…");
                    askGemini(said);
                }
            }
            public void onPartialResults(Bundle b) {}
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
                if (code < 200 || code >= 300) throw new Exception("Gemini API error (" + code + "). Check the API key and API access.");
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
