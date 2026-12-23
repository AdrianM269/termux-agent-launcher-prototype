package com.termux.multisplit.feature_app_build;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;

/** Stores the signing keys selected from the App Build menu (split/base and standalone). */
final class SigningConfigStore {
    static final String CATEGORY_SPLIT = "split";
    static final String CATEGORY_STANDALONE = "standalone";

    private static final String PREFS = "app_build_prefs";

    static final class Config {
        final String keyStorePath;
        final String keyAlias;
        final String storePassword;
        final String keyPassword;

        Config(String keyStorePath, String keyAlias, String storePassword, String keyPassword) {
            this.keyStorePath = keyStorePath;
            this.keyAlias = keyAlias;
            this.storePassword = storePassword;
            this.keyPassword = keyPassword;
        }

        boolean isComplete() {
            return keyStorePath != null && !keyStorePath.trim().isEmpty()
                && keyAlias != null && !keyAlias.trim().isEmpty()
                && storePassword != null && !storePassword.isEmpty()
                && keyPassword != null && !keyPassword.isEmpty();
        }

        boolean isUsable() {
            return isComplete() && new File(keyStorePath).isFile();
        }
    }

    private SigningConfigStore() {
    }

    static Config get(Context context, String category) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        return new Config(
            prefs.getString(key(category, "path"), ""),
            prefs.getString(key(category, "alias"), ""),
            prefs.getString(key(category, "store_password"), ""),
            prefs.getString(key(category, "key_password"), ""));
    }

    static void save(Context context, String category, String keyStorePath,
                     String keyAlias, String storePassword, String keyPassword) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(key(category, "path"), keyStorePath)
            .putString(key(category, "alias"), keyAlias)
            .putString(key(category, "store_password"), storePassword)
            .putString(key(category, "key_password"), keyPassword)
            .apply();
    }

    static String categoryLabel(String category) {
        return CATEGORY_STANDALONE.equals(category) ? "Standalone" : "Split";
    }

    private static String key(String category, String name) {
        return category + "_key_" + name;
    }
}
