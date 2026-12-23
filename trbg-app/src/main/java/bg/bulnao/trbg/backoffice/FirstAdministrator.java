package bg.bulnao.trbg.backoffice;

import bg.bulnao.trbg.kernel.BgNationalIdentifiers;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Дава на началния акаунт {@code admin} данните на първия истински администратор от .env — личните данни не
 * стоят в кода. Действа само докато акаунтът е с измисленото ЕГН от V15; после промените в .env не му влияят.
 */
@Component
public class FirstAdministrator {

    private static final Logger log = LoggerFactory.getLogger(FirstAdministrator.class);
    private static final String SEED_IDENTIFIER = "7501011232";

    private final JdbcTemplate jdbc;
    private final String personIdentifier;
    private final String fullName;

    public FirstAdministrator(JdbcTemplate jdbc,
                              @Value("${trbg.admin.person-identifier:}") String personIdentifier,
                              @Value("${trbg.admin.full-name:}") String fullName) {
        this.jdbc = jdbc;
        this.personIdentifier = personIdentifier.trim();
        this.fullName = fullName.trim();
    }

    /** Преди да се приемат заявки; JdbcTemplate се създава след миграциите. */
    @PostConstruct
    public void apply() {
        if (!personIdentifier.isEmpty()) {
            if (fullName.isEmpty() || !BgNationalIdentifiers.validate(personIdentifier).valid()) {
                throw new IllegalStateException(
                        "TRBG_ADMIN_PERSON_IDENTIFIER не е валидно ЕГН/ЛНЧ или липсва TRBG_ADMIN_FULL_NAME.");
            }
            int updated = jdbc.update("""
                    UPDATE user_account SET person_identifier = ?, full_name = ?, active = TRUE
                    WHERE username = 'admin' AND person_identifier = ?
                      AND NOT EXISTS (SELECT 1 FROM user_account
                                      WHERE username <> 'admin' AND (person_identifier = ? OR username = ?))
                    """, personIdentifier, fullName, SEED_IDENTIFIER, personIdentifier, personIdentifier);
            if (updated > 0) {
                log.info("Акаунтът admin е активиран с данните от TRBG_ADMIN_*.");
            }
        }
        Integer administrators = jdbc.queryForObject("""
                SELECT count(*) FROM user_account
                WHERE role = 'ADMINISTRATOR' AND active AND person_identifier <> ?""", Integer.class, SEED_IDENTIFIER);
        if (administrators == null || administrators == 0) {
            log.error("Няма активен администратор с истинско ЕГН — задайте TRBG_ADMIN_PERSON_IDENTIFIER и "
                    + "TRBG_ADMIN_FULL_NAME (docs/backoffice-cert-auth.md § 2.6).");
        }
    }
}
