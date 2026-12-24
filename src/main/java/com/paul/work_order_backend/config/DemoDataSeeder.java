package com.paul.work_order_backend.config;

import com.paul.work_order_backend.entity.AppUser;
import com.paul.work_order_backend.entity.UserRole;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.entity.WorkSchedule;
import com.paul.work_order_backend.repository.WorkScheduleRepository;
import com.paul.work_order_backend.entity.Priority;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Order(10)
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    public static final String SEED_SCHEDULE_TITLE = "Kiểm tra nguồn BTS";

    private final AppProperties properties;
    private final AppUserRepository userRepository;
    private final WorkScheduleRepository scheduleRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(
            AppProperties properties,
            AppUserRepository userRepository,
            WorkScheduleRepository scheduleRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.scheduleRepository = scheduleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.getSeed().isEnabled()) {
            return;
        }
        AppProperties.Seed seed = properties.getSeed();
        ensureUser("admin.demo", "Quản trị viên", UserRole.ADMIN, seed.getAdminPassword());
        ensureUser("cd.demo", "Điều phối", UserRole.CD, seed.getCdPassword());
        AppUser ftA = ensureUser("ft.a", "FT A", UserRole.FT, seed.getFtaPassword());
        ensureUser("ft.b", "FT B", UserRole.FT, seed.getFtbPassword());

        if (!scheduleRepository.existsByTitle(SEED_SCHEDULE_TITLE)) {
            WorkSchedule schedule = new WorkSchedule();
            schedule.setTitle(SEED_SCHEDULE_TITLE);
            schedule.setCronExpr("0 */5 * * * *");
            schedule.setPriority(Priority.P3);
            schedule.setActive(Boolean.FALSE);
            schedule.setNextRunAt(null);
            schedule.setVersion(1L);
            schedule.setFtUserId(ftA.getId());
            schedule.setDurationMinutes(60);
            scheduleRepository.save(schedule);
            log.info("Seeded default inactive schedule '{}'", SEED_SCHEDULE_TITLE);
        }
    }

    private AppUser ensureUser(String username, String fullName, UserRole role, String rawPassword) {
        return userRepository.findByUsername(username).orElseGet(() -> {
            if (rawPassword == null || rawPassword.length() < 12 || rawPassword.length() > 128) {
                throw new IllegalStateException(
                        "Missing or invalid seed password (12-128 chars) for user '" + username + "'");
            }
            AppUser user = new AppUser();
            user.setUsername(username);
            user.setFullName(fullName);
            user.setRole(role);
            user.setActive(Boolean.TRUE);
            user.setPasswordHash(passwordEncoder.encode(rawPassword));
            AppUser saved = userRepository.save(user);
            log.info("Seeded demo user '{}' with role {}", username, role);
            return saved;
        });
    }
}
