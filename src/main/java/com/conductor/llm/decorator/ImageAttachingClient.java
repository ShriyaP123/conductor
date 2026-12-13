package com.conductor.llm.decorator;

import com.conductor.llm.ImageData;
import com.conductor.llm.LLMClient;
import com.conductor.llm.LLMRequest;
import com.conductor.llm.LLMResponse;
import java.util.List;

/** Decorator: adds the pictures the user attached to every request, so the agents themselves never handle images. */
public class ImageAttachingClient extends LLMClientDecorator {
    private final List<ImageData> images;

    public ImageAttachingClient(LLMClient inner, List<ImageData> images) {
        super(inner);
        this.images = images;
    }

    @Override
    public LLMResponse complete(LLMRequest request) { return inner.complete(request.withImages(images)); }
}
