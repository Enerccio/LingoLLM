package com.github.enerccio.lingollm.ui.dialogs;

import com.github.enerccio.lingollm.domain.collections.ModelTask;
import com.github.enerccio.lingollm.domain.model.impl.ComplexTopic;
import com.github.enerccio.lingollm.domain.service.TopicGenerationService.TopicCallback;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Configurable;
import org.springframework.web.context.request.RequestAttributes;

import java.util.function.Consumer;

/**
 * Has the model write (a new topic or the next lesson of one) while a modal {@link TestGenerationDialog} shows what is
 * written and can stop it: the model for writing lessons is chosen first ({@link ModelChooser}), a failure is shown.
 * The caller gets the topic when it is planned (a new one) and when its lesson is written, or when the writing failed
 * after the plan was saved (the topic then keeps the error).
 */
@Configurable
public class TopicWriting {

    private static final Logger log = LoggerFactory.getLogger(TopicWriting.class);

    @Autowired
    private Localization loc;

    /** Starts the writing with the model it is given. */
    @FunctionalInterface
    public interface Writer {
        CancellationToken start(AI ai, TopicCallback callback) throws Exception;
    }

    private CancellationToken writing;
    private TestGenerationDialog dialog;
    private ComplexTopic planned;

    /**
     * @param status  what the dialog says first
     * @param onTopic gets the topic: written, or planned when its lesson could not be written
     */
    public void start(String status, Writer writer, Consumer<ComplexTopic> onTopic) {
        start(ModelTask.LESSONS, LL_L.LABEL_WRITING_TOPIC, status, writer, onTopic);
    }

    /**
     * As {@link #start(String, Writer, Consumer)} with the model of another task and another title (the report: the
     * model for grading).
     */
    public void start(ModelTask task, LL_L title, String status, Writer writer, Consumer<ComplexTopic> onTopic) {
        if (writing != null) {
            return;
        }
        try {
            new ModelChooser().choose(task, loc.getValue(title), LL_L.MSG_LESSON_NO_MODEL,
                    ai -> write(title, status, writer, ai, onTopic));
        } catch (Exception e) {
            UIUtils.internalServerError(loc, e);
        }
    }

    private void write(LL_L title, String status, Writer writer, AI ai, Consumer<ComplexTopic> onTopic) {
        UI ui = UI.getCurrent();
        RequestAttributes attributes = ThreadCopyRequestAttributes.create();
        planned = null;
        try {
            dialog = new TestGenerationDialog(title, this::stop);
            dialog.create();
            dialog.setStatus(status);
            dialog.open();
            // the callbacks wait for the session lock, which this click holds, so they come after the token is set
            writing = writer.start(ai, new TopicCallback() {
                @Override
                public void onPlanProgress(int done, int total) {
                    access(ui, attributes, () -> {
                        if (dialog != null) {
                            dialog.setStatus(String.format(loc.getValue(LL_L.MSG_PLANNING_TOPIC_PROGRESS), done, total));
                            dialog.setProgress(done, total);
                        }
                    });
                }

                @Override
                public void onPlanned(ComplexTopic topic) {
                    access(ui, attributes, () -> {
                        planned = topic;
                        if (dialog != null) {
                            dialog.setStatus(String.format(loc.getValue(LL_L.MSG_WRITING_TOPIC_LESSON), 1,
                                    topic.getParts().size()));
                        }
                    });
                }

                @Override
                public void onProgress(int done, int total) {
                    access(ui, attributes, () -> {
                        if (dialog != null) {
                            dialog.setProgress(done, total);
                        }
                    });
                }

                @Override
                public void onTopic(ComplexTopic topic) {
                    access(ui, attributes, () -> {
                        finished();
                        onTopic.accept(topic);
                    });
                }

                @Override
                public void onError(Throwable error) {
                    access(ui, attributes, () -> {
                        finished();
                        Notification.error(String.format(loc.getValue(LL_L.MSG_TOPIC_FAILED),
                                InferenceErrors.messageOf(loc, error)), Notification.DURATION_INFINITE);
                        if (planned != null) {
                            onTopic.accept(planned);
                        }
                    });
                }

                @Override
                public void onCancel() {
                    access(ui, attributes, () -> {
                        finished();
                        if (planned != null) {
                            onTopic.accept(planned);
                        }
                    });
                }
            });
        } catch (Exception e) {
            finished();
            UIUtils.internalServerError(loc, e);
        }
    }

    private void stop() {
        CancellationToken token = writing;
        if (token != null) {
            token.cancel();
        }
        finished();
    }

    private void finished() {
        writing = null;
        if (dialog != null) {
            dialog.close();
            dialog = null;
        }
    }

    private void access(UI ui, RequestAttributes attributes, Runnable change) {
        try {
            ui.access(() -> {
                try (InRequestScope _ = new InRequestScope(attributes)) {
                    change.run();
                } catch (Exception e) {
                    UIUtils.internalServerError(loc, e);
                }
            });
        } catch (UIDetachedException e) {
            log.warn("The UI is gone, the written topic is not shown");
        }
    }
}
