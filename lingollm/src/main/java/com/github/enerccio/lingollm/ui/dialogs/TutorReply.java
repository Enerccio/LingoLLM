package com.github.enerccio.lingollm.ui.dialogs;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An answer of the model in a chat split into the correction of the learner's last message and the rest. The prompts
 * of the chats ask the model to begin with a paragraph in English that starts with {@code Correction:} when the
 * learner made a mistake; the chat shows it over the learner's message instead of in the answer. Help the learner
 * asked for is not a correction and stays in the answer.
 *
 * @param correction the correction (with its {@code Correction:}), null when the answer has none
 * @param text       the rest of the answer
 */
public record TutorReply(String correction, String text) {

    /** {@code Correction:} at the start, also in bold or italics. */
    private static final Pattern START = Pattern.compile("^\\s*[*_]{0,2}Correction[*_]{0,2}:", Pattern.CASE_INSENSITIVE);
    private static final Pattern BLANK_LINE = Pattern.compile("\\n[ \\t]*\\n");

    /**
     * Splits the answer. The correction ends at the first blank line, or at the first line break when there is no
     * blank line.
     *
     * @param complete false while the answer is being written: a correction that has not ended yet is held back, so
     *                 it does not show in the answer first
     */
    public static TutorReply parse(String answer, boolean complete) {
        String text = answer == null ? "" : answer;
        if (!START.matcher(text).find()) {
            return new TutorReply(null, text);
        }
        Matcher blank = BLANK_LINE.matcher(text);
        int end;
        int rest;
        if (blank.find()) {
            end = blank.start();
            rest = blank.end();
        } else if (text.indexOf('\n') >= 0 && complete) {
            end = text.indexOf('\n');
            rest = end + 1;
        } else if (complete) {
            // only a correction: nothing else to show it apart from
            return new TutorReply(null, text);
        } else {
            return new TutorReply(null, "");
        }
        return new TutorReply(text.substring(0, end).strip(), text.substring(rest).strip());
    }
}
