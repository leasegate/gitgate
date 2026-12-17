package leasegate.gitgate.app.usage;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Predicate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/// One tab on one site in one browser profile, driven through cdpgate's `cdpg` command under a
/// keyed identity, so one approval lasts for weeks. Parameters go over stdin.
final class Cdp implements AutoCloseable {

    static final ObjectMapper M = new ObjectMapper();
    static final Set<String> GITHUB_LOGIN = Set.of("user_session", "__Host-user_session_same_site", "logged_in", "dotcom_user");
    final String key;
    final String profile;
    final String host;
    final String tab;

    static Cdp github(String profile) throws Exception { return new Cdp("gitgate-usage", profile, "github.com", "https://github.com/robots.txt"); }

    /// Opens `url` in a background tab and waits until the page on `host` has loaded. cdpgate keeps one
    /// grant per `key`, so each site has its own key and their approvals do not replace each other.
    Cdp(String key, String profile, String host, String url) throws Exception {
        this.key = key;
        this.profile = profile;
        this.host = host;
        var grant = run(List.of("approve", "--minutes", "43200"), null);
        var context = grant.path("profiles").path(0).path("contextId").asText();
        if (context.isEmpty()) throw new IllegalStateException("cdpgate gave no profile for " + profile);
        tab = send("Target.createTarget", Map.of("url", url, "browserContextId", context, "background", true), null).path("targetId").asText();
        evaluate("new Promise(r=>{let t=setInterval(()=>{if(location.host==='" + host + "'&&document.readyState==='complete'){clearInterval(t);r(1)}},100)})");
    }

    JsonNode send(String method, Map<String, ?> params, String target) throws Exception {
        var args = new ArrayList<>(List.of("send", method, "--params-stdin", "--timeout", "40000"));
        if (target != null) args.addAll(List.of("--target", target));
        var reply = run(args, M.writeValueAsString(params));
        if (reply.has("error")) throw new IllegalStateException(reply.path("error").path("message").asText());
        return reply.path("result");
    }

    JsonNode evaluate(String js) throws Exception {
        return send("Runtime.evaluate", Map.of("expression", js, "awaitPromise", true, "returnByValue", true), tab).path("result").path("value");
    }

    /// The same paths of the site asked all at once from inside the page: path to body.
    Map<String, String> get(List<String> paths) throws Exception {
        var out = new HashMap<String, String>();
        var js = "Promise.all(" + M.writeValueAsString(paths) + ".map(p=>fetch(p,{headers:{accept:'application/json','x-requested-with':'XMLHttpRequest'}})"
            + ".then(r=>r.ok?r.text():'').catch(()=>'').then(t=>[p,t])))";
        evaluate(js).forEach(pair -> out.put(pair.path(0).asText(), pair.path(1).asText()));
        return out;
    }

    /// The Cookie header of this profile's github.com login, without the per-page session cookie.
    String cookie() throws Exception {
        var c = cookie(GITHUB_LOGIN::contains);
        if (!c.contains("user_session=")) throw new IllegalStateException("profile " + profile + " is not signed in to github.com");
        return c;
    }

    /// The Cookie header of the cookies this profile holds for the site whose names `keep` accepts, read through the tab.
    String cookie(Predicate<String> keep) throws Exception {
        var parts = new ArrayList<String>();
        for (var c : send("Network.getCookies", Map.of("urls", List.of("https://" + host + "/")), tab).path("cookies"))
            if (keep.test(c.path("name").asText())) parts.add(c.path("name").asText() + "=" + c.path("value").asText());
        return String.join("; ", parts);
    }

    JsonNode run(List<String> args, String stdin) throws Exception {
        var command = new ArrayList<String>();
        command.add("cdpg");
        command.addAll(args);
        command.addAll(List.of("--key", key, "--app", "gitgate", "--profiles", profile, "--domains", host));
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
