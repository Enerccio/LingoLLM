package com.github.enerccio.lingollm.ui.workspace;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.StatisticsService;
import com.vaadin.flow.server.VaadinSession;

import java.util.HashSet;
import java.util.Set;

/**
 * Counts the logins of the statistics: a session that opens a profile counts once per day, however often the learner
 * switches back to it or the page is reloaded within the session.
 */
public final class LoginStatistics {

    /** The attribute of the session with the profiles (and days) it counted already. */
    private static final String COUNTED = LoginStatistics.class.getName() + ".counted";

    private LoginStatistics() {
    }

    /**
     * Counts a login to the profile today, unless this session did already. Without a session (tests) it always counts.
     */
    @SuppressWarnings("unchecked")
    public static void record(StatisticsService statisticsService, Language language) throws Exception {
        if (language == null || language.getId() == null) {
            return;
        }
        String key = language.getId() + "@" + statisticsService.today();
        VaadinSession session = VaadinSession.getCurrent();
        if (session != null) {
            Set<String> counted = (Set<String>) session.getAttribute(COUNTED);
            if (counted == null) {
                counted = new HashSet<>();
                session.setAttribute(COUNTED, counted);
            }
            if (!counted.add(key)) {
                return;
            }
        }
        statisticsService.recordLogin(language);
    }
}
