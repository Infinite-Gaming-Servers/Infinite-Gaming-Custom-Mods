package com.infinitecommunications.bridge.util;

import java.util.regex.Pattern;

import net.dv8tion.jda.api.utils.MarkdownSanitizer;

/** Nettoyage des textes qui circulent entre Minecraft et Discord. */
public final class Text {

    private static final Pattern SECTION_CODES = Pattern.compile("§[0-9a-fk-orA-FK-OR]?");
    private static final Pattern AMPERSAND_CODES = Pattern.compile("&([0-9a-fk-orA-FK-OR])");
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\n]]");
    /** @everyone, @here, &lt;@id&gt;, &lt;@!id&gt;, &lt;@&amp;id&gt; : une espace de largeur nulle est glissee apres le @. */
    private static final Pattern MENTIONS = Pattern.compile("@(?=everyone|here|[0-9&!])");
    private static final String ZERO_WIDTH_SPACE = "​";

    private static final Pattern MINI_MESSAGE_TAGS = Pattern.compile(
            "(?i)</?(?:!?)(?:black|dark_blue|dark_green|dark_aqua|dark_red|dark_purple|gold|gray|grey"
                    + "|dark_gr[ae]y|blue|green|aqua|red|light_purple|yellow|white|#[0-9a-f]{6}"
                    + "|color|colour|c|gradient|rainbow|transition|pride|shadow|shadow_color"
                    + "|bold|b|italic|i|em|underlined|u|strikethrough|st|obfuscated|obf|reset)"
                    + "(?::[^<>]*)?/?>");

    /** Removes MiniMessage formatting tags from trusted rank metadata. */
    public static String stripMiniMessage(String text) {
        return MINI_MESSAGE_TAGS.matcher(text).replaceAll("");
    }

    /** Discord announcements never need a Minecraft component or a running game renderer. */
    public static String announcementForDiscord(String message) {
        String plain = stripMiniMessage(message);
        return forDiscord(plain.replaceAll("(?i)[&§](?:#[0-9a-f]{6}|x(?:[&§][0-9a-f]){6})", ""));
    }

    private Text() {
    }

    /** Convertit les codes &x d'un texte de configuration en codes §x. */
    public static String colorize(String configText) {
        return AMPERSAND_CODES.matcher(configText).replaceAll("§$1");
    }

    /** Retire toute mise en forme Minecraft (§ et &) et les caracteres de controle. */
    public static String stripFormatting(String text) {
        if (text == null) {
            return "";
        }
        String out = SECTION_CODES.matcher(text).replaceAll("");
        out = AMPERSAND_CODES.matcher(out).replaceAll("");
        return CONTROL_CHARS.matcher(out).replaceAll("");
    }

    /** Texte venant de Discord, rendu sur pour le chat Minecraft : pas de codes couleur, une ligne, longueur limitee. */
    public static String forMinecraft(String text, int maxLength) {
        String out = stripFormatting(text).replace('\n', ' ').trim();
        if (out.length() > maxLength) {
            out = out.substring(0, maxLength - 1) + "…";
        }
        return out;
    }

    /**
     * Texte venant de Minecraft, rendu sur pour Discord : sans markdown, sans mise en forme Minecraft
     * et sans mention active.
     */
    public static String forDiscord(String text) {
        return neutralizeMentions(MarkdownSanitizer.escape(stripFormatting(text)));
    }

    /**
     * Desamorce les mentions. Le bot envoie deja ses messages avec allowed_mentions vide (rien ne peut
     * notifier), mais on casse aussi le texte : un joueur ne doit pas pouvoir afficher un faux
     * "@everyone" credible dans le salon.
     */
    public static String neutralizeMentions(String text) {
        return MENTIONS.matcher(text).replaceAll("@" + ZERO_WIDTH_SPACE);
    }

    /**
     * Pseudo reel derriere un nom d'affichage, qui peut porter un grade ("[Owner]  Dev") : le nom connu qu'il contient
     * (le plus long s'il y en a plusieurs), sinon son dernier mot s'il a la forme d'un pseudo, sinon le nom tel quel.
     */
    public static String playerName(String display, Iterable<String> known) {
        String clean = stripFormatting(display).trim();
        String found = knownNameIn(clean, known);
        if (!found.isEmpty()) {
            return found;
        }
        String last = clean.substring(clean.lastIndexOf(' ') + 1);
        return last.matches("[A-Za-z0-9_]{1,16}") ? last : clean;
    }

    /** Le nom connu present dans le texte comme mot entier (le plus long s'il y en a plusieurs), ou vide. */
    public static String knownNameIn(String text, Iterable<String> known) {
        String found = "";
        for (String name : known) {
            if (name.length() > found.length() && containsWord(text, name)) {
                found = name;
            }
        }
        return found;
    }

    /** {@code word} present dans {@code text}, sans lettre, chiffre ni "_" colle de part et d'autre. */
    private static boolean containsWord(String text, String word) {
        for (int i = text.indexOf(word); i >= 0; i = text.indexOf(word, i + 1)) {
            int end = i + word.length();
            if ((i == 0 || !isNameChar(text.charAt(i - 1))) && (end == text.length() || !isNameChar(text.charAt(end)))) {
                return true;
            }
        }
        return false;
    }

    // Stacked metadata can itself contain two copies of the same complete label.
    public static String singleRank(String rank) {
        int middle = rank.length() / 2;
        if (middle > 0 && (rank.length() & 1) == 1 && rank.charAt(middle) == ' '
                && rank.regionMatches(0, rank, middle + 1, middle)) {
            return rank.substring(0, middle);
        }
        return rank;
    }

    /** Remove only decorations the selected format will supply, never text inside the nickname. */
    public static String withoutRankEdges(String name, String prefix, String suffix) {
        String label = name.strip();
        while (hasRankEdge(label, prefix, true)) {
            label = label.substring(prefix.length()).stripLeading();
        }
        while (hasRankEdge(label, suffix, false)) {
            label = label.substring(0, label.length() - suffix.length()).stripTrailing();
        }
        return label.isEmpty() ? name : label;
    }

    /** Match whole rank labels at the edges. A rank of "Mod" does not match "Modern". */
    public static boolean hasRankEdge(String name, String rank, boolean prefix) {
        if (rank.isEmpty() || name.length() <= rank.length()) return false;
        if (!(prefix ? name.startsWith(rank) : name.endsWith(rank))) return false;
        int edge = prefix ? rank.length() - 1 : 0;
        int adjacent = prefix ? rank.length() : name.length() - rank.length() - 1;
        return !isNameChar(rank.charAt(edge)) || !isNameChar(name.charAt(adjacent));
    }

    private static boolean isNameChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_';
    }

    /** Remplace les variables {cle} ; args = cle1, valeur1, cle2, valeur2... */
    public static String fill(String template, Object... args) {
        String out = template;
        for (int i = 0; i + 1 < args.length; i += 2) {
            out = out.replace("{" + args[i] + "}", String.valueOf(args[i + 1]));
        }
        return out;
    }
}
