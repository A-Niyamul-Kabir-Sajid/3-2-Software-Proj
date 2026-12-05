package edu.kuet.classsync.upload.drive;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class TokenEncryptorTest {

    @Test
    void roundTripEncryptsAndDecryptsRefreshToken() {
        TokenEncryptor encryptor = new TokenEncryptor("my-super-secret-drive-key-32bytes!", "fallback");
        String cipher = encryptor.encrypt("1//0g-refresh-token-abc");

        assertThat(cipher).startsWith("v1:");
        assertThat(cipher).doesNotContain("1//0g-refresh-token-abc");
        assertThat(encryptor.decrypt(cipher)).isEqualTo("1//0g-refresh-token-abc");
    }

    @Test
    void usesUniqueRandomIvPerEncryption() {
        TokenEncryptor encryptor = new TokenEncryptor("my-super-secret-drive-key-32bytes!", "fallback");
        String c1 = encryptor.encrypt("same-token");
        String c2 = encryptor.encrypt("same-token");

        assertThat(c1).isNotEqualTo(c2);
        assertThat(encryptor.decrypt(c1)).isEqualTo("same-token");
        assertThat(encryptor.decrypt(c2)).isEqualTo("same-token");
    }

    @Test
    void tamperedCiphertextFailsDecryption() {
        TokenEncryptor encryptor = new TokenEncryptor("my-super-secret-drive-key-32bytes!", "fallback");
        String cipher = encryptor.encrypt("secret-token");
        String tampered = cipher.substring(0, cipher.length() - 2) + "AA";

        assertThatThrownBy(() -> encryptor.decrypt(tampered))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void wrongKeyCannotDecryptToken() {
        TokenEncryptor writer = new TokenEncryptor("key-one-secret-32-bytes-minimum!", "fallback");
        TokenEncryptor reader = new TokenEncryptor("key-two-different-32-bytes-min!!", "fallback");
        String cipher = writer.encrypt("secret-token");

        assertThatThrownBy(() -> reader.decrypt(cipher))
                .isInstanceOf(IllegalStateException.class);
    }
}
