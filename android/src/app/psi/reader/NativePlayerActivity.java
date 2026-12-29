package app.psi.reader;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.common.Player;
import androidx.media3.common.TrackGroup;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.TrackSelectionParameters;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.text.Cue;
import androidx.media3.common.text.CueGroup;
import androidx.media3.datasource.DefaultDataSource;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo;
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector;
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Native Media3 ExoPlayer Activity for Phi.
 * Solves 1080p smearing/stalling on Qualcomm c2.qti.avc.decoder (SM4350 et al.)
 * by skipping buggy hardware AVC decoders via a custom MediaCodecSelector and
 * falling back cleanly to c2.android.avc.decoder (software).
 */
public final class NativePlayerActivity extends Activity {
    private static final String TAG = "PhiNativePlayer";

    public static final String EXTRA_URL = "url";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_EPISODE = "episode";
    public static final String EXTRA_QUALITY = "quality";
    public static final String EXTRA_FORMAT = "format";
    public static final String EXTRA_REFERER = "referer";
    public static final String EXTRA_ORIGIN = "origin";
    public static final String EXTRA_USER_AGENT = "user_agent";
    public static final String EXTRA_SUBTITLES_JSON = "subtitles_json";
    public static final String EXTRA_RESUME_MS = "resume_ms";
    public static final String EXTRA_DECODER_MODE = "decoder_mode"; // "auto" | "sw" | "hw"
    public static final String EXTRA_HAS_PREV = "has_prev";
    public static final String EXTRA_HAS_NEXT = "has_next";

    public static final String RESULT_POSITION_MS = "position_ms";
    public static final String RESULT_DURATION_MS = "duration_ms";
    public static final String RESULT_EPISODE = "episode";
    public static final String RESULT_ACTION = "action"; // "close" | "next" | "prev"
    public static final String RESULT_DECODER_MODE = "decoder_mode";

    private static final int SCALE_FIT = 0;
    private static final int SCALE_FILL = 1;
    private static final int SCALE_ZOOM = 2;

