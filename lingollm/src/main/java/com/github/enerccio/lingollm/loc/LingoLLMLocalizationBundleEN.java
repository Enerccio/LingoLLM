package com.github.enerccio.lingollm.loc;

import com.github.enerccio.llm.commons.loc.Language;
import com.github.enerccio.llm.commons.loc.TextBundleBase;

/**
 * LingoLLM's texts in English, the default language: every key of {@link LL_L} has one here.
 */
public class LingoLLMLocalizationBundleEN extends TextBundleBase<LL_L> {

    public LingoLLMLocalizationBundleEN() {
        super(LL_L.class);
    }

    @Override
    public Language getLanguage() {
        return Language.EN;
    }

    @Override
    protected void loadMessages() {
        // --- LABEL ---
        setValue(LL_L.LABEL_LOGOUT, "Logout");
        setValue(LL_L.LABEL_MODELS, "Inference Providers");
        setValue(LL_L.LABEL_ADD_MODEL, "Add Inference Provider");
        setValue(LL_L.LABEL_ADMIN, "Admin");
        setValue(LL_L.LABEL_SETTINGS, "Settings");
        setValue(LL_L.LABEL_DEFAULT_MODEL, "Default Model");
        setValue(LL_L.LABEL_NOTE, "Note");
        setValue(LL_L.LABEL_EXTENSIONS, "Extensions");
        setValue(LL_L.LABEL_UPLOAD_EXTENSION, "Load Extension (.jar)");
        setValue(LL_L.LABEL_UNLOAD_EXTENSION, "Unload");
        setValue(LL_L.LABEL_BUNDLE_ID, "ID");
        setValue(LL_L.LABEL_BUNDLE_NAME, "Extension Name");
        setValue(LL_L.LABEL_BUNDLE_VERSION, "Version");
        setValue(LL_L.LABEL_ACTIONS, "Actions");
        setValue(LL_L.LABEL_EXTENSION_SETTINGS, "Extension Settings");
        setValue(LL_L.LABEL_USERS, "Users");
        setValue(LL_L.LABEL_ADD_USER, "Add User");
        setValue(LL_L.LABEL_DATABASE_BACKUPS, "Database Backups");
        setValue(LL_L.LABEL_CLEANUP, "Cleanup");
        setValue(LL_L.LABEL_DISCARD_CHANGES, "Discard Changes");
        setValue(LL_L.LABEL_RESOURCES, "Resources");
        setValue(LL_L.LABEL_LINKED_OBJECT, "Used by");
        setValue(LL_L.LABEL_REPLACE_CONTENT, "Replace content");
        setValue(LL_L.LABEL_BUNDLE_VERIFICATION, "Verification");
        setValue(LL_L.LABEL_VERIFICATION_REPORT, "Verification Report");
        setValue(LL_L.LABEL_VALID, "Valid");
        setValue(LL_L.LABEL_INVALID, "Invalid");
        setValue(LL_L.LABEL_APP_DESC, "Language learning app with LLM");
        setValue(LL_L.LABEL_START, "Start");
        setValue(LL_L.LABEL_SHARED, "Shared");
        setValue(LL_L.LABEL_SHA256, "SHA-256");
        setValue(LL_L.LABEL_LEARNING, "Learning");
        setValue(LL_L.LABEL_ADD_LANGUAGE, "Add language");
        setValue(LL_L.LABEL_LANGUAGE_CREATOR_TITLE, "New language");
        setValue(LL_L.LABEL_TEMPLATE, "Template");
        setValue(LL_L.LABEL_PROFILE_NAME, "Profile name");
        setValue(LL_L.LABEL_LANGUAGE_PROFILE, "Language profile");
        setValue(LL_L.LABEL_FREE_CHAT, "Free chat");
        setValue(LL_L.LABEL_LEVEL_TEST, "Level test");
        setValue(LL_L.LABEL_LEVEL, "Level");
        setValue(LL_L.LABEL_YOUR_IMPRESSIONS, "Your impressions");
        setValue(LL_L.LABEL_TAKE_GRADE_TEST, "Take Grade Test");
        setValue(LL_L.LABEL_STOP_GENERATION, "Stop Generation");
        setValue(LL_L.LABEL_GENERATING_TEST, "Writing the test");
        setValue(LL_L.LABEL_PREVIOUS, "Previous");
        setValue(LL_L.LABEL_NEXT, "Next");
        setValue(LL_L.LABEL_FINISH, "Finish");
        setValue(LL_L.LABEL_READING_OF, "Reading of");
        setValue(LL_L.LABEL_YOUR_ANSWER, "Your answer");
        setValue(LL_L.LABEL_DONT_KNOW, "I don't know");
        setValue(LL_L.LABEL_CONTINUE_GRADE_TEST, "Continue Grade Test");
        setValue(LL_L.LABEL_DISCARD_GRADE_TEST, "Discard Grade Test");
        setValue(LL_L.LABEL_WRITING, "Writing");
        setValue(LL_L.LABEL_GLYPH, "Character");
        setValue(LL_L.LABEL_READING, "Reading");
        setValue(LL_L.LABEL_ON_READINGS, "On readings");
        setValue(LL_L.LABEL_KUN_READINGS, "Kun readings");
        setValue(LL_L.LABEL_MEANINGS, "Meanings");
        setValue(LL_L.LABEL_WORDS, "Words");
        setValue(LL_L.LABEL_SRS_LEVEL, "SRS level");
        setValue(LL_L.LABEL_HIDE_BURNED, "Hide the meanings and furigana of burned kanji");
        setValue(LL_L.LABEL_WANIKANI_API_KEY, "WaniKani API key");
        setValue(LL_L.LABEL_SYNC_WANIKANI, "Synchronize with WaniKani");
        setValue(LL_L.LABEL_SHOW_MORE, "Show more");
        setValue(LL_L.LABEL_MASS_CHANGE, "Mass change");
        setValue(LL_L.LABEL_SET_SRS_LEVEL, "Set SRS level");
        setValue(LL_L.LABEL_DECKS, "Decks");
        setValue(LL_L.LABEL_NEW_DECK, "New deck");
        setValue(LL_L.LABEL_CARDS, "Cards");
        setValue(LL_L.LABEL_ADD_WORDS, "Add words");
        setValue(LL_L.LABEL_ADD_GLYPHS, "Add characters");
        setValue(LL_L.LABEL_ADD_TO_DECK, "Add to deck");
        setValue(LL_L.LABEL_ALL_DECKS, "All decks");
        setValue(LL_L.LABEL_ADD_SELECTED, "Add selected");
        setValue(LL_L.LABEL_GRAMMAR, "Grammar");
        setValue(LL_L.LABEL_NEW_GRAMMAR, "New grammar point");
        setValue(LL_L.LABEL_PATTERN, "Pattern");
        setValue(LL_L.LABEL_MEANING, "Meaning");
        setValue(LL_L.LABEL_EXPLANATION, "Explanation");
        setValue(LL_L.LABEL_EXAMPLES, "Examples");
        setValue(LL_L.LABEL_STATISTICS, "Statistics");
        setValue(LL_L.LABEL_DAY, "Day");
        setValue(LL_L.LABEL_LOGINS, "Logins");
        setValue(LL_L.LABEL_LESSONS, "Lessons");
        setValue(LL_L.LABEL_SRS_CHANGES, "SRS changes");
        setValue(LL_L.LABEL_LOGIN_STREAK, "Login streak");
        setValue(LL_L.LABEL_DAYS_ACTIVE, "Days active");
        setValue(LL_L.LABEL_PERIOD, "Period");

        // --- ENUM ---
        setValue(LL_L.ENUM_DOMAIN_MESSAGE, "Message");
        setValue(LL_L.ENUM_DOMAIN_TEST, "Test");
        setValue(LL_L.ENUM_DOMAIN_TEST_QUESTION, "Test question");
        setValue(LL_L.ENUM_DOMAIN_TEST_QUESTION_GROUP, "Test question group");
        setValue(LL_L.ENUM_DOMAIN_TEST_RESULT, "Test result");
        setValue(LL_L.ENUM_DOMAIN_TEST_QUESTION_RESULT, "Test answer");
        setValue(LL_L.ENUM_BUNDLE_STATE_UNINSTALLED, "Uninstalled");
        setValue(LL_L.ENUM_BUNDLE_STATE_INSTALLED, "Installed");
        setValue(LL_L.ENUM_BUNDLE_STATE_RESOLVED, "Resolved");
        setValue(LL_L.ENUM_BUNDLE_STATE_STARTING, "Starting");
        setValue(LL_L.ENUM_BUNDLE_STATE_STOPPING, "Stopping");
        setValue(LL_L.ENUM_BUNDLE_STATE_ACTIVE, "Active");
        setValue(LL_L.ENUM_BUNDLE_STATE_UNKNOWN, "Unknown (%d)");
        setValue(LL_L.ENUM_BUNDLE_STATE_STOPPED, "Stopped");
        setValue(LL_L.ENUM_LANGUAGE_JAPANESE, "Japanese");
        setValue(LL_L.ENUM_LANGUAGE_GERMAN, "German");
        setValue(LL_L.ENUM_CEFR_A1, "A1 - Beginner");
        setValue(LL_L.ENUM_CEFR_A2, "A2 - Elementary");
        setValue(LL_L.ENUM_CEFR_B1, "B1 - Intermediate");
        setValue(LL_L.ENUM_CEFR_B2, "B2 - Upper intermediate");
        setValue(LL_L.ENUM_CEFR_C1, "C1 - Advanced");
        setValue(LL_L.ENUM_CEFR_C2, "C2 - Proficient");
        setValue(LL_L.ENUM_DOMAIN_GLYPH, "Character");
        setValue(LL_L.ENUM_GLYPH_SCRIPT_HIRAGANA, "Hiragana");
        setValue(LL_L.ENUM_GLYPH_SCRIPT_KATAKANA, "Katakana");
        setValue(LL_L.ENUM_GLYPH_SCRIPT_KANJI, "Kanji");
        setValue(LL_L.ENUM_GLYPH_SCRIPT_HANJA, "Hanja");
        setValue(LL_L.ENUM_GLYPH_SCRIPT_GREEK, "Greek");
        setValue(LL_L.ENUM_SRS_NONE, "Not learned");
        setValue(LL_L.ENUM_SRS_APPRENTICE_1, "Apprentice I");
        setValue(LL_L.ENUM_SRS_APPRENTICE_2, "Apprentice II");
        setValue(LL_L.ENUM_SRS_APPRENTICE_3, "Apprentice III");
        setValue(LL_L.ENUM_SRS_APPRENTICE_4, "Apprentice IV");
        setValue(LL_L.ENUM_SRS_GURU_1, "Guru I");
        setValue(LL_L.ENUM_SRS_GURU_2, "Guru II");
        setValue(LL_L.ENUM_SRS_MASTER, "Master");
        setValue(LL_L.ENUM_SRS_ENLIGHTENED, "Enlightened");
        setValue(LL_L.ENUM_SRS_BURNED, "Burned");
        setValue(LL_L.ENUM_DOMAIN_WORD, "Word");
        setValue(LL_L.ENUM_DOMAIN_DECK, "Deck");
        setValue(LL_L.ENUM_DOMAIN_DECK_CARD, "Card");
        setValue(LL_L.ENUM_DOMAIN_GRAMMAR, "Grammar point");
        setValue(LL_L.ENUM_DOMAIN_DAILY_STATISTIC, "Daily statistics");

        // --- ERROR ---
        setValue(LL_L.ERROR_EXTENSION_INSTALL_FAILED, "Failed to load extension: %s");
        setValue(LL_L.ERROR_EXTENSION_UNINSTALL_FAILED, "Failed to unload extension: %s");
        setValue(LL_L.ERROR_INVALID_IMAGE, "The file is not a PNG, JPEG, GIF or WebP image, or it is larger than 10 MB.");
        setValue(LL_L.ERROR_EXTENSION_INCOMPATIBLE, "Extension %s does not fit this version of LingoLLM and was not loaded.");
        setValue(LL_L.ERROR_EXTENSION_START_FAILED, "Failed to start extension: %s");
        setValue(LL_L.ERROR_EXTENSION_STOP_FAILED, "Failed to stop extension: %s");
        setValue(LL_L.ERROR_WANIKANI_UNAUTHORIZED, "WaniKani refused the API key. Check it in the WaniKani settings (API Tokens).");
        setValue(LL_L.ERROR_WANIKANI_FAILED, "The synchronization with WaniKani failed: %s");
        setValue(LL_L.ERROR_GRAMMAR_EXISTS, "The profile already has the grammar point %s.");

        // --- MSG ---
        setValue(LL_L.MSG_EXTENSION_INSTALLED_SUCCESS, "Extension loaded successfully.");
        setValue(LL_L.MSG_EXTENSION_UNINSTALLED_SUCCESS, "Extension unloaded successfully.");
        setValue(LL_L.MSG_CONFIRM_UNLOAD_EXTENSION, "Extension \"%s\" will be unloaded and its JAR deleted from the extensions folder. Continue?");
        setValue(LL_L.MSG_CANNOT_DELETE_SELF, "You cannot delete your own account.");
        setValue(LL_L.MSG_UNSAVED_SETTINGS, "Unsaved changes - save or discard them to leave the tab.");
        setValue(LL_L.MSG_RESOURCE_NOT_LINKED, "nothing");
        setValue(LL_L.MSG_RESOURCE_LINK_MISSING, "%s (gone)");
        setValue(LL_L.MSG_RESOURCE_REPLACED, "The content was replaced.");
        setValue(LL_L.MSG_CONFIRM_DELETE_RESOURCES, "Delete %s selected resources? Whatever uses them will lose them. The files stay in the data folder.");
        setValue(LL_L.MSG_RESOURCES_EMPTY, "There are no resources yet. Files you attach to your chats are listed here.");
        setValue(LL_L.MSG_EXTENSION_STARTED, "Extension started.");
        setValue(LL_L.MSG_EXTENSION_STOPPED, "Extension stopped.");
        setValue(LL_L.MSG_COPIED_TO_CLIPBOARD, "Copied to clipboard");
        setValue(LL_L.MSG_GRADE_TEST_RECOMMENDED, "Please take the grade test instead of filling in your level by hand, unless you are sure about it: the test measures it far better than a guess, and the lessons are fitted to it.");
        setValue(LL_L.MSG_GRADE_REQUIRED, "The other tabs unlock once your level is set.");
        setValue(LL_L.MSG_GRADE_SAVED, "Level saved.");
        setValue(LL_L.MSG_GRADE_TEST_NOT_AVAILABLE, "The test is finished. Judging the answers and setting your level is not available yet.");
        setValue(LL_L.MSG_QUESTIONS_PROGRESS, "%s of %s questions written, %s left");
        setValue(LL_L.MSG_GRADE_TEST_NO_MODEL, "Add an inference provider first (tab Inference Providers): the model writes the test.");
        setValue(LL_L.MSG_GRADE_TEST_FAILED, "The test could not be made: %s");
        setValue(LL_L.MSG_QUESTION_OF, "Question %s of %s");
        setValue(LL_L.MSG_TEST_EMPTY, "The test has no questions.");
        setValue(LL_L.MSG_TEST_QUESTION_UNAVAILABLE, "This question can't be shown: its type is not available.");
        setValue(LL_L.MSG_CONFIRM_LEAVE_TEST, "Leave the test? Your answers will be lost.");
        setValue(LL_L.MSG_CONFIRM_FINISH_UNANSWERED, "%s questions are not answered. Finish the test anyway?");
        setValue(LL_L.MSG_WORD_ORDER_HINT, "Tap the parts in the right order. Tap a part of your answer to take it back.");
        setValue(LL_L.MSG_CONFIRM_LEAVE_RECORDED_TEST, "Leave the test? Your answers are saved, you can continue it later.");
        setValue(LL_L.MSG_CONFIRM_DISCARD_GRADE_TEST, "Discard the unfinished grade test and your answers to it? This cannot be undone.");
        setValue(LL_L.MSG_WANIKANI_SYNCED, "Synchronized with WaniKani: %s kanji assignments, %s kanji changed; %s vocabulary assignments, %s words changed.");
        setValue(LL_L.MSG_WANIKANI_NO_KEY, "Enter your WaniKani API key first.");
        setValue(LL_L.MSG_BURNED_HIDDEN, "Burned - click to show");
        setValue(LL_L.MSG_GLYPH_LIST_SEPARATOR_HINT, "Separate several values with commas.");
        setValue(LL_L.MSG_WANIKANI_KEY_STORED, "A key is stored - enter another one to replace it");
        setValue(LL_L.MSG_GLYPHS_SELECTED, "%s selected");
        setValue(LL_L.MSG_SELECT_GLYPHS_AND_LEVEL, "Select the characters and the SRS level to give them.");
        setValue(LL_L.MSG_SRS_LEVELS_CHANGED, "SRS level changed for %s characters.");
        setValue(LL_L.MSG_NO_DECKS, "No decks yet. Create one with New deck.");
        setValue(LL_L.MSG_DECK_EMPTY, "The deck has no cards yet.");
        setValue(LL_L.MSG_CARDS_ADDED, "%s cards added to %s.");
        setValue(LL_L.MSG_SELECT_GLYPHS_AND_DECK, "Select the characters and the deck to add them to.");
        setValue(LL_L.MSG_NO_GRAMMAR, "No grammar points yet. Add one with New grammar point.");
        setValue(LL_L.MSG_EXAMPLES_HINT, "One example per line.");
        setValue(LL_L.MSG_LAST_DAYS, "Last %s days");
        setValue(LL_L.MSG_NO_ACTIVITY, "Nothing happened in this period yet.");
    }
}
