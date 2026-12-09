package org.pocketorganizer;

import android.app.Activity;
import android.app.Presentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.hardware.display.DisplayManager;
import android.media.AudioTrack;
import android.media.AudioFormat;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.database.Cursor;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentLinkedQueue;

public final class MainActivity extends Activity implements DisplayManager.DisplayListener {
    private static final int INK = 0xffffffff;
    private static final int ORGANIZER_BLUE = 0xff000055;
    private final Handler ui = new Handler();
    private final Queue<Runnable> input = new ConcurrentLinkedQueue<>();
    private final List<String> history = new ArrayList<>();
    private final Set<Integer> arrows = new HashSet<>();
    private int movementGeneration;
    private int stickDirection;
    private volatile int cursorStick;
    private volatile boolean cursorClick;
    private final Set<String> revealedHints = new HashSet<>();
    private volatile boolean running;
    private final Object lifecycle = new Object();
    private boolean foreground;
    private int suspendRequested, suspendCompleted;
    private volatile int[] frame;
    private volatile int currentRoom = -1;
    private volatile long inventory;
    private volatile int gameAwards;
    private int displayedAwards = -1;
    private final Set<String> unlockedBadges = new HashSet<>();
    private final Set<String> achievementsAwaitingProgress = new HashSet<>();
    private final ArrayDeque<String> achievementPopups = new ArrayDeque<>();
    private String activeAchievement;
    private View achievementPopup;
    private final Runnable expireAchievementPopup = this::dismissAchievementPopup;
    private final Set<String> revealedBadges = new HashSet<>();
    private LinearLayout achievementList;
    private int displayedInventory = -1;
    private long displayedSnapshot = -1;
    private LinearLayout inventoryStrip, inventoryList;
    private int displayedRoom = -1;
    private RoomHints roomHints;
    private LinearLayout currentHints;
    private enum Opening { STARTUP, PHONE, PLAY }
    private volatile Opening opening = Opening.STARTUP;
    private Opening displayedOpening;
    private Thread engine;
    private File game;
    private volatile String gameDataError;
    private static final String[] PDF_NAMES = {"Game manual", "Greatest Hits", "Walkthrough"};
    private static final String[] PDF_FILES = {"game-manual.pdf", "greatest-hits.pdf", "walkthrough.pdf"};
    private static final String[][] PHONE_NUMBERS = {
        {"3787", "5968", "5633", "5834"},
        {"8627", "2737", "3642", "3425"},
        {"3825", "8487", "2868", "2867"},
        {"7448", "5464", "3425", "6262"}
    };
    private int manualIndex;
    private long lastPhoneSubmit;
    private SharedPreferences settings;
    private DisplayManager displays;
    private Presentation second;
    private GameView gameView;
    private LinearLayout organizer;
    private FrameLayout organizerHost;
    private EditText command;
    private String draft = "", last = "", tab = "Play";
    private int page;
    private Walkthrough.Step checkpoint;
    private String revealedObjective;
    private String utterance, lastPresentedHint;
    private boolean speaking;
    private boolean voiceStarted;
    private String activeBonus;
    private long dialogueStartedAt;
    private final Runnable finishSilentDialogue = this::finishDialogue;
    private int hintStage;
    private long speechSequence;
    private View hintPortrait;
    private TextView hintBubble, hintPrompt;
    private long lastPortraitTap;
    private int rapidTaps, jokeIndex;
    private static final String[] PORTRAIT_JOKES = {
        "Ow! That hurts. I've only got two frames of animation!",
        "Ha! That tickles. I didn't know pixels had nerves.",
        "Easy there. This beard is held on by eight pixels.",
        "I said tap for a hint, not tenderize the designer.",
        "Keep this up and my face is going to need a save slot.",
        "That's my nose, Larry. The parser is on the other tab.",
        "Okay, okay! You've found the secret percussion instrument."
    };
    private boolean precision, shifted;
    private Bitmap portrait;
    private android.graphics.Typeface organizerFont;
    private LinearLayout historyPanel;
    private android.speech.tts.TextToSpeech voice;
    private boolean voiceReady;
    private boolean pinned, swapped, single;
    private boolean restartPending;
    private enum SingleLayout { GAME, ORGANIZER, BOTH }
    private SingleLayout singleLayout = SingleLayout.BOTH;


    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        roomHints = new RoomHints(this);
        organizerFont = android.graphics.Typeface.createFromAsset(getAssets(), "VT323-Regular.ttf");
        settings = getSharedPreferences("organizer", MODE_PRIVATE);
        unlockedBadges.addAll(settings.getStringSet("achievements", Collections.emptySet()));
        achievementsAwaitingProgress.addAll(settings.getStringSet("achievement_reset_conditions", Collections.emptySet()));
        revealedBadges.addAll(settings.getStringSet("revealed_achievements", Collections.emptySet()));
        voice = new android.speech.tts.TextToSpeech(this, status -> {
            voiceReady = status == android.speech.tts.TextToSpeech.SUCCESS;
            if (voiceReady) voice.setOnUtteranceProgressListener(
                new android.speech.tts.UtteranceProgressListener() {
                    @Override public void onStart(String id) { updateSpeech(id, true); }
                    @Override public void onDone(String id) { updateSpeech(id, false); }
                    @Override public void onError(String id) {
                        ui.post(() -> {
                            if (!id.equals(utterance)) return;
                            utterance = null;
                            if (voiceStarted) finishDialogue();
                        });
                    }
                    @Override public void onStop(String id, boolean interrupted) { updateSpeech(id, false); }
                });
        });
        int oldManual = settings.getInt("manual_index", 0);
        int migratedManual = oldManual == 3 ? 2 : oldManual == 1 ? 1 : 0;
        manualIndex = Math.max(0, Math.min(PDF_FILES.length - 1,
            settings.getInt("manual_library_index", migratedManual)));
        page = settings.getInt(pageKey(), 0);
        last = settings.getString("last_command", "");
        pinned = settings.getBoolean("pin", false);
        swapped = settings.getBoolean("swap", false);
        single = settings.getBoolean("single", false);
        if (pinned) tab = "Manual";
        game = new File(getFilesDir(), "game");

