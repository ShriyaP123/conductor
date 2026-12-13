package com.conductor.llm;

import java.util.Set;

/** A picture (for example a pasted screenshot) sent to the AI with a request. data is base64, without a "data:" prefix. */
public record ImageData(String mediaType, String data) {
    public static final Set<String> TYPES = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");
    public static final int MAX_IMAGES = 4;
    public static final int MAX_BASE64_CHARS = 7_000_000;      // about 5 MB of picture

    /** @throws IllegalArgumentException with a message that is safe to show to the user */
    public static void validate(java.util.List<ImageData> images) {
        if (images == null) return;
        if (images.size() > MAX_IMAGES) throw new IllegalArgumentException("You can attach up to " + MAX_IMAGES + " images.");
        for (ImageData i : images) {
            if (i == null || i.mediaType() == null || !TYPES.contains(i.mediaType().toLowerCase()) || i.data() == null || i.data().isBlank()) {
                throw new IllegalArgumentException("Only PNG, JPEG, GIF and WebP images can be attached.");
            }
            if (i.data().length() > MAX_BASE64_CHARS) throw new IllegalArgumentException("An image is too large (limit about 5 MB).");
        }
    }
}
