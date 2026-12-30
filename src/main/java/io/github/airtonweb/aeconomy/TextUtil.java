package io.github.airtonweb.aeconomy;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class TextUtil {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private static final Map<Character, Character> SMALL_CAPS = Map.ofEntries(
            Map.entry('a', 'ᴀ'), Map.entry('b', 'ʙ'), Map.entry('c', 'ᴄ'), Map.entry('d', 'ᴅ'),
            Map.entry('e', 'ᴇ'), Map.entry('f', 'ꜰ'), Map.entry('g', 'ɢ'), Map.entry('h', 'ʜ'),
            Map.entry('i', 'ɪ'), Map.entry('j', 'ᴊ'), Map.entry('k', 'ᴋ'), Map.entry('l', 'ʟ'),
            Map.entry('m', 'ᴍ'), Map.entry('n', 'ɴ'), Map.entry('o', 'ᴏ'), Map.entry('p', 'ᴘ'),
            Map.entry('q', 'ǫ'), Map.entry('r', 'ʀ'), Map.entry('s', 'ѕ'), Map.entry('t', 'ᴛ'),
            Map.entry('u', 'ᴜ'), Map.entry('v', 'ᴠ'), Map.entry('w', 'ᴡ'), Map.entry('x', 'x'),
            Map.entry('y', 'ʏ'), Map.entry('z', 'ᴢ')
    );

    private static final Pattern HEX_LEGACY = Pattern.compile("(?i)[&§]#([0-9a-f]{6})");
    private static final Pattern LEGACY_CODE = Pattern.compile("(?i)[&§]([0-9a-fk-or])");
    private static final Pattern SKIP_SMALL_CAPS = Pattern.compile(
            "(?i)<(?:/?(?:gradient|color|rainbow|transition|bold|b|italic|i|underlined|u|strikethrough|st|obfuscated|obf|reset|" +
                    "black|dark_blue|dark_green|dark_aqua|dark_red|dark_purple|gold|gray|dark_gray|blue|green|aqua|red|" +
                    "light_purple|yellow|white|#[0-9a-f]{6})(?::[^>]*)?)>" +
                    "|[&§]#[0-9a-f]{6}" +
                    "|[&§][0-9a-fk-or]" +
                    "|%[a-zA-Z0-9_]+%" +
                    "|/[a-zA-Z0-9_-]+"
    );

    private TextUtil() {}

    public static String toSmallCaps(String input) {
        if (input == null || input.isEmpty()) return "";
        StringBuilder out = new StringBuilder(input.length());
        Matcher matcher = SKIP_SMALL_CAPS.matcher(input);
        int last = 0;
        while (matcher.find()) {
            appendSmallCaps(out, input, last, matcher.start());
            out.append(matcher.group());
            last = matcher.end();
        }
        appendSmallCaps(out, input, last, input.length());
        return out.toString();
    }

    public static Component toComponent(String input, boolean smallCaps) {
        if (input == null || input.isEmpty()) return Component.empty();
        String text = smallCaps ? toSmallCaps(input) : input;
        text = legacyToMiniMessage(text);
        return MINI_MESSAGE.deserialize(text).decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private static void appendSmallCaps(StringBuilder out, String src, int start, int end) {
        for (int i = start; i < end; i++) {
            char c = src.charAt(i);
            out.append(SMALL_CAPS.getOrDefault(Character.toLowerCase(c), c));
        }
    }

    private static String legacyToMiniMessage(String input) {
        String text = HEX_LEGACY.matcher(input).replaceAll("<#$1>");
        Matcher matcher = LEGACY_CODE.matcher(text);
        StringBuilder out = new StringBuilder(text.length());
        while (matcher.find()) {
            String replacement = switch (Character.toLowerCase(matcher.group(1).charAt(0))) {
                case '0' -> "<black>";
                case '1' -> "<dark_blue>";
                case '2' -> "<dark_green>";
                case '3' -> "<dark_aqua>";
                case '4' -> "<dark_red>";
                case '5' -> "<dark_purple>";
                case '6' -> "<gold>";
                case '7' -> "<gray>";
                case '8' -> "<dark_gray>";
                case '9' -> "<blue>";
                case 'a' -> "<green>";
                case 'b' -> "<aqua>";
                case 'c' -> "<red>";
                case 'd' -> "<light_purple>";
                case 'e' -> "<yellow>";
                case 'f' -> "<white>";
                case 'k' -> "<obfuscated>";
                case 'l' -> "<bold>";
                case 'm' -> "<strikethrough>";
                case 'n' -> "<underlined>";
                case 'o' -> "<italic>";
                case 'r' -> "<reset>";
                default -> matcher.group();
            };
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
