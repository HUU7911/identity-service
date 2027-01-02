package com.api.identity.repository;

import com.api.identity.IntegrationTestSupport;
import com.api.identity.entity.User;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class UserRepositoryTest extends IntegrationTestSupport {

    @Autowired UserRepository repository;
    @Autowired EntityManager entityManager;

    @Test
    void findsByEncodedColumnsAndStoresBase64() {
        String name = unique();
        var user = repository.saveAndFlush(User.builder()
                .username(name).email(name + "@test.com").password("hash-" + name).build());
        entityManager.clear();

        assertThat(repository.findByUsername(name)).isPresent();
        assertThat(repository.findByEmail(name + "@test.com")).isPresent();
        assertThat(repository.existsByEmail(name + "@test.com")).isTrue();

        Object raw = entityManager.createNativeQuery("select username from users where id = ?1")
                .setParameter(1, user.getId()).getSingleResult();
        assertThat(raw).isNotEqualTo(name);
    }
}