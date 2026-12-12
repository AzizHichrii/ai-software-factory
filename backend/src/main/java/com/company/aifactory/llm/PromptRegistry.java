package com.company.aifactory.llm;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Versioned prompts loaded from classpath:prompts/{name}.v{N}.txt.
 * A file has a "### SYSTEM" section and a "### USER" section; {{var}} placeholders are filled at call time.
 */
@Component
public class PromptRegistry {

    public record PromptTemplate(String name, String version, String system, String user) {
        public String renderUser(Map<String, String> vars) {
            return render(user, vars);
        }

        public String renderSystem(Map<String, String> vars) {
            return render(system, vars);
        }

        private static String render(String template, Map<String, String> vars) {
            String out = template;
            for (Map.Entry<String, String> e : vars.entrySet()) {
                out = out.replace("{{" + e.getKey() + "}}", e.getValue() == null ? "" : e.getValue());
            }
            return out;
        }
    }

    private static final Pattern FILE = Pattern.compile("([a-z_-]+)\\.v(\\d+)\\.txt");

    private final Map<String, PromptTemplate> latest = new HashMap<>();

    public PromptRegistry() throws IOException {
        Resource[] resources = new PathMatchingResourcePatternResolver().getResources("classpath*:prompts/*.txt");
        Map<String, Integer> versions = new HashMap<>();
        for (Resource r : resources) {
            Matcher m = FILE.matcher(r.getFilename() == null ? "" : r.getFilename());
            if (!m.matches()) continue;
            String name = m.group(1);
            int version = Integer.parseInt(m.group(2));
            if (versions.getOrDefault(name, 0) >= version) continue;
            String text = r.getContentAsString(StandardCharsets.UTF_8);
            int s = text.indexOf("### SYSTEM");
            int u = text.indexOf("### USER");
            if (s < 0 || u < 0 || u < s) throw new IllegalStateException("Prompt " + r.getFilename() + " is malformed");
            latest.put(name, new PromptTemplate(name, "v" + version,
                    text.substring(s + 10, u).trim(), text.substring(u + 8).trim()));
            versions.put(name, version);
        }
    }

    public PromptTemplate get(String name) {
        PromptTemplate t = latest.get(name);
        if (t == null) throw new IllegalArgumentException("Unknown prompt " + name);
        return t;
    }

    public Map<String, String> versions() {
        Map<String, String> out = new HashMap<>();
        latest.forEach((k, v) -> out.put(k, v.version()));
        return out;
    }
}
