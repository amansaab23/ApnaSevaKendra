package com.asglobal.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class WakeService extends Service {
    public static final String ACTION_START = "com.asglobal.jarvis.START_WAKE";
    public static final String ACTION_STOP = "com.asglobal.jarvis.STOP_WAKE";
    private static final String CHANNEL = "jarvis_mic";
    private static final int NOTIFICATION_ID = 7;
    private static final String PREFS = "jarvis_secure";
    private static final String KEY_ALIAS = "JARVIS_GEMINI_AES";
    private static final String GEMINI_URL = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private WakeWordEngine wakeWord;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private PowerManager.WakeLock wakeLock;
    private boolean shuttingDown = false;
    private String pendingAction = null;
    private String pendingNumber = null;
    private String pendingMessage = null;

    @Override public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        startForeground(NOTIFICATION_ID, buildNotification("Listening locally for “Hey Jarvis”."));
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "JARVIS:WakeListening");
        wakeLock.acquire();
        tts = new TextToSpeech(this, result -> {
            if (result == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("en", "IN"));
        });
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(android.os.Bundle params) {}
                @Override public void onBeginningOfSpeech() { updateNotification("Listening to your command."); }
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() { updateNotification("Processing your voice command."); }
                @Override public void onError(int error) {
                    if (!shuttingDown) {
                        updateNotification("Didn't catch that. Say “Hey Jarvis” again.");
                        resumeWakeWord(1800);
                    }
                }
                @Override public void onResults(android.os.Bundle results) {
                    ArrayList<String> matches = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String command = (matches == null || matches.isEmpty()) ? "" : matches.get(0);
                    if (command.trim().isEmpty()) {
                        resumeWakeWord(1200);
                    } else if (!handlePhoneCommand(command)) {
                        askGemini(command);
                    }
                }
                @Override public void onPartialResults(android.os.Bundle partialResults) {}
                @Override public void onEvent(int eventType, android.os.Bundle params) {}
            });
        }
        wakeWord = new WakeWordEngine(this, () -> onWakeDetected());
        wakeWord.start();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private void onWakeDetected() {
        if (shuttingDown) return;
        updateNotification("Hey Jarvis detected. Listening for your command.");
        if (tts != null) tts.speak("Yes, I am listening.", TextToSpeech.QUEUE_FLUSH, null, "wake_ack");
        handler.postDelayed(this::startCommandListening, 900);
    }

    private void startCommandListening() {
        if (shuttingDown) return;
        if (recognizer == null) {
            updateNotification("Speech recognition is unavailable on this phone.");
            resumeWakeWord(3500);
            return;
        }
        try {
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            intent.putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to JARVIS");
            recognizer.startListening(intent);
        } catch (Exception e) {
            updateNotification("Voice input could not start. Say “Hey Jarvis” again.");
            resumeWakeWord(2500);
        }
    }


    /**
     * Handles a small, explicit allow-list of phone actions.
     * Calls open the system dialer (never place a call silently).
     * Messages open the SMS composer with text prefilled (the user presses Send).
     */
    private boolean handlePhoneCommand(String command) {
        String normalized = command == null ? "" : command.trim();
        String lower = normalized.toLowerCase(Locale.ROOT);

        if (pendingAction != null) {
            if (lower.matches("(?s).*(\\byes\\b|\\bconfirm\\b|ਹਾਂ|ਹਾਂਜੀ|ਠੀਕ ਹੈ|करो|हाँ|जी हाँ).*")) {
                String action = pendingAction;
                String number = pendingNumber;
                String message = pendingMessage;
                clearPendingAction();
                executePhoneAction(action, number, message);
                return true;
            }
            if (lower.matches("(?s).*(\\bno\\b|\\bcancel\\b|ਨਹੀਂ|ਰੱਦ|नहीं|रद्द).*")) {
                clearPendingAction();
                speakAndResume("ਠੀਕ ਹੈ, ਮੈਂ ਰੱਦ ਕਰ ਦਿੱਤਾ।");
                return true;
            }
            clearPendingAction();
        }

        Matcher numberMatcher = Pattern.compile("(?<!\\d)(?:\\+?91[ -]?)?[6-9]\\d{9}(?!\\d)").matcher(normalized);
        if (!numberMatcher.find()) return false;
        String number = numberMatcher.group().replaceAll("[^0-9+]", "");
        if (number.startsWith("+91")) number = number.substring(3);
        else if (number.startsWith("91") && number.length() == 12) number = number.substring(2);

        boolean isWhatsApp = lower.matches("(?s).*(\\bwhatsapp\\b|ਵਟਸਐਪ|व्हाट्सऐप).*");
        boolean isMessage = isWhatsApp || lower.matches("(?s).*(\\b(message|text|sms)\\b|ਮੈਸੇਜ|ਸੁਨੇਹਾ|मैसेज|संदेश).*");
        boolean isCall = lower.matches("(?s).*(\\b(call|phone|dial|ring)\\b|ਕਾਲ|ਫੋਨ|ਫ਼ੋਨ|ਕਰੋ|कॉल|फोन).*");
        if (!isMessage && !isCall) return false;

        pendingNumber = number;
        if (isMessage) {
            Matcher bodyMatcher = Pattern.compile("(?i)(?:\\b(?:saying|that|message is)\\b|ਕਿ|ਲਿਖੋ|कि|लिखो)\\s+(.+)$").matcher(normalized);
            pendingMessage = bodyMatcher.find() ? bodyMatcher.group(1).trim() : "";
            pendingAction = isWhatsApp ? "whatsapp" : "sms";
            if (isWhatsApp) {
                speakAndResume("ਕੀ ਮੈਂ " + number + " ਲਈ WhatsApp chat ਖੋਲ੍ਹਾਂ? ਹਾਂ ਜਾਂ ਨਹੀਂ ਕਹੋ।");
            } else {
                speakAndResume("ਕੀ ਮੈਂ " + number + " ਲਈ SMS ਮੈਸੇਜ ਤਿਆਰ ਕਰਾਂ? ਹਾਂ ਜਾਂ ਨਹੀਂ ਕਹੋ।");
            }
        } else {
            pendingMessage = null;
            pendingAction = "call";
            speakAndResume("ਕੀ ਮੈਂ " + number + " ਦਾ ਨੰਬਰ ਡਾਇਲਰ ਵਿੱਚ ਖੋਲ੍ਹਾਂ? ਹਾਂ ਜਾਂ ਨਹੀਂ ਕਹੋ।");
        }
        handler.postDelayed(this::clearPendingAction, 30000);
        return true;
    }

    private void executePhoneAction(String action, String number, String message) {
        try {
            Intent intent;
            if ("call".equals(action)) {
                intent = new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + number));
            } else if ("whatsapp".equals(action)) {
                String text = message == null ? "" : message;
                String uri = "https://wa.me/91" + number + (text.isEmpty() ? "" : "?text=" + android.net.Uri.encode(text));
                intent = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri));
            } else {
                intent = new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + number));
                if (message != null && !message.isEmpty()) intent.putExtra("sms_body", message);
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            if ("call".equals(action)) {
                speakAndResume("ਡਾਇਲਰ ਖੁੱਲ੍ਹ ਗਿਆ ਹੈ। ਕਾਲ ਕਰਨ ਲਈ ਫੋਨ ਵਿੱਚ ਬਟਨ ਦਬਾਓ।");
            } else if ("whatsapp".equals(action)) {
                speakAndResume("WhatsApp chat ਖੁੱਲ੍ਹ ਗਈ ਹੈ। ਮੈਸੇਜ ਚੈੱਕ ਕਰਕੇ Send ਤੁਸੀਂ ਖੁਦ ਦਬਾਓ।");
            } else {
                speakAndResume("SMS ਐਪ ਖੁੱਲ੍ਹ ਗਈ ਹੈ। ਮੈਸੇਜ ਚੈੱਕ ਕਰਕੇ Send ਦਬਾਓ।");
            }
        } catch (Exception e) {
            speakAndResume("ਮਾਫ਼ ਕਰਨਾ, ਫੋਨ ਐਪ ਨਹੀਂ ਖੁੱਲ੍ਹ ਸਕੀ।");
        }
    }

    private void clearPendingAction() {
        pendingAction = null;
        pendingNumber = null;
        pendingMessage = null;
    }

    private void askGemini(String prompt) {
        updateNotification("JARVIS is thinking.");
        network.execute(() -> {
            HttpURLConnection connection = null;
            try {
                String key = readEncrypted();
                if (key == null || key.isEmpty()) throw new Exception("Open JARVIS once and save your Gemini API key.");
                JSONObject part = new JSONObject().put("text",
                    "You are JARVIS, a helpful personal voice assistant. Reply naturally and concisely in the same language the user speaks. Support Punjabi (Gurmukhi), Hindi and English. If the user mixes languages, respond in the same mix. User said: " + prompt);
                JSONObject body = new JSONObject()
                    .put("contents", new JSONArray().put(new JSONObject().put("parts", new JSONArray().put(part))))
                    .put("generationConfig", new JSONObject().put("temperature", 0.6).put("maxOutputTokens", 700));
                URL url = new URL(GEMINI_URL + java.net.URLEncoder.encode(key, "UTF-8"));
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(20000);
                connection.setReadTimeout(30000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream out = connection.getOutputStream()) {
                    out.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code = connection.getResponseCode();
                BufferedReader reader = new BufferedReader(new InputStreamReader(
                    code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream(),
                    StandardCharsets.UTF_8));
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) response.append(line);
                if (code < 200 || code >= 300) throw new Exception("Gemini API error (" + code + "). Check API key or access.");
                JSONObject parsed = new JSONObject(response.toString());
                String answer = parsed.getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text").trim();
                handler.post(() -> speakAnswer(answer));
            } catch (Exception e) {
                String message = e.getMessage() == null ? "Please check your internet and API key." : e.getMessage();
                handler.post(() -> {
                    updateNotification("JARVIS could not answer. " + message);
                    speakAndResume("Sorry, I could not complete that request.");
                });
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private void speakAnswer(String answer) {
        updateNotification("JARVIS is replying. Say “Hey Jarvis” again when ready.");
        if (tts == null) {
            resumeWakeWord(2500);
            return;
        }
        tts.setLanguage(detectLanguage(answer));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) {}
            @Override public void onDone(String id) {
                if ("jarvis_reply".equals(id)) resumeWakeWord(900);
            }
            @Override public void onError(String id) {
                if ("jarvis_reply".equals(id)) resumeWakeWord(900);
            }
        });
        tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply");
    }

    private void speakAndResume(String message) {
        if (tts != null) {
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) {}
                @Override public void onDone(String id) {
                    if ("jarvis_prompt".equals(id)) resumeWakeWord(800);
                }
                @Override public void onError(String id) {
                    if ("jarvis_prompt".equals(id)) resumeWakeWord(800);
                }
            });
            tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_prompt");
        } else {
            resumeWakeWord(1500);
        }
    }

    private void resumeWakeWord(long delayMs) {
        handler.postDelayed(() -> {
            if (!shuttingDown && wakeWord != null) {
                updateNotification("Listening locally for “Hey Jarvis”.");
                try { wakeWord.resume(); } catch (Exception ignored) {}
            }
        }, delayMs);
    }

    private Locale detectLanguage(String text) {
        for (int i = 0; i < text.length(); i++) {
            Character.UnicodeBlock block = Character.UnicodeBlock.of(text.charAt(i));
            if (block == Character.UnicodeBlock.GURMUKHI) return new Locale("pa", "IN");
            if (block == Character.UnicodeBlock.DEVANAGARI) return new Locale("hi", "IN");
        }
        return new Locale("en", "IN");
    }

    private String readEncrypted() throws Exception {
        android.content.SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        String ivText = prefs.getString("key_iv", null);
        String dataText = prefs.getString("key_data", null);
        if (ivText == null || dataText == null) return null;
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        SecretKey secret = (SecretKey) store.getKey(KEY_ALIAS, null);
        if (secret == null) throw new Exception("Gemini key not found. Save it again in JARVIS.");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, secret, new GCMParameterSpec(128, Base64.decode(ivText, Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(dataText, Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL, "JARVIS voice assistant", NotificationManager.IMPORTANCE_LOW));
        }
    }

    private Notification buildNotification(String message) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return builder.setContentTitle("JARVIS is active")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentIntent(pending)
            .setOngoing(true)
            .build();
    }

    private void updateNotification(String message) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        manager.notify(NOTIFICATION_ID, buildNotification(message));
    }

    @Override public void onDestroy() {
        shuttingDown = true;
        if (wakeWord != null) wakeWord.release();
        if (recognizer != null) { recognizer.cancel(); recognizer.destroy(); }
        if (tts != null) { tts.stop(); tts.shutdown(); }
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        network.shutdownNow();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
