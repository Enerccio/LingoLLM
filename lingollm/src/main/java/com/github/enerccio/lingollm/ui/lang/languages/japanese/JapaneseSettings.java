package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.Configuration;
import com.google.gson.JsonElement;
import org.apache.commons.lang3.StringUtils;

/**
 * The settings of a Japanese language profile, kept in its {@link Language#getLanguageSpecificData()}: whether what
 * the learner burned is hidden ({@value #HIDE_BURNED}: the meanings of burned kanji in the Writing tab and the
 * furigana over them, revealed by a click) and the WaniKani API key ({@value #WANIKANI_API_KEY}, encrypted with the
 * installation key) the SRS levels are synchronized with.
 */
public final class JapaneseSettings {

    public static final String HIDE_BURNED = "hideBurned";
    public static final String WANIKANI_API_KEY = "wanikaniApiKey";

    private JapaneseSettings() {
    }

    public static boolean isHideBurned(Language language) {
        JsonElement value = language == null ? null : language.getLanguageSpecificData().get(HIDE_BURNED);
        return value != null && value.isJsonPrimitive() && value.getAsBoolean();
    }

    /** Changes the setting; the profile has to be saved. */
    public static void setHideBurned(Language language, boolean hide) {
        language.getLanguageSpecificData().addProperty(HIDE_BURNED, hide);
    }

    /** The WaniKani API key in plain text, null when there is none (or it can't be decrypted). */
    public static String getWaniKaniApiKey(Language language, Configuration configuration) {
        JsonElement value = language == null ? null : language.getLanguageSpecificData().get(WANIKANI_API_KEY);
        if (value == null || !value.isJsonPrimitive()) {
            return null;
        }
        return StringUtils.trimToNull(configuration.decrypt(value.getAsString()));
    }

    /** Stores the WaniKani API key encrypted, a blank one removes it; the profile has to be saved. */
    public static void setWaniKaniApiKey(Language language, String apiKey, Configuration configuration) {
        if (StringUtils.isBlank(apiKey)) {
            language.getLanguageSpecificData().remove(WANIKANI_API_KEY);
        } else {
            language.getLanguageSpecificData().addProperty(WANIKANI_API_KEY, configuration.encrypt(apiKey.trim()));
        }
    }
}
