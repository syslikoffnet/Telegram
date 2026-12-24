package org.telegram.messenger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** boundedTurns: история режется в одном месте клиента для всех вызывающих. */
public class PengramAIClientTurnsTest {

    private static PengramAIClient.Turn turn(String role, String content) {
        return new PengramAIClient.Turn(role, content);
    }

    @Test
    public void keepsOnlyLastTwelveTurns() {
        ArrayList<PengramAIClient.Turn> turns = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            turns.add(turn(i % 2 == 0 ? "user" : "assistant", "msg " + i));
        }
        List<PengramAIClient.Turn> bounded = PengramAIClient.boundedTurns(turns);
        assertEquals(12, bounded.size());
        assertEquals("msg 8", bounded.get(0).content);
        assertEquals("msg 19", bounded.get(11).content);
        assertEquals(20, turns.size()); // исходный список не тронут
    }

    @Test
    public void truncatesLongContentAndCapsImages() {
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 9000; i++) {
            longText.append('a');
        }
        ArrayList<String> images = new ArrayList<>(Arrays.asList("1", "2", "3", "4", "5", "6"));
        List<PengramAIClient.Turn> bounded = PengramAIClient.boundedTurns(
                Arrays.asList(new PengramAIClient.Turn("user", longText.toString(), images)));
        assertEquals(8000, bounded.get(0).content.length());
        assertEquals(4, bounded.get(0).images.size());
        assertEquals(6, images.size());
    }

    @Test
    public void nullAndEmptyGiveEmpty() {
        assertEquals(0, PengramAIClient.boundedTurns(null).size());
        assertEquals(0, PengramAIClient.boundedTurns(new ArrayList<>()).size());
    }

    @Test
    public void shortHistoryPassesThrough() {
        ArrayList<PengramAIClient.Turn> turns = new ArrayList<>(Arrays.asList(turn("user", "привет")));
        List<PengramAIClient.Turn> bounded = PengramAIClient.boundedTurns(turns);
        assertEquals(1, bounded.size());
        assertEquals("привет", bounded.get(0).content);
        assertSame(turns.get(0).images, bounded.get(0).images);
    }
}
