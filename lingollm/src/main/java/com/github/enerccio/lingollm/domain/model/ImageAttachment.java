package com.github.enerccio.lingollm.domain.model;

/**
 * Image attached to a message, shown with it. The image is not part of the message text: a chat sends the images of
 * the learner's messages to a multimodal model as attachments ({@code FreeChatService.reply}).
 *
 * @param resource uuid of the {@link com.github.enerccio.llm.commons.domain.model.impl.Resource} holding the image
 * @param caption  text shown with the image, may be empty
 */
public record ImageAttachment(String resource, String caption) {

}
