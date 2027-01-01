import { spawn } from "node:child_process";

const FORBIDDEN_PYTHON = [
  /\bimport\s+(os|sys|subprocess|socket|shutil|pathlib|urllib|http|ctypes|signal)\b/,
  /\bfrom\s+(os|sys|subprocess|socket|shutil|pathlib|urllib|http|ctypes|signal)\b/,
  /\b(__import__|open|exec|eval|compile|globals|locals)\s*\(/,
];

/**
 * Runs untrusted educational Python snippets with strict static checks,
 * isolated env (`-I`), short wall-clock timeout, and output capping.
 * For multi-tenant internet-facing production, run this service inside
 * a non-root container with seccomp/gVisor/Firecracker isolation.
 */
export async function runCodeTests({ language, code, functionName, testCases = [] }, timeoutMs = 2500) {
  const start = Date.now();
  const lang = String(language || "python").toLowerCase();
  if (lang !== "python") {
    return {
      ok: false,
      unsupported: true,
      stdout: "",
      error: `Runtime '${lang}' is not enabled on this host. Configure an isolated container runner (e.g., gVisor/Firecracker sandbox) to execute ${lang} safely.`,
      results: [],
      runtimeMs: Date.now() - start,
    };
  }
  if (typeof code !== "string" || code.length === 0 || code.length > 12000) {
    return { ok: false, stdout: "", error: "Code must be between 1 and 12,000 characters.", results: [], runtimeMs: Date.now() - start };
  }
  if (FORBIDDEN_PYTHON.some((re) => re.test(code))) {
    return { ok: false, stdout: "", error: "Restricted import or builtin blocked by sandbox policy.", results: [], runtimeMs: Date.now() - start };
  }
  if (!/^[A-Za-z_][A-Za-z0-9_]*$/.test(String(functionName || ""))) {
    return { ok: false, stdout: "", error: "Invalid function name.", results: [], runtimeMs: Date.now() - start };
  }

  const payload = JSON.stringify({ code, functionName, testCases });
  const harness = `
import ast, io, json, contextlib, sys
data = json.loads(sys.stdin.read())
USER_CODE = data["code"]
FUNC_NAME = data["functionName"]
TESTS = data["testCases"]
buf = io.StringIO()
ns = {}
try:
    with contextlib.redirect_stdout(buf):
        exec(compile(USER_CODE, "<solution>", "exec"), ns)
    fn = ns.get(FUNC_NAME)
    if not callable(fn):
        print(json.dumps({"ok": False, "stdout": buf.getvalue()[:2000], "error": f"Function '{FUNC_NAME}' not defined.", "results": []}))
    else:
        results = []
        for tc in TESTS:
            try:
                args = [ast.literal_eval(a) for a in tc.get("args", [])]
                expected = ast.literal_eval(tc.get("expected", "None"))
                with contextlib.redirect_stdout(buf):
                    actual = fn(*args)
                passed = actual == expected
                results.append({"label": tc.get("label", "Case"), "passed": bool(passed), "actual": repr(actual), "expected": repr(expected)})
            except Exception as exc:
                results.append({"label": tc.get("label", "Case"), "passed": False, "actual": "Error", "expected": str(tc.get("expected", "")), "error": str(exc)})
        ok = all(r["passed"] for r in results) if results else True
        print(json.dumps({"ok": ok, "stdout": buf.getvalue()[:2000], "error": None, "results": results}))
except Exception as exc:
    print(json.dumps({"ok": False, "stdout": buf.getvalue()[:2000], "error": str(exc), "results": []}))
`;

  const childEnv = {
    PATH: process.env.PATH || "/usr/local/bin:/usr/bin:/bin",
  };
  if (process.env.LD_LIBRARY_PATH) childEnv.LD_LIBRARY_PATH = process.env.LD_LIBRARY_PATH;

  return await new Promise((resolve) => {
    const child = spawn("python3", ["-I", "-c", harness], {
      env: childEnv,
      stdio: ["pipe", "pipe", "pipe"],
    });
    let out = "";
    let err = "";
    let killed = false;

    child.stdin.write(payload);
    child.stdin.end();

    const timer = setTimeout(() => {
      killed = true;
      child.kill("SIGKILL");
    }, timeoutMs);

    child.stdout.on("data", (chunk) => {
      if (out.length < 32768) out += chunk.toString();
    });
    child.stderr.on("data", (chunk) => {
      if (err.length < 8192) err += chunk.toString();
    });
    child.on("error", (e) => {
      clearTimeout(timer);
      resolve({ ok: false, stdout: "", error: `Runner unavailable: ${e.message}`, results: [], runtimeMs: Date.now() - start });
    });
    child.on("close", () => {
      clearTimeout(timer);
      if (killed) {
        resolve({ ok: false, stdout: "", error: `Execution timed out after ${timeoutMs} ms.`, results: [], runtimeMs: Date.now() - start });
        return;
      }
      try {
        const parsed = JSON.parse(out.trim().split("\n").pop() || "{}");
        resolve({ ...parsed, runtimeMs: Date.now() - start });
      } catch {
        resolve({ ok: false, stdout: "", error: err.trim() || out.trim() || "Runner failed to parse output.", results: [], runtimeMs: Date.now() - start });
      }
    });
  });
}
