package com.github.enerccio.lingollm.ui.components;

import com.github.enerccio.lingollm.ui.LingoLLMCssStyles;

import com.github.enerccio.llm.commons.CssStyles;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageString;
import com.github.enerccio.lingollm.ui.lang.languages.common.LanguageStringMetadata;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.Furigana;
import com.vaadin.flow.component.ComponentUtil;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.dom.Element;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Shows a {@link LanguageString} with its annotations: every {@link LanguageStringMetadata} of a kind that has an
 * {@link Annotator} is drawn over the part of the text it covers (furigana as {@code <ruby>}), the text between is
 * plain. Metadata of a kind nobody draws is ignored. When metadata overlaps, the one that starts first wins and the
 * ones that start inside it are not drawn.
 * <p>
 * An {@link AnnotationFilter} can hide annotations the learner is not supposed to see, e.g. the furigana over the kanji
 * a question asks the reading of, see {@link Furigana#hideOver(String)}. An {@link AnnotationConcealer} draws an
 * annotation covered instead (the burned kanji of the learner, {@link Furigana#concealBurned}): a click on it reveals
 * it. The concealer of the UI ({@link #setDefaultConcealer}) is taken when the component is made, so the language UI
 * sets it once for every string it shows. It is an inline component, so it can be used as a label of a choice or a
 * button.
 */
public class LanguageStringComponent extends Span {

    /**
     * Draws the annotation of one kind: wraps the text it covers into an element that also shows the metadata.
     */
    @FunctionalInterface
    public interface Annotator {

        /**
         * @param coveredText the part of the text the metadata covers
         * @param metadata    the annotation
         * @return the element to put in the place of the covered text, it has to contain the text
         */
        Element annotate(String coveredText, LanguageStringMetadata metadata);
    }

    /**
     * Decides which annotations are shown.
     */
    @FunctionalInterface
    public interface AnnotationFilter {

        /**
         * @param coveredText the part of the text the metadata covers
         * @return whether the annotation is drawn
         */
        boolean show(String coveredText, LanguageStringMetadata metadata);
    }

    /**
     * Decides which of the drawn annotations are covered until the learner clicks them.
     */
    @FunctionalInterface
    public interface AnnotationConcealer {

        /**
         * @param coveredText the part of the text the metadata covers
         * @return whether the annotation is drawn covered
         */
        boolean conceal(String coveredText, LanguageStringMetadata metadata);
    }

    private final Map<String, Annotator> annotators = new HashMap<>();

    private LanguageString value;
    private AnnotationFilter filter;
    private AnnotationConcealer concealer;

    public LanguageStringComponent() {
        this(null);
    }

    public LanguageStringComponent(LanguageString value) {
        addClassName(LingoLLMCssStyles.LANGUAGE_STRING);
        annotators.put(Furigana.TYPE, LanguageStringComponent::ruby);
        UI ui = UI.getCurrent();
        concealer = ui == null ? null : ComponentUtil.getData(ui, AnnotationConcealer.class);
        setValue(value);
    }

    /**
     * Sets the concealer the strings made in the UI from now on get, null for none.
     */
    public static void setDefaultConcealer(UI ui, AnnotationConcealer concealer) {
        ComponentUtil.setData(ui, AnnotationConcealer.class, concealer);
    }

    public LanguageString getValue() {
        return value;
    }

    /**
     * Shows the string, null for nothing.
     */
    public void setValue(LanguageString value) {
        this.value = value;
        render();
    }

    /**
     * Hides the annotations the filter does not show, null shows all of them.
     */
    public void setAnnotationFilter(AnnotationFilter filter) {
        this.filter = filter;
        render();
    }

    /**
     * Covers the annotations the concealer conceals (a click reveals one), null covers none.
     */
    public void setAnnotationConcealer(AnnotationConcealer concealer) {
        this.concealer = concealer;
        render();
    }

    /**
     * Makes the annotations of the kind drawn, or drawn differently from now on.
     */
    public void registerAnnotator(String type, Annotator annotator) {
        annotators.put(type, annotator);
        render();
    }

    private static Element ruby(String coveredText, LanguageStringMetadata metadata) {
        Element ruby = new Element("ruby");
        ruby.appendChild(Element.createText(coveredText));
        ruby.appendChild(new Element("rt").setText(metadata.getValue()));
        return ruby;
    }

    private static void conceal(Element annotation) {
        annotation.getClassList().add(LingoLLMCssStyles.ANNOTATION_CONCEALED);
        // a concealed word in a button or a choice reveals itself without pressing it
        annotation.addEventListener("click", event -> annotation.getClassList().remove(LingoLLMCssStyles.ANNOTATION_CONCEALED))
                .stopPropagation();
    }

    private void render() {
        getElement().removeAllChildren();
        if (value == null) {
            return;
        }
        String text = value.getRawString();
        int position = 0;
        for (LanguageStringMetadata metadata : drawn(text)) {
            if (metadata.getStart() < position) {
                continue;
            }
            if (metadata.getStart() > position) {
                getElement().appendChild(Element.createText(text.substring(position, metadata.getStart())));
            }
            String covered = text.substring(metadata.getStart(), metadata.getEnd());
            Element annotation = annotators.get(metadata.getType()).annotate(covered, metadata);
            if (concealer != null && concealer.conceal(covered, metadata)) {
                conceal(annotation);
            }
            getElement().appendChild(annotation);
            position = metadata.getEnd();
        }
        if (position < text.length()) {
            getElement().appendChild(Element.createText(text.substring(position)));
        }
    }

    /**
     * The annotations to draw by their position, the ones outside of the text (the model may write anything) skipped.
     */
    private List<LanguageStringMetadata> drawn(String text) {
        List<LanguageStringMetadata> drawn = new ArrayList<>();
        for (LanguageStringMetadata metadata : value.getMetadata()) {
            if (!annotators.containsKey(metadata.getType()) || metadata.getStart() < 0
                    || metadata.getEnd() > text.length() || metadata.getStart() >= metadata.getEnd()) {
                continue;
            }
            if (filter == null || filter.show(text.substring(metadata.getStart(), metadata.getEnd()), metadata)) {
                drawn.add(metadata);
            }
        }
        drawn.sort(Comparator.comparingInt(LanguageStringMetadata::getStart).thenComparingInt(m -> -m.getEnd()));
        return drawn;
    }
}
