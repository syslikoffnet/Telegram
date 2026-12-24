package org.telegram.messenger;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pengram: защита непереводимых токенов перед отправкой текста внешнему
 * переводчику. Ссылки, адреса почты, упоминания, хэштеги, команды бота и
 * куски кода машинный перевод вправе исказить; заменяем их на буквенно-
 * цифровые заглушки без пробелов (такие сервисы обычно не трогают), после
 * перевода возвращаем оригинал на место. Если сервис заглушку потерял —
 * restore() возвращает null, и вызывающий код уходит в повтор без защиты:
 * заглушка в UI недопустима.
 *
 * Класс намеренно без Android-зависимостей: поведение покрыто юнит-тестами.
 */
public final class PengramTranslatorTokens {

    private PengramTranslatorTokens() {
    }

    public static final class Protected {
        public final String text;
        public final ArrayList<String> tokens;

        Protected(String text, ArrayList<String> tokens) {
            this.text = text;
            this.tokens = tokens;
        }
    }

    private static final int MAX_TOKENS = 24;

    // Порядок важен: URL и почта раньше упоминаний, код — отдельным спаном.
    private static final Pattern TOKEN_PATTERN = Pattern.compile(
            "https?://\\S+"
                    + "|www\\.\\S+"
                    + "|[\\w.+-]+@[\\w-]+\\.[\\w.-]+"
                    + "|`[^`\\n]+`"
                    + "|(?<![\\w/])/[a-zA-Z_]\\w*"
                    + "|(?<![\\w])@[a-zA-Z_]\\w*"
                    + "|(?<![\\w])#[\\p{L}_][\\p{L}\\p{N}_]*");

    static String tokenFor(int index) {
        return "PENGRAMTOKEN" + index + "ENDTOKEN";
    }

    /** Заменить токены заглушками; текст без совпадений возвращается как есть. */
    public static Protected protect(String text) {
        final ArrayList<String> tokens = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            return new Protected(text == null ? "" : text, tokens);
        }
        final Matcher matcher = TOKEN_PATTERN.matcher(text);
        final StringBuffer out = new StringBuffer(text.length());
        while (matcher.find() && tokens.size() < MAX_TOKENS) {
            final String token = tokenFor(tokens.size());
            tokens.add(matcher.group());
            matcher.appendReplacement(out, Matcher.quoteReplacement(token));
        }
        if (tokens.isEmpty()) {
            return new Protected(text, tokens);
        }
        matcher.appendTail(out);
        return new Protected(out.toString(), tokens);
    }

    /**
     * Вернуть оригиналы на места. null — если хоть одна заглушка потерялась
     * при переводе (дубль/пропажу не чиним угадыванием).
     */
    public static String restore(String translated, ArrayList<String> tokens) {
        if (translated == null) {
            return null;
        }
        if (tokens == null || tokens.isEmpty()) {
            return translated;
        }
        String result = translated;
        for (int i = 0; i < tokens.size(); i++) {
            final String token = tokenFor(i);
            if (!result.contains(token)) {
                return null;
            }
            result = result.replace(token, tokens.get(i));
        }
        return result;
    }
}
