package leasegate.gitgate.app;

import java.nio.file.Files;
import java.nio.file.Path;

import leasegate.core.access.PassphraseGate;
import leasegate.gitgate.core.Places;
import leasegate.sshagent.AgentKey;
import leasegate.sshagent.VaultKeys;
import leasegate.vault.Vault;

/// For a CI runner only: gives a machine with no gitgate yet one invented account with a new key and a
/// token that is no token, and the passphrase to unlock it with. Refuses to touch an existing home.
/// Arguments: passphrase, the real gh, the real git, the account's folder.
public class PrepareTrialHome {

    public static void main(String[] args) throws Exception {
        if (Files.exists(Places.settings())) throw new IllegalStateException("not on a machine that already has " + Places.settings());
        Files.createDirectories(Places.home());
        Files.writeString(Places.settings(), """
            [binaries]
            gh = '%s'
            git = '%s'

            [[account]]
            id = "trial"
            name = "Trial"
            userName = "Trial User"
            userEmail = "trial@example.org"
            orgs = ["trial-org"]
            paths = ['%s']
            """.formatted(args[1], args[2], Path.of(args[3]).toAbsolutePath()));
        new PassphraseGate(Places.passphrase()).setInitialPassphrase(args[0]);
        try (var vault = Vault.create(Places.vault(), args[0]).vault()) {
            new VaultKeys(vault, Places.publicKey("trial").getParent()).put("trial", AgentKey.generate("trial"));
            vault.put(Secrets.token("trial", false), "not-a-token");
        }
        System.out.println("prepared " + Places.home());
    }
}