        displays = getSystemService(DisplayManager.class);
        displays.registerDisplayListener(this, ui);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        fullscreen(getWindow());
        if (hasGame()) start();
    }

    private final Runnable redraw = new Runnable() {
        @Override public void run() {
            if (gameView != null) gameView.invalidate();
            if (displayedOpening != opening) {
                Opening next = opening;
                boolean phoneBookChanged = (displayedOpening == Opening.PHONE) != (next == Opening.PHONE);
                displayedOpening = next;
                if (phoneBookChanged || "Settings".equals(tab) || "Keyboard".equals(tab)) renderOrganizer();
            }
            int room = opening == Opening.PLAY ? currentRoom : -1;
            boolean roomChanged = displayedRoom != room;
            boolean readinessChanged = (displayedRoom < 0) != (room < 0);
            displayedRoom = room;
            long snapshot = room < 0 ? 0 : inventory;
            int flags = room < 0 ? 0 : gameAwards;
            if (room >= 0 && (roomChanged || displayedSnapshot != snapshot || displayedAwards != flags)) {
                boolean unlocked = false;
                for (Achievements.Badge badge : Achievements.ALL)
                    if (!achievementsAwaitingProgress.contains(badge.id()) && badge.condition().met(room, snapshot, flags))
                        unlocked |= unlockAchievement(badge);
                if (unlocked) saveAchievements();
            }
            displayedAwards = flags;
            if (readinessChanged || displayedInventory != (int)snapshot) {
                displayedInventory = (int)snapshot;
                renderInventory();
            }
            if (roomChanged || displayedSnapshot != snapshot) {
                displayedSnapshot = snapshot;
                Walkthrough.Step next = Walkthrough.next(room, snapshot);
                boolean stepChanged = !next.equals(checkpoint);
                boolean dialogueChanged = checkpoint == null || !next.hint().equals(checkpoint.hint());
                checkpoint = next;
                if (dialogueChanged) revealedObjective = null;
                if (roomChanged || dialogueChanged) {
                    if (roomChanged) {
                        hintStage = 0;
                        lastPresentedHint = null;
                        rapidTaps = 0;
                        stopSpeech();
                    }
                    if (hintBubble != null) showRoomDialogue();
                }
                if (roomChanged || stepChanged) updateRoomHints();
            }
            ui.postDelayed(this, 16);
        }
    };

    private boolean hasGame() {
        return gameDataError == null && GameFiles.isInstalled(game);
    }

    private void start() {
        start(false);
    }

    private void start(boolean fresh) {
        if (engine != null || !hasGame()) return;
        opening = Opening.STARTUP;
        currentRoom = -1;
        inventory = 0;
        gameAwards = 0;
        frame = null;
        running = true;
        engine = new Thread(() -> {
            synchronized (Core.class) {
                runGame(fresh);
            }
        }, "SCI runtime");
        engine.start();
        renderOrganizer();
    }

    private void runGame(boolean fresh) {
        File storage = new File(getFilesDir(), "scummvm");
        storage.mkdirs();
        boolean loaded = false;
        AudioTrack audio = null;
        boolean exited = false;
        try {
            try {
                GameFiles.verify(game);
            } catch (IOException invalidData) {
                gameDataError = invalidData.getMessage();
                throw invalidData;
            }
            File resume = new File(storage, "lsl2.1000");
            if (fresh) java.nio.file.Files.deleteIfExists(resume.toPath());
            loaded = Core.start(new File(game, GameFiles.LAUNCHER).getPath(), storage.getPath());
            if (!loaded) throw new IOException("ScummVM could not start the imported game");
            boolean restoring = resume.isFile();
            if (restoring) Core.requestResume(Core.LOAD_RESUME);
            int size = AudioTrack.getMinBufferSize(48000, AudioFormat.CHANNEL_OUT_STEREO,
                                                   AudioFormat.ENCODING_PCM_16BIT);
            if (size > 0) {
                audio = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(48000)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build())
                    .setBufferSizeInBytes(size * 2).setTransferMode(AudioTrack.MODE_STREAM).build();
            }
            long deadline = System.nanoTime();
            long nextSave = 0;
            int savedRoom = -1;
            long savedInventory = -1;
            boolean saving = false;
            boolean paused = true;
            while (true) {
                int suspend;
                synchronized (lifecycle) {
                    while (running && !foreground && suspendCompleted == suspendRequested)
                        lifecycle.wait();
                    suspend = suspendRequested;
                    if (!running && suspendCompleted == suspend) break;
                }
                if (suspendCompleted != suspend) {
                    if (audio != null) {
                        audio.pause();
                        audio.flush();
                    }
                    paused = true;
                    input.clear();
                    for (int direction = 273; direction <= 276; direction++)
                        Core.key(false, direction, 0);
                    Core.controller(0, 0, false);
                    Core.pointer(0, 0, false);
                    try {
                        if (opening == Opening.PLAY) {
                            if (!saving || Core.resumeResult() != 0)
                                Core.requestResume(Core.SAVE_RESUME);
                            for (int attempt = 0; attempt < 5 && Core.resumeResult() == 0; attempt++)
                                if (!Core.run()) { exited = true; break; }
                            if (Core.resumeResult() > 0) publishResume(storage, resume);
                            Core.requestResume(Core.CANCEL_RESUME);
                            saving = false;
                        }
                    } finally {
                        synchronized (lifecycle) {
                            suspendCompleted = suspend;
                            lifecycle.notifyAll();
                        }
                    }
                    if (exited) break;
                    continue;
                }
                if (paused) {
                    deadline = System.nanoTime();
                    if (audio != null) audio.play();
                    paused = false;
                }
                Runnable event;
                event = restoring ? null : input.poll();
                if (event != null) event.run();
                int stick = cursorStick;
                Core.controller((short)(stick >>> 16), (short)stick, cursorClick);
                if (!Core.run()) {
                    exited = true;
                    break;
                }
                int result = Core.resumeResult();
                if (restoring && result != 0) {
                    restoring = false;
                    if (result > 0) opening = Opening.PLAY;
                    input.clear();
                }
                inventory = Core.inventory();
                gameAwards = Core.awards();
                currentRoom = Core.room();
                frame = Core.frame();
                classifyOpening(frame);
                long now = android.os.SystemClock.uptimeMillis();
                if (saving && result != 0) {
                    saving = false;
                    if (result > 0) publishResume(storage, resume);
                    savedRoom = currentRoom;
                    savedInventory = inventory;
                    nextSave = now + 30_000;
                }
                if (!restoring && !saving && opening == Opening.PLAY &&
                    (now >= nextSave || currentRoom != savedRoom || inventory != savedInventory)) {
                    Core.requestResume(Core.SAVE_RESUME);
                    saving = true;
                }
                short[] samples = Core.audio();
                if (audio != null && samples != null)
                    audio.write(samples, 0, samples.length, AudioTrack.WRITE_NON_BLOCKING);
                deadline += 16666667;
                long remaining = deadline - System.nanoTime();
                if (remaining > 0) Thread.sleep(remaining / 1000000, (int)(remaining % 1000000));
                else if (remaining < -50000000) deadline = System.nanoTime();
            }
        } catch (Exception | LinkageError error) {
            android.util.Log.e("PocketOrganizer", "Runtime failed", error);
            ui.post(() -> toast(error.getMessage()));
        } finally {
            running = false;
            if (audio != null) audio.release();
            if (loaded) Core.stop();
            boolean gameQuit = exited;
            ui.post(() -> {
                engine = null;
                if (restartPending && !isFinishing() && !isDestroyed()) {
                    restartPending = false;
                    start(true);
                    return;
                }
                if (gameDataError != null) renderOrganizer();
                if (gameQuit && !isFinishing() && !isDestroyed()) finish();
            });
        }
    }

    private void publishResume(File storage, File resume) {
        try {
            android.system.Os.rename(new File(storage, "lsl2.1001").getPath(), resume.getPath());
        } catch (android.system.ErrnoException error) {
            android.util.Log.w("PocketOrganizer", "Could not replace resume save", error);
        }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused) fullscreen(getWindow());
    }

    private void fullscreen(android.view.Window window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        window.getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    private void arrange() {
        rememberDraft();
        dismissSecond();
        Display display = null;
        if (!single) {
            for (Display candidate : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION))
                if (candidate.getState() != Display.STATE_OFF) { display = candidate; break; }
        }
        LinearLayout root = column(this);
        root.setBackgroundColor(Color.BLACK);
        if (display != null) {
            second = new Presentation(this, display) {
                @Override public boolean dispatchKeyEvent(KeyEvent event) {
                    return routeGameKey(event) || super.dispatchKeyEvent(event);
                }
                @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
                    return routeGameMotion(event) || super.dispatchGenericMotionEvent(event);
                }
                @Override public void onWindowFocusChanged(boolean focused) {
                    super.onWindowFocusChanged(focused);
                    if (focused) fullscreen(getWindow());
                }
            };
            second.getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            Context secondary = second.getContext();
            gameView = new GameView(swapped ? secondary : this);
            createOrganizer(swapped ? this : secondary);
            root.addView(swapped ? organizerHost : gameView, -1, -1);
            View secondContent = swapped ? gameView : organizerHost;
            second.setContentView(secondContent);
            try { second.show(); fullscreen(second.getWindow()); }
            catch (WindowManager.InvalidDisplayException error) {
                second = null;
                fallback(root);
            }
        } else fallback(root);
        gameView.setForeground(new CrtFilter());
        organizer.setBackgroundColor(ORGANIZER_BLUE);
        setContentView(root);
        renderOrganizer();
        showAchievementPopup();
    }

    private void createOrganizer(Context context) {
        organizer = column(context);
        organizerHost = new FrameLayout(context);
        organizerHost.addView(organizer, new FrameLayout.LayoutParams(-1, -1));
        achievementPopup = null;
    }

    private void fallback(LinearLayout root) {
        root.removeAllViews();
        root.setOrientation(LinearLayout.HORIZONTAL);
        gameView = new GameView(this);
        createOrganizer(this);
        if (singleLayout != SingleLayout.ORGANIZER)
            root.addView(gameView, new LinearLayout.LayoutParams(0, -1, 1));
        if (singleLayout != SingleLayout.GAME)
            root.addView(organizerHost, new LinearLayout.LayoutParams(0, -1, 1));
    }

    private void setSingleLayout(SingleLayout layout) {
        if (layout == singleLayout) return;
        singleLayout = layout;
        if (layout == SingleLayout.GAME) stopSpeech();
        arrange();
    }

    private void dismissSecond() {
        if (second == null) return;
        second.dismiss();
        second = null;
    }

    @Override public void onDisplayAdded(int id) { if (foreground) arrange(); }
    @Override public void onDisplayRemoved(int id) { if (foreground) arrange(); }
    @Override public void onDisplayChanged(int id) {
        if (!foreground || id == Display.DEFAULT_DISPLAY || single) return;
        boolean available = false;
        for (Display display : displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION))
            available |= display.getState() != Display.STATE_OFF;
        if (available != (second != null)) arrange();
    }

    @Override protected void onDestroy() {
        synchronized (lifecycle) {
            running = false;
            lifecycle.notifyAll();
        }
        ui.removeCallbacksAndMessages(null);
        if (voice != null) voice.shutdown();
        displays.unregisterDisplayListener(this);
        dismissSecond();
        super.onDestroy();
    }

    private LinearLayout column(Context context) {
        LinearLayout result = new LinearLayout(context);
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }

    private Button button(LinearLayout parent, String label, Runnable action) {
        Button button = new Button(parent.getContext());
        button.setText(label);
        button.setAllCaps(false);
        button.setTypeface(organizerFont);
        button.setTextSize(20);
        button.setFocusable(true);
        button.setTextColor(Color.WHITE);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xff0000aa);
        bg.setCornerRadius(0);
        bg.setStroke(2, 0xff5555ff);
        android.graphics.drawable.GradientDrawable active = new android.graphics.drawable.GradientDrawable();
        active.setColor(0xff007777);
        active.setCornerRadius(0);
        active.setStroke(3, INK);
        android.graphics.drawable.GradientDrawable focus = new android.graphics.drawable.GradientDrawable();
        focus.setColor(0xffaa5500);
        focus.setCornerRadius(0);
        focus.setStroke(4, 0xffffff55);
        android.graphics.drawable.StateListDrawable state = new android.graphics.drawable.StateListDrawable();
        state.addState(new int[]{android.R.attr.state_activated}, focus);
        state.addState(new int[]{android.R.attr.state_selected}, active);
        state.addState(new int[]{}, bg);
        button.setBackground(state);
        LinearLayout.LayoutParams spacing = new LinearLayout.LayoutParams(-2, -2);
        spacing.setMargins(4, 4, 4, 4);
        button.setLayoutParams(spacing);
        button.setOnClickListener(v -> action.run());
        parent.addView(button);
        return button;
    }

    private TextView text(LinearLayout parent, String value) {
        TextView view = new TextView(parent.getContext());
        view.setText(value);
        view.setTextColor(INK);
        view.setTextSize(20);
        view.setTypeface(organizerFont);
        view.setPadding(8, 4, 8, 4);
        parent.addView(view);
        return view;
    }

    private LinearLayout strip(LinearLayout parent) {
        HorizontalScrollView scroll = new HorizontalScrollView(parent.getContext());
        scroll.setFillViewport(false);
        LinearLayout row = new LinearLayout(parent.getContext());
        scroll.addView(row);
        parent.addView(scroll, -1, -2);
        return row;
    }

    private void rememberDraft() {
        if (command != null) draft = command.getText().toString();
        command = null;
    }

    private void show(String next) {
        rememberDraft();
        if (!next.equals("A.I Lowe")) stopSpeech();
        tab = next;
        renderOrganizer();
    }

    private void renderOrganizer() {
        if (organizer == null) return;
        boolean showingPhoneBook = opening == Opening.PHONE;
        organizerHost.setForeground(showingPhoneBook || "Manual".equals(tab) ? null : new CrtFilter());
        rememberDraft();
        organizer.removeAllViews();
        inventoryStrip = null;
        historyPanel = null;
        currentHints = null;
        inventoryList = null;
        achievementList = null;
        hintPortrait = null;
        hintBubble = null;
        hintPrompt = null;
        if (second == null && singleLayout == SingleLayout.GAME) return;
        if (showingPhoneBook) {
            renderPhoneBook();
            return;
        }
        LinearLayout tabs = new LinearLayout(organizer.getContext());
        tabs.setBaselineAligned(false);
        tabs.setBackgroundColor(0xff00aaaa);
        organizer.addView(tabs, -1, -2);
        for (String label : new String[]{"Play", "Inventory", "Manual", "Keyboard", "A.I Lowe", "Achievements", "Settings"}) {
            Button entry = compact(button(tabs, label, () -> show(label)), false);
            entry.setHorizontallyScrolling(false);
            entry.setAutoSizeTextTypeUniformWithConfiguration(8, 23, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
            entry.setSelected(label.equals(tab));
        }
        inventoryStrip = strip(organizer);
        inventoryStrip.setGravity(android.view.Gravity.CENTER_VERTICAL);
        renderInventory();
        if (tab.equals("Keyboard")) {
            LinearLayout keyboard = column(organizer.getContext());
            organizer.addView(keyboard, new LinearLayout.LayoutParams(-1, 0, 1));
            renderKeyboard(keyboard);
            return;
        }
        if (tab.equals("A.I Lowe")) {
            LinearLayout hintPanel = column(organizer.getContext());
            organizer.addView(hintPanel, new LinearLayout.LayoutParams(-1, 0, 1));
            renderHints(hintPanel);
            return;
        }
        if (tab.equals("Manual")) {
            LinearLayout manuals = column(organizer.getContext());
            organizer.addView(manuals, new LinearLayout.LayoutParams(-1, 0, 1));
            renderManual(manuals);
            return;
        }
        ScrollView scroll = new ScrollView(organizer.getContext());
        LinearLayout content = column(organizer.getContext());
        scroll.addView(content);
        organizer.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        switch (tab) {
            case "Settings": renderSettings(content); break;
            case "Achievements":
                achievementList = content;
                renderAchievements();
                break;
            case "Inventory":
                editor(content);
                inventoryList = column(content.getContext());
                content.addView(inventoryList, -1, -2);
                renderInventory();
                break;
            default: renderPlay(content);
        }
    }

    private void renderInventory() {
        if (inventoryStrip == null) return;
        inventoryStrip.removeAllViews();
        if (inventoryList != null) inventoryList.removeAllViews();
        text(inventoryStrip, displayedRoom < 0 ? "Inventory · Waiting for game"
            : displayedInventory == 0 ? "Inventory · Empty" : "Inventory");
        for (int i = 0; i < Walkthrough.ITEMS.length; i++) {
            if (displayedInventory < 0 || (displayedInventory & (1 << i)) == 0) continue;
            String item = Walkthrough.ITEMS[i];
            Button chip = button(inventoryStrip, item, () -> insertItem(item));
            chip.setMinimumHeight(0);
            chip.setMinHeight(0);
            chip.setSingleLine();
            chip.setPadding(dp(chip, 8), 0, dp(chip, 8), 0);
            chip.setLayoutParams(new LinearLayout.LayoutParams(-2, dp(chip, 30)));
            if (inventoryList != null) button(inventoryList, item, () -> insertItem(item));
        }
    }

    private void insertItem(String item) {
        if (command == null) show("Play");
        if (command == null) return;
        int position = Math.max(0, command.getSelectionStart());
        String prefix = position > 0 && !Character.isWhitespace(command.getText().charAt(position - 1)) ? " " : "";
        int end = Math.max(position, command.getSelectionEnd());
        String suffix = end < command.length() && !Character.isWhitespace(command.getText().charAt(end)) ? " " : "";
        String insertion = prefix + item + suffix;
        command.getText().replace(position, end, insertion);
        command.setSelection(position + insertion.length());
    }

    private void renderPlay(LinearLayout content) {
        if (!hasGame()) {
            text(content, "Original game files required");
            text(content, "Copy RESOURCE.MAP, RESOURCE.001, RESOURCE.002, and RESOURCE.003 from your English DOS GOG installation to one folder on this device. Then select that folder below.");
            if (gameDataError != null) text(content, gameDataError);
            button(content, "Import game folder", () -> pickGame());
            return;
        }
        if (!running) button(content, "Start game", () -> start());
        text(content, "Parser commands");
        editor(content);
        currentHints = column(content.getContext());
        content.addView(currentHints, -1, -2);
        updateRoomHints();
        commandRows(content, new String[]{"Look", "Save game", "Restore game"}, 3, true);
        LinearLayout catalog = column(content.getContext());
        catalog.setVisibility(View.GONE);
        Button browse = button(content, "Browse other locations", () -> {});
        browse.setOnClickListener(v -> {
            boolean visible = catalog.getVisibility() == View.VISIBLE;
            catalog.setVisibility(visible ? View.GONE : View.VISIBLE);
            browse.setText(visible ? "Browse other locations" : "Hide other locations");
        });
        content.addView(catalog, -1, -2);
        renderCommandCatalog(catalog);
        text(content, "Command history");
        historyPanel = column(content.getContext());
        content.addView(historyPanel);
        updateHistory();
    }

    private void updateRoomHints() {
        if (currentHints == null) return;
        currentHints.removeAllViews();
        if (opening != Opening.PLAY) return;
        List<String> nextCommands = new ArrayList<>();
        if (checkpoint != null) {
            for (Walkthrough.Action action : checkpoint.actions())
                if (action.appliesIn(displayedRoom)) nextCommands.add(action.command());
        }
        RoomHints.Room room = roomHints.get(displayedRoom);
        if (room == null) {
            text(currentHints, displayedRoom < 0 ? "Waiting for the current room"
                : "No location hint for room " + displayedRoom);
        } else {
            text(currentHints, room.title());
            List<String> commands = new ArrayList<>();
            for (String command : room.commands()) {
                if (nextCommands.stream().noneMatch(command::equalsIgnoreCase)) commands.add(command);
            }
            if (room.commands().length == 0) {
                commandRows(currentHints, new String[]{room.clue()}, 1, false, true, displayedRoom);
            } else if (!commands.isEmpty()) {
                text(currentHints, "Scratch to reveal. Tap again to run.");
                commandRows(currentHints, commands.toArray(new String[0]), 2, true, true, displayedRoom);
            }
        }
        if (displayedRoom >= 0 && checkpoint != null) {
            renderNextStep(nextCommands);
        }
    }

    private void renderNextStep(List<String> nextCommands) {
        text(currentHints, "Next step");
        boolean revealed = checkpoint.hint().equals(revealedObjective);
        LinearLayout card = column(currentHints.getContext());
        android.graphics.drawable.GradientDrawable gray = new android.graphics.drawable.GradientDrawable();
        gray.setColor(ScratchCover.COATING_COLOR);
        gray.setStroke(dp(card, 1), 0xffc9d0d5);
        card.setBackground(gray);
        card.setMinimumHeight(Math.max(dp(card, 112), card.getResources().getDisplayMetrics().heightPixels / 3));
        int inset = dp(card, 12);
        card.setPadding(inset, inset, inset, inset);
        card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(-1, -2);
        space.setMargins(4, 4, 4, 4);
        currentHints.addView(card, space);
        TextView message = text(card, revealed ? checkpoint.hint() : "Ask A.i Lowe");
        message.setTextColor(0xff252f39);
        if (revealed) {
            commandRows(card, nextCommands.toArray(new String[0]), 2, true, false, displayedRoom);
        } else {
            message.setGravity(android.view.Gravity.CENTER);
            message.setTextSize(28);
            card.setOnClickListener(view -> show("A.I Lowe"));
        }
    }

    private void renderCommandCatalog(LinearLayout content) {
        text(content, "Rub across a hint to scratch it open. Tap the revealed command to run it.");
        commandGroup(content, "Eve’s house", new String[]{
            "Look around the scene", "Look at the garage", "Read the street sign",
            "Sing to the balcony", "Open Eve's bedroom window", "Look in Eve's pants",
            "Get the dollar bill from Eve's pants"});
        commandGroup(content, "Ball Road and the studio", new String[]{
            "Look at the scene", "Look at the bushes", "Look at the area",
            "Look at the street light", "Look at the door of the music store",
            "Look at the television studio", "Read the sign", "Look at the freeway",
            "Look at the Hollywood Hills", "Look over the wall at the Hollywood sign"});
        commandGroup(content, "Liquor store and Quikie Mart", new String[]{
            "Look at the liquor store", "Search through the store's garbage bin",
            "Look through the knothole in the fence", "Talk to the people through the knothole",
            "Look at the Quikie Mart", "Look in the Quikie Mart window", "Look at the clerk",
            "Talk to the southern woman", "Talk to her", "Look around the Quikie Mart",
            "Buy a lottery ticket", "Look at the soda dispenser",
            "Get a Grotesque Gulp from the dispenser", "Pay the clerk for the Grotesque Gulp"});
        commandGroup(content, "Later scenes (spoilers)", new String[]{
            "Show ticket", "Open drawer", "Wear swimsuit", "Swim", "Dive",
            "Climb out", "Move switch", "Get luggage", "Wear parachute", "Use parachute"});
        text(content, "Build a command");
        commandRows(content, ("ask beat bite bribe burn buy call carry change clean climb close crawl dance dive "
            + "drink eat enter escape exit face fix flirt fresh get give grip hear hello help hit hold hug jump "
            + "kick kiss knock laugh leap leave let lift light listen load lock look move name normal open order "
            + "pay play pocket present pull punch push read rest run search see shake shout show smell speak spend "
            + "spill spray steal swing take talk taste tell thanks throw touch turn unlock wait walk wave wink")
            .split(" "), 5, false);
    }

    private void commandGroup(LinearLayout content, String heading, String[] commands) {
        text(content, heading);
        commandRows(content, commands, 2, true, true);
    }

    private void commandRows(LinearLayout content, String[] commands, int columns, boolean execute) {
        commandRows(content, commands, columns, execute, false);
    }

    private void commandRows(LinearLayout content, String[] commands, int columns, boolean execute,
                             boolean covered) {
        commandRows(content, commands, columns, execute, covered, -1);
    }

    private void commandRows(LinearLayout content, String[] commands, int columns, boolean execute,
                             boolean covered, int room) {
        for (int offset = 0; offset < commands.length; offset += columns) {
            LinearLayout row = new LinearLayout(content.getContext());
            content.addView(row, -1, -2);
            for (int index = offset; index < Math.min(offset + columns, commands.length); index++) {
                String phrase = commands[index];
                String revealKey = room + ":" + phrase;
                boolean concealed = covered && !revealedHints.contains(revealKey);
                Button entry = button(row, phrase, () -> {});
                Runnable reveal = () -> {
                    revealedHints.add(revealKey);
                    entry.setForeground(null);
                    entry.setOnTouchListener(new HintTap());
                    entry.setContentDescription(null);
                };
                if (concealed) {
                    ScratchCover cover = new ScratchCover(organizerFont, reveal);
                    entry.setForeground(cover);
                    entry.setOnTouchListener(cover);
                    entry.setContentDescription("Scratch-off hint. Swipe to uncover.");
                } else if (covered) {
                    entry.setOnTouchListener(new HintTap());
                }
                entry.setOnClickListener(v -> {
                    if (room >= 0 && currentRoom != room) return;
                    if (covered && !revealedHints.contains(revealKey)) {
                        reveal.run();
                    } else if (execute) submit(phrase.toLowerCase(Locale.ROOT), room);
                    else if (room < 0) appendWord(phrase);
                });
                entry.setMinWidth(0);
                entry.setMinimumWidth(0);
                LinearLayout.LayoutParams fit = (LinearLayout.LayoutParams)entry.getLayoutParams();
                fit.width = 0;
                fit.weight = 1;
            }
        }
    }

    private static final class HintTap implements View.OnTouchListener {
        private float startX, startY;
        private boolean moved;

        @Override public boolean onTouch(View entry, MotionEvent event) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = event.getX();
                    startY = event.getY();
                    moved = false;
                    break;
                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    int slop = android.view.ViewConfiguration.get(entry.getContext()).getScaledTouchSlop();
                    moved |= Math.abs(event.getX() - startX) > slop || Math.abs(event.getY() - startY) > slop;
                    if (!moved && event.getActionMasked() == MotionEvent.ACTION_UP) entry.performClick();
                    break;
                default:
                    break;
            }
            return true;
        }
    }

    private void updateHistory() {
        if (historyPanel == null) return;
        historyPanel.removeAllViews();
        for (int i = history.size() - 1; i >= 0; i--) {
            LinearLayout words = strip(historyPanel);
            for (String word : history.get(i).split("\\s+"))
                button(words, word, () -> appendWord(word));
        }
    }

    private void editor(LinearLayout content) {
        LinearLayout row = new LinearLayout(content.getContext());
        content.addView(row);
        command = new EditText(content.getContext());
        command.setSingleLine();
        command.setShowSoftInputOnFocus(false);
        command.setTextColor(INK);
        command.setTypeface(organizerFont);
        command.setTextSize(22);
        command.setHint("Parser command");
        command.setHintTextColor(0xff93a0ba);
        command.setSelectAllOnFocus(false);
        command.setText(draft);
        command.setOnEditorActionListener((v, action, event) -> { send(); return true; });
        row.addView(command, new LinearLayout.LayoutParams(0, -2, 1));
        Button send = button(row, "Send", this::send);
        Button recall = button(row, "Recall", this::recall);
        if (tab.equals("Keyboard")) {
            row.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, 1));
            compact(send, true);
            compact(recall, true);
        }
    }

    private Button compact(Button key, boolean fillHeight) {
        key.setMinWidth(0);
        key.setMinimumWidth(0);
        key.setMinHeight(0);
        key.setMinimumHeight(0);
        key.setPadding(2, 0, 2, 0);
        key.setSingleLine(true);
        key.setAutoSizeTextTypeUniformWithConfiguration(10, 23, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams fit = new LinearLayout.LayoutParams(0, fillHeight ? -1 : dp(key, 38), 1);
        fit.setMargins(2, 2, 2, 2);
        key.setLayoutParams(fit);
        return key;
    }

    private int dp(View view, int size) {
        return Math.round(size * view.getResources().getDisplayMetrics().density);
    }

    private LinearLayout keyboardRow(LinearLayout content) {
        LinearLayout row = new LinearLayout(content.getContext());
        content.addView(row, new LinearLayout.LayoutParams(-1, 0, 1));
        return row;
    }

    private void renderKeyboard(LinearLayout content) {
        editor(content);
        for (String keys : new String[]{"1234567890", "QWERTYUIOP", "ASDFGHJKL", "ZXCVBNM", ".,?!'-/:"}) {
            LinearLayout row = keyboardRow(content);
            for (char key : keys.toCharArray()) {
                compact(button(row, String.valueOf(key),
                    () -> insert(String.valueOf(shifted ? key : Character.toLowerCase(key)))), true);
            }
        }
        LinearLayout actions = keyboardRow(content);
        compact(button(actions, "Shift", () -> {
            shifted = !shifted;
            actions.getChildAt(0).setSelected(shifted);
        }), true).setSelected(shifted);
        compact(button(actions, "Space", () -> insert(" ")), true);
        compact(button(actions, "Backspace", () -> {
            int end = Math.max(0, command.getSelectionEnd());
            int start = Math.max(0, command.getSelectionStart());
            if (start != end) command.getText().delete(Math.min(start, end), Math.max(start, end));
            else if (end > 0) command.getText().delete(end - 1, end);
        }), true);
        compact(button(actions, "Enter", () -> { if (command.length() == 0) tap(13, 13); else send(); }), true);
        LinearLayout shortcuts = keyboardRow(content);
        if (opening == Opening.PLAY)
            compact(button(shortcuts, "Escape", () -> tap(27, 0)), true);
        compact(button(shortcuts, "Tab", () -> tap(9, 9)), true);
        compact(button(shortcuts, "Save (F5)", () -> tap(286, 0)), true);
        compact(button(shortcuts, "Restore (F7)", () -> tap(288, 0)), true);
    }

    private void renderSettings(LinearLayout content) {
        text(content, "Original game settings");
        if (opening == Opening.PLAY) {
            LinearLayout speed = strip(content);
            button(speed, "Speed…", () -> gameSetting('s', true));
            button(speed, "Slower", () -> gameSetting('-', false));
            button(speed, "Normal", () -> gameSetting('=', false));
            button(speed, "Faster", () -> gameSetting('+', false));
            LinearLayout sound = strip(content);
            button(sound, "Volume…", () -> gameSetting('v', true));
            button(sound, "Toggle sound", () -> gameSetting(283, false));
            LinearLayout preferences = strip(content);
            button(preferences, "Filth level…", () -> gameSetting('f', true));
            button(preferences, "Trite phrase…", () -> gameSetting('t', true));
            text(content, "Adjust the original dialog on the game screen.");
            LinearLayout adjust = strip(content);
            button(adjust, "Decrease", () -> tap(276, 0));
            button(adjust, "Increase", () -> tap(275, 0));
            button(adjust, "Accept", () -> tap(13, 13));
            button(adjust, "Cancel", () -> tap(27, 0));
        } else text(content, "Available after the opening.");
        text(content, "Displays");
        button(content, "Switch physical screens", () -> {
            swapped = !swapped;
            settings.edit().putBoolean("swap", swapped).apply();
            arrange();
        });
        button(content, single ? "Enable second screen" : "Use single screen", () -> {
            single = !single;
            settings.edit().putBoolean("single", single).apply();
            arrange();
        });
        if (second == null) {
            LinearLayout layout = strip(content);
            button(layout, "Game", () -> setSingleLayout(SingleLayout.GAME));
            button(layout, "Organizer", () -> setSingleLayout(SingleLayout.ORGANIZER));
            button(layout, "Side by side", () -> setSingleLayout(SingleLayout.BOTH));
            text(content, "L1 switches game and organizer. R1 switches game and side by side.");
        }
        if (!hasGame()) button(content, "Import game folder", this::pickGame);
        if (hasGame()) button(content, "Restart from intro…", () ->
            new android.app.AlertDialog.Builder(this)
                .setTitle("Restart from the intro?")
                .setMessage("This replaces your automatic resume. Manual saves and achievements are kept.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Restart", (dialog, choice) -> restartFromIntro())
                .show());
        if (running) button(content, "Save & quit", this::finish);
        text(content, second == null
            ? "D-pad walks. Y opens game inventory. X or L2 retypes in the game."
            : "D-pad walks. Hold L1 for a short movement pulse. Y opens game inventory. X or L2 retypes in the game.");
    }

    private void saveAchievements() {
        settings.edit().putStringSet("achievements", new HashSet<>(unlockedBadges)).apply();
        renderAchievements();
        showAchievementPopup();
    }

    private boolean unlockAchievement(Achievements.Badge badge) {
        if (!unlockedBadges.add(badge.id())) return false;
        achievementPopups.addLast(badge.title());
        return true;
    }

    private void showAchievementPopup() {
        if (!foreground || organizerHost == null || organizerHost.getParent() == null || achievementPopup != null)
            return;
        if (activeAchievement == null) {
            activeAchievement = achievementPopups.pollFirst();
            if (activeAchievement == null) return;
            ui.postDelayed(expireAchievementPopup, 3_500);
        }

        LinearLayout card = new LinearLayout(organizerHost.getContext());
        card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int padding = dp(card, 10);
        card.setPadding(padding, padding, padding, padding);
        android.graphics.drawable.GradientDrawable border = new android.graphics.drawable.GradientDrawable();
        border.setColor(0xff000055);
        border.setStroke(dp(card, 2), 0xffffff55);
        card.setBackground(border);
        View trophy = new TrophyIcon(card.getContext());
        int iconSize = dp(card, 30);
        card.addView(trophy, new LinearLayout.LayoutParams(iconSize, iconSize));
        LinearLayout labels = column(card.getContext());
        labels.setPadding(padding, 0, 0, 0);
        card.addView(labels, new LinearLayout.LayoutParams(-2, -2));
        TextView heading = text(labels, "Achievement unlocked");
        heading.setTextColor(0xffffff55);
        heading.setTextSize(16);
        TextView title = text(labels, activeAchievement);
        title.setTextSize(20);
        title.setMaxWidth(dp(card, 245));
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(-2, -2,
            android.view.Gravity.BOTTOM | android.view.Gravity.END);
        position.setMargins(padding, padding, padding, padding);
        organizerHost.addView(card, position);
        achievementPopup = card;
        card.announceForAccessibility("Achievement unlocked. " + activeAchievement);
    }

    private void dismissAchievementPopup() {
        if (achievementPopup != null) organizerHost.removeView(achievementPopup);
        achievementPopup = null;
        activeAchievement = null;
        showAchievementPopup();
    }

    private void renderAchievements() {
        if (achievementList == null) return;
        achievementList.removeAllViews();
        text(achievementList, unlockedBadges.size() + " / " + Achievements.ALL.length + " unlocked");
        text(achievementList, "Scratch a locked card to see how to earn it.");
        for (Achievements.Badge badge : Achievements.ALL) {
            boolean unlocked = unlockedBadges.contains(badge.id());
            String label = (unlocked ? "Unlocked · " : "Locked · ") + badge.title() + "\n" + badge.description();
            Button card = button(achievementList, label, () -> {});
            card.getLayoutParams().width = -1;
            card.setSelected(unlocked);
            if (!unlocked && !revealedBadges.contains(badge.id())) {
                Runnable reveal = () -> {
                    revealedBadges.add(badge.id());
                    settings.edit().putStringSet("revealed_achievements", new HashSet<>(revealedBadges)).apply();
                    card.setForeground(null);
                    card.setOnTouchListener(null);
                    card.setContentDescription(null);
                    card.setOnClickListener(null);
                };
                ScratchCover cover = new ScratchCover(organizerFont, reveal);
                card.setForeground(cover);
                card.setOnTouchListener(cover);
                card.setContentDescription("Locked achievement. Scratch to reveal.");
                card.setOnClickListener(view -> reveal.run());
            }
        }
        button(achievementList, "Reset achievements…", () ->
            new android.app.AlertDialog.Builder(this)
                .setTitle("Reset achievements?")
                .setMessage("This clears earned achievements and covers scratched cards again. Game saves are kept. Start a new game to earn already completed milestones again.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (dialog, choice) -> resetAchievements())
                .show());
    }

    private void resetAchievements() {
        unlockedBadges.clear();
        revealedBadges.clear();
        achievementsAwaitingProgress.clear();
        if (displayedRoom >= 0) {
            for (Achievements.Badge badge : Achievements.ALL) {
                if (badge.condition().met(displayedRoom, displayedSnapshot, displayedAwards))
                    achievementsAwaitingProgress.add(badge.id());
            }
        }
        settings.edit().remove("achievements").remove("revealed_achievements")
            .putStringSet("achievement_reset_conditions", new HashSet<>(achievementsAwaitingProgress)).apply();
        achievementPopups.clear();
        ui.removeCallbacks(expireAchievementPopup);
        dismissAchievementPopup();
        renderAchievements();
    }

    private void gameSetting(int key, boolean control) {
        if (opening != Opening.PLAY || !running) return;
        if (second == null && singleLayout == SingleLayout.ORGANIZER) setSingleLayout(SingleLayout.BOTH);
        input.add(() -> {
            Core.keyWithModifiers(true, key, key, control);
            Core.keyWithModifiers(false, key, key, control);
        });
    }

    private void restartFromIntro() {
        achievementsAwaitingProgress.clear();
        settings.edit().remove("achievement_reset_conditions").apply();
        input.clear();
        show("Play");
        if (second == null && singleLayout == SingleLayout.ORGANIZER) setSingleLayout(SingleLayout.BOTH);
        if (engine == null) {
            start(true);
            return;
        }
        restartPending = true;
        synchronized (lifecycle) {
            running = false;
            lifecycle.notifyAll();
        }
    }

    private void renderManual(LinearLayout content) {
        LinearLayout documents = new LinearLayout(content.getContext());
        content.addView(documents, -1, -2);
        for (int i = 0; i < PDF_NAMES.length; i++) {
            final int index = i;
            compact(button(documents, PDF_NAMES[i], () -> selectPdf(index)), false)
                .setSelected(manualIndex == index);
        }
        try (PdfRenderer renderer = new PdfRenderer(ParcelFileDescriptor.open(
                bundledPdf(PDF_FILES[manualIndex]), ParcelFileDescriptor.MODE_READ_ONLY))) {
            int count = renderer.getPageCount();
            if (count == 0) return;
            page = Math.max(0, Math.min(page, count - 1));
            PdfPageView viewer = new PdfPageView(content.getContext(), renderPdfPage(renderer, page));
            LinearLayout tools = strip(content);
            button(tools, "Previous", () -> changePage(page - 1)).setEnabled(page > 0);
            text(tools, (page + 1) + " / " + count);
            button(tools, "Next", () -> changePage(page + 1)).setEnabled(page + 1 < count);
            button(tools, "Zoom −", () -> viewer.zoomBy(.8f));
            button(tools, "Zoom +", () -> viewer.zoomBy(1.25f));
            button(tools, pinned ? "Unpin" : "Pin", () -> {
                pinned = !pinned;
                settings.edit().putBoolean("pin", pinned).apply();
                renderOrganizer();
            });
            boolean bookmarked = settings.getBoolean(bookmarkKey(page), false);
            button(tools, bookmarked ? "Remove bookmark" : "Bookmark", () -> {
                settings.edit().putBoolean(bookmarkKey(page), !bookmarked).apply();
                renderOrganizer();
            });
            if (pinned) button(tools, "Acknowledge prompt", () -> tap(13, 13));
            for (int i = 0; i < count; i++) {
                final int index = i;
                if (settings.getBoolean(bookmarkKey(i), false))
                    button(tools, "Page " + (i + 1), () -> changePage(index));
            }
            content.addView(viewer, new LinearLayout.LayoutParams(-1, 0, 1));
        } catch (IOException | RuntimeException error) {
            text(content, "Unable to open the PDF: " + error.getMessage());
        }
    }

    private Bitmap renderPdfPage(PdfRenderer renderer, int index) {
        try (PdfRenderer.Page pdf = renderer.openPage(index)) {
            float scale = 2600f / Math.max(pdf.getWidth(), pdf.getHeight());
            Bitmap bitmap = Bitmap.createBitmap(Math.round(pdf.getWidth() * scale),
                Math.round(pdf.getHeight() * scale), Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            pdf.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            return bitmap;
        }
    }

    private File bundledPdf(String name) throws IOException {
        File document = new File(getCacheDir(), "bundled-" + name);
        if (document.isFile()) return document;
        File pending = new File(getCacheDir(), "bundled-pending-" + name);
        try (InputStream input = getAssets().open("manual-" + name);
             OutputStream output = new FileOutputStream(pending)) {
            byte[] buffer = new byte[32768];
            int size;
            while ((size = input.read(buffer)) != -1) output.write(buffer, 0, size);
        }
        if (!pending.renameTo(document)) throw new IOException("Could not cache " + name);
        return document;
    }

    private void selectPdf(int index) {
        manualIndex = index;
        settings.edit().putInt("manual_library_index", index).apply();
        page = settings.getInt(pageKey(), 0);
        renderOrganizer();
    }

    private String pageKey() {
        return manualIndex == 0 ? "page" : "page_" + PDF_FILES[manualIndex];
    }

    private String bookmarkKey(int index) {
        String prefix = manualIndex == 0 ? "bookmark_" : "bookmark_" + PDF_FILES[manualIndex] + "_";
        return prefix + index;
    }

    private void renderHints(LinearLayout content) {
        if (portrait == null) {
            try (InputStream art = getAssets().open("al-lowe.png")) {
                portrait = android.graphics.BitmapFactory.decodeStream(art);
            } catch (IOException error) {
                text(content, "Portrait unavailable.");
                return;
            }
        }
        LinearLayout row = new LinearLayout(content.getContext());
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        content.addView(row, -1, -1);
        class PortraitView extends View {
            final Paint paint = new Paint();
            PortraitView(Context context) { super(context); }
            @Override protected void onDraw(Canvas canvas) {
                int half = portrait.getWidth() / 2;
                long elapsed = android.os.SystemClock.uptimeMillis() - dialogueStartedAt;
                int left = speaking && elapsed / 105 % 2 == 0 ? half : 0;
                float scale = Math.min((float)getWidth() / half, (float)getHeight() / portrait.getHeight());
                int width = Math.round(half * scale);
                int height = Math.round(portrait.getHeight() * scale);
                int x = (getWidth() - width) / 2;
                int y = (getHeight() - height) / 2;
                canvas.drawBitmap(portrait, new Rect(left, 0, left + half, portrait.getHeight()),
                    new Rect(x, y, x + width, y + height), paint);
                if (speaking) postInvalidateDelayed(105);
            }
        }
        PortraitView face = new PortraitView(content.getContext());
        hintPortrait = face;
        face.setContentDescription("Al Lowe. Tap for the next hint.");
        face.setFocusable(true);
        row.addView(face, new LinearLayout.LayoutParams(0, -1, 1.1f));
        TextView bubble = new TextView(content.getContext());
        bubble.setTypeface(organizerFont);
        bubble.setTextColor(0xff151328);
        bubble.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bubble.setAutoSizeTextTypeUniformWithConfiguration(14, 36, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
        int inset = dp(bubble, 18);
        bubble.setPadding(inset * 2, inset, inset, inset);
        bubble.setBackground(new android.graphics.drawable.Drawable() {
            final Paint color = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(Canvas canvas) {
                Rect bounds = getBounds();
                float x = bounds.left + inset;
                float y = bounds.exactCenterY();
                color.setColor(0xfff5e3ac);
                canvas.drawRoundRect(x, bounds.top, bounds.right, bounds.bottom, inset, inset, color);
                android.graphics.Path tail = new android.graphics.Path();
                tail.moveTo(bounds.left, y);
                tail.lineTo(x + 1, y - inset);
                tail.lineTo(x + 1, y + inset);
                tail.close();
                canvas.drawPath(tail, color);
            }
            @Override public void setAlpha(int alpha) { color.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter filter) { color.setColorFilter(filter); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        });
        LinearLayout speech = column(content.getContext());
        speech.setPadding(0, inset, inset, inset);
        row.addView(speech, new LinearLayout.LayoutParams(0, -1, 1));
        speech.addView(bubble, new LinearLayout.LayoutParams(-1, 0, 1));
        hintPrompt = text(speech, "");
        hintPrompt.setGravity(android.view.Gravity.CENTER);
        hintBubble = bubble;
        showRoomDialogue();
        View.OnClickListener advanceHint = v -> {
            long now = android.os.SystemClock.uptimeMillis();
            rapidTaps = now - lastPortraitTap <= 550 ? rapidTaps + 1 : 1;
            lastPortraitTap = now;
            if (activeBonus != null) return;
            if (rapidTaps >= 10) {
                if (rapidTaps != 10) return;
                hintStage = roomHints.hintStages(displayedRoom, currentObjective()).size() - 1;
                String joke = PORTRAIT_JOKES[jokeIndex];
                jokeIndex = (jokeIndex + 1) % PORTRAIT_JOKES.length;
                if (unlockAchievement(Achievements.LOWE_JOKE)) saveAchievements();
                hintBubble.setText(joke);
                hintPrompt.setText("");
                playDialogue(joke);
                activeBonus = joke;
            } else {
                hintStage++;
                showRoomDialogue();
            }
        };
        face.setOnClickListener(advanceHint);
        bubble.setOnClickListener(advanceHint);
        hintPrompt.setOnClickListener(advanceHint);
    }

    private String currentObjective() {
        return (checkpoint != null ? checkpoint : Walkthrough.next(-1, 0)).hint();
    }

    private void showRoomDialogue() {
        if (activeBonus != null) {
            hintBubble.setText(activeBonus);
            hintPrompt.setText("");
            return;
        }
        List<String> stages = roomHints.hintStages(displayedRoom, currentObjective());
        int finalStage = stages.size() - 1;
        hintStage = Math.min(hintStage, finalStage);
        String hint = stages.get(hintStage);
        hintBubble.setText(hint);
        hintPrompt.setText(hintStage == finalStage ? "" :
            hintStage + 1 == finalStage ? "Tap for the objective" : "Tap for a closer hint");
        if (displayedRoom >= 0 && checkpoint != null && hintStage == finalStage)
            revealedObjective = checkpoint.hint();
        if (displayedRoom < 0 || hint.equals(lastPresentedHint)) return;
        lastPresentedHint = hint;
        playDialogue(hint);
    }

    private void playDialogue(String dialogue) {
        stopSpeech();
        dialogueStartedAt = android.os.SystemClock.uptimeMillis();
        setTalking(true);
        ui.postDelayed(finishSilentDialogue, Math.min(6_500, 850 + dialogue.length() * 32L));
        if (voiceReady) {
            utterance = Long.toString(++speechSequence);
            voice.speak(dialogue, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, utterance);
        }
    }

    private void updateSpeech(String id, boolean active) {
        ui.post(() -> {
            if (!id.equals(utterance)) return;
            ui.removeCallbacks(finishSilentDialogue);
            voiceStarted = active;
            if (active && !speaking) dialogueStartedAt = android.os.SystemClock.uptimeMillis();
            if (active) setTalking(true);
            else finishDialogue();
        });
    }

    private void stopSpeech() {
        if (utterance != null && voiceReady) voice.stop();
        utterance = null;
        voiceStarted = false;
        activeBonus = null;
        ui.removeCallbacks(finishSilentDialogue);
        setTalking(false);
    }

    private void finishDialogue() {
        utterance = null;
        voiceStarted = false;
        setTalking(false);
        if (activeBonus != null && hintBubble != null) {
            activeBonus = null;
            lastPresentedHint = null;
            showRoomDialogue();
        }
    }

    private void setTalking(boolean active) {
        speaking = active;
        if (hintPortrait != null) hintPortrait.invalidate();
    }

    private void changePage(int next) {
        page = Math.max(next, 0);
        renderOrganizer();
        settings.edit().putInt(pageKey(), page).apply();
    }

    private void pickGame() {
        startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 1);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null) return;
        try {
            if (request == 1) {
                importGame(data.getData());
                start();
            }
        } catch (IOException | RuntimeException error) {
            gameDataError = error.getMessage();
            renderOrganizer();
            toast(error.getMessage());
        }
    }

    private void importGame(Uri tree) throws IOException {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree));
        Map<String, Uri> files = new HashMap<>();
        try (Cursor cursor = getContentResolver().query(children,
                new String[]{"_display_name", "document_id"}, null, null, null)) {
            if (cursor != null) while (cursor.moveToNext()) {
                files.put(cursor.getString(0).toUpperCase(Locale.ROOT),
                    DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(1)));
            }
        }
        for (GameFiles.Resource resource : GameFiles.REQUIRED)
            if (!files.containsKey(resource.name())) throw new IOException("Missing " + resource.name());
        java.nio.file.Path staging = java.nio.file.Files.createTempDirectory(getFilesDir().toPath(), "game-import-");
        java.nio.file.Path launcher = staging.resolve(GameFiles.LAUNCHER);
        try {
            for (GameFiles.Resource resource : GameFiles.REQUIRED)
                copy(files.get(resource.name()), staging.resolve(resource.name()).toFile(), resource);
            GameFiles.verify(staging.toFile());
            java.nio.file.Files.createDirectories(game.toPath());
            for (GameFiles.Resource resource : GameFiles.REQUIRED)
                java.nio.file.Files.move(staging.resolve(resource.name()), game.toPath().resolve(resource.name()),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            java.nio.file.Files.write(launcher, "sci:lsl2\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            java.nio.file.Files.move(launcher, game.toPath().resolve(GameFiles.LAUNCHER),
                java.nio.file.StandardCopyOption.ATOMIC_MOVE, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            gameDataError = null;
        } finally {
            java.nio.file.Files.deleteIfExists(launcher);
            for (GameFiles.Resource resource : GameFiles.REQUIRED)
                java.nio.file.Files.deleteIfExists(staging.resolve(resource.name()));
            java.nio.file.Files.deleteIfExists(staging);
        }
    }

    private void copy(Uri source, File destination, GameFiles.Resource resource) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(source);
             OutputStream out = new FileOutputStream(destination)) {
            if (in == null) throw new IOException("File could not be opened");
            byte[] buffer = new byte[16384];
            int size, total = 0;
            while ((size = in.read(buffer)) != -1) {
                total += size;
                if (total > resource.size()) throw GameFiles.unsupported(resource);
                out.write(buffer, 0, size);
            }
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void recall() {
        if (command == null) show("Keyboard");
        command.setText(last);
        command.setSelection(command.length());
    }

    private void insert(String value) {
        int start = Math.max(0, command.getSelectionStart());
        int end = Math.max(0, command.getSelectionEnd());
        command.getText().replace(Math.min(start, end), Math.max(start, end), value);
        command.setSelection(Math.min(start, end) + value.length());
    }

    private void appendWord(String word) {
        if (command.length() > 0) command.append(" ");
        command.append(word);
    }

    private void send() {
        if (!running || command == null) return;
        String submitted = command.getText().toString().trim();
        if (submitted.isEmpty()) return;
        command.setText("");
        submit(submitted);
    }

    private void submit(String submitted) {
        submit(submitted, -1);
    }

    private void submit(String submitted, int room) {
        if (!running) return;
        last = submitted;
        settings.edit().putString("last_command", last).apply();
        history.add(submitted);
        if (history.size() > 100) history.remove(0);
        for (char character : submitted.toCharArray()) input.add(() -> {
            if (room < 0 || currentRoom == room) keyStroke(Character.toLowerCase(character), character);
        });
        input.add(() -> { if (room < 0 || currentRoom == room) keyStroke(13, 13); });
        updateHistory();
    }

    private static void keyStroke(int key, int character) {
        Core.key(true, key, character);
        Core.key(false, key, character);
    }

    private void renderPhoneBook() {
        LinearLayout tabs = strip(organizer);
        button(tabs, "Skip phone check", () -> enterPhoneNumber("0724"));
        tabs.setGravity(android.view.Gravity.CENTER_VERTICAL);
        text(tabs, "Tap the matching photo");
        try (PdfRenderer renderer = new PdfRenderer(ParcelFileDescriptor.open(
                bundledPdf("phone-book.pdf"), ParcelFileDescriptor.MODE_READ_ONLY))) {
            if (renderer.getPageCount() == 0) return;
            PdfPageView book = new PdfPageView(organizer.getContext(), renderPdfPage(renderer, 0),
                this::selectPhonePhoto);
            book.setContentDescription("Phone book. Tap the matching photo. Pinch to zoom.");
            organizer.addView(book, new LinearLayout.LayoutParams(-1, 0, 1));
        } catch (IOException | RuntimeException error) {
            text(organizer, "Unable to open the phone book: " + error.getMessage());
        }
    }

    private void selectPhonePhoto(float x, float y) {
        // The bottom of the single-page scan contains the alternate-number note.
        float gridHeight = .86f;
        if (y >= gridHeight) return;
        int row = (int)(y * PHONE_NUMBERS.length / gridHeight);
        int column = (int)(x * PHONE_NUMBERS[row].length);
        enterPhoneNumber(PHONE_NUMBERS[row][column]);
    }

    private void enterPhoneNumber(String number) {
        long now = android.os.SystemClock.uptimeMillis();
        if (opening != Opening.PHONE || (lastPhoneSubmit != 0 && now - lastPhoneSubmit < 900)) return;
        lastPhoneSubmit = now;
        for (char key : (number + "\r").toCharArray()) input.add(() -> {
            if (opening == Opening.PHONE) keyStroke(key, key);
        });
    }

    private static int pixel(int[] screen, float x, float y) {
        int width = screen[0];
        return screen[2 + (int)(y * screen[1]) * width + (int)(x * width)];
    }

    // The stock core supplies frames, so recognize the GOG opening by its screen colors.
    // The gameplay status bar latches the end of the opening for the rest of the run.
    private void classifyOpening(int[] screen) {
        if (screen == null || opening == Opening.PLAY) return;
        if (isWhite(pixel(screen, .43f, .015f)) && isWhite(pixel(screen, .53f, .03f))
                && isWhite(pixel(screen, .91f, .025f)) && isWhite(pixel(screen, .39f, .035f))) {
            opening = Opening.PLAY;
            return;
        }
        boolean phoneCheck = isCyan(pixel(screen, .12f, .13f))
            && isCyan(pixel(screen, .88f, .13f)) && isCyan(pixel(screen, .28f, .45f))
            && isWhite(pixel(screen, .71f, .88f)) && isWhite(pixel(screen, .23f, .79f));
        opening = phoneCheck ? Opening.PHONE : Opening.STARTUP;
    }

    private static boolean isWhite(int color) { return (color & 0xf0f0f0) == 0xf0f0f0; }

    private static boolean isCyan(int color) {
        return ((color >> 16) & 255) < 40 && ((color >> 8) & 255) >= 135 && (color & 255) >= 135;
    }

    private void tap(int key, int character) {
        if (running) input.add(() -> keyStroke(key, character));
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return routeGameMotion(event) || super.dispatchGenericMotionEvent(event);
    }

    private boolean routeGameMotion(MotionEvent event) {
        if (!running || event.getActionMasked() != MotionEvent.ACTION_MOVE
                || !event.isFromSource(android.view.InputDevice.SOURCE_JOYSTICK))
            return false;
        android.view.InputDevice device = event.getDevice();
        int source = event.getSource();
        boolean dedicatedRightStick = device != null
            && device.getMotionRange(MotionEvent.AXIS_RX, source) != null
            && device.getMotionRange(MotionEvent.AXIS_RY, source) != null;
        float rightX = event.getAxisValue(dedicatedRightStick ? MotionEvent.AXIS_RX : MotionEvent.AXIS_Z);
        float rightY = event.getAxisValue(dedicatedRightStick ? MotionEvent.AXIS_RY : MotionEvent.AXIS_RZ);
        cursorStick = (Math.round(rightX * 32767) << 16) | (Math.round(rightY * 32767) & 0xffff);

        if (arrows.isEmpty()) {
            float x = event.getAxisValue(MotionEvent.AXIS_X);
            float y = event.getAxisValue(MotionEvent.AXIS_Y);
            float threshold = stickDirection == 0 ? .55f : .35f;
            int direction = 0;
            if (Math.max(Math.abs(x), Math.abs(y)) >= threshold)
                direction = Math.abs(x) > Math.abs(y) ? (x > 0 ? 275 : 276) : (y > 0 ? 274 : 273);
            if (direction != stickDirection) {
                if (direction != 0) tap(direction, 0);
                else if (stickDirection != 0) tap(stickDirection, 0);
                stickDirection = direction;
            }
        }
        return true;
    }

    @Override protected void onResume() {
        super.onResume();
        synchronized (lifecycle) {
            foreground = true;
            lifecycle.notifyAll();
        }
        arrange();
        ui.post(redraw);
    }

    @Override protected void onPause() {
        synchronized (lifecycle) {
            foreground = false;
            if (running) suspendRequested++;
            lifecycle.notifyAll();
        }
        ui.removeCallbacks(redraw);
        stopSpeech();
        dismissSecond();
        cursorStick = 0;
        cursorClick = false;
        stickDirection = 0;
        arrows.clear();
        movementGeneration++;
        precision = false;
        super.onPause();
    }

    @Override protected void onStop() {
        long deadline = android.os.SystemClock.uptimeMillis() + 200;
        synchronized (lifecycle) {
            while (running && suspendCompleted != suspendRequested) {
                long remaining = deadline - android.os.SystemClock.uptimeMillis();
                if (remaining <= 0) break;
                try {
                    lifecycle.wait(remaining);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        super.onStop();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        return routeGameKey(event) || super.dispatchKeyEvent(event);
    }

    private boolean routeGameKey(KeyEvent event) {
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean first = down && event.getRepeatCount() == 0;
        if (second == null && (code == KeyEvent.KEYCODE_BUTTON_L1 || code == KeyEvent.KEYCODE_BUTTON_R1)) {
            if (first) {
                setSingleLayout(code == KeyEvent.KEYCODE_BUTTON_L1
                    ? (singleLayout == SingleLayout.ORGANIZER ? SingleLayout.GAME : SingleLayout.ORGANIZER)
                    : (singleLayout == SingleLayout.BOTH ? SingleLayout.GAME : SingleLayout.BOTH));
            }
            return true;
        }
        int arrow = switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP -> 273;
            case KeyEvent.KEYCODE_DPAD_DOWN -> 274;
            case KeyEvent.KEYCODE_DPAD_RIGHT -> 275;
            case KeyEvent.KEYCODE_DPAD_LEFT -> 276;
            default -> 0;
        };
        if (!running) return arrow != 0 || KeyEvent.isGamepadButton(code);
        if (code == KeyEvent.KEYCODE_BUTTON_THUMBR) {
            final boolean pressed = down;
            input.add(() -> cursorClick = pressed);
            return true;
        }
        if (code == KeyEvent.KEYCODE_BUTTON_L1) {
            precision = down;
            return true;
        }
        if (arrow != 0) {
            if (first) {
                stickDirection = 0;
                arrows.add(arrow);
                input.add(() -> Core.key(true, arrow, 0));
                int generation = ++movementGeneration;
                if (precision) ui.postDelayed(() -> {
                    if (movementGeneration == generation) {
                        releaseArrow(arrow);
                        tap(arrow, 0);
                    }
                }, 110);
            }
            if (!down) releaseArrow(arrow);
            return true;
        }
        int character = event.getUnicodeChar();
        int key = switch (code) {
            case KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_ENTER -> 13;
            case KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_ESCAPE -> 27;
            case KeyEvent.KEYCODE_DEL -> 8;
            case KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_BUTTON_Y -> 9;
            case KeyEvent.KEYCODE_F3, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_L2 -> 284;
            case KeyEvent.KEYCODE_F5 -> 286;
            case KeyEvent.KEYCODE_F7 -> 288;
            default -> Character.toLowerCase(character);
        };
        if (key != 0) {
            if (first) tap(key, character != 0 ? character : (key == 13 ? 13 : 0));
            return true;
        }
        return KeyEvent.isGamepadButton(code);
    }

    private void releaseArrow(int arrow) {
        if (arrows.remove(arrow)) input.add(() -> Core.key(false, arrow, 0));
    }

    private final class GameView extends View {
        private final Paint paint = new Paint();
        private final Rect rect = new Rect();
        private Bitmap bitmap;
        private int[] displayed;

        GameView(Context context) { super(context); }

        @Override protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.BLACK);
            int[] pixels = frame;
            if (pixels == null) {
                paint.setColor(INK);
                paint.setTextSize(24);
                canvas.drawText("ScummVM • SCI", 24, 48, paint);
                return;
            }
            int width = pixels[0], height = pixels[1];
            if (bitmap == null || bitmap.getWidth() != width || bitmap.getHeight() != height)
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            if (displayed != pixels) {
                bitmap.setPixels(pixels, 2, width, 0, 0, width, height);
                displayed = pixels;
            }
            float scale = Math.min(getWidth() / (4f / 3), getHeight());
            int w = (int)(scale * (4f / 3)), h = (int)scale;
            int left = (getWidth() - w) / 2, top = (getHeight() - h) / 2;
            rect.set(left, top, left + w, top + h);
            canvas.drawBitmap(bitmap, null, rect, paint);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int[] pixels = frame;
            if (pixels == null || rect.isEmpty()) return false;
            int x = Math.max(0, Math.min(pixels[0] - 1,
                (int)((event.getX() - rect.left) * pixels[0] / rect.width())));
            int y = Math.max(0, Math.min(pixels[1] - 1,
                (int)((event.getY() - rect.top) * pixels[1] / rect.height())));
            boolean pressed = event.getActionMasked() != MotionEvent.ACTION_UP
                && event.getActionMasked() != MotionEvent.ACTION_CANCEL;
            input.add(() -> Core.pointer(x, y, pressed));
            return true;
        }
    }
}














