package leasegate.gitgate.app.usage;

import java.util.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/// One tab of one browser profile, driven through cdpgate's `cdpg` command under a keyed identity,
/// so one approval lasts for weeks. Parameters go over stdin.
final class Cdp implements AutoCloseable {

    static final ObjectMapper M = new ObjectMapper();
    final String profile;
    final String tab;

    Cdp(String profile) throws Exception {
        this.profile = profile;
        var grant = run(List.of("approve", "--minutes", "43200"), null, profile);
        var context = grant.path("profiles").path(0).path("contextId").asText();
        if (context.isEmpty()) throw new IllegalStateException("cdpgate gave no profile for " + profile);
        tab = send("Target.createTarget", Map.of("url", "https://github.com/", "browserContextId", context), null).path("targetId").asText();
    }

    JsonNode send(String method, Map<String, ?> params, String target) throws Exception {
        var args = new ArrayList<>(List.of("send", method, "--params-stdin", "--timeout", "40000"));
        if (target != null) args.addAll(List.of("--target", target));
        var reply = run(args, M.writeValueAsString(params), profile);
        if (reply.has("error")) throw new IllegalStateException(reply.path("error").path("message").asText());
        return reply.path("result");
    }

    /// The text of a page once it holds `marker`, or what it holds after 15 seconds.
    String text(String url, String marker) throws Exception {
        send("Page.navigate", Map.of("url", url), tab);
        var js = "new Promise(r=>{let n=0,t=setInterval(()=>{let s=document.body?document.body.innerText:'';"
            + "if(location.pathname.startsWith('/login')||document.title.startsWith('Page not found')||(location.href===" + M.writeValueAsString(url) + "&&s.includes(" + M.writeValueAsString(marker) + "))||++n>60){clearInterval(t);r(s)}},250)})";
        return send("Runtime.evaluate", Map.of("expression", js, "awaitPromise", true, "returnByValue", true), tab)
            .path("result").path("value").asText();
    }

    static JsonNode run(List<String> args, String stdin, String profile) throws Exception {
        var command = new ArrayList<String>();
        command.add("cdpg");
        command.addAll(args);
        command.addAll(List.of("--key", "gitgate-usage", "--app", "gitgate", "--profiles", profile, "--domains", "github.com"));
        var p = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try (var in = p.getOutputStream()) { if (stdin != null) in.write(stdin.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
        var out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        var code = p.waitFor();
        if (code != 0) throw new IllegalStateException(code == 3 ? "cdpgate refused the browser for " + profile : "cdpg failed (" + code + "): is cdpgate running and unlocked?");
        return M.readTree(out);
    }

    @Override public void close() {
        try { send("Target.closeTarget", Map.of("targetId", tab), null); } catch (Exception e) { System.err.println("gitgate: usage tab not closed: " + e.getMessage()); }
    }
}
