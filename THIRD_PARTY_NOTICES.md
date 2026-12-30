# Third-party notices

This repository is a personal, unofficial research project for the Baojun Yunduo EQ100 head unit. It is not affiliated with or endorsed by SGMW / Baojun or any supplier.

## Montserrat font

- File: `app/assets/montserrat_regular.otf`
- Source: Montserrat, by Julieta Ula and contributors — <https://github.com/JulietaUla/Montserrat>
- License: **SIL Open Font License, Version 1.1**
- Full license text: `app/assets/Montserrat-OFL.txt`
- Used to reproduce the top-bar typography of the original launcher for the overlay. The font is distributed under the OFL; it is not part of the proprietary original software.

## Frida / frida-java-bridge (optional, not bundled)

The optional `extras/systemui/hide_messagebox.js` helper is designed to run inside SystemUI through [Frida](https://frida.re/) 17 with the Java bridge. This repository does **not** include a Frida binary, a Frida server/gadget, or the Java bridge bundle. If you use that helper, obtain Frida and frida-java-bridge from their upstream projects and comply with their licenses.

## Android / vendor APIs

The app talks to the vehicle through the head unit's `android.car` vendor extension at runtime via reflection. No proprietary `android.car` stub, launcher APK, theme database, or vehicle data is included in this repository.

## SGMW / Baojun application names

`com.sgmw.lingos.eq100.launcher`, `com.dji.autoivi`, `com.desaysv.psmap`, etc. are referenced only as external system components for compatibility notes. No proprietary APK from the vehicle is redistributed here.
