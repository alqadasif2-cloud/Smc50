package com.smc.phone.ytmacro

/**
 * سكربت الوضع التلقائي داخل WebView يوتيوب:
 * يضبط أعلى دقة كإعداد افتراضي مسبقاً في تخزين المشغّل، ثم ينتظر جاهزية الفيديو/البث
 * دون خطوة تغيير الدقة أو فتح قوائم الإعدادات، ثم يُبلّغ التطبيق لتوقيف البث والتعريض والتصوير.
 */
object YoutubeAutoQuality {

    val PRESEED_HIGH_QUALITY_SCRIPT: String = """
        (function() {
            try {
                var now = Date.now();
                var exp = now + 2592000000;
                var payload = JSON.stringify({
                    data: JSON.stringify({ quality: 2160, previousQuality: 2160 }),
                    expiration: exp,
                    creation: now
                });
                if (window.localStorage) {
                    window.localStorage.setItem('yt-player-quality', payload);
                }
                if (window.sessionStorage) {
                    window.sessionStorage.setItem('yt-player-quality', payload);
                }
            } catch (e) {}
        })();
    """.trimIndent()

    val LIVE_EDGE_SYNC_SCRIPT: String = """
        (function() {
            try {
                var attempts = 0;
                var timer = setInterval(function() {
                    attempts++;
                    if (attempts > 15) {
                        clearInterval(timer);
                        return;
                    }
                    var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                    var video = document.querySelector('video.html5-main-video') || document.querySelector('video');
                    if (!player || !video) return;
                    var isLive = false;
                    if (typeof player.getVideoData === 'function') {
                        var vd = player.getVideoData();
                        if (vd && vd.isLive) isLive = true;
                    }
                    if (!isLive && typeof player.isLive === 'function' && player.isLive()) isLive = true;
                    if (!isLive && window.location && window.location.pathname && window.location.pathname.indexOf('/live') !== -1) isLive = true;
                    if (!isLive) {
                        var lb = document.querySelector('.ytp-live-badge, ytm-badge-supported-renderer[data-style="BADGE_STYLE_TYPE_LIVE_NOW"], [data-is-live="true"], .ytp-time-display.ytp-live');
                        if (lb) {
                            var cs = window.getComputedStyle(lb);
                            if (cs && cs.display !== 'none' && cs.visibility !== 'hidden') isLive = true;
                        }
                    }
                    if (!isLive) return;
                    if (typeof player.getDuration === 'function' && typeof player.seekTo === 'function') {
                        var dur = player.getDuration();
                        var cur = (typeof player.getCurrentTime === 'function') ? player.getCurrentTime() : 0;
                        if (dur > 0 && (dur - cur) > 20) {
                            player.seekTo(dur, true);
                        }
                        if (dur > 0 && (dur - cur) <= 20) {
                            clearInterval(timer);
                        }
                    }
                }, 600);
            } catch (e) {}
        })();
    """.trimIndent()

    /**
     * يُستعمل عند فتح رابط يوتيوب يدوياً داخل التطبيق لرفع الدقة لأعلى جودة دون التقاط تلقائي.
     */
    fun buildManualQualityScript(): String = """
        (function() {
            try {
                var exp = Date.now() + 86400000;
                var now = Date.now();
                var payload = JSON.stringify({ data: 'hd2160', expiration: exp, creation: now });
                if (window.localStorage) window.localStorage.setItem('yt-player-quality', payload);
                if (window.sessionStorage) window.sessionStorage.setItem('yt-player-quality', payload);
            } catch (e) {}

            if (window.__ytManualQualTimer) {
                clearInterval(window.__ytManualQualTimer);
                window.__ytManualQualTimer = null;
            }

            var QUALITY_RANK = {
                'highres': 9, 'hd2160': 8, 'hd1440': 7, 'hd1080': 6,
                'hd720': 5, 'large': 4, 'medium': 3, 'small': 2, 'tiny': 1
            };
            var applied = false;
            var attempts = 0;

            window.__ytManualQualTimer = setInterval(function() {
                attempts++;
                if (attempts > 25 || applied) {
                    clearInterval(window.__ytManualQualTimer);
                    window.__ytManualQualTimer = null;
                    return;
                }
                var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                var video = document.querySelector('video.html5-main-video') || document.querySelector('video');
                if (!player || !video) return;

                var levels = [];
                try {
                    if (typeof player.getAvailableQualityData === 'function') {
                        var qd = player.getAvailableQualityData();
                        if (Array.isArray(qd)) {
                            for (var i = 0; i < qd.length; i++) {
                                if (qd[i] && qd[i].quality && qd[i].quality !== 'auto' && qd[i].isPlayable !== false) {
                                    levels.push(qd[i].quality);
                                }
                            }
                        }
                    }
                    if (levels.length === 0 && typeof player.getAvailableQualityLevels === 'function') {
                        var ql = player.getAvailableQualityLevels();
                        if (Array.isArray(ql)) {
                            for (var j = 0; j < ql.length; j++) {
                                if (ql[j] && ql[j] !== 'auto' && ql[j] !== 'unknown') levels.push(ql[j]);
                            }
                        }
                    }
                } catch (e) {}

                if (levels.length > 0) {
                    levels.sort(function(a, b) { return (QUALITY_RANK[b] || 0) - (QUALITY_RANK[a] || 0); });
                    var best = levels[0];
                    try {
                        var pLoad = JSON.stringify({ data: best, expiration: Date.now() + 86400000, creation: Date.now() });
                        if (window.localStorage) window.localStorage.setItem('yt-player-quality', pLoad);
                        if (typeof player.setPlaybackQualityRange === 'function') player.setPlaybackQualityRange(best, best);
                        if (typeof player.setPlaybackQuality === 'function') player.setPlaybackQuality(best);
                        applied = true;
                    } catch (e) {}
                }
            }, 600);
        })();
    """.trimIndent()

