package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.llm.commons.bound.DetachedRequestAttributes;
import com.github.enerccio.llm.commons.bound.SessionPoint;
import com.github.enerccio.llm.commons.domain.security.model.User;
import org.springframework.web.context.request.RequestAttributes;

/**
 * The request context of background work for one user in one language profile (no browser, no session of the
 * container): the user is the owner of the profile and the session's profile (the bean {@code language}) is the
 * profile, so the services act as they do for the user in the browser.
 */
public class ProfileRequestAttributes extends DetachedRequestAttributes {

    /** The name of the target of the session scoped {@code language} bean (the profile of the session). */
    private static final String LANGUAGE_TARGET_NAME = "scopedTarget.language";

    /**
     * @param name what the work is, for the logs
     */
    public ProfileRequestAttributes(String name, User user, Language profile) {
        super(name, user, new SessionPoint());
        Language reference = new Language();
        reference.setId(profile.getId());
        reference.setUuid(profile.getUuid());
        reference.setLanguage(profile.getLanguage());
        reference.setNameOverride(profile.getNameOverride());
        setAttribute(LANGUAGE_TARGET_NAME, reference, RequestAttributes.SCOPE_SESSION);
    }
}
