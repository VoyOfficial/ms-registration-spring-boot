package br.voy.domain.service;

import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class ChainPlaceDetector {

    static final String DEFAULT_TOKENS =
            "mcdonald,mcdonalds,mequi,burger king,bk,starbucks,subway,kfc,habib,giraffas,bobs,pizza hut,dominos,hard rock";

    private final List<String> tokens;

    public ChainPlaceDetector() {
        this(DEFAULT_TOKENS);
    }

    @Autowired
    public ChainPlaceDetector(
            @Value("${voy.places.ranking.chain-name-tokens:" + DEFAULT_TOKENS + "}")
                    String rawTokens) {
        this.tokens = parse(rawTokens);
    }

    public boolean isChain(String name) {
        String normalized = PlaceNameNormalizer.normalize(name);
        if (normalized.isEmpty() || tokens.isEmpty()) {
            return false;
        }
        String[] words = normalized.split(" ");
        String compact = normalized.replace(" ", "");
        for (String token : tokens) {
            if (matches(words, compact, token)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matches(String[] words, String compact, String token) {
        String normalizedToken = PlaceNameNormalizer.normalize(token);
        if (normalizedToken.isEmpty()) {
            return false;
        }
        String[] tokenWords = normalizedToken.split(" ");
        if (tokenWords.length > 1) {
            return containsSequence(words, tokenWords);
        }
        String word = tokenWords[0];
        for (String candidate : words) {
            if (candidate.equals(word)) {
                return true;
            }
        }
        String compactToken = word.replace(" ", "");
        if (compactToken.length() >= 4 && compact.contains(compactToken)) {
            return true;
        }
        return compactToken.length() >= 4 && compact.equals(compactToken);
    }

    private static boolean containsSequence(String[] words, String[] tokenWords) {
        if (tokenWords.length == 0 || words.length < tokenWords.length) {
            return false;
        }
        for (int index = 0; index <= words.length - tokenWords.length; index++) {
            boolean match = true;
            for (int offset = 0; offset < tokenWords.length; offset++) {
                if (!words[index + offset].equals(tokenWords[offset])) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return true;
            }
        }
        return false;
    }

    private static List<String> parse(String rawTokens) {
        List<String> parsed = new ArrayList<>();
        if (rawTokens == null || rawTokens.isBlank()) {
            return parsed;
        }
        for (String part : rawTokens.split(",")) {
            String token = part.trim();
            if (!token.isEmpty()) {
                parsed.add(token);
            }
        }
        return parsed;
    }
}
