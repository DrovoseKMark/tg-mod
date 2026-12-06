package com.radolyn.ayugram.exceptions;

public class AyuPrivacyException extends Exception {
    public AyuPrivacyException() {
        super("Privacy exception");
    }

    public AyuPrivacyException(String message) {
        super(message);
    }
}
