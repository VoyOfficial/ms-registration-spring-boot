package br.voy.infrastructure.curator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.Curator;
import br.voy.domain.entity.User;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.UserRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class LaunchCuratorSeedTest {

    @Test
    @DisplayName("The launch loader seeds 5 to 10 curators for existing users and does not repeat")
    void loaderSeedsExistingUsers() {
        Map<Long, User> users = new HashMap<>();
        Map<Long, Curator> curators = new HashMap<>();
        LaunchCuratorSeed seed = new LaunchCuratorSeed(users(users), curators(curators));
        List<Long> ids = seed.readUserIds();
        assertTrue(ids.size() >= 5 && ids.size() <= 10);
        for (Long id : ids) {
            users.put(id, User.builder().id(id).name("curator").build());
        }

        assertEquals(ids.size(), seed.load());
        assertEquals(0, seed.load());
        assertEquals(ids.size(), curators.size());
        assertTrue(curators.values().stream().allMatch(Curator::isActive));
    }

    private static UserRepository users(Map<Long, User> users) {
        return new UserRepository() {
            @Override
            public User saveUser(User userDomain) {
                users.put(userDomain.getId(), userDomain);
                return userDomain;
            }

            @Override
            public Optional<User> findById(Long userId) {
                return Optional.ofNullable(users.get(userId));
            }

            @Override
            public Optional<User> findByCpf(String cpf) {
                return Optional.empty();
            }
        };
    }

    private static CuratorRepository curators(Map<Long, Curator> curators) {
        return new CuratorRepository() {
            @Override
            public Optional<Curator> findActiveByUserId(Long userId) {
                Curator curator = curators.get(userId);
                if (curator == null || !curator.isActive()) {
                    return Optional.empty();
                }
                return Optional.of(curator);
            }

            @Override
            public Optional<Curator> findByUserId(Long userId) {
                return Optional.ofNullable(curators.get(userId));
            }

            @Override
            public Curator save(Curator curator) {
                curators.put(curator.getUserId(), curator);
                return curator;
            }

            @Override
            public long countActive() {
                return curators.values().stream().filter(Curator::isActive).count();
            }
        };
    }
}