    fun buildScript(runId: Int): String = """
        (function() {
            var RUN_ID = $runId;
            if (window.__ytAutoRunId === RUN_ID && window.__ytAutoTimer) {
                return;
            }
            window.__ytAutoRunId = RUN_ID;
            if (window.__ytAutoTimer) {
                clearInterval(window.__ytAutoTimer);
                window.__ytAutoTimer = null;
            }

            try {
                var initNow = Date.now();
                var initPayload = JSON.stringify({
                    data: JSON.stringify({ quality: 2160, previousQuality: 2160 }),
                    expiration: initNow + 2592000000,
                    creation: initNow
                });
                if (window.localStorage) window.localStorage.setItem('yt-player-quality', initPayload);
                if (window.sessionStorage) window.sessionStorage.setItem('yt-player-quality', initPayload);
            } catch (e) {}

            var QUALITY_LABELS = {
                'highres': '4320p Max',
                'hd2160': '2160p 4K',
                'hd1440': '1440p 2K',
                'hd1080': '1080p HD',
                'hd720': '720p HD',
                'large': '480p',
                'medium': '360p',
                'small': '240p',
                'tiny': '144p'
            };

            var startTime = Date.now();
            var liveEdgeSyncedOnce = false;
            var readyStartedAt = 0;
            var done = false;

            function isLiveStream(player) {
                try {
                    if (player && typeof player.getVideoData === 'function') {
                        var vd = player.getVideoData();
                        if (vd && vd.isLive) return true;
                    }
                    if (player && typeof player.isLive === 'function' && player.isLive()) return true;
                    if (window.location && window.location.pathname && window.location.pathname.indexOf('/live') !== -1) return true;
                    var liveBadge = document.querySelector(
                        '.ytp-live-badge, .ytp-live, ytm-badge-supported-renderer[data-style="BADGE_STYLE_TYPE_LIVE_NOW"], [data-is-live="true"], .ytp-time-display.ytp-live'
                    );
                    if (liveBadge) {
                        var cs = window.getComputedStyle(liveBadge);
                        if (cs && cs.display !== 'none' && cs.visibility !== 'hidden') return true;
                    }
                } catch (e) {}
                return false;
            }

            function syncLiveEdgeOnce(player, video) {
                if (liveEdgeSyncedOnce) return;
                liveEdgeSyncedOnce = true;
                try {
                    if (player && typeof player.getDuration === 'function' && typeof player.seekTo === 'function') {
                        var dur = player.getDuration();
                        var cur = (typeof player.getCurrentTime === 'function') ? player.getCurrentTime() : 0;
                        if (isFinite(dur) && dur > 25 && (dur - cur) > 25) {
                            player.seekTo(dur, true);
                        }
                    } else if (video && video.seekable && video.seekable.length > 0) {
                        var end = video.seekable.end(video.seekable.length - 1);
                        if (isFinite(end) && end > 25 && (end - video.currentTime) > 25) {
                            video.currentTime = Math.max(0, end - 0.5);
                        }
                    }
                } catch (e) {}
            }

            function notifyProgress(stage, label) {
                try {
                    if (window.AndroidAutoBridge && window.__ytAutoRunId === RUN_ID) {
                        window.AndroidAutoBridge.onAutoProgress(RUN_ID, stage, String(label || ''));
                    }
                } catch (e) {}
            }

            function finish(ok, label, w, h) {
                if (done || window.__ytAutoRunId !== RUN_ID) return;
                done = true;
                if (window.__ytAutoTimer) {
                    clearInterval(window.__ytAutoTimer);
                    window.__ytAutoTimer = null;
                }
                try {
                    if (window.AndroidAutoBridge) {
                        window.AndroidAutoBridge.onQualityVerified(
                            RUN_ID,
                            !!ok,
                            String(label || ''),
                            Number(w || 0),
                            Number(h || 0)
                        );
                    }
                } catch (e) {}
            }

            function closeAnyOpenMenus() {
                try {
                    var menu = document.querySelector('.ytp-settings-menu');
                    if (menu && menu.style && menu.style.display !== 'none') {
                        var btn = document.querySelector('.ytp-settings-button');
                        if (btn) btn.click();
                    }
                    var backdrop = document.querySelector('ytm-bottom-sheet-renderer .bottom-sheet-backdrop, tp-yt-iron-overlay-backdrop');
                    if (backdrop && typeof backdrop.click === 'function') {
                        backdrop.click();
                    }
                } catch (e) {}
            }

            function hideTransientOverlays() {
                try {
                    window.scrollTo(0, 0);
                    closeAnyOpenMenus();
                } catch (e) {}
            }

            var lastPlayClickAt = 0;

            function ensureVideoPlaying(player, video, elapsed) {
                try {
                    if (video.paused || (player && player.classList.contains('unstarted-mode'))) {
                        if (typeof player.playVideo === 'function') player.playVideo();
                        var p = video.play();
                        if (p && typeof p.catch === 'function') p.catch(function() {});
                        var nowMs = Date.now();
                        if (elapsed > 1500 && nowMs - lastPlayClickAt > 2500) {
                            var playBtn = document.querySelector(
                                '.ytp-large-play-button, button.ytp-play-button[aria-label*="Play"], button.ytp-play-button[aria-label*="تشغيل"], button[aria-label*="Play video"], button[aria-label*="تشغيل الفيديو"], .player-controls-content button[aria-label*="Play"], .player-controls-content button[aria-label*="تشغيل"]'
                            );
                            if (playBtn && typeof playBtn.click === 'function') {
                                lastPlayClickAt = nowMs;
                                playBtn.click();
                            }
                        }
                    }
                } catch (e) {}
            }

            function currentResLabel(player, vw, vh) {
                var curQ = '';
                try {
                    if (player && typeof player.getPlaybackQuality === 'function') {
                        curQ = player.getPlaybackQuality() || '';
                    }
                } catch (e) {}
                var effectiveRes = Math.max(vh, Math.round(vw * 9 / 16));
                if (effectiveRes >= 2160) return '2160p 4K';
                if (effectiveRes >= 1440) return '1440p 2K';
                if (effectiveRes >= 1080) return '1080p HD';
                if (effectiveRes >= 720) return '720p HD';
                if (QUALITY_LABELS[curQ]) return QUALITY_LABELS[curQ];
                return vh > 0 ? (vh + 'p') : 'أعلى دقة افتراضية';
            }

            notifyProgress('loading', 'انتظار تحميل الفيديو/البث بالدقة الافتراضية...');

            window.__ytAutoTimer = setInterval(function() {
                if (window.__ytAutoRunId !== RUN_ID || done) {
                    clearInterval(window.__ytAutoTimer);
                    window.__ytAutoTimer = null;
                    return;
                }

                var elapsed = Date.now() - startTime;
                var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                var video = document.querySelector('video.html5-main-video') || document.querySelector('video');

                var isAd = player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'));
                if (isAd) {
                    readyStartedAt = 0;
                    notifyProgress('ad', 'جاري انتظار انتهاء/تخطي الإعلان...');
                    return;
                }

                if (!player || !video) {
                    readyStartedAt = 0;
                    notifyProgress('loading', 'انتظار تحميل الصفحة والمشغّل...');
                    return;
                }

                ensureVideoPlaying(player, video, elapsed);

                var live = isLiveStream(player);
                if (live && !video.paused && video.readyState >= 2 && !liveEdgeSyncedOnce) {
                    syncLiveEdgeOnce(player, video);
                }

                var vr = video.getBoundingClientRect();
                var videoVisible = vr.width >= 80 && vr.height >= 45 && !player.classList.contains('unstarted-mode');
                var vw = video.videoWidth || 0;
                var vh = video.videoHeight || 0;
                var frameVisibleReady = videoVisible && !video.paused && !video.ended && vw > 0 && vh > 0 && video.readyState >= 2;

                // بدون مهلة تجاوز: ننتظر حتى يكتمل تحميل الفيديو/البث ويثبت الإطار قبل الإيقاف والتعريض والتصوير
                if (frameVisibleReady) {
                    if (readyStartedAt === 0) {
                        readyStartedAt = Date.now();
                    }
                    var labelNow = currentResLabel(player, vw, vh);
                    notifyProgress('ready', 'تجهيز الإطار (' + labelNow + ')...');

                    if (Date.now() - readyStartedAt >= 1200) {
                        hideTransientOverlays();
                        finish(true, labelNow, vw, vh);
                    }
                } else {
                    readyStartedAt = 0;
                    notifyProgress('loading', 'انتظار اكتمال تحميل الفيديو/البث...');
                }
            }, 350);
        })();
    """.trimIndent()
}
