package com.slayo.auth.tools;

import com.slayo.auth.model.User;
import com.slayo.auth.repository.UserRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Promote or demote a superadmin, same job as the old app/make_admin.py.
 *
 * <pre>
 * java -jar auth.jar --spring.main.web-application-type=none --promote-admin=you@studio.com
 * java -jar auth.jar --spring.main.web-application-type=none --revoke-admin=you@studio.com
 * </pre>
 */
@Component
public class AdminTool implements ApplicationRunner {

    private final UserRepository users;

    public AdminTool(UserRepository users) {
        this.users = users;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean revoke = args.containsOption("revoke-admin");
        boolean promote = args.containsOption("promote-admin");
        if (!revoke && !promote) {
            return;
        }

        String option = revoke ? "revoke-admin" : "promote-admin";
        var values = args.getOptionValues(option);
        if (values == null || values.isEmpty()) {
            System.out.println("usage: --" + option + "=<email>");
            return;
        }

        String email = values.getFirst().trim().toLowerCase();
        User user = users.findByEmail(email).orElse(null);
        if (user == null) {
            System.out.println("no user with email: " + email);
            return;
        }

        user.setSuperadmin(!revoke);
        users.save(user);
        System.out.println((revoke ? "demoted " : "promoted ") + email
                + " (id=" + user.getId() + ") -> is_superadmin=" + user.isSuperadmin());
    }
}
