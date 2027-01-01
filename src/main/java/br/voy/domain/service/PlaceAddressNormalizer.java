package br.voy.domain.service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class PlaceAddressNormalizer {

    private static final Pattern CEP = Pattern.compile("\\b\\d{5}-?\\d{3}\\b");
    private static final Pattern COMPLEMENT =
            Pattern.compile(
                    "\\b(sala|loja|apto|apartamento|bloco|conjunto|andar)\\s*([a-z0-9]+)\\b");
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
                    "bairro",
                    "vila");
    private static final Set<String> STREET_KINDS =
            Set.of("avenida", "rua", "travessa", "alameda", "rodovia", "estrada", "praca", "largo");
    private static final Set<String> CONNECTORS =
            Set.of("de", "da", "do", "das", "dos", "e", "del");
    private static final Set<String> COMPLEMENT_KINDS =
            Set.of("sala", "loja", "apto", "apartamento", "bloco", "conjunto", "andar");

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
        if (streetKindsConflict(leftParsed.streetKind, rightParsed.streetKind)) {
            return false;
        }
        return streetIdentity(
                leftParsed.streetTokens,
                rightParsed.streetTokens,
                leftParsed.streetKind,
                rightParsed.streetKind);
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
        String door = door(withoutCep, folded);
        Set<String> street = streetTokens(folded, door, complements);
        return new Parsed(door, street, complements, streetKind(street));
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
        if ("estr".equals(token) || "estrada".equals(token)) {
            return "estrada";
        }
        if ("pc".equals(token) || "pca".equals(token) || "praca".equals(token)) {
            return "praca";
        }
        if ("ap".equals(token) || "apto".equals(token) || "apartamento".equals(token)) {
            return "apto";
        }
        if ("dr".equals(token) || "doutor".equals(token)) {
            return "doutor";
        }
        if ("dra".equals(token) || "doutora".equals(token)) {
            return "doutora";
        }
        if ("prof".equals(token) || "professor".equals(token)) {
            return "professor";
        }
        if ("profa".equals(token) || "professora".equals(token)) {
            return "professora";
        }
        if ("pref".equals(token) || "prefeito".equals(token)) {
            return "prefeito";
        }
        if ("prefa".equals(token) || "prefeita".equals(token)) {
            return "prefeita";
        }
        if ("sto".equals(token) || "santo".equals(token)) {
            return "santo";
        }
        if ("sta".equals(token) || "santa".equals(token)) {
            return "santa";
        }
        if ("s".equals(token) || "sao".equals(token)) {
            return "sao";
        }
        return token;
    }

    private static String door(String withoutCep, String folded) {
        int comma = withoutCep.indexOf(',');
        if (comma >= 0 && comma < withoutCep.length() - 1) {
            String afterComma = lastStreetDoor(fold(withoutCep.substring(comma + 1)));
            if (!afterComma.isEmpty()) {
                return afterComma;
            }
        }
        return lastStreetDoor(folded);
    }

    private static String lastStreetDoor(String folded) {
        String[] tokens = folded.split("\\s+");
        String door = "";
        for (int index = 0; index < tokens.length; index++) {
            String token = tokens[index];
            if (!token.chars().allMatch(Character::isDigit)) {
                continue;
            }
            if (index > 0 && COMPLEMENT_KINDS.contains(tokens[index - 1])) {
                continue;
            }
            if (index + 1 < tokens.length && "de".equals(tokens[index + 1])) {
                continue;
            }
            door = token;
        }
        return door;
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
        List<String> beforeDoor = new ArrayList<>();
        for (String token : folded.split("\\s+")) {
            if (token.isEmpty()) {
                continue;
            }
            if (!door.isEmpty() && door.equals(token)) {
                break;
            }
            beforeDoor.add(token);
        }
        for (String token : beforeDoor) {
            if (skip.contains(token)) {
                continue;
            }
            if (token.chars().allMatch(Character::isDigit)) {
                continue;
            }
            tokens.add(token);
        }
        return tokens;
    }

    private static String streetKind(Set<String> tokens) {
        for (String token : tokens) {
            if (STREET_KINDS.contains(token)) {
                return token;
            }
        }
        return "";
    }

    private static boolean streetKindsConflict(String left, String right) {
        return !left.isEmpty() && !right.isEmpty() && !left.equals(right);
    }

    private static boolean streetIdentity(
            Set<String> left, Set<String> right, String leftKind, String rightKind) {
        Set<String> leftCore = core(left);
        Set<String> rightCore = core(right);
        if (leftCore.isEmpty() || !leftCore.equals(rightCore)) {
            return false;
        }
        if (!leftKind.isEmpty() || !rightKind.isEmpty()) {
            return true;
        }
        return leftCore.size() > 1;
    }

    private static Set<String> core(Set<String> tokens) {
        Set<String> core = new LinkedHashSet<>();
        for (String token : tokens) {
            if (STREET_TYPES.contains(token) || CONNECTORS.contains(token)) {
                continue;
            }
            core.add(token);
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
        final String streetKind;

        Parsed(
                String door,
                Set<String> streetTokens,
                Map<String, String> complements,
                String streetKind) {
            this.door = door;
            this.streetTokens = streetTokens;
            this.complements = complements;
            this.streetKind = streetKind;
        }

        static Parsed empty() {
            return new Parsed("", Set.of(), Map.of(), "");
        }
    }
}
