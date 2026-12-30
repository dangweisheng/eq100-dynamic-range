# Third-party notices

This repository is a personal, unofficial research project for the Baojun Yunduo EQ100 head unit. It is not affiliated with or endorsed by SGMW / Baojun or any supplier.

## Montserrat font

- File: `app/assets/montserrat_regular.otf`
- Source: Montserrat, by Julieta Ula and contributors — <https://github.com/JulietaUla/Montserrat>
- License: **SIL Open Font License, Version 1.1**
- Full license text: `app/assets/Montserrat-OFL.txt`
- Used to reproduce the top-bar typography of the original launcher for the overlay. The font is distributed under the OFL; it is not part of the proprietary original software.

## Frida / frida-java-bridge (optional)

The optional `extras/systemui/hide_messagebox.js` helper is designed to run inside SystemUI through [Frida](https://frida.re/) 17 with the Java bridge. This repository does **not** include a Frida binary, a Frida server/gadget, or the bridged bundle for that SystemUI helper. If you use that helper, obtain Frida and frida-java-bridge from their upstream projects and comply with their licenses.

The optional `extras/voice_hide/lyra_tips_eq100l_hook.js` is a ready-to-use bridged Frida bundle (it contains frida-java-bridge code) copied from the author's car; it still needs a Frida binary at `/data/local/dsh/frida-lingfans`, which is **not** included. Frida and frida-java-bridge are third-party projects; comply with their licenses.

## LINGFANS Lyra tips hook (optional, provenance)

- File: `extras/voice_hide/lyra_tips_eq100l_hook.js` (499,591 B; SHA256 `6561db3aaafa3ee0b7204062dbfa691db15a7806f792b3ddeb63a4015c2032be`)
- Markers inside: `LINGFANS_LYRA_TIPS_EQ100L_HOOK`, `LINGFANS_SCRIPT_ID: lyra_tips_eq100l_hook`, runtime `lyra_tips_eq100l_hook@578875bc0a6a8d72`
- Source: pulled unchanged on 2026-12-30 from the author's Baojun Yunduo EQ100 head unit at `/data/local/dsh/lyra_tips_eq100l_hook.js`; it is **not authored by this repository**
- Original author / license / redistribution permission are unknown. It is included only as an optional reference for same-car personal research and backup, with no commercial-use claim. If the rights holder objects, it will be removed on request.
- This hook hides voice-engine windows and status fields; it is separate from `OverlayService.suppressVoiceTips()` (the app's `sys.sgmw.statusbar_state=0` gate).

## Android / vendor APIs

The app talks to the vehicle through the head unit's `android.car` vendor extension at runtime via reflection. No proprietary `android.car` stub, launcher APK, theme database, or vehicle data is included in this repository.

## SGMW / Baojun application names

`com.sgmw.lingos.eq100.launcher`, `com.dji.autoivi`, `com.desaysv.psmap`, etc. are referenced only as external system components for compatibility notes. No proprietary APK from the vehicle is redistributed here.
