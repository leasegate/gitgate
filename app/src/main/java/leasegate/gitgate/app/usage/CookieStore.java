package leasegate.gitgate.app.usage;

import java.util.Optional;

/// Where an account's github.com cookie is kept: the tray's vault.
public interface CookieStore {
    Optional<String> cookie(String account);
    void keep(String account, String cookie);
}
