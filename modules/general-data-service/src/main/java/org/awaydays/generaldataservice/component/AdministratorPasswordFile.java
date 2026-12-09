package org.awaydays.generaldataservice.component;

import org.awaydays.generaldataservice.configuration.SetupProperties;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Component
public class AdministratorPasswordFile {
    private final Path destination;
    private final Path pending;

    public AdministratorPasswordFile(SetupProperties setupProperties) throws NoSuchAlgorithmException {
        String username = setupProperties.adminUsername();
        String suffix = "";
        if (!username.equals("Administrator")) {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(username.getBytes(StandardCharsets.UTF_8));
            suffix = "-" + HexFormat.of().formatHex(digest);
        }
        destination =
                setupProperties.credentialDirectory().resolve("administrator" + suffix + "-password");
        pending = destination.resolveSibling(destination.getFileName() + ".pending");
    }

    public String prepare(boolean resume) throws IOException {
        if (Files.notExists(pending)) {
            if (resume)
                throw new IllegalStateException(
                        "Recover the pending administrator credential before retrying setup");
            stagePassword();
        }
        return Files.readString(pending).stripTrailing();
    }

    public boolean publishIfPending() throws IOException {
        if (Files.notExists(pending)) return false;
        Files.move(pending, destination, StandardCopyOption.ATOMIC_MOVE);
        return true;
    }

    public String filename() {
        return destination.getFileName().toString();
    }

    private void stagePassword() throws IOException {
        byte[] random = new byte[32];
        new SecureRandom().nextBytes(random);
        var mode =
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));
        Path temp = Files.createTempFile(destination.getParent(), ".administrator-", ".tmp", mode);
        try {
            Files.writeString(
                    temp, Base64.getUrlEncoder().withoutPadding().encodeToString(random) + "\n");
            Files.createLink(pending, temp);
        } finally {
            Files.delete(temp);
        }
    }
}
