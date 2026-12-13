package com.example.ui.browser

import org.json.JSONObject

object NexaWebScripts {

    /**
     * Synchronizes CSS color-scheme preference with Android system/app theme so sites
     * honoring prefers-color-scheme or color-scheme switch smoothly, applies branded violet focus rings,
     * darkens bright CAPTCHA widgets in dark mode, and selectively darkens stubborn white pages
     * (like Google Search) without double-inverting natively dark pages (like iCloud).
     */
    fun buildColorSchemeSyncJs(isDark: Boolean, allowCssFallback: Boolean = false): String {
        val scheme = if (isDark) "dark" else "light"
        return """
            (function() {
                try {
                    window.__nexaDesiredDark = $isDark;
                    window.__nexaAllowFallback = $allowCssFallback;

                    if (!window.__nexaMatchMediaHooked && typeof window.matchMedia === 'function') {
                        window.__nexaMatchMediaHooked = true;
                        var origMatchMedia = window.matchMedia.bind(window);
                        window.matchMedia = function(query) {
                            var mql = origMatchMedia(query);
                            var q = String(query || '').toLowerCase();
                            if (q.indexOf('prefers-color-scheme') !== -1) {
                                var isDarkQuery = q.indexOf('dark') !== -1;
                                var isLightQuery = q.indexOf('light') !== -1;
                                try {
                                    return new Proxy(mql, {
                                        get: function(target, prop) {
                                            if (prop === 'matches') {
                                                if (window.__nexaDesiredDark) {
                                                    if (isDarkQuery) return true;
                                                    if (isLightQuery) return false;
                                                } else {
                                                    if (isDarkQuery) return false;
                                                    if (isLightQuery) return true;
                                                }
                                            }
                                            var val = target[prop];
                                            return typeof val === 'function' ? val.bind(target) : val;
                                        }
                                    });
                                } catch (proxyErr) {
                                    return mql;
                                }
                            }
                            return mql;
                        };
                    }

                    function parseLuminance(bgStr) {
                        if (!bgStr || bgStr === 'transparent' || bgStr === 'rgba(0, 0, 0, 0)') return null;
                        var m = bgStr.match(/rgba?\((\d+),\s*(\d+),\s*(\d+)(?:,\s*([\d.]+))?\)/i);
                        if (!m) return null;
                        var a = m[4] !== undefined ? parseFloat(m[4]) : 1.0;
                        if (a < 0.15) return null;
                        var r = parseInt(m[1], 10) / 255;
                        var g = parseInt(m[2], 10) / 255;
                        var b = parseInt(m[3], 10) / 255;
                        return 0.2126 * r + 0.7152 * g + 0.0722 * b;
                    }

                    function detectLightComputedBg() {
                        if (!document.body) return false;
                        var candidates = [
                            document.body,
                            document.documentElement,
                            document.querySelector('#main'),
                            document.querySelector('#cnt'),
                            document.querySelector('main'),
                            document.querySelector('#app'),
                            document.querySelector('#root'),
                            document.querySelector('body > div')
                        ];
                        for (var i = 0; i < candidates.length; i++) {
                            var el = candidates[i];
                            if (!el) continue;
                            var lum = parseLuminance(window.getComputedStyle(el).backgroundColor || '');
                            if (lum !== null) {
                                if (lum <= 0.42) return false;
                                if (lum > 0.72) return true;
                            }
                        }
                        return true;
                    }

                    window.__nexaApplyThemeSync = function() {
                        try {
                            var wantDark = !!window.__nexaDesiredDark;
                            var targetScheme = wantDark ? 'dark' : 'light';
                            if (document.documentElement) {
                                document.documentElement.style.colorScheme = targetScheme;
                                document.documentElement.setAttribute('data-nexa-theme', targetScheme);
                            }
                            var metas = document.querySelectorAll('meta[name="color-scheme"]');
                            if (metas.length === 0 && document.head) {
                                var meta = document.createElement('meta');
                                meta.setAttribute('name', 'color-scheme');
                                meta.setAttribute('content', targetScheme);
                                document.head.appendChild(meta);
                            } else {
                                for (var i = 0; i < metas.length; i++) {
                                    if (metas[i].getAttribute('content') !== targetScheme) {
                                        metas[i].setAttribute('content', targetScheme);
                                    }
                                }
                            }

                            var oldUxStyle = document.getElementById('__nexa_dark_ux_css');
                            if (wantDark) {
                                if (!oldUxStyle && document.head) {
                                    var ux = document.createElement('style');
                                    ux.id = '__nexa_dark_ux_css';
                                    ux.textContent = [
                                        'input:focus, textarea:focus, select:focus, [contenteditable="true"]:focus { outline: 2px solid #8B5CF6 !important; outline-offset: 1px !important; box-shadow: 0 0 0 3px rgba(139,92,246,0.28) !important; }',
                                        'input, textarea, [contenteditable="true"] { caret-color: #A78BFA !important; }',
                                        'img[src*="captcha" i], img[alt*="captcha" i], img[id*="captcha" i], img[class*="captcha" i], .captcha img, canvas[id*="captcha" i], canvas[class*="captcha" i] { filter: invert(0.90) hue-rotate(180deg) contrast(1.12) !important; border-radius: 8px !important; }'
                                    ].join(' ');
                                    document.head.appendChild(ux);
                                }
                            } else if (oldUxStyle) {
                                oldUxStyle.remove();
                            }

                            var isLightComputedBg = wantDark ? detectLightComputedBg() : false;
                            var oldFallback = document.getElementById('__nexa_fallback_dark_css');
                            if (wantDark && (window.__nexaAllowFallback || isLightComputedBg)) {
                                if (!oldFallback && document.head) {
                                    var s = document.createElement('style');
                                    s.id = '__nexa_fallback_dark_css';
                                    s.textContent = 'html{filter:invert(0.91) hue-rotate(180deg);background:#0d1018 !important;} img,video,picture,canvas,svg,iframe{filter:invert(1) hue-rotate(180deg) !important;} picture img,svg svg,video img{filter:none !important;}';
                                    document.head.appendChild(s);
                                }
                            } else if (oldFallback) {
                                oldFallback.remove();
                            }
                        } catch (innerErr) {}
                    };

                    window.__nexaApplyThemeSync();
                    setTimeout(window.__nexaApplyThemeSync, 280);
                    setTimeout(window.__nexaApplyThemeSync, 950);

                    if (!window.__nexaThemeObsHooked && document.documentElement) {
                        window.__nexaThemeObsHooked = true;
                        var themeTimer = null;
                        var themeObs = new MutationObserver(function() {
                            if (themeTimer) clearTimeout(themeTimer);
                            themeTimer = setTimeout(function() {
                                if (window.__nexaApplyThemeSync) window.__nexaApplyThemeSync();
                            }, 220);
                        });
                        themeObs.observe(document.documentElement, {
                            childList: true,
                            subtree: false,
                            attributes: true,
                            attributeFilter: ['style', 'class']
                        });
                        if (document.body) {
                            themeObs.observe(document.body, {
                                attributes: true,
                                attributeFilter: ['style', 'class', 'bgcolor']
                            });
                        }
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * Detects password inputs dynamically (including SPAs and 2-step login flows)
     * and caches entered username/password prior to framework state resets on submit.
     */
    val PASSWORD_OBSERVER_JS: String = """
        (function() {
            if (!window.NexaPassBridge) return;

            function isVisible(el) {
                if (!el) return false;
                var style = window.getComputedStyle(el);
                if (!style || style.display === 'none' || style.visibility === 'hidden') return false;
                return !!(el.offsetWidth || el.offsetHeight || el.getClientRects().length);
            }

            function isUsernameLikeInput(el) {
                if (!el || el.disabled || el.readOnly) return false;
                var type = (el.type || 'text').toLowerCase();
                if (type !== 'email' && type !== 'text' && type !== 'tel' && type !== '') return false;
                var hint = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.autocomplete || '') + ' ' + (el.placeholder || '')).toLowerCase();
                if (hint.indexOf('search') !== -1 || hint.indexOf('captcha') !== -1 || hint.indexOf('otp') !== -1 || hint.indexOf('code') !== -1) return false;
                return true;
            }

            function cacheUsername(val) {
                var clean = (val || '').trim();
                if (!clean || clean.length > 160) return;
                window.__nexaCachedUser = clean;
                try { sessionStorage.setItem('__nexa_last_user', clean); } catch (e) {}
            }

            function getCachedUsername() {
                if (window.__nexaCachedUser) return window.__nexaCachedUser;
                try { return sessionStorage.getItem('__nexa_last_user') || ''; } catch (e) { return ''; }
            }

            function findPasswordInputs() {
                return Array.from(document.querySelectorAll('input[type="password"]')).filter(isVisible);
            }

            function findUsernameForPassword(pwdInput) {
                var scope = (pwdInput && pwdInput.form) ? pwdInput.form : document;
                var candidates = Array.from(scope.querySelectorAll(
                    'input[type="email"], input[type="text"], input[type="tel"], input:not([type])'
                )).filter(function(el) {
                    return isVisible(el) && isUsernameLikeInput(el);
                });
                for (var i = 0; i < candidates.length; i++) {
                    var ac = (candidates[i].autocomplete || '').toLowerCase();
                    if ((ac.indexOf('username') !== -1 || ac.indexOf('email') !== -1) && (candidates[i].value || '').trim()) {
                        return candidates[i].value.trim();
                    }
                }
                for (var j = candidates.length - 1; j >= 0; j--) {
                    var val = (candidates[j].value || '').trim();
                    if (val.length > 0) return val;
                }
                var hiddenUser = scope.querySelector('input[autocomplete="username"], input[autocomplete="email"], input[type="hidden"][name*="user"], input[type="hidden"][name*="login"], input[type="hidden"][name*="email"]');
                if (hiddenUser && (hiddenUser.value || '').trim()) {
                    return hiddenUser.value.trim();
                }
                return getCachedUsername();
            }

            function reportLoginFormState() {
                try {
                    var pwds = findPasswordInputs();
                    window.NexaPassBridge.onLoginFormState(pwds.length > 0, window.location.href || '');
                } catch (e) {}
            }

            function captureCredentials(root) {
                try {
                    var pwds = root
                        ? Array.from(root.querySelectorAll('input[type="password"]'))
                        : findPasswordInputs();
                    var foundPwd = '';
                    var pwdEl = null;
                    for (var i = 0; i < pwds.length; i++) {
                        var v = pwds[i].value || '';
                        if (v.length >= 1) {
                            foundPwd = v;
                            pwdEl = pwds[i];
                            break;
                        }
                    }
                    if (!foundPwd && window.__nexaCachedPwd && window.__nexaCachedPwd.length >= 1) {
                        foundPwd = window.__nexaCachedPwd;
                    }
                    if (foundPwd.length >= 1) {
                        var user = findUsernameForPassword(pwdEl);
                        window.NexaPassBridge.onCredentialsSubmitted(
                            user || '',
                            foundPwd,
                            window.location.href || ''
                        );
                    }
                } catch (e) {}
            }

            reportLoginFormState();

            if (!window.__nexaPassHooked) {
                window.__nexaPassHooked = true;

                document.addEventListener('input', function(e) {
                    var t = e.target;
                    if (!t || t.tagName !== 'INPUT') return;
                    if ((t.type || '').toLowerCase() === 'password') {
                        if (t.value && t.value.length > 0) {
                            window.__nexaCachedPwd = t.value;
                        }
                    } else if (isVisible(t) && isUsernameLikeInput(t)) {
                        cacheUsername(t.value);
                    }
                }, true);

                document.addEventListener('submit', function(e) {
                    captureCredentials(e.target);
                }, true);

                document.addEventListener('click', function(e) {
                    var target = e.target && e.target.closest ? e.target.closest('button, input[type="submit"], [role="button"]') : null;
                    if (target) {
                        var form = target.form || target.closest('form');
                        captureCredentials(form || document);
                    }
                }, true);

                document.addEventListener('keydown', function(e) {
                    if (e.key === 'Enter' && e.target && e.target.tagName === 'INPUT') {
                        captureCredentials(e.target.form || document);
                    }
                }, true);

                var scanTimer = null;
                var obs = new MutationObserver(function() {
                    if (scanTimer) clearTimeout(scanTimer);
                    scanTimer = setTimeout(reportLoginFormState, 250);
                });
                if (document.documentElement) {
                    obs.observe(document.documentElement, { childList: true, subtree: true });
                }
            }
        })();
    """.trimIndent()

    /**
     * React/Vue-compatible credential autofill using native HTMLInputElement.prototype.value setter.
     */
    fun buildAutofillJs(username: String, password: String, onlyIfEmpty: Boolean = false): String {
        val safeUser = JSONObject.quote(username)
        val safePass = JSONObject.quote(password)
        return """
            (function() {
                function setNativeValue(el, value) {
                    if (!el) return;
                    var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
                    if (setter) {
                        setter.call(el, value);
                    } else {
                        el.value = value;
                    }
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                }
                function isVisible(el) {
                    if (!el) return false;
                    var s = window.getComputedStyle(el);
                    return s && s.display !== 'none' && s.visibility !== 'hidden' &&
                        !!(el.offsetWidth || el.offsetHeight || el.getClientRects().length);
                }
                var pwdInputs = Array.from(document.querySelectorAll('input[type="password"]')).filter(isVisible);
                if (pwdInputs.length === 0) return false;
                var pwdEl = pwdInputs[0];
                if ($onlyIfEmpty && pwdEl.value && pwdEl.value.length > 0) return false;
                var scope = pwdEl.form || document;
                var userCandidates = Array.from(scope.querySelectorAll(
                    'input[type="email"], input[type="text"], input[type="tel"], input:not([type])'
                )).filter(function(el) {
                    if (!isVisible(el) || el.disabled || el.readOnly) return false;
                    var hint = ((el.name || '') + ' ' + (el.id || '') + ' ' + (el.autocomplete || '')).toLowerCase();
                    return hint.indexOf('search') === -1 && hint.indexOf('captcha') === -1;
                });
                if (userCandidates.length > 0 && $safeUser) {
                    var targetUser = userCandidates.find(function(c) {
                        var ac = (c.autocomplete || '').toLowerCase();
                        return ac.indexOf('username') !== -1 || ac.indexOf('email') !== -1;
                    }) || userCandidates[0];
                    if (!$onlyIfEmpty || !(targetUser.value || '').trim()) {
                        setNativeValue(targetUser, $safeUser);
                    }
                }
                setNativeValue(pwdEl, $safePass);
                return true;
            })();
        """.trimIndent()
    }

    /**
     * Keeps page visibility reported as visible so audio/video players continue playing
     * in the background when enabled, or restores default visibility behavior when disabled.
     */
    fun buildBackgroundPlaybackJs(enabled: Boolean): String {
        val flag = if (enabled) "true" else "false"
        return """
            (function() {
                try {
                    window.__nexaBgPlaybackEnabled = $flag;
                    if (!window.__nexaBgPlaybackHooked) {
                        window.__nexaBgPlaybackHooked = true;
                        var hiddenProto = Object.getOwnPropertyDescriptor(Document.prototype, 'hidden');
                        var visProto = Object.getOwnPropertyDescriptor(Document.prototype, 'visibilityState');
                        Object.defineProperty(document, 'hidden', {
                            configurable: true,
                            get: function() {
                                if (window.__nexaBgPlaybackEnabled) return false;
                                return hiddenProto && hiddenProto.get ? hiddenProto.get.call(document) : false;
                            }
                        });
                        Object.defineProperty(document, 'visibilityState', {
                            configurable: true,
                            get: function() {
                                if (window.__nexaBgPlaybackEnabled) return 'visible';
                                return visProto && visProto.get ? visProto.get.call(document) : 'visible';
                            }
                        });
                        var origAdd = document.addEventListener.bind(document);
                        document.addEventListener = function(type, listener, options) {
                            if (type === 'visibilitychange' && typeof listener === 'function') {
                                var wrapped = function(ev) {
                                    if (window.__nexaBgPlaybackEnabled) return;
                                    return listener.call(this, ev);
                                };
                                return origAdd(type, wrapped, options);
                            }
                            return origAdd(type, listener, options);
                        };
                        window.addEventListener('visibilitychange', function(ev) {
                            if (window.__nexaBgPlaybackEnabled && ev.stopImmediatePropagation) {
                                ev.stopImmediatePropagation();
                            }
                        }, true);
                    }
                } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * Finds the best active or largest video element and prepares it cleanly for Picture-in-Picture.
     */
    val PREPARE_VIDEO_FOR_PIP_JS: String = """
        (function() {
            try {
                var videos = Array.from(document.querySelectorAll('video'));
                if (!videos.length) return 'none';
                var active = videos.find(function(v) { return !v.paused && !v.ended && v.readyState >= 2; }) ||
                    videos.sort(function(a, b) {
                        var ra = a.getBoundingClientRect();
                        var rb = b.getBoundingClientRect();
                        return (rb.width * rb.height) - (ra.width * ra.height);
                    })[0];
                if (!active) return 'none';
                if (active.scrollIntoView) {
                    active.scrollIntoView({ behavior: 'instant', block: 'center' });
                }
                if (active.paused) {
                    var p = active.play();
                    if (p && p.catch) p.catch(function(){});
                }
                if (active.requestFullscreen && !document.fullscreenElement) {
                    var fs = active.requestFullscreen();
                    if (fs && fs.catch) fs.catch(function(){});
                }
                return 'ok';
            } catch (e) {
                return 'err';
            }
        })();
    """.trimIndent()

    /**
     * Improves Android WebView keyboard & touch ergonomics:
     * 1) Keeps focused inputs, textareas, and contenteditable blocks scrolled cleanly into view
     *    when the soft keyboard opens or visualViewport shrinks.
     * 2) Reports touches inside scrolled nested containers/modals so pull-to-refresh never triggers
     *    when scrolling inner drawers, dialogs, or horizontal carousels.
     */
    val KEYBOARD_AND_SCROLL_HELPER_JS: String = """
        (function() {
            function isEditableElement(el) {
                if (!el) return false;
                var tag = (el.tagName || '').toUpperCase();
                if (tag === 'TEXTAREA' || tag === 'SELECT') return true;
                if (tag === 'INPUT') {
                    var t = (el.type || 'text').toLowerCase();
                    return ['hidden','checkbox','radio','button','submit','reset','file','range','color'].indexOf(t) === -1;
                }
                return !!el.isContentEditable;
            }

            function getVisibleViewportHeight() {
                var innerH = window.innerHeight || 0;
                var vvH = (window.visualViewport && window.visualViewport.height) ? window.visualViewport.height : innerH;
                if (innerH > 0 && vvH > 0) return Math.min(innerH, vvH);
                return vvH || innerH || 600;
            }

            function scrollScrollableAncestor(el, deltaY) {
                var cur = el ? el.parentElement : null;
                while (cur && cur !== document.body && cur !== document.documentElement) {
                    try {
                        var st = window.getComputedStyle(cur);
                        var oy = (st.overflowY || '').toLowerCase();
                        if ((oy === 'auto' || oy === 'scroll' || oy === 'overlay') && cur.scrollHeight > cur.clientHeight + 4) {
                            var prev = cur.scrollTop;
                            cur.scrollTop = prev + deltaY;
                            if (Math.abs(cur.scrollTop - prev) > 2) return true;
                        }
                    } catch (e) {}
                    cur = cur.parentElement;
                }
                return false;
            }

            window.__nexaEnsureFocusedVisible = function() {
                try {
                    var el = document.activeElement;
                    if (!el) return;
                    var vh = getVisibleViewportHeight();

                    if ((el.tagName || '').toUpperCase() === 'IFRAME') {
                        var handledSameOrigin = false;
                        try {
                            var doc = el.contentDocument;
                            var innerEl = doc ? doc.activeElement : null;
                            if (innerEl && isEditableElement(innerEl)) {
                                var frameRect = el.getBoundingClientRect();
                                var innerRect = innerEl.getBoundingClientRect();
                                var absTop = frameRect.top + innerRect.top;
                                var absBottom = frameRect.top + innerRect.bottom;
                                if (absBottom > vh - 24 || absTop < 12) {
                                    var delta = Math.round(absTop - vh * 0.36);
                                    if (!scrollScrollableAncestor(el, delta)) {
                                        window.scrollBy(0, delta);
                                    }
                                }
                                handledSameOrigin = true;
                            }
                        } catch (crossOriginErr) {}

                        if (!handledSameOrigin && window.__nexaLastTouchTime && (Date.now() - window.__nexaLastTouchTime < 3000)) {
                            var ty = window.__nexaLastTouchClientY || 0;
                            if (ty > vh - 28) {
                                var scrollDelta = Math.round(ty - vh * 0.38);
                                if (!scrollScrollableAncestor(el, scrollDelta)) {
                                    window.scrollBy(0, scrollDelta);
                                }
                            }
                        }
                        return;
                    }

                    if (!isEditableElement(el)) return;
                    var rect = el.getBoundingClientRect();
                    if (rect.bottom > vh - 22 || rect.top < 12) {
                        el.scrollIntoView({ behavior: 'auto', block: 'center', inline: 'nearest' });
                        var rectAfter = el.getBoundingClientRect();
                        if (rectAfter.bottom > vh - 20) {
                            var extra = Math.round(rectAfter.bottom - vh + 56);
                            if (!scrollScrollableAncestor(el, extra)) {
                                window.scrollBy(0, extra);
                            }
                        }
                    }
                } catch (e) {}
            };

            if (window.__nexaKeyboardAndScrollHooked) return;
            window.__nexaKeyboardAndScrollHooked = true;

            function scheduleFocusCheck() {
                if (!window.__nexaEnsureFocusedVisible) return;
                setTimeout(window.__nexaEnsureFocusedVisible, 90);
                setTimeout(window.__nexaEnsureFocusedVisible, 260);
                setTimeout(window.__nexaEnsureFocusedVisible, 460);
            }

            document.addEventListener('focusin', function(e) {
                var t = e.target;
                if (isEditableElement(t) || (t && (t.tagName || '').toUpperCase() === 'IFRAME')) {
                    scheduleFocusCheck();
                }
            }, true);

            if (window.visualViewport) {
                window.visualViewport.addEventListener('resize', scheduleFocusCheck);
            }
            window.addEventListener('resize', scheduleFocusCheck);

            function hasActiveInnerScroll(startEl) {
                var cur = startEl;
                while (cur && cur !== document.body && cur !== document.documentElement) {
                    try {
                        var st = window.getComputedStyle(cur);
                        var oy = (st.overflowY || '').toLowerCase();
                        var ox = (st.overflowX || '').toLowerCase();
                        if ((oy === 'auto' || oy === 'scroll' || oy === 'overlay') && cur.scrollHeight > cur.clientHeight + 2 && cur.scrollTop > 0) {
                            return true;
                        }
                        if ((ox === 'auto' || ox === 'scroll') && cur.scrollWidth > cur.clientWidth + 8) {
                            return true;
                        }
                    } catch (e) {}
                    cur = cur.parentElement;
                }
                return false;
            }

            document.addEventListener('touchstart', function(e) {
                try {
                    if (e.touches && e.touches.length > 0) {
                        window.__nexaLastTouchClientY = e.touches[0].clientY;
                        window.__nexaLastTouchTime = Date.now();
                    }
                    if (window.NexaPassBridge && window.NexaPassBridge.onTouchScrollContainer) {
                        var blocked = hasActiveInnerScroll(e.target);
                        window.NexaPassBridge.onTouchScrollContainer(blocked);
                    }
                } catch (err) {}
            }, { passive: true, capture: true });

            document.addEventListener('pointerdown', function(e) {
                try {
                    if (typeof e.clientY === 'number') {
                        window.__nexaLastTouchClientY = e.clientY;
                        window.__nexaLastTouchTime = Date.now();
                    }
                } catch (err) {}
            }, { passive: true, capture: true });

            document.addEventListener('touchend', function() {
                try {
                    if (window.NexaPassBridge && window.NexaPassBridge.onTouchScrollContainer) {
                        window.NexaPassBridge.onTouchScrollContainer(false);
                    }
                } catch (err) {}
            }, { passive: true, capture: true });
        })();
    """.trimIndent()

    val ENSURE_FOCUSED_INPUT_VISIBLE_JS: String = """
        (function() {
            try {
                if (window.__nexaEnsureFocusedVisible) {
                    window.__nexaEnsureFocusedVisible();
                }
            } catch (e) {}
        })();
    """.trimIndent()

    val EXTRACT_SELECTED_TEXT_JS: String = """
        (function() {
            try {
                var sel = window.getSelection ? window.getSelection().toString() : '';
                return (sel || '').trim().substring(0, 4000);
            } catch (e) {
                return '';
            }
        })();
    """.trimIndent()

    fun buildBlobDownloadJs(blobUrl: String, fileNameHint: String, mimeTypeHint: String): String {
        val safeUrl = JSONObject.quote(blobUrl)
        val safeName = JSONObject.quote(fileNameHint)
        val safeMime = JSONObject.quote(mimeTypeHint)
        return """
            (function() {
                try {
                    if (!window.NexaPassBridge || !window.NexaPassBridge.onBlobDownloaded) return;
                    fetch($safeUrl).then(function(res) {
                        return res.blob();
                    }).then(function(blob) {
                        var reader = new FileReader();
                        reader.onloadend = function() {
                            if (typeof reader.result === 'string') {
                                window.NexaPassBridge.onBlobDownloaded(reader.result, $safeName, blob.type || $safeMime || 'application/octet-stream');
                            }
                        };
                        reader.readAsDataURL(blob);
                    }).catch(function() {});
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
