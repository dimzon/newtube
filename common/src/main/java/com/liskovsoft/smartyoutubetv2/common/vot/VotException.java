package com.liskovsoft.smartyoutubetv2.common.vot;

public class VotException extends Exception {
    private final VotErrorKind mKind;

    public VotException(String message) {
        this(message, VotErrorKind.UNKNOWN);
    }

    public VotException(String message, VotErrorKind kind) {
        super(message);
        mKind = kind != null ? kind : VotErrorKind.UNKNOWN;
    }

    public VotException(String message, VotErrorKind kind, Throwable cause) {
        super(message, cause);
        mKind = kind != null ? kind : VotErrorKind.UNKNOWN;
    }

    public VotErrorKind getKind() {
        return mKind;
    }
}
