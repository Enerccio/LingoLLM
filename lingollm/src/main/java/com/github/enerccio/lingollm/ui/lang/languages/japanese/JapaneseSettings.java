package com.github.enerccio.lingollm.ui.lang.languages.japanese;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.Configuration;
import com.google.gson.JsonElement;
import org.apache.commons.lang3.StringUtils;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The settings of a Japanese language profile, kept in its {@link Language#getLanguageSpecificData()}: whether what
 * the learner burned is hidden ({@value #HIDE_BURNED}: the meanings of burned kanji in the Writing tab and the
 * furigana over them, revealed by a click) and the WaniKani API key ({@value #WANIKANI_API_KEY}, encrypted with the
 * installation key) the SRS levels are synchronized with, and the Bunpro API key ({@value #BUNPRO_API_KEY}, encrypted
 * the same way) grammar and vocabulary come over with, and WaniKani's order of the kanji
 * ({@value #WANIKANI_KANJI_ORDER}) the Writing tab can sort by, and since when the synchronizations record the practice
 * on WaniKani ({@value #WANIKANI_PRACTICE_SINCE}) and on Bunpro ({@value #BUNPRO_PRACTICE_SINCE}) in the review history.
 */
public final class JapaneseSettings {

    public static final String HIDE_BURNED = "hideBurned";
    public static final String WANIKANI_API_KEY = "wanikaniApiKey";
    public static final String BUNPRO_API_KEY = "bunproApiKey";
    /** The kanji of WaniKani in its order (level, then lesson position), one string, from the last synchronization. */
    public static final String WANIKANI_KANJI_ORDER = "wanikaniKanjiOrder";
    /**
     * When the first WaniKani synchronization that took the review statistics over ran (ISO instant): it only stored
     * them, the later ones record the answers given since as practice outside the app.
     */
    public static final String WANIKANI_PRACTICE_SINCE = "wanikaniPracticeSince";
    /** The same for Bunpro: when the first synchronization that kept the streaks of the items ran. */
    public static final String BUNPRO_PRACTICE_SINCE = "bunproPracticeSince";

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
        return getKey(language, WANIKANI_API_KEY, configuration);
    }

    /** Stores the WaniKani API key encrypted, a blank one removes it; the profile has to be saved. */
    public static void setWaniKaniApiKey(Language language, String apiKey, Configuration configuration) {
        setKey(language, WANIKANI_API_KEY, apiKey, configuration);
    }

    /** The Bunpro API key in plain text, null when there is none (or it can't be decrypted). */
    public static String getBunproApiKey(Language language, Configuration configuration) {
        return getKey(language, BUNPRO_API_KEY, configuration);
    }

    /** Stores the Bunpro API key encrypted, a blank one removes it; the profile has to be saved. */
    public static void setBunproApiKey(Language language, String apiKey, Configuration configuration) {
        setKey(language, BUNPRO_API_KEY, apiKey, configuration);
    }

    /** The position of every kanji in WaniKani's order (from 0), empty before the first synchronization. */
    public static Map<String, Integer> getWaniKaniKanjiOrder(Language language) {
        JsonElement value = language == null ? null : language.getLanguageSpecificData().get(WANIKANI_KANJI_ORDER);
        if (value == null || !value.isJsonPrimitive()) {
            return Map.of();
        }
        Map<String, Integer> order = new HashMap<>();
        value.getAsString().codePoints().forEach(c -> order.putIfAbsent(Character.toString(c), order.size()));
        return order;
    }

    /** Keeps WaniKani's order of the kanji; the profile has to be saved. */
    public static void setWaniKaniKanjiOrder(Language language, List<String> kanji) {
        language.getLanguageSpecificData().addProperty(WANIKANI_KANJI_ORDER, String.join("", kanji));
    }

    /**
     * Since when the synchronizations of a service record the practice there ({@link #WANIKANI_PRACTICE_SINCE},
     * {@link #BUNPRO_PRACTICE_SINCE}); empty before the first one.
     */
    public static Optional<Instant> getPracticeSince(Language language, String key) {
        JsonElement value = language == null ? null : language.getLanguageSpecificData().get(key);
        if (value == null || !value.isJsonPrimitive()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Instant.parse(value.getAsString()));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    /** Keeps since when the practice of a service is recorded; the profile has to be saved. */
    public static void setPracticeSince(Language language, String key, Instant since) {
        language.getLanguageSpecificData().addProperty(key, since.toString());
    }

    private static String getKey(Language language, String name, Configuration configuration) {
        JsonElement value = language == null ? null : language.getLanguageSpecificData().get(name);
        if (value == null || !value.isJsonPrimitive()) {
            return null;
        }
        return StringUtils.trimToNull(configuration.decrypt(value.getAsString()));
    }

    private static void setKey(Language language, String name, String apiKey, Configuration configuration) {
        if (StringUtils.isBlank(apiKey)) {
            language.getLanguageSpecificData().remove(name);
        } else {
            language.getLanguageSpecificData().addProperty(name, configuration.encrypt(apiKey.trim()));
        }
    }
}
