package com.github.enerccio.lingollm.ui.components;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.HasSize;
import com.vaadin.flow.component.HasStyle;
import com.vaadin.flow.component.Tag;
import com.vaadin.flow.component.dependency.JsModule;
import com.vaadin.flow.component.dependency.NpmPackage;

import java.util.Locale;

/**
 * The tutor: an animated character (Rive, {@code avatars/tutor.riv} drawn by {@code lingo-avatar.js}) who idles,
 * talks or thinks ({@link #setState}), reacts to answers ({@link #react}) and looks where she is told ({@link #look}).
 * The browser runs the animation; the server only sets these properties. Square, as wide as it is sized (by default as
 * wide as its container).
 * <p>
 * The character is "Talk, Move, Breathe!" by SaadHasnain, based on "Curious Phone Girl" by 3dfactor (both CC BY 4.0,
 * modified by {@code tools/tutor_avatar.py}); see {@code lingollm/src/avatars/README.md}.
 */
@Tag("lingo-avatar")
@JsModule("./lingo-avatar.js")
@NpmPackage(value = "@rive-app/canvas-advanced", version = "2.59.0")
public class LingoAvatar extends Component implements HasSize, HasStyle {

    /** What the tutor does until told otherwise. */
    public enum State {
        /** Breathing, blinking and looking around a little. */
        IDLE,
        /** Talking (while she reads or says something). */
        TALKING,
        /** Looking at her phone (while the model writes or judges). */
        THINKING
    }

    /** A reaction played once, then she goes on with her {@link State}. */
    public enum Reaction {
        /** A smile and two nods. */
        CORRECT,
        /** Shaking the head with a worried face. */
        WRONG,
        /** A big smile and a sway, at the end of a lesson. */
        CELEBRATE
    }

    private State state = State.IDLE;
    private int reactions;

    public LingoAvatar() {
        setState(State.IDLE);
    }

    public State getState() {
        return state;
    }

    public void setState(State state) {
        this.state = state == null ? State.IDLE : state;
        getElement().setProperty("state", this.state.name().toLowerCase(Locale.ROOT));
    }

    /** Talks for the given time (a speech bubble shown), then goes on with her {@link State}. */
    public void talk(double seconds) {
        getElement().setProperty("talk", seconds + " " + ++reactions);
    }

    /** Plays the reaction once; the same reaction twice in a row plays twice. */
    public void react(Reaction reaction) {
        getElement().setProperty("reaction", reaction.name().toLowerCase(Locale.ROOT) + " " + ++reactions);
    }

    /**
     * Where she looks, each from -1 to 1: {@code x} from left to right, {@code y} from down to up as the page shows it;
     * 0, 0 is at the learner.
     */
    public void look(double x, double y) {
        getElement().setProperty("lookX", x);
        getElement().setProperty("lookY", y);
    }
}
