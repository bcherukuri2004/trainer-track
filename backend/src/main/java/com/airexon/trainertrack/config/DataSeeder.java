package com.airexon.trainertrack.config;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.airexon.trainertrack.branch.Branch;
import com.airexon.trainertrack.branch.BranchRepository;
import com.airexon.trainertrack.branch.QrCodes;
import com.airexon.trainertrack.user.PasswordPolicy;
import com.airexon.trainertrack.user.Role;
import com.airexon.trainertrack.user.User;
import com.airexon.trainertrack.user.UserRepository;

/**
 * Creates the first administrator from ADMIN_EMAIL / ADMIN_PASSWORD when no admin exists yet,
 * and (dev only, app.demo-data=true) a demo trainer and branches.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository users;
    private final BranchRepository branches;
    private final PasswordEncoder encoder;
    private final AppProperties props;

    public DataSeeder(UserRepository users, BranchRepository branches, PasswordEncoder encoder, AppProperties props) {
        this.users = users;
        this.branches = branches;
        this.encoder = encoder;
        this.props = props;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedAdmin();
        if (props.demoData()) {
            seedDemo();
        }
    }

    private void seedAdmin() {
        if (users.existsByRole(Role.ADMIN)) {
            return;
        }
        AppProperties.BootstrapAdmin a = props.bootstrapAdmin();
        if (a == null || a.email() == null || a.email().isBlank() || a.password() == null || a.password().isBlank()) {
            log.warn("No administrator exists. Set ADMIN_EMAIL and ADMIN_PASSWORD to create one on startup.");
            return;
        }
        PasswordPolicy.check(a.password());
        String name = a.name() == null || a.name().isBlank() ? "Administrator" : a.name();
        users.save(new User(name, a.email().trim().toLowerCase(Locale.ROOT), null, encoder.encode(a.password()),
                Role.ADMIN));
        log.info("Created initial administrator {}", a.email());
    }

    private void seedDemo() {
        if (branches.count() == 0) {
            branches.save(new Branch("HYD-LKP", "Hyderabad - Lakdikapul (Corporate)",
                    "Mustafa Tower, Red Hills Road, Lakdikapul, Hyderabad 500004", 17.4036, 78.4620, 150,
                    QrCodes.newToken()));
            branches.save(new Branch("HYD-BJH", "Hyderabad - Banjara Hills",
                    "KGF Towers, Masab Tank, Banjara Hills, Hyderabad 500028", 17.4009, 78.4553, 150,
                    QrCodes.newToken()));
            log.info("Seeded demo branches");
        }
        if (!users.existsByEmailIgnoreCase("trainer@trainertrack.local")) {
            users.save(new User("Demo Trainer", "trainer@trainertrack.local", "+91 90000 00000",
                    encoder.encode("Trainer@123"), Role.TRAINER));
            log.info("Seeded demo trainer trainer@trainertrack.local");
        }
    }
}
