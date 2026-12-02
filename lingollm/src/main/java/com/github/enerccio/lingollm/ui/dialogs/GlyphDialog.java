package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.GlyphScript;
import com.github.enerccio.lingollm.domain.collections.SrsLevel;
import com.github.enerccio.lingollm.domain.model.impl.Glyph;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Kana;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.KanjiGlyph;
import com.github.enerccio.llm.commons.loc.L;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.button.ButtonVariant;
import com.vaadin.flow.component.combobox.ComboBox;
import com.vaadin.flow.component.dialog.Dialog;
import com.vaadin.flow.component.formlayout.FormLayout;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;

import java.util.Arrays;
import java.util.List;

/**
 * Edits one {@link Glyph} of the learner: its reading and SRS level, for a kanji also its on and kun readings, meanings
 * and words. A glyph that is still the default of the language is stored by the first save; "Reset to default"
 * removes the stored one, so the static data shows again.
 */
@Configurable
public class GlyphDialog extends Dialog {

    /** Called after the glyph was saved or reset. */
    @FunctionalInterface
    public interface GlyphChanged {
        void changed();
    }

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private Localization loc;

    private final Glyph glyph;
    private final Language language;
    private final GlyphChanged onChange;

    private TextField readingField;
    private TextField onField;
    private TextField kunField;
    private TextArea meaningsField;
    private TextArea wordsField;
    private ComboBox<SrsLevel> srsCombo;
    private ComboBox<SrsLevel> reverseSrsCombo;

    /**
     * @param glyph    the glyph as the learner has it (stored or the default)
     * @param language the profile a new glyph belongs to
     */
    public GlyphDialog(Glyph glyph, Language language, GlyphChanged onChange) {
        this.glyph = glyph;
        this.language = language;
        this.onChange = onChange;
    }

    private boolean isKanji() {
        return glyph.getScript() == GlyphScript.KANJI;
    }

    /** Whether the on readings are shown (and typed) in hiragana: the setting of the profile, for a kanji. */
    private boolean isOnHiragana() {
        return isKanji() && language != null && language.isOnyomiInHiragana();
    }

    public void create() {
        setHeaderTitle(loc.getValue(L.LABEL_EDIT));
        setWidth("560px");
        setMaxWidth("100%");

        Span character = new Span(glyph.getName());
        character.addClassName(LingoLLMCssStyles.GLYPH_CHAR);

        FormLayout form = new FormLayout();
        form.setWidthFull();
        form.setResponsiveSteps(new FormLayout.ResponsiveStep("0", 1));
        form.addFormItem(character, loc.getValue(LL_L.LABEL_GLYPH));

        readingField = new TextField();
        readingField.setWidthFull();
        readingField.setValue(StringUtils.defaultString(KanjiGlyph.shownReading(glyph, isOnHiragana())));
        form.addFormItem(readingField, loc.getValue(LL_L.LABEL_READING));

        if (isKanji()) {
            String hint = loc.getValue(LL_L.MSG_GLYPH_LIST_SEPARATOR_HINT);
            onField = listField(KanjiGlyph.getOn(glyph, isOnHiragana()), hint);
            form.addFormItem(onField, loc.getValue(LL_L.LABEL_ON_READINGS));
            kunField = listField(KanjiGlyph.getKun(glyph), hint);
            form.addFormItem(kunField, loc.getValue(LL_L.LABEL_KUN_READINGS));
            meaningsField = new TextArea();
            meaningsField.setWidthFull();
            meaningsField.setHelperText(hint);
            meaningsField.setValue(String.join(", ", KanjiGlyph.getMeanings(glyph)));
            form.addFormItem(meaningsField, loc.getValue(LL_L.LABEL_MEANINGS));
            wordsField = new TextArea();
            wordsField.setWidthFull();
            wordsField.setHelperText(hint);
            wordsField.setValue(String.join(", ", KanjiGlyph.getWords(glyph)));
            form.addFormItem(wordsField, loc.getValue(LL_L.LABEL_WORDS));
        }

        srsCombo = new ComboBox<>();
        srsCombo.setWidthFull();
        srsCombo.setItems(SrsLevel.values());
        srsCombo.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        srsCombo.setValue(glyph.getSrsLevel());
        form.addFormItem(srsCombo, loc.getValue(LL_L.LABEL_SRS_LEVEL));
        reverseSrsCombo = srsCombo(loc);
        reverseSrsCombo.setValue(glyph.getReverseSrsLevel());
        form.addFormItem(reverseSrsCombo, loc.getValue(LL_L.LABEL_REVERSE_SRS_LEVEL));
        add(form);

        Button saveButton = new Button(loc.getValue(L.LABEL_SAVE), event -> save());
        saveButton.addThemeVariants(ButtonVariant.LUMO_PRIMARY);
        Button resetButton = new Button(loc.getValue(L.LABEL_RESET_TO_DEFAULT), event -> reset());
        resetButton.addThemeVariants(ButtonVariant.LUMO_ERROR);
        resetButton.setVisible(glyph.isStored());
        Button cancelButton = new Button(loc.getValue(L.LABEL_CANCEL), event -> close());
        getFooter().add(resetButton, cancelButton, saveButton);
    }

    /** A combo box of the SRS levels (the dialogs of words and glyphs). */
    static ComboBox<SrsLevel> srsCombo(Localization loc) {
        ComboBox<SrsLevel> combo = new ComboBox<>();
        combo.setWidthFull();
        combo.setItems(SrsLevel.values());
        combo.setItemLabelGenerator(level -> loc.getValue(level.getLabel()));
        return combo;
    }

    private static TextField listField(List<String> values, String hint) {
        TextField field = new TextField();
        field.setWidthFull();
        field.setHelperText(hint);
        field.setValue(String.join(", ", values));
        return field;
    }

    /** The values of a field of several, separated by commas (also the Japanese 、). */
    static List<String> split(String value) {
        return Arrays.stream(StringUtils.defaultString(value).split("[,、，]"))
                .map(String::trim)
                .filter(StringUtils::isNotEmpty)
                .toList();
    }

    private void save() {
        try {
            // a stored glyph is loaded again, so a stale copy does not overwrite what changed meanwhile (a sync)
            Glyph target = glyph.isStored() ? glyphService.find(glyph.getId()) : glyph;
            if (target == null) {
                // reset meanwhile (in another window): show what there is now
                close();
                onChange.changed();
                return;
            }
            if (target.getLanguage() == null && language != null) {
                target.setLanguage(languageService.find(language.getId()));
            }
            String reading = StringUtils.trimToNull(readingField.getValue());
            if (isKanji()) {
                List<String> on = split(onField.getValue());
                if (isOnHiragana()) {
                    // shown in hiragana, kept in katakana
                    on = on.stream().map(Kana::toKatakana).toList();
                    reading = KanjiGlyph.storedReading(reading, on);
                }
                KanjiGlyph.setOn(target, on);
                KanjiGlyph.setKun(target, split(kunField.getValue()));
                KanjiGlyph.setMeanings(target, split(meaningsField.getValue()));
                KanjiGlyph.setWords(target, split(wordsField.getValue()));
            }
            target.setReading(reading);
            target.setSrsLevel(srsCombo.getValue());
            target.setReverseSrsLevel(reverseSrsCombo.getValue());
            glyphService.save(target);
            close();
            onChange.changed();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void reset() {
        try {
            glyphService.reset(glyph);
            close();
            onChange.changed();
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }
}
