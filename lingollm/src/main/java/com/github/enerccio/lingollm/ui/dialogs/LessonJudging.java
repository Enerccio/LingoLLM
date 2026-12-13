package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.model.impl.TestResult;
import com.github.enerccio.lingollm.domain.model.impl.Word;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgeCallback;
import com.github.enerccio.lingollm.domain.service.TestJudgingService.JudgedQuestion;
import com.github.enerccio.lingollm.loc.LL_L;
import com.github.enerccio.lingollm.ui.workspace.ModelChooser;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.model.impl.AI;
import com.github.enerccio.llm.commons.domain.service.CancellationToken;
import com.github.enerccio.llm.commons.domain.service.InferenceErrors;
import com.github.enerccio.llm.commons.loc.Localization;
import com.github.enerccio.llm.commons.ui.widgets.Notification;
import com.github.enerccio.llm.commons.utils.UIUtils;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.UIDetachedException;
import com.vaadin.flow.server.VaadinSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.List;

/**
 * Judges the finished attempt at a lesson's exercises and completes the lesson ({@link LessonService#complete}: its
 * items reviewed), for the windows of a topic ({@link TopicDialog}, {@link GuidedTopicDialog}). When some answers need
 * the model, the model of grading is chosen first and the window is told while it works; answers the server judges
 * itself are judged at once, on the calling thread. A failure is shown as a notification.
 */
@Configurable
public class LessonJudging {

    /** What the window does while and after the answers are judged. */
    public interface Listener {
        /** The model judges the answers now; {@link LessonJudging#stop()} stops it. */
        default void judgingWithModel() {
        }

        /** The answers are judged and the lesson is completed. */
        void completed();

        /** Judging ended without completing the lesson: stopped, or failed (the error is shown already). */
        void ended();
    }

    private static final Logger log = LoggerFactory.getLogger(LessonJudging.class);

    @Autowired
    private Localization loc;

    @Autowired
    private TestJudgingService judgingService;

    @Autowired
    private LessonService lessonService;

    private final Lesson lesson;
    private final List<Word> defaultWords;
    private final Listener listener;
    // not null while the answers are judged
    private CancellationToken judging;

    /**
     * @param defaultWords the words of the static data of the language, for the new words of the lesson
     */
    public LessonJudging(Lesson lesson, List<Word> defaultWords, Listener listener) {
        this.lesson = lesson;
        this.defaultWords = defaultWords;
        this.listener = listener;
    }

    /** Whether the answers are being judged. */
    public boolean isRunning() {
        return judging != null;
    }

    /** Has the answers of the attempt judged (the model chosen first when some need it), then completes the lesson. */
    public void judge(TestResult result) {
        if (judging != null) {
            return;
        }
        try {
            if (judgingService.needsModel(result)) {
                new ModelChooser().choose(ModelTask.GRADING, loc.getValue(LL_L.LABEL_JUDGING_ANSWERS),
                        LL_L.MSG_LESSON_NO_MODEL, ai -> start(result, ai));
            } else {
                start(result, null);
            }
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Stops the model; the window is told the judging {@link Listener#ended() ended}. */
    public void stop() {
        CancellationToken token = judging;
        judging = null;
        if (token != null) {
            token.cancel();
            listener.ended();
        }
    }

    private void start(TestResult result, AI ai) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        try {
            judging = new CancellationToken();
            if (ai != null) {
                listener.judgingWithModel();
            }
            CancellationToken token = judgingService.judge(lesson.getLanguage(), result, ai, new JudgeCallback() {
                @Override
                public void onJudged(List<JudgedQuestion> judged) {
                    access(ui, attributes, () -> {
                        if (judging == null) {
                            return;
                        }
                        judging = null;
                        complete(judged);
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        if (judging == null) {
                            return;
                        }
                        judging = null;
                        listener.ended();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_ANSWERS_NOT_JUDGED),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> {
                        if (judging == null) {
                            return;
                        }
                        judging = null;
                        listener.ended();
                    });
                }
            });
            // judged at once (nothing for the model): judging is over already
            if (judging != null) {
                judging = token;
            }
        } catch (Exception e) {
            judging = null;
            listener.ended();
            UIUtils.internalServerError(loc, e);
        }
    }

    private void complete(List<JudgedQuestion> judged) {
        try {
            lessonService.complete(lesson, judged, defaultWords);
            listener.completed();
        } catch (Exception e) {
            listener.ended();
            UIUtils.internalServerError(loc, e);
        }
    }

    /** Runs the change in the session of the user: at once when this thread holds the session, else through access. */
    private void access(UI ui, RequestAttributes attributes, Runnable change) {
        VaadinSession session = ui == null ? null : ui.getSession();
        if (session == null || session.hasLock()) {
            change.run();
            return;
        }
        try {
            ui.access(() -> {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    change.run();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
        } catch (UIDetachedException e) {
            log.warn("The UI is gone, the judged answers are not shown");
        }
    }
}
