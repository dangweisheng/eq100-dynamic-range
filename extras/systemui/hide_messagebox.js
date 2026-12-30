// Hide the original top-bar message-center button (StatusBarView/messagebox).
// Runs inside com.android.systemui after boot.
// The plugin classes live in SGMWSystemUIPlugin.apk, so first find their
// PathClassLoader and install it in Frida's class factory.
Java.perform(function () {
    var TARGET_CLASS = 'com.android.systemui.plugin.statusbar.StatusBarView';
    var VIEW_GONE = 8;
    var lastWhite = -1;

    function publishTopbarColor(inst, verbose) {
        try {
            var tv = inst.mVB.value.time.value;
            if (tv == null) return;
            var color = tv.getCurrentTextColor();
            var u = color >>> 0;
            var r = (u >>> 16) & 255;
            var g = (u >>> 8) & 255;
            var b = u & 255;
            var white = ((r + g + b) / 3 > 128) ? 1 : 0;
            if (white === lastWhite) return;
            var ctx = inst.getContext();
            var Global = Java.use('android.provider.Settings$Global');
            Global.putInt(ctx.getContentResolver(), 'dsh_topbar_text_white', white);
            lastWhite = white;
            console.log('DSH_SYSUI_COLOR text=0x' + u.toString(16) + ' white=' + white);
        } catch (e) {
            if (verbose) console.log('DSH_SYSUI_COLOR error: ' + e);
        }
    }

    function hideIfNeeded(inst, verbose) {
        try {
            var vb = inst.mVB.value;
            if (vb == null) {
                if (verbose) console.log('DSH_SYSUI_HIDE mVB is null');
                return;
            }
            var mb = vb.messagebox.value;
            if (mb == null) {
                if (verbose) console.log('DSH_SYSUI_HIDE messagebox is null');
                return;
            }
            if (mb.getVisibility() === VIEW_GONE) return;
            Java.scheduleOnMainThread(function () {
                try {
                    mb.setVisibility(VIEW_GONE);
                    mb.setClickable(false);
                    mb.setOnClickListener(null);
                    console.log('DSH_SYSUI_HIDE messagebox hidden vis=' + mb.getVisibility());
                } catch (e) {
                    console.log('DSH_SYSUI_HIDE main error: ' + e);
                }
            });
        } catch (e) {
            if (verbose) console.log('DSH_SYSUI_HIDE hideIfNeeded error: ' + e);
        }
    }

    function scan(verbose) {
        var found = 0;
        try {
            Java.choose(TARGET_CLASS, {
                onMatch: function (inst) {
                    found++;
                    publishTopbarColor(inst, verbose);
                    hideIfNeeded(inst, verbose);
                },
                onComplete: function () {
                    if (verbose) console.log('DSH_SYSUI_HIDE scan statusBarViews=' + found);
                }
            });
        } catch (e) {
            if (verbose) console.log('DSH_SYSUI_HIDE choose error: ' + e);
        }
    }

    function startLoop() {
        scan(true);
        // Re-apply if SystemUI recreates the status bar view (theme/locale/etc.).
        setInterval(function () { scan(false); }, 3000);
        console.log('DSH_SYSUI_HIDE loop started');
    }

    function initLoader(round) {
        var loaderFound = false;
        try {
            Java.enumerateClassLoaders({
                onMatch: function (loader) {
                    if (loaderFound) return;
                    try {
                        loader.loadClass(TARGET_CLASS);
                        Java.classFactory.loader = loader;
                        loaderFound = true;
                        console.log('DSH_SYSUI_HIDE loader=' + loader);
                    } catch (e) { }
                },
                onComplete: function () {
                    console.log('DSH_SYSUI_HIDE loader_found=' + loaderFound + ' round=' + round);
                    if (loaderFound) {
                        startLoop();
                    } else if (round < 30) {
                        setTimeout(function () {
                            Java.perform(function () { initLoader(round + 1); });
                        }, 2000);
                    }
                }
            });
        } catch (e) {
            console.log('DSH_SYSUI_HIDE enumerateClassLoaders error: ' + e);
            if (round < 30) {
                setTimeout(function () {
                    Java.perform(function () { initLoader(round + 1); });
                }, 2000);
            }
        }
    }

    initLoader(0);
});
