package com.company.aifactory.agent.code_generation;

import java.util.Map;

/**
 * Minimal template rendering for the deterministic generators. Placeholders use @@name@@ so they never
 * clash with Spring ${...} properties or Angular {{...}} interpolation in the generated files.
 */
final class Tpl {

    private Tpl() {}

    static String render(String template, Map<String, String> vars) {
        String out = template;
        for (Map.Entry<String, String> e : vars.entrySet()) {
            out = out.replace("@@" + e.getKey() + "@@", e.getValue());
        }
        int i = out.indexOf("@@");
        if (i >= 0) {
            throw new IllegalStateException("Unresolved placeholder near: " + out.substring(i, Math.min(out.length(), i + 40)));
        }
        return out;
    }
}
