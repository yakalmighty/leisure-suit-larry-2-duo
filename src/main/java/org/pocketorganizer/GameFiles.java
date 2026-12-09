package org.pocketorganizer;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

final class GameFiles {
    record Resource(String name, int size, String sha256) {}

    // English DOS data from the supported GOG release. No game data ships here.
    static final Resource[] REQUIRED = {
        new Resource("RESOURCE.MAP", 4758, "ade055e03c9e042e2f5fe989bb0c60998c9b097768a59dace8ed265ddcf7b7f1"),
        new Resource("RESOURCE.001", 477625, "60b61bc386b1ec10ebec204e7ebedf4665f757ea38f248b40b317b16715a2812"),
        new Resource("RESOURCE.002", 406935, "f3cb4b07fe5a31393eebd79dc93921d9a4c7b6de400544aea14f9cf7963c275c"),
        new Resource("RESOURCE.003", 592533, "aa288d640b446d7275f9e79ffb348ff89fe62d1afd53fd56e613eed1a976427d")
    };
    static final String LAUNCHER = "Larry.scummvm";

    static boolean isInstalled(File folder) {
        if (!new File(folder, LAUNCHER).isFile()) return false;
        for (Resource resource : REQUIRED)
            if (!new File(folder, resource.name()).isFile()) return false;
        return true;
    }

    static void verify(File folder) throws IOException {
        for (Resource resource : REQUIRED) {
            File file = new File(folder, resource.name());
            if (!file.isFile()) throw new IOException("Missing " + resource.name());
            if (file.length() != resource.size() || !resource.sha256().equals(digest(file)))
                throw unsupported(resource);
        }
    }

    static IOException unsupported(Resource resource) {
        return new IOException(resource.name() + " does not match the supported English DOS GOG release.");
    }

    private static String digest(File file) throws IOException {
        try (FileInputStream input = new FileInputStream(file)) {
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[16_384];
            int read;
            while ((read = input.read(buffer)) != -1) sha256.update(buffer, 0, read);
            StringBuilder result = new StringBuilder(64);
            for (byte value : sha256.digest()) result.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            return result.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }
}
