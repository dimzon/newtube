package com.liskovsoft.sharedutils.storage;

/** Shared names for the single secure accounts file ({@code files/secure/accounts.json}). */
public final class SecureAccounts {
    public static final String FILE_NAME = "accounts.json";
    public static final String SECTION_PASSWORDS = "passwords";
    public static final String SECTION_YOUTUBE = "youtubeAccounts";
    public static final String SECTION_OAUTH2 = "oauth2Accounts";
    public static final String SECTION_AUTH_TOKEN = "authToken";
    public static final String SECTION_VOT = "vot";

    private SecureAccounts() {
        // NOP
    }
}
