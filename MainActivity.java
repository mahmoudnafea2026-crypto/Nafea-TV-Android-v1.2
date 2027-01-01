package com.nafeatv.android;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

public class MainActivity extends Activity {
    private FrameLayout root;
    private WebView webView;
    private FrameLayout playerContainer;
    private PlayerView playerView;
    private ExoPlayer exoPlayer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isPlayingNative = false;
    private boolean isMiniMode = false;

    private final Runnable progressTicker = new Runnable() {
        @Override
        public void run() {
            if (isPlayingNative && exoPlayer != null) {
                double cur = exoPlayer.getCurrentPosition() / 1000.0;
                long durMs = exoPlayer.getDuration();
                double dur = (durMs > 0) ? (durMs / 1000.0) : 0;
                boolean playing = exoPlayer.isPlaying();
                webView.evaluateJavascript(
                    "window.onNativeTimeUpdate && window.onNativeTimeUpdate(" + cur + "," + dur + "," + playing + ")",
                    null
                );
                handler.postDelayed(this, 500);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        hideSystemUI();

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#071120"));

        // Inflate TextureView-based PlayerView inside a FrameLayout container
        playerContainer = new FrameLayout(this);
        playerContainer.setBackgroundColor(Color.BLACK);
        playerContainer.setVisibility(View.GONE);

        playerView = (PlayerView) LayoutInflater.from(this).inflate(R.layout.exo_texture_player, playerContainer, false);
        playerContainer.addView(playerView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Tapping the mini preview video expands to Fullscreen!
        playerContainer.setOnClickListener(v -> {
            if (isMiniMode) {
                webView.evaluateJavascript("window.expandFromNativeMini && window.expandFromNativeMini()", null);
            }
        });

        DefaultHttpDataSource.Factory httpFactory = new DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15000)
            .setReadTimeoutMs(15000)
            .setUserAgent("NafeaTV/1.2 (Android)");

        exoPlayer = new ExoPlayer.Builder(this)
            .setMediaSourceFactory(new DefaultMediaSourceFactory(this).setDataSourceFactory(httpFactory))
            .build();

        exoPlayer.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(PlaybackException error) {
                runOnUiThread(() -> webView.evaluateJavascript(
                    "window.onNativePlayerError && window.onNativePlayerError()", null
                ));
            }
        });
        playerView.setPlayer(exoPlayer);

        // WebView
        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#071120"));
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);

        webView.addJavascriptInterface(new NativePlayerBridge(), "AndroidPlayer");
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());

        root.addView(playerContainer, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(webView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(root);
        webView.loadUrl("file:///android_asset/www/index.html");
        webView.requestFocus();
    }

    private void applyLayoutMode(boolean mini, boolean isRtl) {
        isMiniMode = mini;
        if (mini) {
            DisplayMetrics dm = getResources().getDisplayMetrics();
            int screenW = dm.widthPixels;
            int screenH = dm.heightPixels;
            int boxW = Math.min((int) (screenW * 0.34f), (int) (380 * dm.density));
            int boxH = (int) (boxW * 9f / 16f);
            int marginH = (int) (18 * dm.density);
            int marginBottom = (int) (64 * dm.density); // leaves room for mini control bar underneath

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(boxW, boxH);
            lp.gravity = Gravity.BOTTOM | (isRtl ? Gravity.LEFT : Gravity.RIGHT);
            lp.setMargins(marginH, 0, marginH, marginBottom);
            playerContainer.setLayoutParams(lp);

            GradientDrawable border = new GradientDrawable();
            border.setColor(Color.BLACK);
            border.setStroke((int) (2 * dm.density), Color.parseColor("#e8c574"));
            playerContainer.setBackground(border);
            int pad = (int) (2 * dm.density);
            playerContainer.setPadding(pad, pad, pad, pad);

            // In Mini Mode, WebView has normal dark background and video floats ON TOP!
            webView.setBackgroundColor(Color.parseColor("#071120"));
            playerContainer.setVisibility(View.VISIBLE);
            playerContainer.bringToFront();
        } else {
            // In Fullscreen Mode, video fills screen and transparent WebView HUD floats ON TOP!
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
            playerContainer.setLayoutParams(lp);
            playerContainer.setPadding(0, 0, 0, 0);
            playerContainer.setBackgroundColor(Color.BLACK);
            playerContainer.setVisibility(View.VISIBLE);

            webView.setBackgroundColor(Color.TRANSPARENT);
            webView.bringToFront();
            webView.requestFocus();
        }
    }

    private class NativePlayerBridge {
        @JavascriptInterface
        public void play(String url, boolean mini, boolean isRtl) {
            runOnUiThread(() -> {
                isPlayingNative = true;
                applyLayoutMode(mini, isRtl);
                exoPlayer.stop();
                exoPlayer.setMediaItem(MediaItem.fromUri(url));
                exoPlayer.prepare();
                exoPlayer.setPlayWhenReady(true);
                handler.removeCallbacks(progressTicker);
                handler.post(progressTicker);
            });
        }

        @JavascriptInterface
        public void setMode(boolean mini, boolean isRtl) {
            runOnUiThread(() -> {
                if (isPlayingNative) {
                    applyLayoutMode(mini, isRtl);
                }
            });
        }

        @JavascriptInterface
        public void stop() {
            runOnUiThread(() -> {
                isPlayingNative = false;
                isMiniMode = false;
                handler.removeCallbacks(progressTicker);
                exoPlayer.stop();
                exoPlayer.clearMediaItems();
                playerContainer.setVisibility(View.GONE);
                webView.setBackgroundColor(Color.parseColor("#071120"));
                webView.bringToFront();
                webView.requestFocus();
            });
        }

        @JavascriptInterface
        public void seekTo(double seconds) {
            runOnUiThread(() -> {
                if (exoPlayer != null) exoPlayer.seekTo(Math.max(0, (long) (seconds * 1000)));
            });
        }

        @JavascriptInterface
        public void togglePlayPause() {
            runOnUiThread(() -> {
                if (exoPlayer != null) {
                    if (exoPlayer.isPlaying()) exoPlayer.pause();
                    else exoPlayer.play();
                }
            });
        }
    }

    private void hideSystemUI() {
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUI();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (exoPlayer != null) exoPlayer.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(progressTicker);
        if (exoPlayer != null) exoPlayer.release();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            webView.evaluateJavascript("window.handleAndroidBack ? window.handleAndroidBack() : false", value -> {
                if (!"true".equals(value)) finish();
            });
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_CHANNEL_UP) {
            webView.evaluateJavascript("window.zapChannel && window.zapChannel(1)", null);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            webView.evaluateJavascript("window.zapChannel && window.zapChannel(-1)", null);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }
}
