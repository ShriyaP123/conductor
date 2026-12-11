package com.conductor.core.router;

import java.util.List;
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
