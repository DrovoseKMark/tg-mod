package com.radolyn.ayugram.utils;

public class AyuState {
    private static final AyuStateVariable sendReadPacket = new AyuStateVariable();
    private static final AyuStateVariable hideRead = new AyuStateVariable();
    private static final AyuStateVariable allowReadPacket = new AyuStateVariable();
    private static final AyuStateVariable automaticallyScheduled = new AyuStateVariable();
    private static final AyuStateVariable deleteScheduledMessages = new AyuStateVariable();

    public static void setAllowReadPacket(boolean val, int resetAfter) {
        allowReadPacket.setValue(val, resetAfter);
    }

    public static boolean getAllowReadPacket() {
        return allowReadPacket.processVariable();
    }

    public static void setHideRead(boolean val, int resetAfter) {
        hideRead.setValue(val, resetAfter);
    }

    public static boolean getHideRead() {
        return hideRead.processVariable();
    }

    public static void setSendReadPacket(boolean val, int resetAfter) {
        sendReadPacket.setValue(val, resetAfter);
    }

    public static boolean getSendReadPacket() {
        return sendReadPacket.processVariable();
    }

    public static void setAutomaticallyScheduled(boolean val, int resetAfter) {
        automaticallyScheduled.setValue(val, resetAfter);
    }

    public static boolean getAutomaticallyScheduled() {
        return automaticallyScheduled.processVariable();
    }

    public static void setDeleteScheduledMessages(boolean val, int resetAfter) {
        deleteScheduledMessages.setValue(val, resetAfter);
    }

    public static boolean getDeleteScheduledMessages() {
        return deleteScheduledMessages.processVariable();
    }
}
