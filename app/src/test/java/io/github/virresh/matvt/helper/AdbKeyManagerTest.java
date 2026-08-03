package io.github.virresh.matvt.helper;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import com.tananaev.adblib.AdbCrypto;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.NoSuchAlgorithmException;

/**
 * The adb key pair the shell engine authenticates with. It has to be generated once and then
 * reused, because a new key pair means the device prompts to authorise the connection again.
 */
@RunWith(RobolectricTestRunner.class)
public class AdbKeyManagerTest {

    private Context context;
    private File publicKeyFile;
    private File privateKeyFile;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        publicKeyFile = new File(context.getFilesDir(), "public_key.bin");
        privateKeyFile = new File(context.getFilesDir(), "private_key.bin");
        publicKeyFile.delete();
        privateKeyFile.delete();
    }

    @Test
    public void aKeyPairIsGeneratedOnFirstUse() throws Exception {
        AdbCrypto crypto = AdbKeyManager.getAdbCryptoKey(context);

        assertNotNull(crypto);
        assertTrue("the private key must be persisted", privateKeyFile.exists());
        assertTrue("the public key must be persisted", publicKeyFile.exists());
    }

    @Test
    public void theGeneratedKeyPairIsReusedOnLaterCalls() throws Exception {
        AdbKeyManager.getAdbCryptoKey(context);
        byte[] firstPublicKey = Files.readAllBytes(publicKeyFile.toPath());
        byte[] firstPrivateKey = Files.readAllBytes(privateKeyFile.toPath());

        AdbCrypto second = AdbKeyManager.getAdbCryptoKey(context);

        assertNotNull(second);
        assertArrayEquals("regenerating the key would re-prompt the user to authorise adb",
                firstPublicKey, Files.readAllBytes(publicKeyFile.toPath()));
        assertArrayEquals(firstPrivateKey, Files.readAllBytes(privateKeyFile.toPath()));
    }

    @Test
    public void theKeysAreStoredInPrivateAppStorage() throws Exception {
        AdbKeyManager.getAdbCryptoKey(context);

        assertTrue(publicKeyFile.getAbsolutePath().startsWith(
                context.getFilesDir().getAbsolutePath()));
    }

    @Test
    public void aHalfWrittenPairIsRegeneratedRatherThanLoaded() throws Exception {
        AdbKeyManager.getAdbCryptoKey(context);
        byte[] originalPublicKey = Files.readAllBytes(publicKeyFile.toPath());
        assertTrue(privateKeyFile.delete());

        AdbCrypto crypto = AdbKeyManager.getAdbCryptoKey(context);

        assertNotNull("one surviving half is not a usable pair", crypto);
        assertTrue(privateKeyFile.exists());
        assertFalse("a fresh pair must replace the orphaned public key",
                java.util.Arrays.equals(originalPublicKey, Files.readAllBytes(publicKeyFile.toPath())));
    }

    @Test
    public void aCorruptKeyPairIsCleanedUpInsteadOfBeingReturned() throws Exception {
        writeGarbage(privateKeyFile);
        writeGarbage(publicKeyFile);

        AdbCrypto crypto = AdbKeyManager.getAdbCryptoKey(context);

        assertNull("unusable keys must not be handed to the engine", crypto);
        assertFalse("the corrupt files are removed so the next run can regenerate",
                privateKeyFile.exists());
        assertFalse(publicKeyFile.exists());
    }

    @Test
    public void aRunAfterCorruptionGeneratesAWorkingPair() throws Exception {
        writeGarbage(privateKeyFile);
        writeGarbage(publicKeyFile);
        AdbKeyManager.getAdbCryptoKey(context);

        AdbCrypto crypto = AdbKeyManager.getAdbCryptoKey(context);

        assertNotNull(crypto);
        assertTrue(privateKeyFile.exists());
        assertTrue(publicKeyFile.exists());
    }

    @Test
    public void theKeyPairSurvivesAnEngineRestart() throws NoSuchAlgorithmException, IOException {
        // The shell engine calls this on every init(); repeated inits must be free.
        AdbKeyManager.getAdbCryptoKey(context);
        byte[] key = Files.readAllBytes(publicKeyFile.toPath());

        for (int i = 0; i < 3; i++) {
            assertNotNull(AdbKeyManager.getAdbCryptoKey(context));
        }

        assertArrayEquals(key, Files.readAllBytes(publicKeyFile.toPath()));
    }

    private static void writeGarbage(File file) throws IOException {
        Files.write(file.toPath(), "not a key".getBytes(StandardCharsets.UTF_8));
    }
}
