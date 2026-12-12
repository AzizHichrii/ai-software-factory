"""Deterministic static checks on generated code (used by the Review Agent)."""
import re

SECRET = re.compile(
    r"""(?i)\b(password|passwd|secret|api[_-]?key|access[_-]?token|private[_-]?key)\b\s*[:=]\s*["']?([^"'\s$\{][^"'\s]{5,})""")
AWS_KEY = re.compile(r"AKIA[0-9A-Z]{16}")
PEM = re.compile(r"-----BEGIN (RSA |EC )?PRIVATE KEY-----")
CORS_ANY = re.compile(r"""allowedOrigins\(\s*"\*"\s*\)|Access-Control-Allow-Origin["']?\s*[:,]\s*["']\*""")
SQL_CONCAT = re.compile(r"""(createNativeQuery|createQuery|@Query)\s*\(\s*(value\s*=\s*)?"[^"]*"\s*\+""")
EMPTY_CATCH = re.compile(r"catch\s*\([^)]*\)\s*\{\s*\}")
SYSOUT = re.compile(r"System\.(out|err)\.print|\.printStackTrace\(\)")
CONSOLE = re.compile(r"console\.log\(")
INNER_HTML = re.compile(r"\[innerHTML\]|\.innerHTML\s*=|bypassSecurityTrust")
HTTP_URL = re.compile(r"""["'`]https?://(?!localhost|127\.0\.0\.1)[^"'`]+["'`]""")
TODO = re.compile(r"\b(TODO|FIXME|XXX)\b")


def _line(text: str, pos: int) -> int:
    return text.count("\n", 0, pos) + 1


def analyze(files: dict[str, str]) -> dict:
    findings: list[dict] = []
    metrics = {"files": 0, "lines": 0, "javaFiles": 0, "tsFiles": 0, "testFiles": 0}

    def add(severity: str, rule: str, path: str, text: str, match: re.Match | None, message: str) -> None:
        findings.append({"severity": severity, "rule": rule, "path": path,
                         "line": _line(text, match.start()) if match else None, "message": message})

    for path, text in files.items():
        metrics["files"] += 1
        metrics["lines"] += text.count("\n") + 1
        is_java = path.endswith(".java")
        is_ts = path.endswith(".ts")
        is_test = "/src/test/" in path or path.endswith(".spec.ts")
        metrics["javaFiles"] += int(is_java)
        metrics["tsFiles"] += int(is_ts)
        metrics["testFiles"] += int(is_test)

        if not is_test:
            for m in SECRET.finditer(text):
                value = m.group(2)
                if value.lower() in {"null", "none", "true", "false"} or value.startswith("${"):
                    continue
                add("CRITICAL", "hardcoded-secret", path, text, m, "Possible hard-coded secret; use an environment variable")
        for regex, rule, message in ((AWS_KEY, "cloud-key", "Cloud access key in source"),
                                     (PEM, "private-key", "Private key in source")):
            m = regex.search(text)
            if m:
                add("CRITICAL", rule, path, text, m, message)
        m = CORS_ANY.search(text)
        if m:
            add("MAJOR", "cors-wildcard", path, text, m, "CORS allows any origin")
        if is_java:
            m = SQL_CONCAT.search(text)
            if m:
                add("MAJOR", "sql-concatenation", path, text, m, "SQL built by string concatenation (injection risk)")
            m = EMPTY_CATCH.search(text)
            if m:
                add("WARNING", "empty-catch", path, text, m, "Exception silently ignored")
            if not is_test:
                m = SYSOUT.search(text)
                if m:
                    add("WARNING", "console-output", path, text, m, "Use a logger instead of System.out / printStackTrace")
        if is_ts and not is_test:
            m = CONSOLE.search(text)
            if m:
                add("WARNING", "console-log", path, text, m, "console.log left in production code")
            m = INNER_HTML.search(text)
            if m:
                add("MAJOR", "unsafe-html", path, text, m, "Raw HTML binding (XSS risk)")
            if "/environments/" not in path:
                m = HTTP_URL.search(text)
                if m:
                    add("WARNING", "hardcoded-url", path, text, m, "Hard-coded URL; use the environment configuration")
        m = TODO.search(text)
        if m:
            add("INFO", "todo", path, text, m, "Unfinished work marker")
        if text.count("\n") > 600:
            add("WARNING", "large-file", path, text, None, "File longer than 600 lines")
    return {"findings": findings, "metrics": metrics}
