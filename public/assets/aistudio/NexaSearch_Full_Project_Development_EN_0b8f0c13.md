# NexaSearch — FULL PROJECT DEVELOPMENT

## Complete Android browser improvements, bug fixes, Google Passkeys, a new app icon, and APK build

Work with the existing NexaSearch project and its current repository.

The goal is to bring the app to the level of a complete, modern Android browser with a clean interface, stable operation, and a professional codebase.

**IMPORTANT:**
- Do not create the app from scratch.
- Do not change the name NexaSearch.
- Do not remove existing working features.
- Do not redesign the interface unnecessarily.
- Do not replace real functionality with placeholders.
- Make the changes directly in the project files.
- Always verify the build after making changes.
- Work in my fork; do not modify the original repository.

---

## 1. ANDROIDMANIFEST.XML — COMPLETE FIX

Find the actual `AndroidManifest.xml` file used to build the app.

Review and fix it completely.

Check:

- package and namespace;
- `applicationId` in Gradle;
- `android:name`;
- `android:label`;
- `android:icon`;
- `android:roundIcon`;
- `android:theme`;
- `android:allowBackup`;
- `android:supportsRtl`;
- `android:usesCleartextTraffic`;
- `android:hardwareAccelerated`;
- `android:exported`;
- all Activities;
- all Services;
- all BroadcastReceivers;
- all ContentProviders;
- required meta-data;
- intent filters.

Remove unnecessary components and duplicate permissions.

Keep the required permissions:

- INTERNET;
- ACCESS_NETWORK_STATE;
- FOREGROUND_SERVICE;
- any other permissions actually used by the app.

Check compatibility with the current Android SDK.

At the end, provide the complete updated XML file, not just separate snippets.

## 2. VPN — PRESERVE FUNCTIONALITY

Do not break the existing VPN.

If the project uses AmneziaWG, preserve the required components:

- `org.amnezia.awg.backend.GoBackend$VpnService`;
- `android.permission.BIND_VPN_SERVICE`;
- `android.net.VpnService`;
- the required intent filter;
- permissions required for the foreground service.

Remove internal VPN technical parameters from the user interface.

Remove obsolete IP addresses, test addresses, unnecessary ports, `Jc=3`, and other parameters that we previously decided to remove.

Check the entire project, not just the manifest.

Do not remove real API endpoints or working VPN configurations.

## 3. GOOGLE LOGIN — PASSKEYS AND TWO-FACTOR AUTHENTICATION

This is one of the most important requirements.

Implement official Google authentication with support for modern identity-verification methods.

Support:

- Google Sign-In;
- Google OAuth 2.0 / OpenID Connect;
- Google Passkeys;
- Google two-step verification;
- device biometric authentication;
- device PIN;
- hardware security keys;
- other verification methods Google makes available to the specific user.

### Authentication flow

1. The user taps **Sign in with Google**.
2. The official Google authentication flow opens.
3. The user enters their credentials on Google's side.
4. If two-step verification is enabled, Google offers the available verification methods.
5. If the user uses a Passkey, Google starts the corresponding flow.
6. The user verifies their identity.
7. After successful authentication, the user returns to NexaSearch.
8. The app receives the authenticated result and creates a secure session.

### Important security requirements

- Do not bypass 2FA.
- Do not disable Passkeys.
- Do not imitate Google Login with a custom HTML form.
- Do not ask for the Google password inside NexaSearch.
- Do not store passwords, verification codes, or private keys.
- Do not intercept authentication secrets.
- Use official Google libraries.
- Verify the ID Token on the server if a custom backend is used.
- Store tokens securely.

Google must manage the selection and verification of two-step authentication methods itself.

### Error handling

Handle:

- authentication cancellation;
- incorrect account;
- rejected verification;
- no network connection;
- expired sessions;
- Google OAuth errors;
- Passkey unavailable on the device.

Show clear, user-friendly messages instead of raw technical exceptions.

## 4. NEW ORIGINAL LOGO

Completely replace the existing NexaSearch logo.

The old one looks too artificial and resembles a typical AI-generated image.

Create an original brand mark.

Visual style:

- minimalist;
- geometric;
- modern;
- professional;
- technology-oriented;
- recognizable;
- no unnecessary effects;
- no arbitrary gradients;
- no tiny text;
- no generic AI-generated look.

Do not copy Chrome, Firefox, Opera, or other browsers.

Create a complete app icon.

Prepare:

- mipmap-mdpi;
- mipmap-hdpi;
- mipmap-xhdpi;
- mipmap-xxhdpi;
- mipmap-xxxhdpi;
- adaptive icon;
- foreground;
- background;
- round icon, if required.

Check for resource conflicts and duplicate icons.

## 5. ADDRESS BAR — FIX HIDING WHILE SCROLLING

Currently, the address bar does not hide when the user scrolls down a page.

Fix this issue.

Required behavior:

