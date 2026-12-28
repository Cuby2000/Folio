package app.folio;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.*;

/** Index over existing sentence positions; never changes bookmarks or recordings. */
final class Chapters {
    static final class Entry {
        final int position;
        final String title;
        Entry(int position, String title) {
            this.position = position;
            this.title = title;
        }
    }

    private static final String ROMAN = "[ivxlcdm]{1,15}";
    private static final String NUMBER = "[0-9]{1,4}";
    private static final int[] ROMAN_VALUES = {1, 5, 10, 50, 100, 500, 1000};
    private static final List<String> ENGLISH = Arrays.asList(
        "", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten");
    private static final List<String> SPANISH = Arrays.asList(
        "", "uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez");
    private static final Pattern EXPLICIT = Pattern.compile(
        "^(chapter|capitulo|chapitre|capitol(?:ul)?|kapitel|capitolo|c\\s*a\\s*p\\.?|"
        + "part(?:e|ie)?|book|libro|livre|section|seccion|sectiunea|abschnitt)\\s+("
        + NUMBER + "|" + ROMAN + "|" + String.join("|", ENGLISH.subList(1, ENGLISH.size()))
        + "|" + String.join("|", SPANISH.subList(1, SPANISH.size()))
        + ")(?=$|[\\s.:)–—-])(.*)$");
    private static final Pattern SPACED_CAP = Pattern.compile(
        "^c\\s*a\\s*p\\.?\\s+([ivxlcdm](?:\\s*[ivxlcdm]){0,14})[.)]?$");
    private static final Pattern NUMBERED_TITLE = Pattern.compile(
        "^(" + NUMBER + "|" + ROMAN + ")([.)]|\\s+[-–—:])?\\s+\\p{Lu}.{1,99}$");
    private static final Pattern VALID_ROMAN = Pattern.compile(
        "m{0,3}(cm|cd|d?c{0,3})(xc|xl|l?x{0,3})(ix|iv|v?i{0,3})");
    private static final Pattern FRONT = Pattern.compile(
        "^(?:introduction|introduccion|introducere|prologue|prologo|prolog|preface|prefacio|prefata|"
        + "epilogue|epilogo|epilog|conclusion|concluzie|afterword|acknowledgments|agradecimientos)"
        + "(?:\\s*[:—–-]\\s*.+)?$");
    private static final Pattern CONTENTS = Pattern.compile(
        "^(?:table of contents|contents|contenido|indice|sommaire|cuprins|inhaltsverzeichnis)\\s*:?$");
    private static final Pattern PAGE_LEADER = Pattern.compile("(?:\\.{2,}|…+|(?:\\.\\s+){2,})\\s*\\d+$");
    private static final Pattern MARKDOWN = Pattern.compile("^#{1,6}\\s+(\\S.*?)(?:\\s+#+)?$");

    private static final class Candidate {
        final Entry entry;
        final String family;
        final int number;
        final boolean weak;

        Candidate(Entry entry, String family, int number, boolean weak) {
            this.entry = entry;
            this.family = family;
            this.number = number;
            this.weak = weak;
        }
    }

    private static String tidy(String s) {
        return s.replaceAll("\\s+", " ").trim();
    }

    private static String normalize(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFKD).replaceAll("\\p{M}+", "")
            .toLowerCase(Locale.ROOT);
    }

    private static int number(String token) {
        if (token.matches(NUMBER)) return Integer.parseInt(token);
        int word = Math.max(ENGLISH.indexOf(token), SPANISH.indexOf(token));
        if (word > 0) return word;
        if (token.isEmpty() || !VALID_ROMAN.matcher(token).matches()) return -1;
        int total = 0, previous = 0;
        for (int i = token.length() - 1; i >= 0; i--) {
            int value = "ivxlcdm".indexOf(token.charAt(i));
            int digit = ROMAN_VALUES[value];
            total += digit < previous ? -digit : digit;
            previous = digit;
        }
        return total;
    }

