package com.conductor.core.router;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Routes by looking for telltale words in the request. Rules are checked in order and the
 * first match wins; a request that matches nothing is treated as a research question.
 */
public class KeywordRouter implements TaskRouter {

    private record Rule(String agent, String description, List<String> keywords) {}

    private static final List<Rule> RULES = List.of(
        new Rule("translator", "a translation request",
            List.of("translat", "into spanish", "in spanish", "into french", "in french",
                    "into german", "in german", "into hindi", "in hindi")),
        new Rule("summarizer", "a summarizing request",
            List.of("summar", "tl;dr", "tldr", "shorten", "key points", "condense", "in a nutshell")),
        new Rule("reviewer", "a review request",
            List.of("review", "critique", "proofread", "find bugs", "find problems", "check my", "check this")),
        new Rule("planner", "a planning request",
            List.of("plan", "roadmap", "steps to", "break down", "break this down", "schedule",
                    "timeline", "strategy", "milestones", "outline")),
        new Rule("coder", "a coding request",
            List.of("code", "coding", "write a program", "a program that", "function", "script", "implement",
                    "algorithm", "debug", "java", "python", "typescript", "c++", "sql query", "regex",
                    "snippet", "method", "class "))
    );

    /** Words that split one request into steps: "research X, then write the code for it". */
    private static final Pattern STEP_SPLIT = Pattern.compile(
            "\\b(?:and then|then|after that|afterwards|next|finally)\\b|;", Pattern.CASE_INSENSITIVE);
    /** "and" only splits a request when each side clearly asks for a different kind of work. */
    private static final Pattern AND = Pattern.compile("\\band\\b", Pattern.CASE_INSENSITIVE);
    private static final List<String> RESEARCH_WORDS = List.of("research", "explain", "compare", "what is", "what are", "how does", "why ");
    static final int MAX_STEPS = 3;

    @Override
    public List<Route> routeAll(String request) {
        if (request == null) return List.of(route(request));
        List<Route> steps = new ArrayList<>();
        for (String chunk : STEP_SPLIT.split(request)) {
            for (String part : splitOnAnd(chunk)) {
                if (part.isBlank()) continue;
                Route r = route(part);
                if (steps.isEmpty() || !steps.get(steps.size() - 1).agent().equals(r.agent())) {
                    steps.add(new Route(r.agent(), r.reason(), part.trim()));
                }
            }
        }
        if (steps.size() < 2) return List.of(route(request));        // one step: behave exactly as before
        return steps.size() > MAX_STEPS ? steps.subList(0, MAX_STEPS) : steps;
    }

    /** "Summarize this and write code" becomes two parts; "Compare SQL and NoSQL" stays one. */
    private List<String> splitOnAnd(String text) {
        Matcher m = AND.matcher(text);
        while (m.find()) {
            String left = text.substring(0, m.start());
            String right = text.substring(m.end());
            Optional<String> a = clearAgent(left);
            Optional<String> b = clearAgent(right);
            if (a.isPresent() && b.isPresent() && !a.get().equals(b.get())) {
                List<String> parts = new ArrayList<>();
                parts.add(left);
                parts.addAll(splitOnAnd(right));
                return parts;
            }
        }
        return List.of(text);
    }

    /** The agent a piece of text clearly asks for, or empty when it has no telltale word. */
    private Optional<String> clearAgent(String text) {
        String t = text.toLowerCase();
        for (Rule rule : RULES) {
            for (String k : rule.keywords()) {
                if (Pattern.compile("\\b" + Pattern.quote(k)).matcher(t).find()) return Optional.of(rule.agent());
            }
        }
        for (String k : RESEARCH_WORDS) {
            if (Pattern.compile("\\b" + Pattern.quote(k)).matcher(t).find()) return Optional.of("researcher");
        }
        return Optional.empty();
    }

    @Override
    public Route route(String request) {
        String text = request == null ? "" : request.toLowerCase();
        for (Rule rule : RULES) {
            for (String keyword : rule.keywords()) {
                if (Pattern.compile("\\b" + Pattern.quote(keyword)).matcher(text).find()) {
                    return new Route(rule.agent(),
                            "Detected " + rule.description() + " (matched \"" + keyword.trim() + "\")");
                }
            }
        }
        return new Route("researcher", "Detected a general question, so it is treated as research");
    }
}
