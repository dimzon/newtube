package com.liskovsoft.smartyoutubetv2.common.vot;

/** Why a translation request failed; mapped to user-facing messages by the phone controller. */
public enum VotErrorKind {
    NETWORK,
    TIMEOUT,
    AUTH,
    RATE_LIMITED,
    SERVER,
    UNSUPPORTED,
    CANCELLED,
    PROTOCOL,
    UNKNOWN
}
