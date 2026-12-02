package com.harmoni.pos.ai.application.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rejects answers that contain figures not present in the supplied page context.
 *
 * <p>A small local model can invent an amount or count even when told not to.
 * Numbers are the highest-risk part of a restaurant answer, and they are easy to
 * check: every figure in the reply must also appear in the grounding text, after
 * removing thousands separators and currency formatting. Single-digit numbers
 * are ignored because they are usually list markers.</p>
 */
@Slf4j
@Component
public class GroundedAnswerGuard {

    static final String UNVERIFIED = "I can only answer from the data shown on this page, "
            + "and I could not verify that answer. Please check the relevant report or ask "
            + "a narrower question.";

    private static final Pattern NUMBER = Pattern.compile("\\d[\\d.,]*");

    /**
     * @param answer   the model's answer
     * @param grounding the page context and reference the answer may rely on
     * @return the answer when every figure is grounded, otherwise a safe refusal
     */
    public String guard(String answer, String grounding) {
        if (answer == null || answer.isBlank()) {
            return answer;
        }
        String groundingDigits = digits(grounding);
        for (String number : numbers(answer)) {
            String value = digits(number);
            if (value.length() < 2) {
                continue;
            }
            if (!groundingDigits.contains(value)) {
                log.warn("Rejecting ungrounded AI answer: figure {} is not in the page context", number);
                return UNVERIFIED;
            }
        }
        return answer;
    }

    private static List<String> numbers(String text) {
        List<String> found = new ArrayList<>();
        Matcher matcher = NUMBER.matcher(text);
        while (matcher.find()) {
            String token = matcher.group();
            if (!token.isBlank()) {
                found.add(token);
            }
        }
        return found;
    }

    private static String digits(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder digits = new StringBuilder(text.length());
        for (int index = 0; index < text.length(); index++) {
            char value = text.charAt(index);
            if (Character.isDigit(value)) {
                digits.append(value);
            }
        }
        return digits.toString();
    }
}
