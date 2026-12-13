package br.voy.infrastructure.curator;

import br.voy.domain.entity.Curator;
import br.voy.domain.entity.User;
import br.voy.domain.repository.CuratorRepository;
import br.voy.domain.repository.UserRepository;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "voy.places.curators.seed-enabled", matchIfMissing = true)
public class LaunchCuratorSeed implements ApplicationRunner {

    static final String RESOURCE = "curators/launch-curators.txt";

    private final UserRepository userRepository;
    private final CuratorRepository curatorRepository;

    public LaunchCuratorSeed(UserRepository userRepository, CuratorRepository curatorRepository) {
        this.userRepository = userRepository;
        this.curatorRepository = curatorRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        load();
    }

    public int load() {
        int created = 0;
        for (Long userId : readUserIds()) {
            Optional<User> user = userRepository.findById(userId);
            if (user == null || user.isEmpty()) {
                continue;
            }
            if (curatorRepository.findByUserId(userId).isPresent()) {
                continue;
            }
            curatorRepository.save(
                    Curator.builder()
                            .userId(userId)
                            .active(true)
                            .createdAt(LocalDateTime.now())
                            .build());
            created++;
        }
        return created;
    }

    public List<Long> readUserIds() {
        List<Long> ids = new ArrayList<>();
        ClassPathResource resource = new ClassPathResource(RESOURCE);
        if (!resource.exists()) {
            return ids;
        }
        try (InputStream input = resource.getInputStream();
                BufferedReader reader =
                        new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.contains("@")) {
                    continue;
                }
                ids.add(Long.valueOf(trimmed));
            }
        } catch (Exception ex) {
            throw new IllegalStateException("launch curator seed unreadable", ex);
        }
        return ids;
    }
}
