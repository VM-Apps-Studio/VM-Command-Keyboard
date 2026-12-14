# DESIGN_NOTES.md — VM CommandKeyboard

Applied standard: `Universal_App_UI_UX_CORE_v1.2.md` (and `REFERENCE_v1.2.md`).

## 1. Intentional Deviations from CORE v1.2

| Rule / Section | Baseline in CORE | Deviation in App | Reason |
|---|---|---|---|
| **Default Accent (§3.6, §3.8)** | Blue (`#1F5FBF`) | Brand Teal (`#1D6B60` light / `#7FD3C5` dark) | Existing brand identity and launcher icon (`ic_launcher_background`) use Teal; CORE §0 & §3.6 prioritize existing brand colors. Blue and 4 other CORE §3.8 presets remain available in Appearance settings. |
| **IME Keyboard Key Height (§3.3)** | 48×48dp touch target | `kb_key_height` = 46dp; IME search/variable rows = 44dp | Compact IME height is required so the keyboard + suggestion/command list + host app text field remain simultaneously visible on phones. |
| **Toolbar Height (§3.1 / M3)** | 64dp standard M3 TopAppBar | `toolbar_height` = 56dp | Compact utility layout maximizes vertical space for command lists while keeping navigation/action icons at 48dp touch targets. |
| **Adaptive Rail on Tablets (§5)** | Bottom bar → Rail → Drawer | BottomNavigationView kept with `max_content_width` = 840dp centered | Single-activity 3-tab structure stays predictable; wide screens center content at 840dp instead of stretching cards edge-to-edge. |
| **Accent Swatch Contrast Table (§3.8)** | Verify all pairs | Contrast ratios for Brand Teal (`6.32:1` light, `9.71:1` dark) and CORE §3.8 Blue/Green/Purple/Saffron/Rose presets are verified against fixed neutrals (`#FFFFFF` / `#1B1D1B`). | Preserves readability across all 6 accents and both Light/Dark modes. |

## 2. What Could Not Be Verified in This Environment

Because this workspace runs in a headless Linux sandbox without an Android SDK (`ANDROID_HOME` unset) or physical Android device:
1. **Gradle build & unit tests** (`./gradlew assembleDebug testDebugUnitTest`) were not executed here — please run them via GitHub Actions / Android Studio.
2. **Real-device visual & accessibility checks** (Hindi Devanagari matra rendering at Small/Default/Large text scales, TalkBack focus order, Accessibility Scanner, and IME keyboard layout in portrait/landscape) could not be run and should be verified on a real device.
