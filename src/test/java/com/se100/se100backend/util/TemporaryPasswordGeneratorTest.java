package com.se100.se100backend.util;

import com.se100.se100backend.dto.PasswordPolicy;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class TemporaryPasswordGeneratorTest {

    @RepeatedTest(50)
    void satisfiesPasswordPolicyAndAvoidsAmbiguousCharacters() {
        String password = TemporaryPasswordGenerator.generate();

        assertThat(password).hasSize(12).matches(PasswordPolicy.REGEX).doesNotContainPattern("[O0Il1]");
    }

    @Test
    void generatesDifferentPasswords() {
        Set<String> passwords = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            passwords.add(TemporaryPasswordGenerator.generate());
        }
        assertThat(passwords).hasSize(100);
    }
}