    private static final float[] SPEEDS = new float[]{0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
    private static final String DEFAULT_UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";

    private ExoPlayer player;
    private DefaultTrackSelector trackSelector;
    private SurfaceView surfaceView;
    private FrameLayout rootLayout;
    private FrameLayout videoFrame;
    private View controlsOverlay;
    private View topBar;
    private View centerControls;
    private View bottomBar;
    private ProgressBar loadingSpinner;
    private TextView subtitleView;
    private TextView titleView;
    private TextView epView;
    private TextView decoderBadge;
    private TextView decoderToastPill;
    private ImageView playPauseBtn;
    private boolean showingPauseIcon = true;
    private TextView timeCurView;
    private TextView timeDurView;
    private SeekBar seekBar;
    private TextView speedBtn;
    private TextView subBtn;
    private TextView audioBtn;
    private TextView aspectBtn;
    private TextView prevBtn;
    private TextView nextBtn;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private boolean controlsVisible = true;
    private boolean isSeeking = false;
    private boolean isLandscape = true;
    private int scaleMode = SCALE_FIT;
    private int speedIdx = 1;
    private int videoWidth = 0;
    private int videoHeight = 0;
    private boolean autoSwitchedToSw = false;

    private String streamUrl = "";
    private String titleText = "Phi Player";
    private String episodeLabel = "";
    private String qualityHint = "";
    private String formatHint = "";
    private String refererHeader = "";
    private String originHeader = "";
    private String userAgent = DEFAULT_UA;
    private String subtitlesJson = "[]";
    private String decoderMode = "auto"; // auto | sw | hw
    private String activeVideoDecoder = "";
    private long resumePositionMs = 0L;
    private long lastKnownPositionMs = 0L;
    private long lastKnownDurationMs = 0L;
    private boolean hasPrevEp = false;
    private boolean hasNextEp = false;
    private boolean subtitlesEnabled = true;
    private boolean resultSent = false;

    private final List<SubTrack> subTracks = new ArrayList<>();
    private int selectedSubIndex = -1;

    private static final class SubTrack {
        final String url;
        final String label;
        final String language;
        final boolean isDefault;

        SubTrack(String url, String label, String language, boolean isDefault) {
            this.url = url;
            this.label = label;
            this.language = language;
            this.isDefault = isDefault;
        }
    }

    private final Runnable progressTick = new Runnable() {
        @Override
        public void run() {
            if (player != null && !isSeeking) {
                long pos = Math.max(0L, player.getCurrentPosition());
                long dur = player.getDuration();
                lastKnownPositionMs = pos;
                if (dur > 0L && dur != C.TIME_UNSET) {
                    lastKnownDurationMs = dur;
                    timeDurView.setText(formatTime(dur));
                    seekBar.setMax((int) Math.min(Integer.MAX_VALUE, dur / 1000L));
                    seekBar.setProgress((int) Math.min(Integer.MAX_VALUE, pos / 1000L));
                    long buf = Math.max(pos, player.getBufferedPosition());
                    seekBar.setSecondaryProgress((int) Math.min(Integer.MAX_VALUE, buf / 1000L));
                }
                timeCurView.setText(formatTime(pos));
            }
            uiHandler.postDelayed(this, 500L);
        }
    };

    private final Runnable hideControlsTask = new Runnable() {
        @Override
        public void run() {
            if (player != null && player.isPlaying()) {
                setControlsVisible(false);
            }
        }
    };

    private final Runnable hideDecoderToastTask = new Runnable() {
        @Override
        public void run() {
            if (decoderToastPill != null) {
                decoderToastPill.animate().alpha(0f).setDuration(250L)
                        .withEndAction(() -> decoderToastPill.setVisibility(View.GONE))
                        .start();
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        applyImmersiveFullscreen();

        readIntentExtras();
        buildUi();
        setContentView(rootLayout);
        initPlayer(resumePositionMs);
        uiHandler.post(progressTick);
        scheduleHideControls();
    }

    private void readIntentExtras() {
        Intent in = getIntent();
        if (in == null) return;
        streamUrl = safe(in.getStringExtra(EXTRA_URL));
        titleText = safe(in.getStringExtra(EXTRA_TITLE));
        if (titleText.isEmpty()) titleText = "Phi Player";
        episodeLabel = safe(in.getStringExtra(EXTRA_EPISODE));
        qualityHint = safe(in.getStringExtra(EXTRA_QUALITY));
        formatHint = safe(in.getStringExtra(EXTRA_FORMAT)).toLowerCase(Locale.ROOT);
        refererHeader = safe(in.getStringExtra(EXTRA_REFERER));
        originHeader = safe(in.getStringExtra(EXTRA_ORIGIN));
        String ua = safe(in.getStringExtra(EXTRA_USER_AGENT));
        if (!ua.isEmpty()) userAgent = ua;
        subtitlesJson = safe(in.getStringExtra(EXTRA_SUBTITLES_JSON));
        if (subtitlesJson.isEmpty()) subtitlesJson = "[]";
        String dm = safe(in.getStringExtra(EXTRA_DECODER_MODE)).toLowerCase(Locale.ROOT);
        if ("sw".equals(dm) || "hw".equals(dm) || "auto".equals(dm)) {
            decoderMode = dm;
        }
        resumePositionMs = Math.max(0L, in.getLongExtra(EXTRA_RESUME_MS, 0L));
        lastKnownPositionMs = resumePositionMs;
        hasPrevEp = in.getBooleanExtra(EXTRA_HAS_PREV, false);
        hasNextEp = in.getBooleanExtra(EXTRA_HAS_NEXT, false);

        parseSubtitlesJson();
    }

    private void parseSubtitlesJson() {
        subTracks.clear();
        selectedSubIndex = -1;
        try {
            JSONArray arr = new JSONArray(subtitlesJson);
            int defIdx = -1;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String url = safe(o.optString("url", ""));
                if (url.isEmpty()) url = safe(o.optString("proxyUrl", ""));
                if (url.isEmpty()) url = safe(o.optString("directUrl", ""));
                if (url.isEmpty()) continue;
                String lang = safe(o.optString("language", "en"));
                String label = safe(o.optString("label", ""));
                if (label.isEmpty()) label = lang.isEmpty() ? "Sub " + (subTracks.size() + 1) : lang;
                boolean isDef = o.optBoolean("isDefault", false);
                if (isDef && defIdx < 0) defIdx = subTracks.size();
                subTracks.add(new SubTrack(url, label, lang, isDef));
            }
            if (!subTracks.isEmpty()) {
                selectedSubIndex = defIdx >= 0 ? defIdx : 0;
                subtitlesEnabled = true;
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed parsing subtitles json", t);
        }
    }

    private void buildUi() {
        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(Color.BLACK);

        videoFrame = new FrameLayout(this);
        videoFrame.setBackgroundColor(Color.BLACK);
        surfaceView = new SurfaceView(this);
        FrameLayout.LayoutParams sLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.CENTER);
        videoFrame.addView(surfaceView, sLp);
        rootLayout.addView(videoFrame, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Subtitle overlay (native TextView — zero media3-ui dependency)
        subtitleView = new TextView(this);
        subtitleView.setTextColor(Color.WHITE);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        subtitleView.setTypeface(Typeface.DEFAULT_BOLD);
        subtitleView.setGravity(Gravity.CENTER);
        subtitleView.setLineSpacing(dp(2), 1.0f);
        subtitleView.setShadowLayer(dp(4), 0f, dp(1), Color.BLACK);
        GradientDrawable subBg = new GradientDrawable();
        subBg.setColor(0x99000000);
        subBg.setCornerRadius(dp(6));
        subtitleView.setBackground(subBg);
        subtitleView.setPadding(dp(12), dp(4), dp(12), dp(4));
        subtitleView.setVisibility(View.GONE);
        FrameLayout.LayoutParams subLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        subLp.bottomMargin = dp(64);
        subLp.leftMargin = dp(24);
        subLp.rightMargin = dp(24);
        rootLayout.addView(subtitleView, subLp);

        // Subtle decoder badge toast
        decoderToastPill = makePillText("", 0xCC18141A, Color.WHITE, 11f);
        decoderToastPill.setVisibility(View.GONE);
        FrameLayout.LayoutParams dtLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        dtLp.topMargin = dp(62);
        rootLayout.addView(decoderToastPill, dtLp);

        // Gesture touch target for single-tap toggle & double-tap ±10s seek
        final GestureDetector gd = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                setControlsVisible(!controlsVisible);
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                int w = rootLayout.getWidth();
                if (w > 0 && player != null) {
                    boolean forward = e.getX() >= w * 0.5f;
                    seekBy(forward ? 10_000L : -10_000L);
                    showDecoderToast(forward ? "+10s" : "−10s");
                }
                return true;
            }
        });
        rootLayout.setOnTouchListener((v, ev) -> {
            gd.onTouchEvent(ev);
            return true;
        });

        // Controls overlay
        controlsOverlay = new FrameLayout(this);
        controlsOverlay.setBackgroundColor(0x55000000);
        FrameLayout overlay = (FrameLayout) controlsOverlay;

        // Top Bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(14), dp(12), dp(14), dp(10));
        GradientDrawable topGrad = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xD9000000, 0x00000000});
        top.setBackground(topGrad);
        topBar = top;

        TextView backBtn = makeRoundIconBtn("‹", dp(40), 0xCC141016, Color.WHITE, 22f);
        backBtn.setOnClickListener(v -> finishWithAction("close"));
        top.addView(backBtn);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.setPadding(dp(12), 0, dp(8), 0);
        titleView = new TextView(this);
        titleView.setText(titleText);
        titleView.setTextColor(Color.WHITE);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        titleView.setTypeface(Typeface.DEFAULT_BOLD);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(titleView);

        epView = new TextView(this);
        String meta = episodeLabel.isEmpty() ? "" : ("EP " + episodeLabel);
        if (!qualityHint.isEmpty()) meta = meta.isEmpty() ? qualityHint : (meta + " · " + qualityHint);
        epView.setText(meta);
        epView.setTextColor(0xCCDFDBD2);
        epView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        epView.setSingleLine(true);
        if (meta.isEmpty()) epView.setVisibility(View.GONE);
        titleCol.addView(epView);

        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        top.addView(titleCol, tLp);

        // Decoder Mode Toggle Pill (AUTO-SW / SW / HW)
        decoderBadge = makePillText(decoderBadgeText(), 0xCC1F1A24, 0xFF38D5EE, 11f);
        decoderBadge.setOnClickListener(v -> {
            cycleDecoderMode();
            scheduleHideControls();
        });
        top.addView(decoderBadge, marginStart(dp(6)));

        // Aspect toggle
        aspectBtn = makePillText("Fit", 0xCC1F1A24, Color.WHITE, 11f);
        aspectBtn.setOnClickListener(v -> {
            cycleScaleMode();
            scheduleHideControls();
        });
        top.addView(aspectBtn, marginStart(dp(6)));

        // Rotate toggle
        TextView rotateBtn = makePillText("Rotate", 0xCC1F1A24, Color.WHITE, 11f);
        rotateBtn.setOnClickListener(v -> {
            isLandscape = !isLandscape;
            setRequestedOrientation(isLandscape
                    ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    : ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT);
            scheduleHideControls();
        });
        top.addView(rotateBtn, marginStart(dp(6)));

        // External player handoff
        TextView extBtn = makePillText("External", 0xCC1F1A24, 0xFFFFB53D, 11f);
        extBtn.setOnClickListener(v -> openInExternalPlayer());
        top.addView(extBtn, marginStart(dp(6)));

        overlay.addView(top, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP));

        // Center Controls (-10, Play/Pause, +10)
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.HORIZONTAL);
        center.setGravity(Gravity.CENTER);
        centerControls = center;

        TextView rwBtn = makeRoundIconBtn("−10", dp(52), 0xCC141016, Color.WHITE, 13f);
        rwBtn.setOnClickListener(v -> {
            seekBy(-10_000L);
            scheduleHideControls();
        });
        center.addView(rwBtn);

        playPauseBtn = new ImageView(this);
        GradientDrawable ppBg = new GradientDrawable();
        ppBg.setShape(GradientDrawable.OVAL);
        ppBg.setColor(0xFFD61F2C);
        playPauseBtn.setBackground(ppBg);
        playPauseBtn.setScaleType(ImageView.ScaleType.CENTER);
        playPauseBtn.setContentDescription("Play or Pause");
        playPauseBtn.setImageDrawable(makePlayPauseDrawable(true, Color.WHITE, dp(26)));
        LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(dp(66), dp(66));
        ppLp.leftMargin = dp(28);
        ppLp.rightMargin = dp(28);
        playPauseBtn.setOnClickListener(v -> togglePlayPause());
        center.addView(playPauseBtn, ppLp);

        TextView ffBtn = makeRoundIconBtn("+10", dp(52), 0xCC141016, Color.WHITE, 13f);
        ffBtn.setOnClickListener(v -> {
            seekBy(10_000L);
            scheduleHideControls();
        });
        center.addView(ffBtn);

        overlay.addView(center, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));

        // Bottom Bar (seekbar + times + options row)
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(16), dp(14), dp(16), dp(14));
        GradientDrawable botGrad = new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xE6000000, 0x00000000});
        bottom.setBackground(botGrad);
        bottomBar = bottom;

        LinearLayout seekRow = new LinearLayout(this);
        seekRow.setOrientation(LinearLayout.HORIZONTAL);
        seekRow.setGravity(Gravity.CENTER_VERTICAL);

        timeCurView = new TextView(this);
        timeCurView.setText("0:00");
        timeCurView.setTextColor(Color.WHITE);
        timeCurView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        timeCurView.setTypeface(Typeface.MONOSPACE);
        seekRow.addView(timeCurView);

        seekBar = new SeekBar(this);
        seekBar.setProgressDrawable(makeSeekProgressDrawable());
        seekBar.setThumb(makeSeekThumbDrawable());
        seekBar.setSplitTrack(false);
        seekBar.setPadding(dp(8), dp(6), dp(8), dp(6));
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (fromUser) timeCurView.setText(formatTime(progress * 1000L));
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
                isSeeking = true;
                uiHandler.removeCallbacks(hideControlsTask);
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
                isSeeking = false;
                if (player != null) {
                    player.seekTo(sb.getProgress() * 1000L);
                }
                scheduleHideControls();
            }
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        sbLp.leftMargin = dp(8);
        sbLp.rightMargin = dp(8);
        seekRow.addView(seekBar, sbLp);

        timeDurView = new TextView(this);
        timeDurView.setText("0:00");
        timeDurView.setTextColor(0xCCDFDBD2);
        timeDurView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        timeDurView.setTypeface(Typeface.MONOSPACE);
        seekRow.addView(timeDurView);
        bottom.addView(seekRow);

        LinearLayout optRow = new LinearLayout(this);
        optRow.setOrientation(LinearLayout.HORIZONTAL);
        optRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams orLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        orLp.topMargin = dp(8);

        prevBtn = makePillText("‹ Prev EP", 0xCC1F1A24, hasPrevEp ? Color.WHITE : 0x55FFFFFF, 11.5f);
        prevBtn.setEnabled(hasPrevEp);
        prevBtn.setOnClickListener(v -> finishWithAction("prev"));
        optRow.addView(prevBtn);

        View spacer = new View(this);
        optRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        speedBtn = makePillText("1x", 0xCC1F1A24, Color.WHITE, 11.5f);
        speedBtn.setOnClickListener(v -> {
            speedIdx = (speedIdx + 1) % SPEEDS.length;
            float sp = SPEEDS[speedIdx];
            if (player != null) player.setPlaybackParameters(new PlaybackParameters(sp));
            speedBtn.setText(sp == 1.0f ? "1x" : (sp + "x"));
            scheduleHideControls();
        });
        optRow.addView(speedBtn, marginStart(dp(6)));

        subBtn = makePillText("CC", 0xCC1F1A24, Color.WHITE, 11.5f);
        subBtn.setOnClickListener(v -> showSubtitleDialog());
        optRow.addView(subBtn, marginStart(dp(6)));

        audioBtn = makePillText("Audio", 0xCC1F1A24, Color.WHITE, 11.5f);
        audioBtn.setOnClickListener(v -> showAudioDialog());
        optRow.addView(audioBtn, marginStart(dp(6)));

        nextBtn = makePillText("Next EP ›", 0xFFD61F2C, hasNextEp ? Color.WHITE : 0x55FFFFFF, 11.5f);
        nextBtn.setEnabled(hasNextEp);
        nextBtn.setOnClickListener(v -> finishWithAction("next"));
        optRow.addView(nextBtn, marginStart(dp(6)));

        bottom.addView(optRow, orLp);

        overlay.addView(bottom, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM));

        rootLayout.addView(controlsOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        // Buffering spinner above controls so it stays clearly visible when loading
        loadingSpinner = new ProgressBar(this);
        loadingSpinner.setIndeterminate(true);
        loadingSpinner.setVisibility(View.VISIBLE);
        rootLayout.addView(loadingSpinner, new FrameLayout.LayoutParams(
                dp(48), dp(48), Gravity.CENTER));
    }

    private boolean isKnownBuggyQcomDevice() {
        String soc = "";
        if (Build.VERSION.SDK_INT >= 31) {
            soc = safe(Build.SOC_MODEL);
        }
        String hw = (safe(Build.HARDWARE) + " " + safe(Build.BOARD) + " " + soc).toLowerCase(Locale.ROOT);
        return hw.contains("sm4350") || hw.contains("holi") || hw.contains("blair") || hw.contains("qcom");
    }

    private boolean qualityHintIs1080pOrHigher() {
        String q = qualityHint.toLowerCase(Locale.ROOT);
        return q.contains("1080") || q.contains("2160") || q.contains("4k") || q.contains("1440");
    }

    private boolean shouldSkipQcomAvcHardware() {
        if ("sw".equals(decoderMode)) return true;
        if ("hw".equals(decoderMode)) return false;
        // "auto" (Safe mode): skip c2.qti.avc.decoder for 1080p+ or after dynamic switch
        return autoSwitchedToSw || qualityHintIs1080pOrHigher() || (videoHeight >= 1000 || videoWidth >= 1800)
                || isKnownBuggyQcomDevice();
    }

    private MediaCodecSelector buildCodecSelector() {
        return (mimeType, requiresSecureDecoder, requiresTunnelingDecoder) -> {
            List<MediaCodecInfo> all = MediaCodecSelector.DEFAULT.getDecoderInfos(
                    mimeType, requiresSecureDecoder, requiresTunnelingDecoder);
            if (mimeType == null || !mimeType.startsWith("video/")) {
                return all;
            }
            if ("hw".equals(decoderMode)) {
                return all;
            }
            boolean isAvc = MimeTypes.VIDEO_H264.equalsIgnoreCase(mimeType);
            boolean forceSw = "sw".equals(decoderMode);
            boolean skipQcom = forceSw || (isAvc && shouldSkipQcomAvcHardware());
            if (!skipQcom) {
                return all;
            }
            List<MediaCodecInfo> swOnly = new ArrayList<>();
            List<MediaCodecInfo> safeHw = new ArrayList<>();
            List<MediaCodecInfo> blocked = new ArrayList<>();
            for (MediaCodecInfo info : all) {
                String n = info.name == null ? "" : info.name.toLowerCase(Locale.ROOT);
                boolean isSw = info.softwareOnly || n.startsWith("c2.android.") || n.startsWith("omx.google.");
                boolean isBuggyQcom = n.contains("c2.qti.avc") || n.contains("omx.qcom.video.decoder.avc");
                if (isSw) {
                    swOnly.add(info);
                } else if (isBuggyQcom) {
                    blocked.add(info);
                } else {
                    safeHw.add(info);
                }
            }
            List<MediaCodecInfo> ordered = new ArrayList<>();
            if (forceSw) {
                ordered.addAll(swOnly);
                ordered.addAll(safeHw);
                ordered.addAll(blocked);
            } else {
                // In Safe Auto mode: prefer software AVC over c2.qti.avc.decoder, keep non-buggy HW if present
                ordered.addAll(swOnly);
                ordered.addAll(safeHw);
                if (ordered.isEmpty()) ordered.addAll(blocked);
            }
            Log.i(TAG, "CodecSelector(" + mimeType + ", mode=" + decoderMode + ") -> "
                    + (ordered.isEmpty() ? "none" : ordered.get(0).name));
            return ordered;
        };
    }

    private void initPlayer(long startPosMs) {
        releasePlayer();
        if (streamUrl.isEmpty()) {
            Toast.makeText(this, "Missing stream URL", Toast.LENGTH_LONG).show();
            finishWithAction("close");
            return;
        }

        DefaultRenderersFactory renderersFactory = new DefaultRenderersFactory(this)
                .setMediaCodecSelector(buildCodecSelector())
                .setEnableDecoderFallback(true)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF);

        trackSelector = new DefaultTrackSelector(this);
        trackSelector.setParameters(trackSelector.buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
                .setPreferredTextLanguage(subTracks.isEmpty() ? null : subTracks.get(Math.max(0, selectedSubIndex)).language)
                .build());

        DefaultLoadControl loadControl = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                        20_000,   // min buffer ms
                        90_000,   // max buffer ms
                        2_000,    // playback start buffer ms
                        4_000)    // rebuffer ms
                .build();

        Map<String, String> headers = new HashMap<>();
        if (!refererHeader.isEmpty()) headers.put("Referer", refererHeader);
        if (!originHeader.isEmpty()) headers.put("Origin", originHeader);

        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
                .setUserAgent(userAgent)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(10_000)
                .setReadTimeoutMs(15_000);
        if (!headers.isEmpty()) {
            httpFactory.setDefaultRequestProperties(headers);
        }

        DefaultDataSource.Factory dataSourceFactory = new DefaultDataSource.Factory(this, httpFactory);
        DefaultMediaSourceFactory mediaSourceFactory = new DefaultMediaSourceFactory(dataSourceFactory);

        AudioAttributes audioAttrs = new AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build();

        player = new ExoPlayer.Builder(this, renderersFactory)
                .setTrackSelector(trackSelector)
                .setLoadControl(loadControl)
                .setMediaSourceFactory(mediaSourceFactory)
                .setAudioAttributes(audioAttrs, true)
                .setHandleAudioBecomingNoisy(true)
                .build();

        player.setVideoSurfaceView(surfaceView);
        player.setPlaybackParameters(new PlaybackParameters(SPEEDS[speedIdx]));

        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                String sn = state == Player.STATE_IDLE ? "IDLE"
                        : state == Player.STATE_BUFFERING ? "BUFFERING"
                        : state == Player.STATE_READY ? "READY"
                        : state == Player.STATE_ENDED ? "ENDED" : String.valueOf(state);
                Log.i(TAG, "State=" + sn + " playWhenReady=" + player.getPlayWhenReady()
                        + " isPlaying=" + player.isPlaying()
                        + " suppression=" + player.getPlaybackSuppressionReason()
                        + " pos=" + player.getCurrentPosition()
                        + " dur=" + player.getDuration());
                boolean buffering = (state == Player.STATE_BUFFERING);
                loadingSpinner.setVisibility(buffering ? View.VISIBLE : View.GONE);
                if (state == Player.STATE_ENDED && hasNextEp) {
                    finishWithAction("next");
                }
                updatePlayPauseIcon();
            }

            @Override
            public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
                Log.i(TAG, "PlayWhenReady=" + playWhenReady + " reason=" + reason);
                updatePlayPauseIcon();
            }

            @Override
            public void onPlaybackSuppressionReasonChanged(int reason) {
                Log.i(TAG, "SuppressionReason=" + reason);
                // If audio focus was briefly held by WebView closing, retry play once
                if (reason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
                    uiHandler.postDelayed(() -> {
                        if (player != null && !player.isPlaying()) player.play();
                    }, 350L);
                }
            }

            @Override
            public void onTracksChanged(Tracks tracks) {
                int vCount = 0, aCount = 0, tCount = 0;
                StringBuilder info = new StringBuilder();
                for (Tracks.Group grp : tracks.getGroups()) {
                    TrackGroup tg = grp.getMediaTrackGroup();
                    if (grp.getType() == C.TRACK_TYPE_VIDEO) vCount += tg.length;
                    else if (grp.getType() == C.TRACK_TYPE_AUDIO) aCount += tg.length;
                    else if (grp.getType() == C.TRACK_TYPE_TEXT) tCount += tg.length;
                    for (int i = 0; i < tg.length; i++) {
                        Format f = tg.getFormat(i);
                        info.append(" [t=").append(grp.getType())
                                .append(" sel=").append(grp.isTrackSelected(i))
                                .append(" sup=").append(grp.isTrackSupported(i))
                                .append(" ").append(f.sampleMimeType)
                                .append(" ").append(f.width).append("x").append(f.height)
                                .append("]");
                    }
                }
                Log.i(TAG, "Tracks v=" + vCount + " a=" + aCount + " t=" + tCount + info);
            }

            @Override
            public void onRenderedFirstFrame() {
                Log.i(TAG, "Rendered first frame! size=" + videoWidth + "x" + videoHeight + " decoder=" + activeVideoDecoder);
                loadingSpinner.setVisibility(View.GONE);
            }

            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                updatePlayPauseIcon();
                if (isPlaying) {
                    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    scheduleHideControls();
                } else {
                    getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                    uiHandler.removeCallbacks(hideControlsTask);
                }
            }

            @Override
            public void onVideoSizeChanged(VideoSize vs) {
                if (vs != null && vs.width > 0 && vs.height > 0) {
                    videoWidth = vs.width;
                    videoHeight = vs.height;
                    applySurfaceScale();
                    // Safety net: if auto mode somehow landed on buggy c2.qti.avc.decoder for 1080p+, switch to SW
                    if ("auto".equals(decoderMode) && !autoSwitchedToSw
                            && (videoHeight >= 1000 || videoWidth >= 1800)
                            && isBuggyActiveDecoder()) {
                        autoSwitchedToSw = true;
                        long pos = Math.max(0L, player.getCurrentPosition());
                        Log.i(TAG, "Detected 1080p+ on " + activeVideoDecoder + "; auto-switching to SW decoder at " + pos + "ms");
                        showDecoderToast("Switching to SW decoder");
                        updateDecoderBadge();
                        uiHandler.post(() -> initPlayer(pos));
                    }
                }
            }

            @Override
            public void onCues(CueGroup cueGroup) {
                if (!subtitlesEnabled || cueGroup == null || cueGroup.cues == null || cueGroup.cues.isEmpty()) {
                    subtitleView.setVisibility(View.GONE);
                    return;
                }
                Set<String> dedup = new LinkedHashSet<>();
                for (Cue c : cueGroup.cues) {
                    if (c == null || c.text == null) continue;
                    String t = c.text.toString().trim();
                    if (!t.isEmpty()) dedup.add(t);
                }
                if (dedup.isEmpty()) {
                    subtitleView.setVisibility(View.GONE);
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (String line : dedup) {
                    if (sb.length() > 0) sb.append('\n');
                    sb.append(line);
                }
                subtitleView.setText(Html.fromHtml(sb.toString().replace("\n", "<br/>"), Html.FROM_HTML_MODE_LEGACY));
                subtitleView.setVisibility(View.VISIBLE);
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                loadingSpinner.setVisibility(View.GONE);
                String msg = error.getMessage();
                Log.e(TAG, "Playback error: " + error.getErrorCodeName() + " " + msg, error);
                Toast.makeText(NativePlayerActivity.this,
                        "Player error: " + error.getErrorCodeName(), Toast.LENGTH_LONG).show();
            }
        });

        player.addAnalyticsListener(new AnalyticsListener() {
            @Override
            public void onVideoDecoderInitialized(EventTime eventTime, String decoderName,
                                                  long initializedTimestampMs, long initializationDurationMs) {
                activeVideoDecoder = decoderName == null ? "" : decoderName;
                Log.i(TAG, "Active video decoder: " + activeVideoDecoder);
                uiHandler.post(() -> {
                    updateDecoderBadge();
                    showDecoderToast("Decoder: " + activeVideoDecoder);
                });
            }

            @Override
            public void onVideoInputFormatChanged(EventTime eventTime, Format format,
                                                  androidx.media3.exoplayer.DecoderReuseEvaluation evaluation) {
                if (format != null) {
                    Log.i(TAG, "Video input format: " + format.sampleMimeType + " "
                            + format.width + "x" + format.height + " codecs=" + format.codecs);
                }
            }

            @Override
            public void onLoadError(EventTime eventTime, androidx.media3.exoplayer.source.LoadEventInfo loadEventInfo,
                                    androidx.media3.exoplayer.source.MediaLoadData mediaLoadData,
                                    java.io.IOException error, boolean wasCanceled) {
                Log.w(TAG, "LoadError canceled=" + wasCanceled + " dataType="
                        + (mediaLoadData != null ? mediaLoadData.dataType : -1)
                        + " err=" + (error != null ? error.getMessage() : "null"));
            }
        });

        String safePath = streamUrl;
        int qIdx = safePath.indexOf('?');
        if (qIdx >= 0) safePath = safePath.substring(0, qIdx);
        Log.i(TAG, "Preparing stream url=" + safePath + " format=" + formatHint
                + " quality=" + qualityHint
                + " activeSub=" + (subtitlesEnabled && selectedSubIndex >= 0 ? subTracks.get(selectedSubIndex).label : "off")
                + " totalSubs=" + subTracks.size() + " startPosMs=" + startPosMs);

        player.setMediaItem(buildMediaItem(), startPosMs > 0L ? startPosMs : C.TIME_UNSET);
        player.setPlayWhenReady(true);
        player.prepare();
        updateDecoderBadge();
    }

    private MediaItem buildMediaItem() {
        MediaItem.Builder mb = new MediaItem.Builder().setUri(Uri.parse(streamUrl));
        String lowerUrl = streamUrl.toLowerCase(Locale.ROOT);
        boolean isHls = "hls".equals(formatHint)
                || "m3u8".equals(formatHint)
                || lowerUrl.contains(".m3u8")
                || lowerUrl.contains("m3u8")
                || lowerUrl.contains("/api/hls")
                || lowerUrl.contains("/api/playlist");
        boolean isMp4 = "mp4".equals(formatHint) || (lowerUrl.contains(".mp4") && !isHls);
        if (isHls) {
            mb.setMimeType(MimeTypes.APPLICATION_M3U8);
        } else if (isMp4) {
            mb.setMimeType(MimeTypes.VIDEO_MP4);
        }
        // IMPORTANT: attach ONLY the active subtitle track so MergingMediaSource never stalls on 14+ upstream sub requests
        if (subtitlesEnabled && selectedSubIndex >= 0 && selectedSubIndex < subTracks.size()) {
            SubTrack st = subTracks.get(selectedSubIndex);
            String sl = st.url.toLowerCase(Locale.ROOT);
            String mime = MimeTypes.TEXT_VTT;
            if (sl.contains(".srt")) mime = MimeTypes.APPLICATION_SUBRIP;
            else if (sl.contains(".ass") || sl.contains(".ssa")) mime = MimeTypes.TEXT_SSA;
            List<MediaItem.SubtitleConfiguration> configs = new ArrayList<>();
            configs.add(new MediaItem.SubtitleConfiguration.Builder(Uri.parse(st.url))
                    .setMimeType(mime)
                    .setLanguage(st.language)
                    .setLabel(st.label)
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build());
            mb.setSubtitleConfigurations(configs);
        }
        return mb.build();
    }

    private boolean isBuggyActiveDecoder() {
        String n = activeVideoDecoder.toLowerCase(Locale.ROOT);
        return n.contains("c2.qti.avc") || n.contains("omx.qcom.video.decoder.avc");
    }

    private void cycleDecoderMode() {
        if ("auto".equals(decoderMode)) decoderMode = "sw";
        else if ("sw".equals(decoderMode)) decoderMode = "hw";
        else {
            decoderMode = "auto";
            autoSwitchedToSw = false;
        }
        long pos = player != null ? Math.max(0L, player.getCurrentPosition()) : lastKnownPositionMs;
        updateDecoderBadge();
        showDecoderToast("Decoder mode: " + decoderBadgeText());
        initPlayer(pos);
    }

    private String decoderBadgeText() {
        if ("sw".equals(decoderMode)) return "SW";
        if ("hw".equals(decoderMode)) return "HW";
        if (activeVideoDecoder.toLowerCase(Locale.ROOT).contains("android")) return "AUTO·SW";
        if (!activeVideoDecoder.isEmpty()) return "AUTO·HW";
        return "AUTO";
    }

    private void updateDecoderBadge() {
        if (decoderBadge == null) return;
        decoderBadge.setText(decoderBadgeText());
        if ("hw".equals(decoderMode) || (isBuggyActiveDecoder() && !"sw".equals(decoderMode))) {
            decoderBadge.setTextColor(0xFFFFB53D);
        } else {
            decoderBadge.setTextColor(0xFF38D5EE);
        }
    }

    private void cycleScaleMode() {
        scaleMode = (scaleMode + 1) % 3;
        if (scaleMode == SCALE_FIT) aspectBtn.setText("Fit");
        else if (scaleMode == SCALE_FILL) aspectBtn.setText("Fill");
        else aspectBtn.setText("Zoom");
        applySurfaceScale();
    }

    private void applySurfaceScale() {
        if (surfaceView == null || videoFrame == null || videoWidth <= 0 || videoHeight <= 0) return;
        int vw = videoFrame.getWidth();
        int vh = videoFrame.getHeight();
        if (vw <= 0 || vh <= 0) return;
        float videoAr = (float) videoWidth / (float) videoHeight;
        float frameAr = (float) vw / (float) vh;
        int outW = vw;
        int outH = vh;
        if (scaleMode == SCALE_FIT) {
            if (videoAr > frameAr) {
                outW = vw;
                outH = Math.round(vw / videoAr);
            } else {
                outH = vh;
                outW = Math.round(vh * videoAr);
            }
        } else if (scaleMode == SCALE_ZOOM) {
            if (videoAr > frameAr) {
                outH = vh;
                outW = Math.round(vh * videoAr);
            } else {
                outW = vw;
                outH = Math.round(vw / videoAr);
            }
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(outW, outH, Gravity.CENTER);
        surfaceView.setLayoutParams(lp);
    }

    private void showSubtitleDialog() {
        if (player == null || trackSelector == null) return;
        List<String> labels = new ArrayList<>();
        labels.add((!subtitlesEnabled ? "✓ " : "") + "Off");
        for (int i = 0; i < subTracks.size(); i++) {
            SubTrack st = subTracks.get(i);
            String prefix = (subtitlesEnabled && i == selectedSubIndex) ? "✓ " : "";
            labels.add(prefix + st.label);
        }

        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Subtitles")
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    if (which == 0) {
                        subtitlesEnabled = false;
                        subtitleView.setVisibility(View.GONE);
                        trackSelector.setParameters(trackSelector.buildUponParameters()
                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                .build());
                    } else {
                        int newIdx = which - 1;
                        boolean changed = (newIdx != selectedSubIndex) || !subtitlesEnabled;
                        selectedSubIndex = newIdx;
                        subtitlesEnabled = true;
                        String lang = subTracks.get(newIdx).language;
                        trackSelector.setParameters(trackSelector.buildUponParameters()
                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                .setPreferredTextLanguage(lang)
                                .build());
                        if (changed) {
                            long pos = Math.max(0L, player.getCurrentPosition());
                            player.setMediaItem(buildMediaItem(), pos > 0L ? pos : C.TIME_UNSET);
                            player.prepare();
                            player.play();
                        }
                    }
                    scheduleHideControls();
                })
                .show();
    }

    private void showAudioDialog() {
        if (player == null || trackSelector == null) return;
        List<String> labels = new ArrayList<>();
        final List<TrackSelectionOverride> overrides = new ArrayList<>();
        Tracks tracks = player.getCurrentTracks();
        for (Tracks.Group grp : tracks.getGroups()) {
            if (grp.getType() != C.TRACK_TYPE_AUDIO) continue;
            TrackGroup tg = grp.getMediaTrackGroup();
            for (int i = 0; i < tg.length; i++) {
                Format f = tg.getFormat(i);
                String name = safe(f.label);
                if (name.isEmpty()) name = safe(f.language);
                if (name.isEmpty()) name = "Audio " + (labels.size() + 1);
                if (f.channelCount > 0) name += " (" + f.channelCount + "ch)";
                labels.add(name);
                overrides.add(new TrackSelectionOverride(tg, i));
            }
        }
        if (labels.isEmpty()) {
            Toast.makeText(this, "Single audio track", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this, AlertDialog.THEME_DEVICE_DEFAULT_DARK)
                .setTitle("Audio Track")
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    TrackSelectionParameters.Builder b = trackSelector.buildUponParameters();
                    b.clearOverridesOfType(C.TRACK_TYPE_AUDIO);
                    TrackSelectionOverride ov = overrides.get(which);
                    if (ov != null) b.addOverride(ov);
                    trackSelector.setParameters(b.build());
                })
                .show();
    }

    private void openInExternalPlayer() {
        String subUrl = (!subTracks.isEmpty() && selectedSubIndex >= 0 && selectedSubIndex < subTracks.size())
                ? subTracks.get(selectedSubIndex).url : "";
        if (player != null) player.pause();
        MainActivity.launchExternalPlayerStatic(this, streamUrl,
                episodeLabel.isEmpty() ? titleText : (titleText + " EP " + episodeLabel),
                refererHeader, originHeader, subUrl, "");
    }

    private void togglePlayPause() {
        if (player == null) return;
        if (player.isPlaying()) player.pause();
        else player.play();
        updatePlayPauseIcon();
        scheduleHideControls();
    }

    private void updatePlayPauseIcon() {
        if (playPauseBtn == null || player == null) return;
        boolean shouldShowPause = player.isPlaying() || player.getPlayWhenReady();
        if (shouldShowPause != showingPauseIcon) {
            showingPauseIcon = shouldShowPause;
            playPauseBtn.setImageDrawable(makePlayPauseDrawable(shouldShowPause, Color.WHITE, dp(26)));
        }
    }

    private void seekBy(long deltaMs) {
        if (player == null) return;
        long dur = player.getDuration();
        long target = Math.max(0L, player.getCurrentPosition() + deltaMs);
        if (dur > 0L && dur != C.TIME_UNSET) target = Math.min(dur, target);
        player.seekTo(target);
    }

    private void setControlsVisible(boolean visible) {
        controlsVisible = visible;
        controlsOverlay.setVisibility(visible ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) subtitleView.getLayoutParams();
        lp.bottomMargin = visible ? dp(88) : dp(28);
        subtitleView.setLayoutParams(lp);
        if (visible) scheduleHideControls();
        else uiHandler.removeCallbacks(hideControlsTask);
    }

    private void scheduleHideControls() {
        uiHandler.removeCallbacks(hideControlsTask);
        if (player != null && player.isPlaying()) {
            uiHandler.postDelayed(hideControlsTask, 3500L);
        }
    }

    private void showDecoderToast(String msg) {
        if (decoderToastPill == null) return;
        uiHandler.removeCallbacks(hideDecoderToastTask);
        decoderToastPill.setText(msg);
        decoderToastPill.setAlpha(1f);
        decoderToastPill.setVisibility(View.VISIBLE);
        uiHandler.postDelayed(hideDecoderToastTask, 2200L);
    }

    private void applyImmersiveFullscreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                WindowInsetsController c = getWindow().getInsetsController();
                if (c != null) {
                    c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                    c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                }
            } catch (Throwable ignored) {}
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    private void finishWithAction(String action) {
        if (resultSent) {
            finish();
            return;
        }
        resultSent = true;
        if (player != null) {
            lastKnownPositionMs = Math.max(0L, player.getCurrentPosition());
            long d = player.getDuration();
            if (d > 0L && d != C.TIME_UNSET) lastKnownDurationMs = d;
        }
        Intent res = new Intent();
        res.putExtra(RESULT_POSITION_MS, lastKnownPositionMs);
        res.putExtra(RESULT_DURATION_MS, lastKnownDurationMs);
        res.putExtra(RESULT_EPISODE, episodeLabel);
        res.putExtra(RESULT_ACTION, action);
        res.putExtra(RESULT_DECODER_MODE, decoderMode);
        setResult(RESULT_OK, res);
        finish();
    }

    @Override
    public void onBackPressed() {
        finishWithAction("close");
    }

    @Override
    protected void onPause() {
        if (player != null) {
            lastKnownPositionMs = Math.max(0L, player.getCurrentPosition());
            player.pause();
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        uiHandler.removeCallbacksAndMessages(null);
        releasePlayer();
        super.onDestroy();
    }

    private void releasePlayer() {
        if (player != null) {
            try { player.release(); } catch (Throwable ignored) {}
            player = null;
        }
        trackSelector = null;
    }

    private Drawable makePlayPauseDrawable(final boolean isPause, final int color, final int sizePx) {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        return new Drawable() {
            @Override
            public void draw(Canvas canvas) {
                android.graphics.Rect b = getBounds();
                float w = b.width();
                float h = b.height();
                float cx = b.centerX();
                float cy = b.centerY();
                if (isPause) {
                    float barW = w * 0.20f;
                    float barH = h * 0.72f;
                    float gap = w * 0.14f;
                    float r = barW * 0.28f;
                    float top = cy - barH * 0.5f;
                    float bot = cy + barH * 0.5f;
                    RectF left = new RectF(cx - gap * 0.5f - barW, top, cx - gap * 0.5f, bot);
                    RectF right = new RectF(cx + gap * 0.5f, top, cx + gap * 0.5f + barW, bot);
                    canvas.drawRoundRect(left, r, r, paint);
                    canvas.drawRoundRect(right, r, r, paint);
                } else {
                    float triH = h * 0.72f;
                    float triW = w * 0.62f;
                    float leftX = cx - triW * 0.40f;
                    float rightX = leftX + triW;
                    Path p = new Path();
                    p.moveTo(leftX, cy - triH * 0.5f);
                    p.lineTo(rightX, cy);
                    p.lineTo(leftX, cy + triH * 0.5f);
                    p.close();
                    canvas.drawPath(p, paint);
                }
            }

            @Override
            public void setAlpha(int alpha) {
                paint.setAlpha(alpha);
            }

            @Override
            public void setColorFilter(ColorFilter colorFilter) {
                paint.setColorFilter(colorFilter);
            }

            @Override
            public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }

            @Override
            public int getIntrinsicWidth() {
                return sizePx;
            }

            @Override
            public int getIntrinsicHeight() {
                return sizePx;
            }
        };
    }

    private TextView makeRoundIconBtn(String text, int sizePx, int bgColor, int fgColor, float textSp) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(fgColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(bgColor);
        tv.setBackground(bg);
        tv.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
        return tv;
    }

    private android.graphics.drawable.Drawable makeSeekProgressDrawable() {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x40FFFFFF);
        bg.setCornerRadius(dp(3));

        GradientDrawable secFill = new GradientDrawable();
        secFill.setColor(0x66FFFFFF);
        secFill.setCornerRadius(dp(3));
        android.graphics.drawable.ClipDrawable secClip =
                new android.graphics.drawable.ClipDrawable(secFill, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL);

        GradientDrawable primFill = new GradientDrawable();
        primFill.setColor(0xFFD61F2C);
        primFill.setCornerRadius(dp(3));
        android.graphics.drawable.ClipDrawable primClip =
                new android.graphics.drawable.ClipDrawable(primFill, Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL);

        android.graphics.drawable.LayerDrawable layers = new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{bg, secClip, primClip});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.secondaryProgress);
        layers.setId(2, android.R.id.progress);
        int h = dp(4);
        layers.setLayerHeight(0, h);
        layers.setLayerHeight(1, h);
        layers.setLayerHeight(2, h);
        layers.setLayerGravity(0, Gravity.CENTER_VERTICAL);
        layers.setLayerGravity(1, Gravity.CENTER_VERTICAL);
        layers.setLayerGravity(2, Gravity.CENTER_VERTICAL);
        return layers;
    }

    private android.graphics.drawable.Drawable makeSeekThumbDrawable() {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setSize(dp(14), dp(14));
        d.setColor(Color.WHITE);
        d.setStroke(dp(2), 0xFFD61F2C);
        return d;
    }

    private TextView makePillText(String text, int bgColor, int fgColor, float textSp) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(fgColor);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dp(18));
        tv.setBackground(bg);
        tv.setPadding(dp(11), dp(6), dp(11), dp(6));
        return tv;
    }

    private LinearLayout.LayoutParams marginStart(int px) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = px;
        return lp;
    }

    private int dp(float val) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, val, getResources().getDisplayMetrics()));
    }

    private static String safe(String s) {
        return s == null ? "" : s.trim();
    }

    private static String formatTime(long ms) {
        if (ms <= 0L) return "0:00";
        long totalSec = ms / 1000L;
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0L) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        return String.format(Locale.US, "%d:%02d", m, s);
    }
}
