package com.example.player

object NetflixSyncScripts {

    const val NETFLIX_HOME_URL = "https://www.netflix.com"

    // Desktop Chrome User-Agent prevents Netflix from forcing a redirect to the external Android app
    const val DESKTOP_CHROME_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    const val JS_BRIDGE_NAME = "WatchMateBridge"

    /**
     * Lightweight, idempotent JS sync observer injected into netflix.com.
     * - Watches DOM mutations so Netflix SPA transitions (/browse -> /watch/...) are automatically hooked.
     * - Listens to HTML5 <video> play, pause, seeked, and periodic 2.5s heartbeats.
     * - Suppresses outbound echoes during remote sync application via __watchMateRemoteLockUntil.
     * - Exposes window.__watchMateApplySync(shouldPlay, targetSec, driftToleranceSec) supporting
     *   Netflix's Cadmium player API with automatic fallback to standard HTML5 video.currentTime.
     */
    val INJECTED_SYNC_OBSERVER_JS: String = """
        (function() {
          const BRIDGE = window.$JS_BRIDGE_NAME;
          if (!BRIDGE) return;

          window.__watchMateRemoteLockUntil = window.__watchMateRemoteLockUntil || 0;
          window.__watchMateHookedVideo = window.__watchMateHookedVideo || null;

          function getCadmiumPlayer() {
            try {
              const api = window.netflix &&
                window.netflix.appContext &&
                window.netflix.appContext.state &&
                window.netflix.appContext.state.playerApp &&
                window.netflix.appContext.state.playerApp.getAPI &&
                window.netflix.appContext.state.playerApp.getAPI().videoPlayer;
              if (!api) return null;
              const ids = api.getAllPlayerSessionIds();
              if (!ids || ids.length === 0) return null;
              return api.getVideoPlayerBySessionId(ids[0]);
            } catch (e) {
              return null;
            }
          }

          function emitEvent(eventType, video) {
            try {
              if (!video) return;
              const now = Date.now();
              if (eventType !== 'heartbeat' && now < (window.__watchMateRemoteLockUntil || 0)) {
                return;
              }
              const pos = Number.isFinite(video.currentTime) ? video.currentTime : 0;
              BRIDGE.onPlaybackEvent(eventType, pos, !!video.paused, window.location.href || '');
            } catch (e) {}
          }

          function hookVideoElement() {
            const video = document.querySelector('video');
            if (!video) {
              if (window.__watchMateHookedVideo) {
                window.__watchMateHookedVideo = null;
                try { BRIDGE.onVideoDetected(false, window.location.href || ''); } catch (e) {}
              }
              return;
            }
            if (window.__watchMateHookedVideo === video) return;

            window.__watchMateHookedVideo = video;
            try { BRIDGE.onVideoDetected(true, window.location.href || ''); } catch (e) {}

            video.addEventListener('play', function() { emitEvent('play', video); }, { passive: true });
            video.addEventListener('pause', function() { emitEvent('pause', video); }, { passive: true });
            video.addEventListener('seeked', function() { emitEvent('seeked', video); }, { passive: true });
          }

          window.__watchMateApplySync = function(shouldPlay, targetSec, driftToleranceSec) {
            try {
              const video = document.querySelector('video');
              if (!video) return 'no_video';

              const tolerance = typeof driftToleranceSec === 'number' ? driftToleranceSec : 1.5;
              const current = Number.isFinite(video.currentTime) ? video.currentTime : 0;
              const drift = Math.abs(current - targetSec);

              window.__watchMateRemoteLockUntil = Date.now() + 1100;

              if (drift > tolerance) {
                const cadmium = getCadmiumPlayer();
                if (cadmium && typeof cadmium.seek === 'function') {
                  cadmium.seek(Math.round(targetSec * 1000));
                } else {
                  video.currentTime = targetSec;
                }
              }

              if (shouldPlay && video.paused) {
                const playPromise = video.play();
                if (playPromise && typeof playPromise.catch === 'function') {
                  playPromise.catch(function() {});
                }
              } else if (!shouldPlay && !video.paused) {
                video.pause();
              }

              return 'applied';
            } catch (e) {
              return 'error';
            }
          };

          if (!window.__watchMateObserverInstalled) {
            window.__watchMateObserverInstalled = true;
            const observer = new MutationObserver(function() {
              hookVideoElement();
            });
            if (document.body) {
              observer.observe(document.body, { childList: true, subtree: true });
            }
            setInterval(function() {
              hookVideoElement();
              const v = document.querySelector('video');
              if (v) {
                emitEvent('heartbeat', v);
              }
            }, 2500);
          }

          hookVideoElement();
        })();
    """.trimIndent()

    fun buildApplySyncScript(
        shouldPlay: Boolean,
        targetSec: Double,
        driftToleranceSec: Double
    ): String {
        return "window.__watchMateApplySync && window.__watchMateApplySync($shouldPlay, $targetSec, $driftToleranceSec);"
    }
}
