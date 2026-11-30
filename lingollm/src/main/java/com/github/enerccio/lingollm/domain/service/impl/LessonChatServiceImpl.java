package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.CEFR;
import com.github.enerccio.lingollm.domain.model.LessonItemOutcome;
import com.github.enerccio.lingollm.domain.model.LessonItemRef;
import com.github.enerccio.lingollm.domain.model.impl.FreeChat;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.model.impl.Lesson;
import com.github.enerccio.lingollm.domain.service.FreeChatService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.LessonChatService;
import com.github.enerccio.lingollm.domain.service.LessonService;
import com.github.enerccio.llm.commons.domain.service.TemplateService;
import com.github.enerccio.llm.commons.domain.traits.CommonTx;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class LessonChatServiceImpl implements LessonChatService {

    @Autowired
    private LessonService lessonService;

    @Autowired
    private FreeChatService freeChatService;

    @Autowired
    private LanguageService languageService;

    @Autowired
    private TemplateService templateService;

    @Override
    @CommonTx
    public FreeChat chatFor(Lesson lesson) throws Exception {
        Lesson loaded = lesson == null || lesson.getId() == null ? null : lessonService.find(lesson.getId());
        if (loaded == null) {
            throw new IllegalArgumentException("No such lesson");
        }
        FreeChat chat = loaded.getChat() == null ? null : freeChatService.find(loaded.getChat().getId());
        if (chat != null) {
            return chat;
        }
        Language profile = languageService.find(loaded.getLanguage());
        String template = languageService.getLessonChatPrompt(profile);
        if (StringUtils.isBlank(template)) {
            throw new IllegalStateException("There is no prompt for the lesson chats of " + profile.getLanguage());
        }
        CEFR level = profile.getUserGrade() == null ? CEFR.A1 : profile.getUserGrade();
        List<LessonItemRef> items = loaded.getItems();
        List<LessonItemOutcome> outcomes = loaded.getOutcomes();
        List<String> mistakes = new ArrayList<>();
        for (int i = 0; i < items.size() && i < outcomes.size(); i++) {
            if (outcomes.get(i) != null && !outcomes.get(i).correct()) {
                mistakes.add(items.get(i).describe());
            }
        }
        Map<String, Object> variables = new LinkedHashMap<>();
        variables.put("language", StringUtils.capitalize(profile.getLanguage().name().toLowerCase()));
        variables.put("level", level.name());
        variables.put("levelDescription", level.getDescription());
        variables.put("lessonTitle", StringUtils.defaultString(loaded.getTitle()));
        variables.put("lessonItems", items.stream().map(LessonItemRef::describe).toList());
        variables.put("mistakes", mistakes);

        chat = new FreeChat();
        chat.setLanguage(profile);
        chat.setPrompt(loaded.getTitle());
        chat.setRootPrompt(templateService.processTemplate(template, "lessonChatPrompt", new PromptData(variables)));
        chat = freeChatService.save(chat);
        loaded.setChat(chat);
        lessonService.save(loaded);
        return chat;
    }
}
