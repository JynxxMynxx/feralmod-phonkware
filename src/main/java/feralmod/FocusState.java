package feralmod;

/** Refocusing is not consent to resume physical gameplay input. */
public final class FocusState {
    private boolean awaitingClick;
    public void enable(boolean focused) { awaitingClick = !focused; }
    public void lostFocus() { awaitingClick = true; }
    public boolean blocked(boolean focused) { return !focused || awaitingClick; }
    public void click(boolean focused) { if (focused) awaitingClick = false; }
    public void reset() { awaitingClick = false; }
    public boolean awaitingClick() { return awaitingClick; }
}