    private static Candidate classify(String line, int position, boolean standalone) {
        if (line.length() > 170 || PAGE_LEADER.matcher(line).find()) return null;
        String normalized = normalize(line);
        Entry entry = new Entry(position, line);
        Matcher markdown = MARKDOWN.matcher(line);
        if (markdown.matches() && !CONTENTS.matcher(normalize(markdown.group(1))).matches())
            return new Candidate(new Entry(position, markdown.group(1)), "", 0, false);
        if (FRONT.matcher(normalized).matches()) return new Candidate(entry, "", 0, false);

        Matcher spaced = SPACED_CAP.matcher(normalized);
        if (spaced.matches()) {
            int value = number(spaced.group(1).replace(" ", ""));
            if (value > 0) return new Candidate(entry, "chapter", value, false);
        }
        Matcher explicit = EXPLICIT.matcher(normalized);
        if (explicit.matches()) {
            int value = number(explicit.group(2));
            String suffix = explicit.group(3).trim();
            String label = explicit.group(1);
            boolean abbreviated = label.replace(" ", "").matches("cap\\.?");
            boolean hasSeparator = suffix.matches("[:–—-]\\s*\\S.*");
            boolean shortTitle = standalone && suffix.length() <= 65 && !suffix.matches(".*[.!?]$");
            if (value > 0 && (suffix.isEmpty() || suffix.matches("[.)]") ||
                hasSeparator || (!abbreviated && shortTitle))) {
                String family = label.startsWith("part") ? "part"
                    : label.matches("book|libro|livre") ? "book"
                    : label.matches("section|seccion|sectiunea|abschnitt") ? "section" : "chapter";
                return new Candidate(entry, family, value, false);
            }
        }

        if (!standalone) return null;
        // Bare Arabic numbers are indistinguishable from page numbers in text.
        String roman = normalize(line.replaceFirst("[.)]$", ""));
        if (line.equals(line.toUpperCase(Locale.ROOT)) && roman.matches(ROMAN)) {
            int value = number(roman);
            if (value > 0) return new Candidate(entry, "bare roman", value, true);
        }
        Matcher titled = NUMBERED_TITLE.matcher(line);
        if (titled.matches() && !line.matches(".*[.!?]$")) {
            String token = titled.group(1);
            int value = number(normalize(token));
            if (value > 0 && (token.matches(NUMBER) || token.equals(token.toUpperCase(Locale.ROOT))))
                return new Candidate(entry, "numbered title", value, true);
        }
        return null;
    }

    static List<Entry> scan(String raw, List<String> passages) {
        if (passages.isEmpty()) return Collections.emptyList();
        List<Candidate> candidates = new ArrayList<>();
        int position = 0, contents = -1;
        for (String block : raw.replace("\r", "").split("\\n\\s*\\n")) {
            String flattened = tidy(block);
            if (flattened.isEmpty()) continue;
            String[] rows = block.split("\\n");
            int start = 0, end = 0;
            for (String row : rows) {
                String line = tidy(row);
                if (line.isEmpty()) continue;
                // Locate the physical line in the same flattened text used by Passages.
                // Matching in order avoids jumping to an earlier mention of the heading.
                while (end <= start && position < passages.size()) {
                    String passage = passages.get(position++);
                    int match = flattened.indexOf(passage, end);
                    if (match < 0) break;
                    end = match + passage.length();
                }
                if (end <= start) return Collections.emptyList();
                Candidate candidate = classify(line, position - 1, flattened.equals(line));
                if (candidate != null) candidates.add(candidate);
                if (position <= 80 && CONTENTS.matcher(normalize(line.replaceFirst("^#{1,6}\\s+", ""))).matches())
                    contents = position - 1;
                start += line.length() + 1;
            }
            // The final physical line can contain several sentences.
            while (end < flattened.length() && position < passages.size()) {
                String passage = passages.get(position++);
                int match = flattened.indexOf(passage, end);
                if (match < 0) return Collections.emptyList();
                end = match + passage.length();
            }
        }
        return select(candidates, contents);
    }

    private static List<Entry> select(List<Candidate> candidates, int contents) {
        Set<String> seen = new HashSet<>();
        Set<Candidate> indexCopies = new HashSet<>();
        if (contents >= 0) {
            for (int i = candidates.size() - 1; i >= 0; i--) {
                Candidate current = candidates.get(i);
                if (current.entry.position < contents) break;
                String key = current.weak || current.family.isEmpty()
                    ? normalize(current.entry.title) : current.family + ":" + current.number;
                if (!seen.add(key) && current.entry.position - contents <= 35) indexCopies.add(current);
            }
        }
        candidates.removeAll(indexCopies);
        long explicit = candidates.stream().filter(c -> c.family.equals("chapter")).count();
        Set<Candidate> supported = new HashSet<>();
        Map<String, Candidate> previousWeak = new HashMap<>();
        for (Candidate current : candidates) {
            if (!current.weak) continue;
            Candidate previous = previousWeak.put(current.family, current);
            if (previous != null && current.number == previous.number + 1 &&
                current.entry.position - previous.entry.position >= 2) {
                supported.add(previous);
                supported.add(current);
            }
        }
        List<Entry> result = new ArrayList<>();
        Map<String, Integer> lastNumber = new HashMap<>();
        for (Candidate current : candidates) {
            if (current.weak && (explicit >= 2 || !supported.contains(current))) continue;
            if (!result.isEmpty() && result.get(result.size() - 1).position == current.entry.position) continue;
            if (!current.family.isEmpty()) {
                Integer previous = lastNumber.put(current.family, current.number);
                if (previous != null && previous == current.number) continue;
                if (current.family.equals("part") || current.family.equals("book")) lastNumber.remove("chapter");
            }
            result.add(current.entry);
        }
        return Collections.unmodifiableList(result);
    }
}
