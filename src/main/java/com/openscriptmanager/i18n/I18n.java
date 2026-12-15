package com.openscriptmanager.i18n;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

public final class I18n {

    private static final ResourceBundle BUNDLE =
            ResourceBundle.getBundle("com/openscriptmanager/i18n/messages", Locale.getDefault());

    private I18n() {
    }

    public static String t(String key) {
        try {
            return BUNDLE.getString(key);
        } catch (MissingResourceException e) {
            return key;
        }
    }

    public static String t(String key, Object... args) {
        try {
            return MessageFormat.format(BUNDLE.getString(key), args);
        } catch (MissingResourceException e) {
            return key;
        }
    }

    public static ResourceBundle bundle() {
        return BUNDLE;
    }
}
