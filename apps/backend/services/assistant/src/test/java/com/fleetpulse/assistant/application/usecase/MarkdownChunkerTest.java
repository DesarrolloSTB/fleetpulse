package com.fleetpulse.assistant.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class MarkdownChunkerTest {
    private final MarkdownChunker chunker = new MarkdownChunker();

    @Test
    void makesOneSourceForEachMarkdownHeading() {
        var chunks = chunker.chunk("guide.md", "# Vehicle status\nOnline state.\n\n## Phone GPS\nPhone tracking.");

        assertEquals(2, chunks.size());
        assertEquals("knowledge/guide.md#vehicle-status", chunks.get(0).source());
        assertEquals("# Vehicle status\nOnline state.", chunks.get(0).text());
        assertEquals("knowledge/guide.md#phone-gps", chunks.get(1).source());
        assertEquals("## Phone GPS\nPhone tracking.", chunks.get(1).text());
    }

    @Test
    void keepsTheTextBeforeTheFirstHeadingAndCleansTheNames() {
        var chunks = chunker.chunk("guide.md", "Intro.\n\n# (Beta) Can I share?  \nYes.");

        assertEquals("knowledge/guide.md#content", chunks.get(0).source());
        assertEquals("knowledge/guide.md#beta-can-i-share", chunks.get(1).source());
    }
}
