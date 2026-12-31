package com.hbm_m.datagen;
//? if forge {

import java.util.Map;

/** Modern DamageSource requests suffixed keys even when 1.7.10 used the base message. */
final class DeathMessageTranslations {
    private static final String PREFIX = "death.attack.";

    private DeathMessageTranslations() {}

    static void deferVariants(String key, String value, Map<String, String> deferred, boolean russian) {
        if (!key.startsWith(PREFIX) || key.indexOf('.', PREFIX.length()) >= 0) return;

        // Explicit translations (including Restport and the BRDM title case) take precedence at flush.
        String base = value.replace("%s", "%1$s");
        if (!base.contains("%1$s") || base.contains("%3$s")) {
            throw new IllegalArgumentException("Invalid death message arguments for " + key);
        }
        String stem = base.endsWith(".") ? base.substring(0, base.length() - 1) : base;
        if (base.contains("%2$s")) {
            deferred.put(key + ".player", base);
            deferred.put(key + ".item", stem + (russian ? " с помощью %3$s." : " using %3$s."));
        } else {
            deferred.put(key + ".player", stem + (russian ? " во время боя с %2$s." : " while fighting %2$s."));
            deferred.put(key + ".item", stem + " (%2$s, %3$s).");
        }
    }
}
//?}
