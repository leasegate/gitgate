package leasegate.gitgate.app.usage;

import java.nio.charset.StandardCharsets;
import java.util.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/// One tab on github.com in one browser profile, driven through cdpgate's `cdpg` command under a
/// keyed identity, so one approval lasts for weeks. Parameters go over stdin.
final class Cdp implements AutoCloseable {

    static final ObjectMapper M = new ObjectMapper();
    final String profile;
    final String tab;

    Cdp(String profile) throws Exception {
        this.profile = profile;
        var grant = run(List.of("approve", "--minutes", "43200"), null, profile);
        var context = grant.path("profiles").path(0).path("contextId").asText();
        if (context.isEmpty()) throw new IllegalStateException("cdpgate gave no profile for " + profile);
        tab = send("Target.createTarget", Map.of("url", "https://github.com/robots.txt", "browserContextId", context, "background", true), null).path("targetId").asText();
        evaluate("new Promise(r=>{let t=setInterval(()=>{if(location.host==='github.com'&&document.readyState==='complete'){clearInterval(t);r(1)}},100)})");
    }

    JsonNode send(String method, Map<String, ?> params, String target) throws Exception {
        var args = new ArrayList<>(List.of("send", method, "--params-stdin", "--timeout", "40000"));
        if (target != null) args.addAll(List.of("--target", target));
        var reply = run(args, M.writeValueAsString(params), profile);
        if (reply.has("error")) throw new IllegalStateException(reply.path("error").path("message").asText());
        return reply.path("result");
    }

    JsonNode evaluate(String js) throws Exception {
        return send("Runtime.evaluate", Map.of("expression", js, "awaitPromise", true, "returnByValue", true), tab).path("result").path("value");
    }

    /// The same paths of github.com asked all at once from inside the page: path to body.
    Map<String, String> get(List<String> paths) throws Exception {
        var out = new HashMap<String, String>();
        var js = "Promise.all(" + M.writeValueAsString(paths) + ".map(p=>fetch(p,{headers:{accept:'application/json','x-requested-with':'XMLHttpRequest'}})"
            + ".then(r=>r.ok?r.text():'').catch(()=>'').then(t=>[p,t])))";
        evaluate(js).forEach(pair -> out.put(pair.path(0).asText(), pair.path(1).asText()));
        return out;
    }

    /// The Cookie header of this profile's github.com login, without the per-page session cookie.
    String cookie() throws Exception {
        var keep = Set.of("user_session", "__Host-user_session_same_site", "logged_in", "dotcom_user");
        var parts = new ArrayList<String>();
        for (var c : send("Network.getCookies", Map.of("urls", List.of("https://github.com/")), tab).path("cookies"))
            if (keep.contains(c.path("name").asText())) parts.add(c.path("name").asText() + "=" + c.path("value").asText());
        if (parts.stream().noneMatch(p -> p.startsWith("user_session="))) throw new IllegalStateException("profile " + profile + " is not signed in to github.com");
        return String.join("; ", parts);
    }

    static JsonNode run(List<String> args, String stdin, String profile) throws Exception {
        var command = new ArrayList<String>();
        command.add("cdpg");
        command.addAll(args);
        command.addAll(List.of("--key", "gitgate-usage", "--app", "gitgate", "--profiles", profile, "--domains", "github.com"));
        var p = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try (var in = p.getOutputStream()) { if (stdin != null) in.write(stdin.getBytes(StandardCharsets.UTF_8)); }
        var out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        var code = p.waitFor();
        if (code != 0) throw new IllegalStateException(code == 3 ? "cdpgate refused the browser for " + profile : "cdpg failed (" + code + "): is cdpgate running and unlocked?");
        return M.readTree(out);
    }

    @Override public void close() {
        try { send("Target.closeTarget", Map.of("targetId", tab), null); } catch (Exception e) { System.err.println("gitgate: usage tab not closed: " + e.getMessage()); }
    }
}
