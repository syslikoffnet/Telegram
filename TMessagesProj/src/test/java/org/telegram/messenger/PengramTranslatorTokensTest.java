package org.telegram.messenger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Поведение защиты непереводимых токенов: переводчик видит заглушки,
 *  пользователь получает оригиналы; потерянная заглушка — отказ (null). */
public class PengramTranslatorTokensTest {

    @Test
    public void roundTripRestoresUrlMentionAndCode() {
        String original = "Смотри https://example.com/a?b=1 и @user, код `x = 1` ок";
        PengramTranslatorTokens.Protected p = PengramTranslatorTokens.protect(original);
        assertEquals(3, p.tokens.size());
        assertTrue(p.text.contains("PENGRAMTOKEN0ENDTOKEN"));
        // имитация перевода: окружающий текст изменился, заглушки на месте
        String translated = p.text.replace("Смотри", "Look").replace("и", "and").replace("ок", "ok");
        assertEquals(original.replace("Смотри", "Look").replace("и", "and").replace("ок", "ok"),
                PengramTranslatorTokens.restore(translated, p.tokens));
    }

    @Test
    public void emailIsOneTokenNotMention() {
        PengramTranslatorTokens.Protected p = PengramTranslatorTokens.protect("пиши на ivan.petrov+tag@mail.example.com срочно");
        assertEquals(1, p.tokens.size());
        assertEquals("ivan.petrov+tag@mail.example.com", p.tokens.get(0));
    }

    @Test
    public void commandAndHashtagAreTokens() {
        PengramTranslatorTokens.Protected p = PengramTranslatorTokens.protect("нажми /start и #новости");
        assertEquals(2, p.tokens.size());
        assertEquals("/start", p.tokens.get(0));
        assertEquals("#новости", p.tokens.get(1));
    }

    @Test
    public void droppedTokenFailsRestore() {
        PengramTranslatorTokens.Protected p = PengramTranslatorTokens.protect("ссылка https://t.me/x тут");
        assertNull(PengramTranslatorTokens.restore("translated without the token", p.tokens));
    }

    @Test
    public void plainTextUnchanged() {
        PengramTranslatorTokens.Protected p = PengramTranslatorTokens.protect("обычный текст без токенов");
        assertTrue(p.tokens.isEmpty());
        assertEquals("обычный текст без токенов", p.text);
        assertEquals("anything", PengramTranslatorTokens.restore("anything", p.tokens));
    }

    @Test
    public void nullAndEmptyAreSafe() {
        assertEquals("", PengramTranslatorTokens.protect(null).text);
        assertEquals("", PengramTranslatorTokens.protect("").text);
        assertNull(PengramTranslatorTokens.restore(null, PengramTranslatorTokens.protect("x").tokens));
    }
}
