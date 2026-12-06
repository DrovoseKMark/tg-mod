package com.radolyn.ayugram.utils;

public class AyuStateVariable {
    public boolean val;
    public long resetAfter;

    public AyuStateVariable() {
        this.val = false;
        this.resetAfter = -1;
    }

    public AyuStateVariable(boolean val, long resetAfter) {
        this.val = val;
        this.resetAfter = resetAfter;
    }

    public boolean processVariable() {
        if (resetAfter == -1) {
            return val;
        }
        if (System.currentTimeMillis() > resetAfter) {
            val = false;
            resetAfter = -1;
        }
        return val;
    }

    public void setValue(boolean val, int resetAfterSeconds) {
        this.val = val;
        this.resetAfter = resetAfterSeconds > 0
                ? System.currentTimeMillis() + (resetAfterSeconds * 1000L)
                : -1;
    }
}
