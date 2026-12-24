package br.voy.domain.service;

import java.text.Normalizer;
import java.util.Locale;

public final class PlaceNameNormalizer {

    private PlaceNameNormalizer() {}

    public static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String decomposed =
                Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return decomposed.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    public static String matchKey(String name) {
        String normalized = normalize(name);
        if (!normalized.isEmpty()) {
            return normalized;
        }
        return unicodeFold(name);
    }

    public static boolean sameName(String left, String right) {
        String leftKey = matchKey(left);
        String rightKey = matchKey(right);
        if (leftKey.isEmpty() || rightKey.isEmpty()) {
            return false;
        }
        return leftKey.equals(rightKey);
    }

    static String unicodeFold(String name) {
        if (name == null) {
            return "";
        }
        String decomposed =
                Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return decomposed.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    public static double similarity(String left, String right) {
        String normalizedLeft = matchKey(left);
        String normalizedRight = matchKey(right);
        if (normalizedLeft.isEmpty() || normalizedRight.isEmpty()) {
            return 0d;
        }
        int distance = levenshtein(normalizedLeft, normalizedRight);
        int length = Math.max(normalizedLeft.length(), normalizedRight.length());
        if (length == 0) {
            return 1d;
        }
        return 1d - ((double) distance / length);
    }

    private static int levenshtein(String left, String right) {
        int[] previous = new int[right.length() + 1];
        int[] current = new int[right.length() + 1];
        for (int column = 0; column <= right.length(); column++) {
            previous[column] = column;
        }
        for (int row = 1; row <= left.length(); row++) {
            current[0] = row;
            for (int column = 1; column <= right.length(); column++) {
                int cost = left.charAt(row - 1) == right.charAt(column - 1) ? 0 : 1;
                current[column] =
                        Math.min(
                                Math.min(current[column - 1] + 1, previous[column] + 1),
                                previous[column - 1] + cost);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[right.length()];
    }
}
