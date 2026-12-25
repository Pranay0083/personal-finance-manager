package com.syfe.finance.auth;

import com.syfe.finance.category.CategoryService;
import com.syfe.finance.domain.AppUser;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates a complete account or rolls back all registration writes. */
@Service
class RegistrationService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final CategoryService categories;

    RegistrationService(UserRepository users, PasswordEncoder encoder, CategoryService categories) {
        this.users = users;
        this.encoder = encoder;
        this.categories = categories;
    }

    @Transactional
    long register(RegisterRequest input) {
        var user = users.save(new AppUser(input.username(), encoder.encode(input.password()),
                input.fullName(), input.phoneNumber()));
        categories.seedDefaults(user);
        return user.getId();
    }
}
