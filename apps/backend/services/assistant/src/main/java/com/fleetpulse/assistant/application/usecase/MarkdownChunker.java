package com.fleetpulse.assistant.application.usecase;

import com.fleetpulse.assistant.domain.assistant.KnowledgeDocument;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MarkdownChunker {
    private static final Pattern HEADING = Pattern.compile("(?m)^#{1,6}\\s+(.+?)\\s*$");

    public List<KnowledgeDocument> chunk(String path, String markdown) {
        Matcher headings = HEADING.matcher(markdown);
        List<KnowledgeDocument> chunks = new ArrayList<>();
        int start = 0;
        String currentHeading = null;
        while (headings.find()) {
            add(chunks, path, markdown.substring(start, headings.start()), currentHeading);
            start = headings.start();
            currentHeading = headings.group(1);
        }
        add(chunks, path, markdown.substring(start), currentHeading);
        return List.copyOf(chunks);
    }

    private static void add(List<KnowledgeDocument> chunks, String path, String section, String heading) {
        String text = section.trim();
        if (text.isEmpty()) {
            return;
        }
        String name = heading == null ? "content" : slug(heading);
        chunks.add(new KnowledgeDocument("knowledge/" + path + "#" + name, text));
    }

    private static String slug(String heading) {
        return heading.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }
}
