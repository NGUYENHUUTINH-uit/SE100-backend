package com.se100.se100backend.repository.specification;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserSpecificationsTest {

    @Test
    void escapesLikeWildcards() {
        assertThat(UserSpecifications.escapeLike("50%_a\\b")).isEqualTo("50\\%\\_a\\\\b");
    }
}
