package io.github.vaclavlohr.lumenmaze;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.Random;

public final class MainActivity extends Activity {
    private static final int INK = 0xff10171c;
    private static final int PANEL = 0xff18252b;
    private static final int BORDER = 0xff2e4248;
    private static final int TEXT = 0xfff0f6f3;
    private static final int MUTED = 0xffa6b8b8;
    private static final int MINT = 0xff96f9d8;
    private static final int GOLD = 0xfffcad7d;
    private static final float STEP = 1f / 120f;

    private final NumberFormat numbers = NumberFormat.getIntegerInstance(Locale.forLanguageTag("cs-CZ"));
    private final Choreographer.FrameCallback frame = this::renderFrame;
    private SharedPreferences preferences;
    private MazeGame game;
    private MazeView mazeView;
    private TextView score;
    private TextView record;
    private TextView lives;
    private TextView level;
    private TextView remaining;
    private TextView overlayTitle;
    private TextView overlayMessage;
    private Button overlayButton;
    private Button pauseButton;
    private View overlay;
    private LinearLayout controls;
    private long previousFrame;
    private float accumulator;
    private int persistedBest;
    private boolean frameScheduled;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = getSharedPreferences("lumen_maze", MODE_PRIVATE);
        persistedBest = preferences.getInt("best", 0);
        Object retained = getLastNonConfigurationInstance();
        game = retained instanceof MazeGame ? (MazeGame) retained : new MazeGame(persistedBest, new Random());
        setContentView(buildScreen());
        refreshState();
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        return game;
    }

    @Override
    protected void onPause() {
        super.onPause();
        game.pause();
        refreshState();
        saveBest();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (game == null) {
            return super.dispatchKeyEvent(event);
        }
        MazeGame.Direction direction = switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_W -> MazeGame.Direction.UP;
            case KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_D -> MazeGame.Direction.RIGHT;
            case KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_S -> MazeGame.Direction.DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_A -> MazeGame.Direction.LEFT;
            default -> null;
        };
        if (direction != null && game.state == MazeGame.State.RUNNING) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                game.steer(direction);
            }
            return true;
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_SPACE || event.getKeyCode() == KeyEvent.KEYCODE_ESCAPE) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (event.getKeyCode() == KeyEvent.KEYCODE_SPACE) {
                    activate();
                } else if (game.state == MazeGame.State.RUNNING) {
                    activate();
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private View buildScreen() {
        FrameLayout screen = new FrameLayout(this);
        screen.setBackgroundColor(INK);
        LinearLayout root = stack();
        root.setPadding(dp(16), dp(8), dp(16), dp(10));
        screen.addView(root, new FrameLayout.LayoutParams(-1, -1));
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            screen.setOnApplyWindowInsetsListener((view, insets) -> {
                android.graphics.Insets bars = insets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label(25, TEXT, true);
        title.setText(R.string.app_name);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1));
        pauseButton = button(14, MINT, PANEL, BORDER);
        pauseButton.setText(R.string.pause);
        pauseButton.setOnClickListener(view -> activate());
        toolbar.addView(pauseButton, new LinearLayout.LayoutParams(-2, dp(48)));
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(48)));

        LinearLayout stats = new LinearLayout(this);
        stats.setBackground(shape(PANEL, BORDER, 12));
        score = metric(stats, R.string.score, TEXT);
        record = metric(stats, R.string.record, MINT);
        lives = metric(stats, R.string.lives, GOLD);
        LinearLayout.LayoutParams statsParams = new LinearLayout.LayoutParams(-1, dp(53));
        statsParams.topMargin = dp(8);
        root.addView(stats, statsParams);

        boolean sideControls = getResources().getConfiguration().screenWidthDp >
                getResources().getConfiguration().screenHeightDp;
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(sideControls ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout playfield = stack();
        body.addView(playfield, sideControls
                ? new LinearLayout.LayoutParams(0, -1, 1)
                : new LinearLayout.LayoutParams(-1, 0, 1));

        FrameLayout board = new FrameLayout(this);
        mazeView = new MazeView(this, game);
        board.addView(mazeView, new FrameLayout.LayoutParams(-1, -1));
        overlay = buildOverlay();
        board.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        playfield.addView(board, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout progress = new LinearLayout(this);
        progress.setGravity(Gravity.CENTER_VERTICAL);
        progress.setPadding(dp(8), 0, dp(8), 0);
        level = label(11, MINT, true);
        remaining = label(11, MUTED, true);
        progress.addView(level, new LinearLayout.LayoutParams(0, dp(22), 1));
        progress.addView(remaining, new LinearLayout.LayoutParams(-2, dp(22)));
        playfield.addView(progress, new LinearLayout.LayoutParams(-1, dp(22)));

        controls = buildControls();
        LinearLayout.LayoutParams controlsParams = sideControls
                ? new LinearLayout.LayoutParams(dp(170), -2)
                : new LinearLayout.LayoutParams(-1, -2);
        controlsParams.topMargin = dp(3);
        body.addView(controls, controlsParams);
        return screen;
    }

    private TextView metric(LinearLayout row, int captionId, int valueColor) {
        LinearLayout column = stack();
        column.setGravity(Gravity.CENTER);
        TextView caption = label(10, MUTED, true);
        caption.setText(captionId);
        caption.setLetterSpacing(0.12f);
        TextView value = label(19, valueColor, true);
        value.setTypeface(Typeface.create("monospace", Typeface.BOLD));
        value.setSingleLine();
        column.addView(caption);
        column.addView(value);
        row.addView(column, new LinearLayout.LayoutParams(0, -1, 1));
        return value;
    }

    private View buildOverlay() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setBackgroundColor(0x9c0b1216);
        scroll.setClickable(true);
        FrameLayout centering = new FrameLayout(this);
        scroll.addView(centering, new ScrollView.LayoutParams(-1, -2));

        LinearLayout card = stack();
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(16), dp(10), dp(16), dp(12));
        card.setBackground(shape(PANEL, BORDER, 18));
        FrameLayout.LayoutParams centered = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        centered.setMargins(dp(12), dp(4), dp(12), dp(4));
        centering.addView(card, centered);

        overlayTitle = label(23, TEXT, true);
        overlayTitle.setMaxWidth(dp(240));
        overlayTitle.setGravity(Gravity.CENTER);
        card.addView(overlayTitle);
        overlayMessage = label(13, MUTED, false);
        overlayMessage.setGravity(Gravity.CENTER);
        overlayMessage.setMaxWidth(dp(218));
        LinearLayout.LayoutParams messageParams = new LinearLayout.LayoutParams(-2, -2);
        messageParams.topMargin = dp(5);
        card.addView(overlayMessage, messageParams);

        overlayButton = button(15, INK, MINT, 0);
        overlayButton.setMinWidth(dp(146));
        overlayButton.setOnClickListener(view -> activate());
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-2, dp(48));
        actionParams.topMargin = dp(9);
        card.addView(overlayButton, actionParams);
        return scroll;
    }

    private LinearLayout buildControls() {
        LinearLayout area = stack();
        area.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout top = new LinearLayout(this);
        addArrow(top, "↑", R.string.up, MazeGame.Direction.UP);
        area.addView(top);

        LinearLayout bottom = new LinearLayout(this);
        addArrow(bottom, "←", R.string.left, MazeGame.Direction.LEFT);
        addArrow(bottom, "↓", R.string.down, MazeGame.Direction.DOWN);
        addArrow(bottom, "→", R.string.right, MazeGame.Direction.RIGHT);
        area.addView(bottom);

        TextView hint = label(12, MUTED, false);
        hint.setText(R.string.control_hint);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(dp(8), dp(3), dp(8), 0);
        area.addView(hint);
        return area;
    }

    private void addArrow(LinearLayout row, String symbol, int description, MazeGame.Direction direction) {
        Button arrow = button(22, MINT, PANEL, BORDER);
        arrow.setText(symbol);
        arrow.setContentDescription(getString(description));
        arrow.setOnClickListener(view -> game.steer(direction));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(48), dp(48));
        params.setMargins(dp(2), dp(2), dp(2), dp(2));
        row.addView(arrow, params);
    }

    private void activate() {
        game.action();
        refreshState();
    }

    private void refreshState() {
        boolean playing = game.state == MazeGame.State.RUNNING;
        overlay.setVisibility(playing ? View.GONE : View.VISIBLE);
        pauseButton.setVisibility(playing || game.state == MazeGame.State.PAUSED ? View.VISIBLE : View.INVISIBLE);
        pauseButton.setText(playing ? R.string.pause : R.string.resume);
        controls.setAlpha(playing ? 1f : 0.48f);
        changeControlsEnabled(controls, playing);
        switch (game.state) {
            case INTRO -> setOverlay(R.string.app_name, getString(R.string.intro), R.string.start);
            case PAUSED -> setOverlay(R.string.paused, getString(R.string.pause_hint), R.string.resume);
            case LIFE_LOST -> setOverlay(R.string.lost_life, getString(R.string.life_hint), R.string.resume);
            case LEVEL_CLEAR -> setOverlay(R.string.level_clear, getString(R.string.next_hint), R.string.next);
            case GAME_OVER -> setOverlay(R.string.game_over, result(), R.string.restart);
            case WON -> setOverlay(R.string.won, result(), R.string.restart);
            case RUNNING -> { }
        }
        updateScores();
        mazeView.invalidate();
        if (playing) {
            scheduleFrame();
        } else {
            if (frameScheduled) {
                Choreographer.getInstance().removeFrameCallback(frame);
                frameScheduled = false;
            }
            previousFrame = 0L;
            accumulator = 0f;
            saveBest();
        }
    }

    private void changeControlsEnabled(LinearLayout area, boolean enabled) {
        for (int row = 0; row < 2; row++) {
            LinearLayout buttons = (LinearLayout) area.getChildAt(row);
            for (int index = 0; index < buttons.getChildCount(); index++) {
                buttons.getChildAt(index).setEnabled(enabled);
            }
        }
    }

    private void setOverlay(int title, String message, int action) {
        overlayTitle.setText(title);
        overlayMessage.setText(message);
        overlayButton.setText(action);
        overlayButton.requestFocus();
    }

    private String result() {
        return getString(R.string.result, game.score, game.best);
    }

    private void updateScores() {
        score.setText(numbers.format(game.score));
        record.setText(numbers.format(game.best));
        lives.setText(numbers.format(game.lives));
        level.setText(getString(R.string.level, game.level + 1, MazeBoards.LEVELS.length));
        remaining.setText(getString(R.string.remaining, game.remaining));
    }

    private void scheduleFrame() {
        if (!frameScheduled) {
            Choreographer.getInstance().postFrameCallback(frame);
            frameScheduled = true;
        }
    }

    private void renderFrame(long frameNanos) {
        frameScheduled = false;
        if (game.state != MazeGame.State.RUNNING) {
            return;
        }
        if (previousFrame != 0L) {
            accumulator += Math.min((frameNanos - previousFrame) / 1_000_000_000f, 0.075f);
        }
        previousFrame = frameNanos;
        int previousScore = game.score;
        while (accumulator >= STEP) {
            game.tick(STEP);
            accumulator -= STEP;
            if (game.state != MazeGame.State.RUNNING) {
                refreshState();
                return;
            }
        }
        if (previousScore != game.score) {
            updateScores();
        }
        mazeView.invalidate();
        scheduleFrame();
    }

    private void saveBest() {
        if (game.best > persistedBest) {
            persistedBest = game.best;
            preferences.edit().putInt("best", persistedBest).apply();
        }
    }

    private LinearLayout stack() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private TextView label(int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setIncludeFontPadding(false);
        if (bold) {
            view.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        }
        return view;
    }

    private Button button(int size, int color, int background, int border) {
        Button view = new Button(this);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setAllCaps(false);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setMinHeight(0);
        view.setMinimumHeight(0);
        view.setMinWidth(0);
        view.setMinimumWidth(0);
        view.setPadding(dp(10), 0, dp(10), 0);
        view.setStateListAnimator(null);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x4096f9d8),
                shape(background, border, 12), shape(Color.WHITE, 0, 12)));
        return view;
    }

    private GradientDrawable shape(int fill, int border, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(radius));
        if (border != 0) {
            drawable.setStroke(dp(1), border);
        }
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
