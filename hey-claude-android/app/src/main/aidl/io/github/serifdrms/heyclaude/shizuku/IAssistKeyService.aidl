package io.github.serifdrms.heyclaude.shizuku;

interface IAssistKeyService {

    // Transaction code Shizuku uses to tear the service down.
    void destroy() = 16777114;

    // Sends KEYCODE_ASSIST, the same event as holding the side key.
    boolean pressAssistKey() = 1;

    // Starts Google Maps navigation to a place.
    boolean navigate(String place) = 2;

    // Opens an app's launcher screen, given as package/activity.
    boolean openApp(String component) = 3;

    // Turns the screen on and shows the fingerprint / PIN screen.
    boolean showUnlockPrompt() = 4;

    // Types the screen lock PIN: 4 to 16 letters or digits.
    boolean typePin(String pin) = 5;

    // Confirms the PIN on phones that don't do so automatically.
    boolean pressEnter() = 6;
}
