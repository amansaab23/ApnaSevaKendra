package com.asglobal.jarvis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.database.Cursor;
import android.provider.ContactsContract;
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
    public static final String ACTION_LISTEN_NOW = "com.asglobal.jarvis.LISTEN_NOW";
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
    private final ArrayList<String[]> pendingContactMatches = new ArrayList<>();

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
                    } else if (!handlePhoneCommand(command) && !handleAppCommand(command)) {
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
        if (intent != null && ACTION_LISTEN_NOW.equals(intent.getAction())) {
            handler.postDelayed(this::startCommandListening, 350);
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
        if (wakeWord != null) wakeWord.pause();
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
     * Launch common phone apps directly from natural voice commands.
     * Unknown requests continue to Gemini.
     */
    private boolean handleAppCommand(String command) {
        String lower = command == null ? "" : command.toLowerCase(Locale.ROOT).trim();
        lower = lower.replace("hey jarvis", " ").replace("jarvis", " ").replace("please", " ");
        boolean openIntent = lower.contains("open") || lower.contains("launch") || lower.contains("start")
            || lower.contains("kholo") || lower.contains("khol") || lower.contains("chalao")
            || lower.contains("ਖੋਲ੍ਹੋ") || lower.contains("ਖੋਲ") || lower.contains("ਚਲਾਓ")
            || lower.contains("खोलो") || lower.contains("चलाओ");
        if (!openIntent) return false;

        String packageName = null;
        String spokenName = null;
        Intent launch = null;

        if (lower.contains("youtube") || lower.contains("you tube")) {
            packageName = "com.google.android.youtube"; spokenName = "YouTube";
        } else if (lower.contains("chrome") || lower.contains("browser")) {
            packageName = "com.android.chrome"; spokenName = "Chrome";
        } else if (lower.contains("google")) {
            packageName = "com.google.android.googlequicksearchbox"; spokenName = "Google";
        } else if (lower.contains("camera") || lower.contains("ਕੈਮਰਾ") || lower.contains("कैमरा")) {
            spokenName = "Camera"; launch = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE);
        } else if (lower.contains("whatsapp") || lower.contains("ਵਟਸਐਪ")) {
            packageName = "com.whatsapp"; spokenName = "WhatsApp";
        } else if (lower.contains("maps") || lower.contains("map")) {
            packageName = "com.google.android.apps.maps"; spokenName = "Google Maps";
        } else if (lower.contains("gmail") || lower.contains("email")) {
            packageName = "com.google.android.gm"; spokenName = "Gmail";
        } else if (lower.contains("settings") || lower.contains("setting")) {
            spokenName = "Settings"; launch = new Intent(android.provider.Settings.ACTION_SETTINGS);
        } else if (lower.contains("calculator") || lower.contains("calc")) {
            spokenName = "Calculator";
            launch = getPackageManager().getLaunchIntentForPackage("com.google.android.calculator");
            if (launch == null) launch = getPackageManager().getLaunchIntentForPackage("com.android.calculator2");
        } else if (lower.contains("clock") || lower.contains("alarm")) {
            spokenName = "Clock";
            launch = getPackageManager().getLaunchIntentForPackage("com.google.android.deskclock");
            if (launch == null) launch = getPackageManager().getLaunchIntentForPackage("com.android.deskclock");
        } else if (lower.contains("contacts") || lower.contains("contact")) {
            spokenName = "Contacts";
            launch = new Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI);
        } else if (lower.contains("phone") || lower.contains("dialer")) {
            spokenName = "Phone"; launch = new Intent(Intent.ACTION_DIAL);
        } else if (lower.contains("gallery") || lower.contains("photos")) {
            packageName = "com.google.android.apps.photos"; spokenName = "Photos";
        } else if (lower.contains("play store") || lower.contains("playstore")) {
            packageName = "com.android.vending"; spokenName = "Play Store";
        }

        if (spokenName == null) return false;
        try {
            if (launch == null && packageName != null) launch = getPackageManager().getLaunchIntentForPackage(packageName);
            if (launch == null && ("YouTube".equals(spokenName) || "Google".equals(spokenName))) {
                String url = "YouTube".equals(spokenName) ? "https://www.youtube.com" : "https://www.google.com";
                launch = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url));
            }
            if (launch == null) {
                speakAndResume(spokenName + " app is not installed on this phone.");
                return true;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
            speakAndResume("Opening " + spokenName + ".");
        } catch (Exception e) {
            speakAndResume("Could not open " + spokenName + ". Please check if it is installed.");
        }
        return true;
    }

    /**
     * Direct phone actions only run when the spoken command clearly names
     * the action and contains a valid Indian mobile number.
     */
    private boolean handlePhoneCommand(String command) {
        String normalized = command == null ? "" : command.trim();
        String lower = normalized.toLowerCase(Locale.ROOT);

        if ("choose_contact".equals(pendingAction)) {
            String choice = lower.replaceAll("[^0-9]", "");
            int index = -1;
            if (!choice.isEmpty()) {
                try { index = Integer.parseInt(choice) - 1; } catch (Exception ignored) {}
            } else if (lower.matches(".*(first|one|ਪਹਿਲਾ|ਪਹਿਲੀ|पहला|एक).*")) index = 0;
            else if (lower.matches(".*(second|two|ਦੂਜਾ|ਦੂਜੀ|दूसरा|दो).*")) index = 1;
            if (index >= 0 && index < pendingContactMatches.size()) {
                String[] chosen = pendingContactMatches.get(index);
                pendingContactMatches.clear();
                pendingAction = null;
                executePhoneAction("call", chosen[1], null);
            } else {
                pendingContactMatches.clear();
                pendingAction = null;
                speakAndResume("ਚੋਣ ਸਮਝ ਨਹੀਂ ਆਈ। ਕਿਰਪਾ ਕਰਕੇ ਨਾਮ ਨਾਲ ਦੁਬਾਰਾ ਕਾਲ ਕਹੋ।");
            }
            return true;
        }

        if ("sms_body".equals(pendingAction)) {
            if (lower.matches("(?s).*(\\b(cancel|stop)\\b|ਰੱਦ|ਨਹੀਂ|रद्द|नहीं).*")) {
                clearPendingAction();
                speakAndResume("ਠੀਕ ਹੈ, ਮੈਸੇਜ ਰੱਦ ਕਰ ਦਿੱਤਾ।");
                return true;
            }
            String number = pendingNumber;
            clearPendingAction();
            String body = normalized.trim();
            if (!body.isEmpty()) executePhoneAction("sms", number, body);
            else speakAndResume("ਮੈਸੇਜ ਖਾਲੀ ਹੈ। ਮੈਂ ਨਹੀਂ ਭੇਜਿਆ।");
            return true;
        }

        Matcher numberMatcher = Pattern.compile("(?<!\\d)(?:\\+?91[ -]?)?[6-9]\\d{9}(?!\\d)").matcher(normalized);
        if (!numberMatcher.find()) {
            boolean callIntent = lower.matches("(?s).*(\\b(call|phone|dial|ring)\\b|ਕਾਲ|ਫੋਨ|ਫ਼ੋਨ|ਕਰੋ|ਲਗਾ|ਲਾ ਦੇ|कॉल|फोन|लगाओ|करो).*");
            if (!callIntent) return false;
            String contactName = normalized.replaceAll("(?i)\\b(hey\\s+jarvis|jarvis|please|call|phone|dial|ring|to|nu|noo|te|la|lagaa|laga|kar|karo|de|do)\\b", " ");
            contactName = contactName.replaceAll("(ਕਾਲ|ਫੋਨ|ਫ਼ੋਨ|ਨੂੰ|ਨੁੰ|ਤੇ|ਲਗਾ ਦਿਓ|ਲਗਾ ਦੇ|ਲਾ ਦੇ|ਕਰੋ|ਕਰ|ਹੈ|ਜਾਰਵਿਸ|ਕਾਲ ਕਰੋ|ਕਾਲ ਲਗਾ ਦਿਓ|ਕਾਲ ਲਾ ਦੇ|ਕਰ ਦੇ|करो|कॉल|फोन|लगाओ|लगाइए|कर दो|को)", " ");
            contactName = contactName.replaceAll("[,.:;!?]", " ").trim().replaceAll("\\s+", " ");
            if (contactName.isEmpty()) {
                speakAndResume("ਕਿਸ contact ਨੂੰ ਕਾਲ ਕਰਨੀ ਹੈ? ਨਾਮ ਦੱਸੋ।");
                return true;
            }
            if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                speakAndResume("Contacts permission ਨਹੀਂ ਮਿਲੀ। JARVIS settings ਵਿੱਚ Contacts permission ਦਿਓ।");
                return true;
            }
            ArrayList<String[]> matches = findContacts(contactName);
            if (matches.isEmpty()) {
                speakAndResume(contactName + " ਨਾਮ ਦਾ contact ਨਹੀਂ ਮਿਲਿਆ।");
            } else if (matches.size() == 1) {
                executePhoneAction("call", matches.get(0)[1], null);
            } else {
                pendingContactMatches.clear();
                pendingContactMatches.addAll(matches);
                StringBuilder prompt = new StringBuilder("ਇਸ ਨਾਮ ਦੇ ਕਈ contacts ਹਨ। ");
                for (int i = 0; i < Math.min(matches.size(), 4); i++) prompt.append(i + 1).append(". ").append(matches.get(i)[0]).append("। ");
                prompt.append("ਜਿਸ ਨੂੰ ਕਾਲ ਕਰਨੀ ਹੈ ਉਸ ਦਾ ਨੰਬਰ ਬੋਲੋ।");
                pendingAction = "choose_contact";
                speakAndResume(prompt.toString());
            }
            return true;
        }
        String number = numberMatcher.group().replaceAll("[^0-9+]", "");
        if (number.startsWith("+91")) number = number.substring(3);
        else if (number.startsWith("91") && number.length() == 12) number = number.substring(2);

        boolean isWhatsApp = lower.matches("(?s).*(\\bwhatsapp\\b|ਵਟਸਐਪ|व्हाट्सऐप).*");
        boolean isMessage = isWhatsApp || lower.matches("(?s).*(\\b(send|message|text|sms|bhej|bhejo)\\b|ਭੇਜੋ|ਭੇਜ ਦੇ|ਮੈਸੇਜ|ਸੁਨੇਹਾ|भेजो|भेज|मैसेज|संदेश).*");
        boolean isCall = lower.matches("(?s).*(\\b(call|phone|dial|ring)\\b|ਕਾਲ|ਫੋਨ|ਫ਼ੋਨ|कॉल|फोन).*");
        if (!isMessage && !isCall) return false;

        if (isCall && !isMessage) {
            executePhoneAction("call", number, null);
            return true;
        }

        String body = extractMessageBody(normalized, number);
        if (body.isEmpty()) {
            if (isWhatsApp) {
                executePhoneAction("whatsapp", number, "");
            } else {
                pendingAction = "sms_body";
                pendingNumber = number;
                speakAndResume("ਕਿਹੜਾ SMS ਭੇਜਣਾ ਹੈ? ਮੈਸੇਜ ਬੋਲੋ।");
            }
            return true;
        }
        executePhoneAction(isWhatsApp ? "whatsapp" : "sms", number, body);
        return true;
    }

    private ArrayList<String[]> findContacts(String name) {
        ArrayList<String[]> found = new ArrayList<>();
        Cursor cursor = null;
        try {
            String[] projection = {
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            };
            cursor = getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                new String[]{"%" + name + "%"},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
            );
            if (cursor != null) {
                while (cursor.moveToNext() && found.size() < 8) {
                    String display = cursor.getString(0);
                    String phone = cursor.getString(1);
                    if (phone == null) continue;
                    phone = phone.replaceAll("[^0-9+]", "");
                    if (phone.startsWith("+91")) phone = phone.substring(3);
                    else if (phone.startsWith("91") && phone.length() == 12) phone = phone.substring(2);
                    if (phone.matches("[6-9]\\d{9}")) {
                        boolean duplicate = false;
                        for (String[] item : found) if (item[1].equals(phone)) duplicate = true;
                        if (!duplicate) found.add(new String[]{display, phone});
                    }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return found;
    }

    private String extractMessageBody(String command, String number) {
        String body = command.replace(number, " ");
        body = body.replaceAll("(?i)\\+?91[ -]?[6-9]\\d{9}", " ");
        body = body.replaceFirst("(?i)^\\s*(?:please\\s*)?(?:send|text|sms|message|whatsapp)\\b", " ");
        body = body.replaceFirst("^\\s*(?:ਮੈਸੇਜ|ਸੁਨੇਹਾ|ਭੇਜੋ|ਵਟਸਐਪ|मैसेज|संदेश|भेजो|व्हाट्सऐप)\\s*", " ");
        body = body.replaceFirst("(?i)^\\s*(?:this\\s+)?(?:message\\s+)?(?:saying|that|is|to)\\b", " ");
        body = body.replaceFirst("(?i)^\\s*(?:saying|that|is)\\b", " ");
        body = body.replaceFirst("(?i)^\\s*(?:te|nu|noo)\\b", " ");
        body = body.replaceFirst("^\\s*(?:ਤੇ|ਨੂੰ|ਨੁੰ)\\s*", " ");
        body = body.replaceFirst("(?i)\\s+(?:send|bhej|bhejo|bhej de|भेजो|भेज|ਭੇਜੋ|ਭੇਜ ਦੇ)\\s*$", " ");
        body = body.replaceFirst("(?i)\\bto\\s*$", " ");
        if (body.trim().equalsIgnoreCase("this") || body.trim().equalsIgnoreCase("message")) body = "";
        body = body.replaceAll("^[\\s,:;.-]+|[\\s,:;.-]+$", "").trim();
        return body;
    }

    private void executePhoneAction(String action, String number, String message) {
        try {
            if ("call".equals(action)) {
                if (checkSelfPermission(android.Manifest.permission.CALL_PHONE) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    Intent call = new Intent(Intent.ACTION_CALL, android.net.Uri.parse("tel:" + number));
                    call.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(call);
                    speakAndResume("ਹੁਣ ਕਾਲ ਲਗਾ ਰਿਹਾ ਹਾਂ।");
                } else {
                    Intent dial = new Intent(Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + number));
                    dial.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(dial);
                    speakAndResume("Call permission ਨਹੀਂ ਮਿਲੀ। Dialer ਖੁੱਲ੍ਹ ਗਿਆ ਹੈ; Call ਦਬਾਓ।");
                }
                return;
            }

            if ("sms".equals(action)) {
                if (message == null || message.trim().isEmpty()) {
                    speakAndResume("ਮੈਸੇਜ ਖਾਲੀ ਹੈ, ਇਸ ਲਈ ਨਹੀਂ ਭੇਜਿਆ।");
                    return;
                }
                if (checkSelfPermission(android.Manifest.permission.SEND_SMS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    android.telephony.SmsManager sms = android.telephony.SmsManager.getDefault();
                    if (message.length() > 160) {
                        java.util.ArrayList<String> parts = sms.divideMessage(message);
                        sms.sendMultipartTextMessage(number, null, parts, null, null);
                    } else {
                        sms.sendTextMessage(number, null, message, null, null);
                    }
                    speakAndResume("SMS ਭੇਜਣ ਦੀ ਬੇਨਤੀ ਭੇਜ ਦਿੱਤੀ ਹੈ।");
                } else {
                    Intent send = new Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:" + number));
                    send.putExtra("sms_body", message);
                    send.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(send);
                    speakAndResume("SMS permission ਨਹੀਂ ਮਿਲੀ। ਮੈਸੇਜ ਤਿਆਰ ਹੈ; Send ਦਬਾਓ।");
                }
                return;
            }

            if ("whatsapp".equals(action)) {
                String text = message == null ? "" : message;
                String uri = "https://wa.me/91" + number + (text.isEmpty() ? "" : "?text=" + android.net.Uri.encode(text));
                Intent whatsapp = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(uri));
                whatsapp.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(whatsapp);
                speakAndResume("WhatsApp chat ਖੁੱਲ੍ਹ ਗਈ ਹੈ। ਮੈਸੇਜ ਚੈੱਕ ਕਰਕੇ Send ਤੁਸੀਂ ਖੁਦ ਦਬਾਓ।");
            }
        } catch (Exception e) {
            speakAndResume("ਮਾਫ਼ ਕਰਨਾ, ਇਹ ਕਾਰਵਾਈ ਨਹੀਂ ਹੋ ਸਕੀ। Permission, SIM ਅਤੇ ਨੈੱਟਵਰਕ ਚੈੱਕ ਕਰੋ।");
        }
    }

    private void clearPendingAction() {
        pendingAction = null;
        pendingNumber = null;
        pendingMessage = null;
        pendingContactMatches.clear();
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
