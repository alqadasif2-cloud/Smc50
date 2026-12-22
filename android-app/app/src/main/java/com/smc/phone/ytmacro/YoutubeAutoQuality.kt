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
                var exp = Date.now() + 86400000;
                var now = Date.now();
                var payload = JSON.stringify({ data: 'hd2160', expiration: exp, creation: now });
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
                var initPayload = JSON.stringify({ data: 'hd2160', expiration: Date.now() + 86400000, creation: Date.now() });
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

                    if (Date.now() - readyStartedAt >= 800) {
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

    /**
     * يُنفَّذ بعد تكبير عرض الفيديو/البث إلى الوضع العريض (أثناء بقاء البث قيد التشغيل)
     * لرفع الدقة إلى أعلى جودة متاحة عبر API ثم قائمة الجودة (DOM) عند الحاجة،
     * والانتظار حتى يثبت الإطار عالي الدقة فعلياً قبل الإيقاف والتصوير.
     */
    fun buildRaiseQualityScript(runId: Int): String = """
        (function() {
            var RUN_ID = $runId;
            if (window.__ytWideQualRunId === RUN_ID && window.__ytWideQualTimer) {
                return;
            }
            window.__ytWideQualRunId = RUN_ID;
            if (window.__ytWideQualTimer) {
                clearInterval(window.__ytWideQualTimer);
                window.__ytWideQualTimer = null;
            }

            var QUALITY_RANK = {
                'highres': 9,
                'hd2160': 8,
                'hd1440': 7,
                'hd1080': 6,
                'hd720': 5,
                'large': 4,
                'medium': 3,
                'small': 2,
                'tiny': 1
            };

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

            var QUALITY_MIN_HEIGHT = {
                'highres': 2160,
                'hd2160': 2160,
                'hd1440': 1440,
                'hd1080': 1080,
                'hd720': 720,
                'large': 480,
                'medium': 360,
                'small': 240,
                'tiny': 144
            };

            var startTime = Date.now();
            var requestedQuality = null;
            var qualityAppliedAt = 0;
            var apiApplied = false;
            var vodSeekNudged = false;
            var domAttempted = false;
            var domInProgress = false;
            var domFinishedAt = 0;
            var domPickedRes = 0;
            var confirmStartedAt = 0;
            var lastPlayClickAt = 0;
            var done = false;

            function notifyProgress(stage, label) {
                try {
                    if (window.AndroidAutoBridge && window.__ytWideQualRunId === RUN_ID) {
                        window.AndroidAutoBridge.onAutoProgress(RUN_ID, stage, String(label || ''));
                    }
                } catch (e) {}
            }

            function finish(label, w, h) {
                if (done || window.__ytWideQualRunId !== RUN_ID) return;
                done = true;
                if (window.__ytWideQualTimer) {
                    clearInterval(window.__ytWideQualTimer);
                    window.__ytWideQualTimer = null;
                }
                closeAnyOpenMenus();
                try {
                    if (window.AndroidAutoBridge) {
                        window.AndroidAutoBridge.onWidescreenQualityReady(
                            RUN_ID,
                            String(label || ''),
                            Number(w || 0),
                            Number(h || 0)
                        );
                    }
                } catch (e) {}
            }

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

            function ensureVideoPlaying(player, video) {
                try {
                    if (video.paused || (player && player.classList.contains('unstarted-mode'))) {
                        if (player && typeof player.playVideo === 'function') player.playVideo();
                        var p = video.play();
                        if (p && typeof p.catch === 'function') p.catch(function() {});
                        var nowMs = Date.now();
                        if (nowMs - lastPlayClickAt > 2500) {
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

            function pickHighestQuality(player) {
                var levels = [];
                try {
                    if (typeof player.getAvailableQualityData === 'function') {
                        var qData = player.getAvailableQualityData();
                        if (Array.isArray(qData)) {
                            for (var i = 0; i < qData.length; i++) {
                                var item = qData[i];
                                if (item && item.quality && item.quality !== 'auto' && item.isPlayable !== false) {
                                    levels.push(item.quality);
                                }
                            }
                        }
                    }
                } catch (e) {}

                if (levels.length === 0) {
                    try {
                        if (typeof player.getAvailableQualityLevels === 'function') {
                            var raw = player.getAvailableQualityLevels();
                            if (Array.isArray(raw)) {
                                for (var j = 0; j < raw.length; j++) {
                                    if (raw[j] && raw[j] !== 'auto' && raw[j] !== 'unknown') {
                                        levels.push(raw[j]);
                                    }
                                }
                            }
                        }
                    } catch (e) {}
                }

                if (levels.length === 0) return null;
                levels.sort(function(a, b) {
                    return (QUALITY_RANK[b] || 0) - (QUALITY_RANK[a] || 0);
                });
                return levels[0];
            }

            function applyQualityOnce(player, video, q) {
                try {
                    var qPayload = JSON.stringify({ data: q, expiration: Date.now() + 86400000, creation: Date.now() });
                    if (window.localStorage) window.localStorage.setItem('yt-player-quality', qPayload);
                    if (window.sessionStorage) window.sessionStorage.setItem('yt-player-quality', qPayload);
                } catch (e) {}
                try {
                    if (typeof player.setPlaybackQualityRange === 'function') {
                        player.setPlaybackQualityRange(q, q);
                    }
                    if (typeof player.setPlaybackQuality === 'function') {
                        player.setPlaybackQuality(q);
                    }
                } catch (e) {}

                if (!isLiveStream(player) && !vodSeekNudged && !video.paused && video.readyState >= 2 && video.currentTime > 0.3) {
                    vodSeekNudged = true;
                    try {
                        if (typeof player.seekTo === 'function') {
                            player.seekTo(video.currentTime + 0.05, true);
                        }
                    } catch (e) {}
                }
            }

            function isVisibleElement(el) {
                if (!el) return false;
                try {
                    var r = el.getBoundingClientRect();
                    var cs = window.getComputedStyle(el);
                    return r.width > 0 && r.height > 0 && cs.display !== 'none' && cs.visibility !== 'hidden';
                } catch (e) {
                    return true;
                }
            }

            function findMenuItems() {
                var raw = document.querySelectorAll(
                    '.ytp-menuitem, ytm-menu-item, ytm-menu-service-item-renderer, ' +
                    'ytm-bottom-sheet-renderer [role="menuitem"], ytm-bottom-sheet-renderer [role="menuitemradio"], ' +
                    'ytm-bottom-sheet-renderer [role="option"], ytm-bottom-sheet-renderer button, ' +
                    'tp-yt-paper-dialog [role="menuitem"], tp-yt-paper-dialog [role="option"], ' +
                    '[role="menuitem"], [role="menuitemradio"], [role="option"]'
                );
                var visible = [];
                for (var i = 0; i < raw.length; i++) {
                    if (isVisibleElement(raw[i])) visible.push(raw[i]);
                }
                return visible.length > 0 ? visible : Array.prototype.slice.call(raw);
            }

            function isOptionAlreadySelected(el) {
                if (!el) return false;
                try {
                    if (el.getAttribute('aria-checked') === 'true' || el.getAttribute('aria-selected') === 'true') {
                        return true;
                    }
                    var html = el.innerHTML || '';
                    if (html.indexOf('checkmark') !== -1 || html.indexOf('ytp-menuitem-checked') !== -1) {
                        return true;
                    }
                    if (el.querySelector('[aria-checked="true"], .ytp-menuitem-toggle-checkbox[aria-checked="true"]')) {
                        return true;
                    }
                } catch (e) {}
                return false;
            }

            function pickBestResolutionOption(opts) {
                var bestOpt = null;
                var bestRes = -1;
                for (var k = 0; k < opts.length; k++) {
                    var t = (opts[k].textContent || '').trim();
                    var lower = t.toLowerCase();
                    if (lower.indexOf('auto') !== -1 || lower.indexOf('تلقائي') !== -1 || lower.indexOf('موصى') !== -1 || lower.indexOf('recommended') !== -1) {
                        continue;
                    }
                    var m = t.match(/(\d{3,4})\s*p/i);
                    if (m) {
                        var res = parseInt(m[1], 10);
                        if (res > bestRes) {
                            bestRes = res;
                            bestOpt = opts[k];
                        }
                    }
                }
                return { opt: bestOpt, res: bestRes, alreadySelected: isOptionAlreadySelected(bestOpt) };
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
                    var sheets = document.querySelectorAll('ytm-bottom-sheet-renderer, .ytp-settings-menu');
                    for (var i = 0; i < sheets.length; i++) {
                        if (sheets[i].style) sheets[i].style.display = 'none';
                    }
                } catch (e) {}
            }

            function findSettingsButton() {
                var candidates = [
                    '.ytp-settings-button',
                    'button[aria-label*="Playback settings"]',
                    'button[aria-label*="إعدادات التشغيل"]',
                    'button[aria-label*="Settings"]',
                    'button[aria-label*="الإعدادات"]',
                    'button[aria-label*="إعدادات"]',
                    'ytm-player-settings-button button',
                    'button.player-settings-icon',
                    '.player-controls-top button[aria-haspopup]',
                    '.player-controls-content button[aria-label*="Settings"]',
                    '.player-controls-content button[aria-label*="الإعدادات"]'
                ];
                for (var i = 0; i < candidates.length; i++) {
                    var el = document.querySelector(candidates[i]);
                    if (el && isVisibleElement(el)) return el;
                }
                for (var j = 0; j < candidates.length; j++) {
                    var elAny = document.querySelector(candidates[j]);
                    if (elAny) return elAny;
                }
                return null;
            }

            function finishDomAttempt() {
                closeAnyOpenMenus();
                domInProgress = false;
                domFinishedAt = Date.now();
            }

            function tryDomQualityMenuOnce() {
                if (domAttempted || domInProgress) return;
                domAttempted = true;
                domInProgress = true;

                try {
                    var settingsBtn = findSettingsButton();
                    if (!settingsBtn) {
                        var playerEl = document.getElementById('movie_player') || document.querySelector('ytm-player, .html5-video-player');
                        if (playerEl && typeof playerEl.click === 'function') {
                            playerEl.click();
                        }
                    }

                    setTimeout(function() {
                        if (window.__ytWideQualRunId !== RUN_ID || done) {
                            finishDomAttempt();
                            return;
                        }
                        var btn = findSettingsButton();
                        if (!btn || typeof btn.click !== 'function') {
                            finishDomAttempt();
                            return;
                        }
                        btn.click();

                        setTimeout(function() {
                            if (window.__ytWideQualRunId !== RUN_ID || done) {
                                finishDomAttempt();
                                return;
                            }
                            var items = findMenuItems();
                            var qualityRow = null;
                            for (var i = 0; i < items.length; i++) {
                                var txt = (items[i].textContent || '').toLowerCase();
                                if (txt.indexOf('quality') !== -1 || txt.indexOf('الجودة') !== -1 || txt.indexOf('جودة') !== -1) {
                                    qualityRow = items[i];
                                    break;
                                }
                            }
                            if (!qualityRow) {
                                finishDomAttempt();
                                return;
                            }
                            qualityRow.click();

                            setTimeout(function() {
                                if (window.__ytWideQualRunId !== RUN_ID || done) {
                                    finishDomAttempt();
                                    return;
                                }
                                var opts = findMenuItems();
                                var directPick = pickBestResolutionOption(opts);
                                if (directPick.opt) {
                                    domPickedRes = directPick.res;
                                    if (!directPick.alreadySelected && typeof directPick.opt.click === 'function') {
                                        directPick.opt.click();
                                    }
                                    setTimeout(finishDomAttempt, 300);
                                    return;
                                }

                                var advOpt = null;
                                var higherPicOpt = null;
                                for (var m = 0; m < opts.length; m++) {
                                    var ot = (opts[m].textContent || '').toLowerCase();
                                    if (ot.indexOf('advanced') !== -1 || ot.indexOf('خيارات متقدمة') !== -1 || ot.indexOf('متقدمة') !== -1) {
                                        advOpt = opts[m];
                                        break;
                                    }
                                    if (ot.indexOf('higher picture quality') !== -1 || ot.indexOf('جودة صورة أعلى') !== -1 || ot.indexOf('جودة أعلى') !== -1) {
                                        higherPicOpt = opts[m];
                                    }
                                }

                                if (advOpt && typeof advOpt.click === 'function') {
                                    advOpt.click();
                                    setTimeout(function() {
                                        if (window.__ytWideQualRunId !== RUN_ID || done) {
                                            finishDomAttempt();
                                            return;
                                        }
                                        var advOpts = findMenuItems();
                                        var advPick = pickBestResolutionOption(advOpts);
                                        if (advPick.opt) {
                                            domPickedRes = advPick.res;
                                            if (!advPick.alreadySelected && typeof advPick.opt.click === 'function') {
                                                advPick.opt.click();
                                            }
                                        } else if (higherPicOpt && typeof higherPicOpt.click === 'function') {
                                            if (!isOptionAlreadySelected(higherPicOpt)) {
                                                higherPicOpt.click();
                                            }
                                        }
                                        setTimeout(finishDomAttempt, 300);
                                    }, 380);
                                } else if (higherPicOpt && typeof higherPicOpt.click === 'function') {
                                    if (!isOptionAlreadySelected(higherPicOpt)) {
                                        higherPicOpt.click();
                                    }
                                    setTimeout(finishDomAttempt, 300);
                                } else {
                                    finishDomAttempt();
                                }
                            }, 380);
                        }, 380);
                    }, 260);
                } catch (e) {
                    finishDomAttempt();
                }
            }

            notifyProgress('raising', 'جاري رفع الدقة لأعلى جودة في الوضع العريض...');

            window.__ytWideQualTimer = setInterval(function() {
                if (window.__ytWideQualRunId !== RUN_ID || done) {
                    clearInterval(window.__ytWideQualTimer);
                    window.__ytWideQualTimer = null;
                    return;
                }

                var elapsed = Date.now() - startTime;
                var player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                var video = document.querySelector('video.html5-main-video') || document.querySelector('video');

                if (!player || !video) {
                    notifyProgress('raising', 'انتظار جاهزية المشغّل في الوضع العريض...');
                    return;
                }

                var isAd = player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting');
                if (isAd) {
                    confirmStartedAt = 0;
                    notifyProgress('ad', 'جاري انتظار انتهاء/تخطي الإعلان...');
                    return;
                }

                ensureVideoPlaying(player, video);

                if (!apiApplied) {
                    var bestNow = pickHighestQuality(player);
                    if (bestNow) {
                        apiApplied = true;
                        requestedQuality = bestNow;
                        qualityAppliedAt = Date.now();
                        notifyProgress('raising', 'ضبط الدقة في الوضع العريض على ' + (QUALITY_LABELS[bestNow] || bestNow) + '...');
                        applyQualityOnce(player, video, bestNow);
                    } else if (elapsed > 2000 && !domAttempted) {
                        qualityAppliedAt = Date.now();
                        notifyProgress('raising', 'اختيار أعلى دقة من قائمة الجودة...');
                        tryDomQualityMenuOnce();
                    }
                }

                var vw = video.videoWidth || 0;
                var vh = video.videoHeight || 0;
                var curQ = '';
                try {
                    if (typeof player.getPlaybackQuality === 'function') {
                        curQ = player.getPlaybackQuality() || '';
                    }
                } catch (e) {}

                var effectiveRes = Math.max(vh, Math.round(vw * 9 / 16));
                var minTargetH = Math.max(
                    requestedQuality ? (QUALITY_MIN_HEIGHT[requestedQuality] || 0) : 0,
                    domPickedRes || 0
                );
                var curRank = QUALITY_RANK[curQ] || 0;
                var reqRank = requestedQuality ? (QUALITY_RANK[requestedQuality] || 0) : 0;
                var sinceApplied = qualityAppliedAt > 0 ? (Date.now() - qualityAppliedAt) : elapsed;
                var sinceDomDone = domFinishedAt > 0 ? (Date.now() - domFinishedAt) : 0;

                var strictPixelMatch = (minTargetH > 0 && effectiveRes >= minTargetH);
                var apiRankMatch = (reqRank > 0 && curRank >= reqRank && effectiveRes >= Math.min(minTargetH, 720));
                var capped1080Match = (sinceApplied > 7000 && minTargetH > 1080 && effectiveRes >= 1080);
                var settledAfterDom = (domFinishedAt > 0 && sinceDomDone > 6000 && vw > 0 && vh > 0);
                var qualityMatches = strictPixelMatch || apiRankMatch || capped1080Match || settledAfterDom;

                // إذا لم ترتفع الدقة عبر API بعد 3 ثوانٍ، نفتح قائمة الجودة في الوضع العريض مرة واحدة
                if (!qualityMatches && apiApplied && sinceApplied > 3000 && !domAttempted && !domInProgress) {
                    notifyProgress('raising', 'تأكيد أعلى دقة من قائمة الجودة (' + (vh > 0 ? (vh + 'p') : '...') + ')...');
                    tryDomQualityMenuOnce();
                }

                var frameReady = !video.paused && !video.ended && vw > 0 && vh > 0 && video.readyState >= 2;

                if (qualityMatches && frameReady && !domInProgress) {
                    if (confirmStartedAt === 0) {
                        confirmStartedAt = Date.now();
                    }
                    var activeLabel = effectiveRes >= 2160 ? '2160p 4K' :
                        (effectiveRes >= 1440 ? '1440p 2K' :
                        (effectiveRes >= 1080 ? '1080p HD' :
                        (effectiveRes >= 720 ? '720p HD' : (QUALITY_LABELS[curQ] || (vh + 'p')))));

                    notifyProgress('verifying', 'تأكيد ثبات أعلى دقة (' + activeLabel + ')...');

                    if (Date.now() - confirmStartedAt >= 1500) {
                        finish(activeLabel, vw, vh);
                    }
                } else {
                    confirmStartedAt = 0;
                    if (!domInProgress && (apiApplied || domAttempted)) {
                        var nowTxt = vh > 0 ? (vh + 'p') : '...';
                        notifyProgress('raising', 'انتظار ارتفاع الدقة في الوضع العريض (' + nowTxt + ')...');
                    }
                }
            }, 350);
        })();
    """.trimIndent()
}