- When scrolling down, the address bar smoothly hides.
- When scrolling up, it appears.
- When the page reaches the very top, it is visible.
- When a new tab is opened, it is visible.
- It must not disappear while the address field is focused.
- Opening the keyboard must not break the layout.
- Its state must update correctly when switching tabs.

Prevent:

- page jumps;
- flickering;
- jitter;
- conflicts with Android gestures;
- incorrect changes to the WebView height.

If the bar is implemented natively, fix the Kotlin components.

If WebView is used, track page scrolling correctly.

## 6. MODERN INTERFACE

Bring the existing interface into a consistent visual style.

I want a clean, attractive, professional browser.

Requirements:

- a consistent design system;
- consistent spacing;
- high-quality typography;
- clean cards;
- smooth animations;
- a consistent icon style;
- polished loading states;
- clear error messages;
- well-designed navigation;
- support for different screen sizes.

Do not overload the interface with decorative elements.

Avoid excessive gradients, glows, and blur effects.

Preserve the existing NexaSearch visual concept.

## 7. SETTINGS

Organize the settings properly.

Divide them into logical categories:

1. General.
2. Appearance.
3. Privacy.
4. Security.
5. VPN.
6. Ad and tracker blocking.
7. Accounts.
8. About.

Do not create duplicate sections.

## 8. BROWSER AND TABS

Review and fix the existing features:

- opening websites;
- creating tabs;
- closing tabs;
- switching tabs;
- browsing history;
- bookmarks;
- downloads;
- page navigation and back/forward;
- address bar;
- search queries;
- page-loading error handling.

Preserve all existing functionality.

## 9. WEBVIEW

Check:

- JavaScript;
- DOM Storage;
- link handling;
- file downloads and uploads;
- cookies;
- SSL;
- scaling;
- PWA support;
- error handling;
- secure URL handling.

Do not disable SSL verification.

Do not allow unrestricted filesystem access through JavaScript.

Do not enable insecure HTTP without a genuine requirement.

## 10. PRIVACY AND AD BLOCKING

Preserve the existing ad- and tracker-blocking system.

Check:

- ad-domain blocking;
- tracker blocking;
- filter management;
- clearing browsing history;
- clearing cookies;
- clearing cache;
- private browsing, if implemented.

Do not remove existing filters or settings.

Do not claim protection that is not actually implemented.

## 11. PROJECT STRUCTURE AND GRADLE

Review:

- `build.gradle`;
- `settings.gradle`;
- `gradle.properties`;
- `gradle-wrapper.properties`;
- `AndroidManifest.xml`;
- `build.sh`;
- XML resources;
- Kotlin files;
- dependencies.

Fix errors and duplicated code or resources.

Do not update dependencies without a good reason.

If you add new classes, use clear names and separate component responsibilities.

## 12. GITHUB ACTIONS AND APK BUILD

The build must run through GitHub Actions in my fork.

Do not modify the original repository.

Review the workflow.

Requirements:

- fix GitHub Actions errors;
- ensure `debug.keystore` is created before Gradle runs, if it does not already exist;
- build the Debug APK;
- upload the APK as an artifact;
- verify that compilation succeeds;
- do not expose secret keys or passwords.

## 13. FINAL TESTING

Verify that:

1. The app launches.
2. `AndroidManifest.xml` is valid.
3. The VPN works.
4. The address bar hides when scrolling down.
5. The address bar appears when scrolling up.
6. Tabs work.
7. The new icon displays correctly.
8. Google Login works.
9. Google Passkeys are supported through Google's official authentication flow.
10. Two-step verification is neither bypassed nor broken.
11. The authentication session is stored securely.
12. Old IP addresses and unnecessary technical parameters are absent from the user interface.
13. The APK builds successfully.

## 14. REPORT

When finished, provide:

- the complete updated `AndroidManifest.xml`;
- the new app icon;
- a list of modified files;
- an explanation of the address-bar fix;
- an explanation of the Google Login integration;
- confirmation that the official Passkeys and 2FA flow is supported;
- a list of removed old IP addresses and technical parameters;
- test results;
- the GitHub Actions link;
- the finished APK link.

## MAIN RULES

1. Do not create a new project.
2. Do not change the NexaSearch name.
3. Do not break the VPN.
4. Do not remove existing features.
5. Do not replace real authentication with placeholders.
6. Do not imitate Google Passkeys.
7. Do not bypass two-step verification.
8. Do not stop at recommendations — make the actual file changes.
9. Do not claim the build succeeded unless it actually completed successfully.
10. Fix discovered errors until a working build is produced.

**FINAL GOAL:** Deliver a complete, attractive, stable NexaSearch browser with an original logo, a fixed auto-hiding address bar, a working VPN, full browser functionality, and official support for Google Login, Passkeys, and two-step verification.

**Additional requirements added at the end:**
- Recompile the app after making the changes.
- Page refresh must happen only when the user taps the refresh button. Do not automatically refresh pages.
- Remove the forced/enhanced dark theme. Provide only three normal appearance options: Light, Dark, and System default. The System option must follow the Android device's current appearance setting.
