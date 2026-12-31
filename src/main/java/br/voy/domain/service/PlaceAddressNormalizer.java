package br.voy.domain.service;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PlaceAddressNormalizer {

    private static final Pattern CEP = Pattern.compile("\\b\\d{5}-?\\d{3}\\b");
    private static final Pattern DOOR =
            Pattern.compile("(?:^|\\s|,)(?:n[o.]?\\s*)?(\\d{1,6})(?:\\s|$|,|-)");
    private static final Pattern COMPLEMENT =
            Pattern.compile("\\b(sala|loja|apto|apartamento|bloco)\\s*([a-z0-9]+)\\b");
    private static final Set<String> STREET_TYPES =
            Set.of(
                    "avenida",
                    "rua",
                    "travessa",
                    "alameda",
                    "rodovia",
                    "estrada",
                    "praca",
                    "largo",
                    "centro",
                    "bairro");
    private static final Set<String> UF =
            Set.of(
                    "ac", "al", "ap", "am", "ba", "ce", "df", "es", "go", "ma", "mt", "ms", "mg",
                    "pa", "pb", "pr", "pe", "pi", "rj", "rn", "rs", "ro", "rr", "sc", "sp", "se",
                    "to");

    private PlaceAddressNormalizer() {}

    public static boolean sameStreetAndDoor(String left, String right) {
        Parsed leftParsed = parse(left);
        Parsed rightParsed = parse(right);
        if (leftParsed.door.isEmpty() || rightParsed.door.isEmpty()) {
            return false;
        }
        if (!leftParsed.door.equals(rightParsed.door)) {
            return false;
        }
        if (complementsConflict(leftParsed.complements, rightParsed.complements)) {
            return false;
        }
        return streetOverlap(leftParsed.streetTokens, rightParsed.streetTokens);
    }

    public static String doorNumber(String address) {
        return parse(address).door;
    }

    static Parsed parse(String address) {
        if (address == null || address.isBlank()) {
            return Parsed.empty();
        }
        String withoutCep = CEP.matcher(address).replaceAll(" ");
        String folded = fold(withoutCep);
        Map<String, String> complements = complements(folded);
        String door = door(folded);
        Set<String> street = streetTokens(folded, door, complements);
        return new Parsed(door, street, complements);
    }

    private static String fold(String address) {
        String decomposed =
                Normalizer.normalize(address, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String lowered = decomposed.toLowerCase(Locale.ROOT).replace('º', ' ').replace('°', ' ');
        String spaced = lowered.replaceAll("[^a-z0-9]+", " ").trim();
        StringBuilder expanded = new StringBuilder();
        for (String token : spaced.split("\\s+")) {
            if (token.isEmpty()) {
                continue;
            }
            if (expanded.length() > 0) {
                expanded.append(' ');
            }
            expanded.append(expand(token));
        }
        return expanded.toString();
    }

    private static String expand(String token) {
        if ("av".equals(token) || "avenida".equals(token)) {
            return "avenida";
        }
        if ("r".equals(token) || "rua".equals(token)) {
            return "rua";
        }
        if ("tv".equals(token) || "travessa".equals(token)) {
            return "travessa";
        }
        if ("al".equals(token) || "alameda".equals(token)) {
            return "alameda";
        }
        if ("rod".equals(token) || "rodovia".equals(token)) {
            return "rodovia";
        }
        if ("ap".equals(token) || "apto".equals(token) || "apartamento".equals(token)) {
            return "apto";
        }
        return token;
    }

    private static String door(String folded) {
        Matcher matcher = DOOR.matcher(" " + folded + " ");
        if (matcher.find()) {
            return matcher.group(1);
        }
        return "";
    }

    private static Map<String, String> complements(String folded) {
        Map<String, String> found = new LinkedHashMap<>();
        Matcher matcher = COMPLEMENT.matcher(folded);
        while (matcher.find()) {
            String kind = matcher.group(1);
            if ("apartamento".equals(kind)) {
                kind = "apto";
            }
            found.put(kind, matcher.group(2));
        }
        return found;
    }

    private static Set<String> streetTokens(
            String folded, String door, Map<String, String> complements) {
        Set<String> tokens = new LinkedHashSet<>();
        Set<String> skip = new LinkedHashSet<>(complements.keySet());
        skip.addAll(complements.values());
        if (!door.isEmpty()) {
            skip.add(door);
        }
        for (String token : folded.split("\\s+")) {
            if (token.isEmpty() || skip.contains(token) || UF.contains(token)) {
                continue;
            }
            if (token.chars().allMatch(Character::isDigit)) {
                continue;
            }
            tokens.add(token);
        }
        return tokens;
    }

    private static boolean streetOverlap(Set<String> left, Set<String> right) {
        Set<String> leftCore = core(left);
        Set<String> rightCore = core(right);
        if (leftCore.isEmpty() || rightCore.isEmpty()) {
            return false;
        }
        for (String token : leftCore) {
            if (rightCore.contains(token)) {
                return true;
            }
        }
        return false;
    }

    private static Set<String> core(Set<String> tokens) {
        Set<String> core = new LinkedHashSet<>();
        for (String token : tokens) {
            if (token.length() >= 4 && !STREET_TYPES.contains(token)) {
                core.add(token);
            }
        }
        return core;
    }

    private static boolean complementsConflict(
            Map<String, String> left, Map<String, String> right) {
        for (Map.Entry<String, String> entry : left.entrySet()) {
            String other = right.get(entry.getKey());
            if (other != null && !other.equals(entry.getValue())) {
                return true;
            }
        }
        return false;
    }

    static final class Parsed {
        final String door;
        final Set<String> streetTokens;
        final Map<String, String> complements;

        Parsed(String door, Set<String> streetTokens, Map<String, String> complements) {
            this.door = door;
            this.streetTokens = streetTokens;
            this.complements = complements;
        }

        static Parsed empty() {
            return new Parsed("", Set.of(), Map.of());
        }
    }
}
